# Agent evals

Measures how well coding agents use Cloudy, with and without [`skills/`](../skills). Each run is graded by compiling
the code and comparing rendered pictures on desktop. Run it after a larger change to the skill or to the API. It is not part
of CI, because it needs a Claude Code and a Codex login and costs money.

```bash
export ANDROID_HOME=~/Library/Android/sdk
runs=~/Library/Caches/cloudy-agent-eval

# The version in project/build.gradle.kts, built from this checkout and published to a folder.
./gradlew {:cloudy,:cloudy-shaders}:publish{KotlinMultiplatform,Desktop}PublicationToMavenLocal \
  -PRELEASE_SIGNING_ENABLED=false -Dmaven.repo.local=$runs/m2

for arm in none skill; do
  python3 agent-evals/run.py $runs/today $runs/m2 --arm $arm --agent sonnet
  python3 agent-evals/run.py $runs/today $runs/m2 --arm $arm --agent codex
done
python3 agent-evals/grade.py $runs/today $runs/m2
```

- `--mode draft` (the default) is an agent that cannot build. `--mode shell` can, and takes much longer.
- The published version must be the one that `project/build.gradle.kts` names. While `main` still carries the version of the
  last release, change `preRelease` in `buildSrc` for the publish command, and change it back.
- `run.py` works on macOS only. It hides this checkout, the runs and your own agent instructions from the
  agent. Add the folders of your other Cloudy checkouts to `hidden` in `profile()`.
- To add a task, add `tasks/<name>/` with `prompt.txt`, the starting file and `Check.kt`, and an answer in `solutions/`.
  Check that the answer passes and that the untouched starting file fails.

## Limits

- The pictures are drawn on desktop only. What Android 12L and below show is checked in the source text: `backdrop` looks for
  `fallback = BlurFallback.CpuBlur` or
  `cpuBlurEnabled = true` (the compatible pixel-radius overload) as a named argument of `cloudy`.
  `oldblur` checks for `cpuBlurEnabled = true` on alpha01, `migrate` for a `rimWidth` of 0,
  `panel` for a dark gray `fallback`, and `android12` for a `mirage` or `cloudy` call that takes the recorded `Sky`. A
  submission that passes the value under another name fails, and one that passes it to an unused modifier is not noticed.
- A draft cannot compile Kotlin or read the library, but Codex still has a shell for its file edits.
- A few runs for each task show large differences only.
