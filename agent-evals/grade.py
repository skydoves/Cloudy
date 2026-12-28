#!/usr/bin/env python3
"""Compiles every submission, then renders it and compares the pictures.

usage: grade.py <runs dir> <local Maven repo that holds Cloudy>

A run is a directory named <arm>.<agent>.<task>.<n> with the project the agent worked in.
Writes result.json next to each run's project and prints a summary.
"""
import collections, json, os, re, shutil, subprocess, sys
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent


def gradle(work, repo, *tasks):
    command = [str(HERE.parent / "gradlew"), "-p", str(work), f"-PcloudyRepo={repo}", "--continue",
               "--console=plain", "--no-build-cache", "--parallel", "--max-workers=4", *tasks]
    done = subprocess.run(command, capture_output=True, text=True)
    return done.stdout + done.stderr


def without_comments(source):
    """Kotlin source without its comments, which can be nested. Strings stay, also when they contain slashes."""
    strings = r'""".*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])+\''
    code, comment = re.compile(rf"/\*|//[^\n]*|{strings}|.", re.S), re.compile(r"/\*|\*/|.", re.S)
    kept, depth, at = [], 0, 0
    while token := (comment if depth else code).match(source, at):
        text, at = token.group(), token.end()
        if text == "/*":
            depth += 1
        elif depth:
            depth -= text == "*/"
        elif not text.startswith("//"):
            kept.append(text)
    return "".join(kept)


def main():
    runs_dir, repo = Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve()
    runs = sorted(p for p in runs_dir.iterdir() if (p / "project").is_dir())
    for run in [r for r in runs if (r / "agent.jsonl").exists() and not (r / "run.json").exists()]:
        print(f"UNFINISHED {run.name}: not graded, run.py repeats it")
        runs.remove(run)
    work = runs_dir / ".grade"
    shutil.rmtree(work, ignore_errors=True)
    work.mkdir()
    shutil.copy(HERE / "grade/build.gradle.kts", work)
    shutil.copy(HERE.parent / "gradle.properties", work)
    settings = (HERE / "project/settings.gradle.kts").read_text()
    modules = {}
    for index, run in enumerate(runs):
        name = f"r{index}"
        modules[name] = run
        task = run.name.split(".")[2]
        # Tests that the agent added stay out: only its code is graded, by the tests of this folder.
        shutil.copytree(run / "project/src/commonMain", work / name / "src/commonMain")
        tests = work / name / "src/desktopTest/kotlin/app"
        tests.mkdir(parents=True)
        shutil.copytree(HERE / "grade/support", tests, dirs_exist_ok=True)
        shutil.copy(HERE / "tasks" / task / "Check.kt", tests)
        version = re.search(r"cloudy:([\w.-]+)", (run / "project/build.gradle.kts").read_text()).group(1)
        (work / name / "gradle.properties").write_text(f"cloudyVersion={version}\n")
        settings += f'\ninclude(":{name}")'
    (work / "settings.gradle.kts").write_text(settings)

    log = gradle(work, repo, "compileKotlinDesktop")
    (runs_dir / "compile.log").write_text(log)
    errors, deprecated = collections.defaultdict(list), collections.defaultdict(list)
    for kind, name, text in re.findall(r"^(e|w): file://\S*?/\.grade/(r\d+)/src/commonMain/(.*)$", log, re.M):
        if kind == "e":
            errors[name].append(text)
        elif "deprecated" in text.lower() or "is deprecated" in text:
            deprecated[name].append(text)
    compiled = set(re.findall(r"^> Task :(r\d+):compileKotlinDesktop$", log, re.M))
    for name in modules:
        if name not in compiled and not errors[name]:
            errors[name].append("the build failed without an error in the source, see compile.log")
    for name, run in modules.items():
        source = "\n".join(p.read_text() for p in (run / "project/src/commonMain").rglob("*.kt"))
        source = without_comments(source)
        (work / name / "src/desktopTest/kotlin/app/Facts.kt").write_text(
            "package app\n\nval source: String = %s\nval deprecations: String = %s\n"
            % tuple(json.dumps(t).replace("$", "\\$") for t in (source, "; ".join(deprecated[name]))))

    log = gradle(work, repo, *[f":{n}:desktopTest" for n in modules if not errors[n]])
    (runs_dir / "test.log").write_text(log)
    table = collections.defaultdict(list)
    for name, run in modules.items():
        checks = {}
        for report in (work / name / "build/test-results/desktopTest").glob("*.xml"):
            for case in ET.parse(report).getroot().iter("testcase"):
                failure = next((n for n in case if n.tag in ("failure", "error", "skipped")), None)
                checks[case.get("name")] = None if failure is None else (failure.get("message") or failure.tag)[:300]
        if not errors[name] and not checks:
            checks["finishes"] = "no test results: the tests timed out or crashed, see test.log"
        result = {
            "compiles": not errors[name],
            "errors": errors[name],
            "checks": checks,
            "pass": not errors[name] and bool(checks) and not any(checks.values()),
        }
        (run / "result.json").write_text(json.dumps(result, indent=2))
        arm, agent, task, _ = run.name.split(".")
        table[(agent, task, arm)].append(result)
        failed = [k for k, v in checks.items() if v is not None]
        print(f"{'PASS' if result['pass'] else 'FAIL'} {run.name} errors={len(errors[name])} failed={failed}")
    print()
    for key, results in sorted(table.items()):
        print(*key, f"compile {sum(r['compiles'] for r in results)}/{len(results)}",
              f"pass {sum(r['pass'] for r in results)}/{len(results)}")


main()
