"""Reports which screenshots a pull request changes compared with main.

`compare` runs in the pull request's own job and needs Pillow. It writes report.json and, for every
case that is not identical, the images to show.

`render` runs in the job that may write to the repository. The report comes from the pull request, so
nothing in it is trusted: `render` checks every field before it reaches the comment or a file path.
"""

import argparse
import json
import re
import shutil
from pathlib import Path

MARKER = "<!-- roborazzi-screenshot-diff -->"
HOST_GROUP = "JVM"

# The captures are identical from run to run, so this only absorbs rounding.
TOLERANCE = 2

MAX_IMAGE_ROWS = 60
MAX_IMAGE_BYTES = 5_000_000

DEVICE_FILE = re.compile(r"band_api([0-9]{2})_([A-Za-z0-9_]+)_actual\.png")
GROUP = re.compile(r"API [0-9]{2}|JVM")
CASE = re.compile(r"[A-Za-z0-9_]{1,80}")
SHA = re.compile(r"[0-9a-f]{40}")
IMAGES = {"changed": ("main", "pr", "diff"), "new": ("pr",), "missing": ("main",)}


def device_captures(folder):
    found = {}
    for path in sorted(Path(folder).rglob("*.png")):
        match = DEVICE_FILE.fullmatch(path.name)
        if match:
            found[f"API {match[1]}", match[2]] = path
    return found


def host_captures(references, results=None):
    """The committed reference images, replaced by what the run drew where it did not match them."""
    found = {(HOST_GROUP, p.stem): p for p in sorted(Path(references).glob("*.png"))}
    if results:
        for path in sorted(Path(results).rglob("*_actual.png")):
            found[HOST_GROUP, path.stem.removesuffix("_actual")] = path
    return found


def difference(before, after):
    """Returns the share of changed pixels in percent and an image that marks them in red."""
    from PIL import Image, ImageChops

    before, after = before.convert("RGBA"), after.convert("RGBA")
    if before.size != after.size:
        return 100.0, Image.new("RGB", after.size, "red")
    channels = [
        band.point(lambda v: 255 if v > TOLERANCE else 0)
        for band in ImageChops.difference(before, after).split()
    ]
    mask = channels[0]
    for channel in channels[1:]:
        mask = ImageChops.lighter(mask, channel)
    changed = mask.histogram()[255]
    if changed == 0:
        return 0.0, None
    faded = Image.blend(
        after.convert("L").convert("RGB"), Image.new("RGB", after.size, "white"), 0.7
    )
    faded.paste("red", mask=mask)
    return 100.0 * changed / (after.width * after.height), faded


def image_name(group, case, kind):
    return f"{group.replace(' ', '').lower()}-{case}-{kind}.png"


def compare(base, pull, out):
    from PIL import Image

    images = Path(out) / "images"
    images.mkdir(parents=True, exist_ok=True)
    cases, unchanged = [], 0
    for key in sorted(base.keys() | pull.keys()):
        group, case = key
        entry = {"group": group, "case": case}
        if key not in pull:
            entry["state"] = "missing"
            shutil.copy(base[key], images / image_name(group, case, "main"))
        elif key not in base:
            entry["state"] = "new"
            shutil.copy(pull[key], images / image_name(group, case, "pr"))
        else:
            with Image.open(base[key]) as before, Image.open(pull[key]) as after:
                percent, marked = difference(before, after)
            if marked is None:
                unchanged += 1
                continue
            entry |= {"state": "changed", "percent": round(percent, 2)}
            shutil.copy(base[key], images / image_name(group, case, "main"))
            shutil.copy(pull[key], images / image_name(group, case, "pr"))
            marked.save(images / image_name(group, case, "diff"))
        cases.append(entry)
    return {"unchanged": unchanged, "cases": cases}


def is_count(value):
    return isinstance(value, int) and not isinstance(value, bool) and 0 <= value < 10_000


def checked(report):
    """Returns the report with only the fields `render` uses, or raises ValueError."""
    if not isinstance(report, dict) or not is_count(report.get("unchanged")):
        raise ValueError("bad report")
    base, behind = report.get("base"), report.get("behind")
    if base is not None and not (isinstance(base, str) and SHA.fullmatch(base)):
        raise ValueError("bad base")
    if not is_count(behind) or not isinstance(report.get("cases"), list):
        raise ValueError("bad report")
    cases = []
    for entry in report["cases"]:
        if not isinstance(entry, dict):
            raise ValueError("bad case")
        group, case, state = (entry.get(k) for k in ("group", "case", "state"))
        if not all(isinstance(v, str) for v in (group, case, state)):
            raise ValueError("bad case")
        if not GROUP.fullmatch(group) or not CASE.fullmatch(case) or state not in IMAGES:
            raise ValueError("bad case")
        percent = entry.get("percent", 0)
        if isinstance(percent, bool) or not isinstance(percent, (int, float)):
            raise ValueError("bad case")
        if not 0 <= percent <= 100:
            raise ValueError("bad case")
        cases.append({"group": group, "case": case, "state": state, "percent": percent})
    return {"base": base, "behind": behind, "unchanged": report["unchanged"], "cases": cases}


