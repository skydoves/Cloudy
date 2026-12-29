# Which Cloudy is in this build?

## Read existing evidence first

Do not run the wrapper, Gradle, plugins or project scripts during diagnosis. Read existing plain reports,
lockfiles and configuration as text. If the project is untrusted or its origin is unknown, stop there.
Ask for missing evidence. Never write a report into the project.

1. List each consuming module, source set and relevant configuration. Trace aliases through
   `gradle/libs.versions.toml` and `version.ref`, plus properties, constraints, substitutions and included builds.
   Record the requested dependency, selected coordinate, repository and revision separately for each target.
2. Optionally use the [inventory helper](../scripts/version.py) from a trusted skill installation with a trusted
   Python 3.9+ interpreter. From outside the project, run `python3 -I -B /trusted/cloudy/scripts/version.py :shared`
   and feed an existing plain report on standard input. Supply all expected module paths, such as `:shared :app`.
   Use one configuration per module per report. Check off each expected configuration separately, including
   any absent from the report. The helper cannot discover targets. It reads one plain build log at a time.
   Exit 2 indicates missing, failed or complex input. Exit 0 only means coordinates were read.
   Neither verifies origin, API, publication or an upgrade path.
3. Reconcile the selected artifact with repository filters, artifact records or a source checkout pinned to
   a revision. Compare signatures in that artifact or existing build evidence. A local build can publish as
   `1.0.0-alpha01` while exposing newer APIs. A successful integer call alone cannot identify a release because
   deprecated overloads may still compile. A version catalog, task name or a successful build alone is insufficient.
4. Mark every missing, conflicting or unverified target separately. Do not generalize from another module.
   Until all affected targets are accounted for, leave code and dependencies untouched and ask for evidence.
   Once verified, use the [migration routes](migration.md) and the requested destination. Check the previous
   lockfile or dependency diff if the bump already landed.

## Optional query in a trusted project

Only if the project, wrapper and build logic are trusted and running the build is authorized, you may query
one target. Gradle executes project code even for a report. Replace the module and configuration with the
actual names. Display the result on the terminal and check the command succeeded before using it.

```sh
./gradlew :shared:dependencyInsight --configuration desktopCompileClasspath --dependency com.github.skydoves:cloudy --console=plain
```

On failure, stop and report the target and error. Do not reuse stale output or retry an untrusted wrapper.
