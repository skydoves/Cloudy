#!/usr/bin/env python3
"""Creates the project an agent works in: make_run.py <runs dir> <arm>.<agent>.<task>.<n>"""
import re, shutil, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent


def make(runs, name):
    task = name.split(".")[2]
    project = Path(runs) / name / "project"
    shutil.copytree(HERE / "project", project)
    app = project / "src/commonMain/kotlin/app"
    app.mkdir(parents=True, exist_ok=True)
    for file in (HERE / "tasks" / task).glob("*.kt"):
        if file.name != "Check.kt":
            shutil.copy(file, app)
    version = HERE / "tasks" / task / "cloudy-version.txt"
    if version.exists():
        build = project / "build.gradle.kts"
        text = re.sub(r"(cloudy:)[\w.-]+", rf"\g<1>{version.read_text().strip()}", build.read_text())
        # The older versions have no cloudy-shaders.
        build.write_text(re.sub(r".*cloudy-shaders:.*\n", "", text))
    return project


if __name__ == "__main__":
    print(make(*sys.argv[1:3]))