def is_png(path):
    if path.parent.is_symlink() or path.is_symlink() or not path.is_file():
        return False
    if path.stat().st_size > MAX_IMAGE_BYTES:
        return False
    with path.open("rb") as file:
        return file.read(8) == b"\x89PNG\r\n\x1a\n"


def render(report, images, publish, image_url, run_url, succeeded):
    """Returns the comment and copies the images it shows into [publish]."""
    lines = [MARKER, "### Screenshots", ""]
    if not succeeded:
        lines += [f":x: The [screenshot run]({run_url}) did not succeed.", ""]
    if report is None:
        return "\n".join(lines + [f"There is no comparison for this [run]({run_url}).", ""])
    if report["base"] is None:
        lines += ["No finished run of `main` was found to compare with.", ""]
        return "\n".join(lines)

    cases = report["cases"]
    total = report["unchanged"] + len(cases)
    behind = report["behind"]
    against = f"`main` at {report['base'][:9]}"
    if behind:
        against += f", {behind} commit{'s' if behind > 1 else ''} before this pull request's base"
    counts = [
        f"{sum(c['state'] == state for c in cases)} {state}"
        for state in ("changed", "new", "missing")
        if any(c["state"] == state for c in cases)
    ]
    if not cases:
        lines += [f"No change in {total} screenshots, compared with {against}.", ""]
        return "\n".join(lines)
    lines += [f"**{', '.join(counts)}** of {total} screenshots, compared with {against}.", ""]

    shown = 0
    publish = Path(publish)

    def cell(entry, kind):
        name = image_name(entry["group"], entry["case"], kind)
        source = Path(images) / name
        if not is_png(source):
            return "not available"
        publish.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, publish / name)
        return f'<img src="{image_url}/{name}?raw=true" width="220">'

    titles = {
        "changed": ("Changed", "| Case | `main` | This pull request | Changed pixels |"),
        "new": ("New", "| Case | This pull request |"),
        "missing": ("Missing", "| Case | `main` |"),
    }
    for state, (title, header) in titles.items():
        rows = [c for c in cases if c["state"] == state]
        if not rows:
            continue
        lines += [f"#### {title}", ""]
        if state == "missing":
            lines += ["The test was removed, or it failed before it could capture.", ""]
        lines += [header, "|---" * (header.count("|") - 1) + "|"]
        for entry in rows:
            label = f"{entry['group']} `{entry['case']}`"
            if state == "changed":
                label += f"<br>{max(entry['percent'], 0.01):.2f}% of pixels"
            if shown < MAX_IMAGE_ROWS:
                cells = [cell(entry, kind) for kind in IMAGES[state]]
            else:
                cells = ["see the run"] * len(IMAGES[state])
            shown += 1
            lines.append("| " + " | ".join([label, *cells]) + " |")
        lines.append("")
    lines += [f"[Run]({run_url})", ""]
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)

    command = commands.add_parser("compare")
    command.add_argument("--base-sha", default="")
    command.add_argument("--behind", type=int, default=0)
    command.add_argument("--base-device", required=True)
    command.add_argument("--base-host", required=True)
    command.add_argument("--pull-device", required=True)
    command.add_argument("--pull-host", required=True)
    command.add_argument("--host-results", required=True)
    command.add_argument("--out", required=True)

    command = commands.add_parser("render")
    command.add_argument("--report", required=True)
    command.add_argument("--publish", required=True)
    command.add_argument("--image-url", required=True)
    command.add_argument("--run-url", required=True)
    command.add_argument("--succeeded", choices=("true", "false"), required=True)
    command.add_argument("--out", required=True)

    args = parser.parse_args()
    if args.command == "compare":
        report = {"unchanged": 0, "cases": []}
        if args.base_sha:
            report = compare(
                device_captures(args.base_device) | host_captures(args.base_host),
                device_captures(args.pull_device)
                | host_captures(args.pull_host, args.host_results),
                args.out,
            )
        report |= {"base": args.base_sha or None, "behind": args.behind}
        Path(args.out).mkdir(parents=True, exist_ok=True)
        (Path(args.out) / "report.json").write_text(json.dumps(report, indent=2))
        print(json.dumps(report, indent=2))
    else:
        folder = Path(args.report)
        try:
            report = checked(json.loads((folder / "report.json").read_text()))
        except (OSError, ValueError, RecursionError) as error:
            print(f"No usable report: {error}")
            report = None
        body = render(
            report,
            folder / "images",
            args.publish,
            args.image_url,
            args.run_url,
            args.succeeded == "true",
        )
        Path(args.out).write_text(body)


if __name__ == "__main__":
    main()
