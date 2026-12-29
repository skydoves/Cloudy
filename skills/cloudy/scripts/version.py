"""Inventory plain dependencyInsight output from stdin. No API or upgrade decisions."""
import re
import sys


def inspect(report, expected):
    failed = False
    if len(re.findall(r"^BUILD SUCCESSFUL\b", report, re.M)) != 1 or re.search(
        r"FAILED|^FAILURE:|^BUILD FAILED", report, re.M
    ):
        print("STOP: failed, incomplete or combined builds")
        failed = True

    seen = set()
    selected = {}
    for part in re.split(r"^> Task ", report, flags=re.M)[1:]:
        header, _, body = part.partition("\n")
        task = header.split(" ", 1)[0]
        if not task.endswith(":dependencyInsight"):
            continue
        name = task.removesuffix(":dependencyInsight") or ":"
        if not re.fullmatch(r":[\w.:-]*", name):
            print("STOP: unsupported task name")
            failed = True
            continue
        if name in seen:
            print(name, "STOP: repeated task, separate configurations")
            failed = True
        seen.add(name)
        rows = re.findall(r"^com\.github\.skydoves:(cloudy[\w-]*)(.*)$", body, re.M)
        versions = {tail[1:].strip() for _, tail in rows if tail.startswith(":")}
        issues = []
        if "No dependencies matching" in body or not any(m == "cloudy" for m, _ in rows):
            issues.append("missing core")
        if "FAILED" in header + body:
            issues.append("failed task")
        if any(not re.fullmatch(r":[\w.+-]+", tail.strip()) for _, tail in rows):
            issues.append("substitution or conflict")
        if len(versions) > 1:
            issues.append("conflicting selections")
        if any(m.startswith("cloudy-shaders") for m, _ in rows):
            issues.append("check shaders origin separately")
        if issues or len(versions) != 1:
            print(name, "STOP:", ", ".join(issues) or "unresolved version")
            failed = True
        else:
            selected[name] = versions.pop()
            print(name, "coordinate only:", selected[name], "origin unverified")
    for name in sorted(set(expected) - seen):
        print(name, "STOP: missing report")
        failed = True
    if len(set(selected.values())) > 1:
        print("STOP: conflicting targets", sorted(selected.items()))
        failed = True
    if not seen or "No dependencies matching" in report:
        print("STOP: missing dependency or task")
        failed = True
    if re.search(r"com\.github\.skydoves:cloudy[^\n]* -> ", report):
        print("STOP: inspect substitutions or resolution changes")
        failed = True
    print("STOP: verify repository, revision and API for each target before choosing a route.")
    return 2 if failed else 0


if __name__ == "__main__":
    expected = sys.argv[1:]
    if expected and expected[0] in ("keep", "preview", "1.0.0-alpha01"):
        print("Ignoring legacy destination. Inventory only.")
        expected = expected[1:]
    if any(not re.fullmatch(r":[\w.:-]*", arg) for arg in expected):
        sys.exit("STOP: supply expected module paths such as :shared.")
    sys.exit(inspect(sys.stdin.read(), expected))
