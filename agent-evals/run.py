#!/usr/bin/env python3
"""Gives the tasks to a coding agent, with and without the skill.

usage: run.py <runs dir> <Maven repo> --arm none|skill --agent sonnet|haiku|opus|codex --mode draft|shell
              [--tasks backdrop,port] [--count 3] [--parallel 4]

draft: the agent cannot build or look into the library, so this is what it writes without trying it.
shell: the agent can also run commands, such as the build.

macOS only. The agent runs in a sandbox that hides the home folder's repositories, other runs and this folder,
and the user's own agent instructions, so that both arms start from the same knowledge.
"""
import argparse, concurrent.futures, json, os, shutil, subprocess, time
from pathlib import Path

from make_run import make

HERE = Path(__file__).resolve().parent
HOME = Path.home()
TASKS = sorted(p.name for p in (HERE / "tasks").iterdir() if p.is_dir())
NOTE = "\n\nNobody can answer questions during this task, so finish it with what you have."
DRAFT = NOTE + (" You cannot build the project, search the web or look for the library's files here: only read and edit the "
                "files of this project. Write the code you believe is right.")


def profile(runs, run, repo, mode):
    hidden = [HOME / "orca", HOME / "nunu-os", HOME / "StudioProjects", HOME / "AGENTS.md", HOME / ".m2",
              HOME / ".claude/CLAUDE.md", HOME / ".claude/projects", HOME / ".claude/skills", HOME / ".agents",
              HOME / ".codex/AGENTS.md", HOME / ".codex/skills", HOME / ".codex/memories", HERE.parent, runs.parent]
    rule = lambda path: f'(subpath "{path}")' if path.is_dir() else f'(literal "{path}")'
    return "\n".join([
        "(version 1)", "(allow default)",
        f"(deny file-read* {' '.join(rule(p) for p in hidden)})",
        f'(allow file-read-metadata (subpath "{runs.parent}"))',
        # Codex needs a shell to read files, so a draft is kept from building by hiding Java and the libraries.
        *([f"(allow file-read* {rule(run)} {rule(repo)})"] if mode == "shell" else [
            f"(allow file-read* {rule(run)})",
            f'(deny file-read* {rule(repo)} (subpath "{HOME}/.gradle/caches"))',
            r'(deny process-exec (regex #"/java$") (regex #"/kotlinc?$"))']),
        f'(deny file-write* (subpath "{HOME}"))',
        f'(allow file-write* {rule(run)} (subpath "{HOME}/.gradle") (subpath "{HOME}/.codex") (subpath "{HOME}/.claude")'
        f' (literal "{HOME}/.claude.json") (regex #"^{HOME}/\\.claude\\.json") (subpath "{HOME}/Library/Caches/claude-cli-nodejs")'
        f' (subpath "{HOME}/.konan") (subpath "{HOME}/Library/Application Support/kotlin"))',
    ])


def command(agent, mode, prompt):
    if agent == "codex":
        return ["codex", "exec", "--ignore-user-config", "--ephemeral", "--skip-git-repo-check", "--json", "-m", "gpt-6.3-astra", "--effort", "medium", "--web-search", "disabled", "--disable", "apps",
                "--dangerously-bypass-approvals-and-sandbox", prompt]
    tools = "Read,Glob,Grep,Edit,Write,Skill" + (",Bash" if mode == "shell" else "")
    settings = {"claudeMdExcludes": [str(HOME / ".claude/CLAUDE.md"), str(HOME / "AGENTS.md")]}
    return ["claude", "-p", prompt, "--model", agent, "--setting-sources", "project", "--strict-mcp-config",
            "--settings", json.dumps(settings), "--no-session-persistence", "--tools", tools,
            "--permission-mode", "bypassPermissions" if mode == "shell" else "acceptEdits",
            "--max-budget-usd", "4", "--output-format", "stream-json", "--verbose"]


def one(args, task, number):
    name = f"{args.arm}.{args.agent}-{args.mode}.{task}.{number}"
    if (args.runs / name / "run.json").exists():
        return f"skipped {name}: it exists"
    if (args.runs / name).exists():
        aside = args.runs / ".unfinished" / f"{name}.{time.time_ns()}"
        aside.parent.mkdir(exist_ok=True)
        (args.runs / name).rename(aside)
    project = make(args.runs, name)
    run = project.parent
    (project / "gradle.properties").write_text(
        f"cloudyRepo={args.repo}\norg.gradle.jvmargs=-Xmx2g\norg.gradle.caching=true\n")
    for file in ("gradlew", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties"):
        (project / file).parent.mkdir(parents=True, exist_ok=True)
        shutil.copy(HERE.parent / file, project / file)
    if args.arm != "none":
        for folder in (".claude/skills", ".agents/skills"):
            shutil.copytree(HERE.parent / "skills", project / folder)
    prompt = (HERE / "tasks" / task / "prompt.txt").read_text().strip() + (DRAFT if args.mode == "draft" else NOTE)
    (run / "sandbox.sb").write_text(profile(args.runs, run, args.repo, args.mode))
    environment = {k: v for k, v in os.environ.items() if not k.startswith(("CLAUDE", "ORCA", "ANTHROPIC"))}
    started = time.time()
    with open(run / "agent.jsonl", "w") as out, open(run / "agent.err", "w") as err:
        try:
            code = subprocess.run(
                ["sandbox-exec", "-f", str(run / "sandbox.sb"), *command(args.agent, args.mode, prompt)],
                cwd=project, stdout=out, stderr=err, stdin=subprocess.DEVNULL, env=environment, timeout=1500).returncode
        except subprocess.TimeoutExpired:
            code = "timeout"
    (run / "run.json").write_text(json.dumps({"exit": code, "seconds": round(time.time() - started)}))
    return f"{name} exit={code} {time.time() - started:.0f}s"


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("runs", type=lambda p: Path(p).resolve())
    parser.add_argument("repo", type=lambda p: Path(p).resolve())
    parser.add_argument("--arm", default="none")
    parser.add_argument("--agent", default="sonnet")
    parser.add_argument("--mode", default="draft", choices=["draft", "shell"])
    parser.add_argument("--tasks", default=",".join(TASKS))
    parser.add_argument("--count", type=int, default=3)
    parser.add_argument("--parallel", type=int, default=4)
    args = parser.parse_args()
    args.runs.mkdir(parents=True, exist_ok=True)
    with concurrent.futures.ThreadPoolExecutor(args.parallel) as pool:
        jobs = [pool.submit(one, args, task, n + 1) for n in range(args.count) for task in args.tasks.split(",")]
        for job in concurrent.futures.as_completed(jobs):
            print(job.result(), flush=True)


main()
