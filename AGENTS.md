# Agent rules for rtok

## Environment
- Install the pinned toolchain with `mise install` (versions in `mise.toml`). Details:
  [toolchain.md](toolchain.md).
- Run builds and tests through mise: `mise run <task>` or `mise exec -- <command>`. Do not
  install JDK, Kotlin, Gradle, Python or the other tools by hand or with Homebrew.

## Builds and tests: use the smart tasks
- Default: `mise run test-smart` (tests) and `mise run build-smart` (build). The script
  `scripts/smart.py` picks the run itself and prints the decision and the reason.
- It runs **FULL** (`./gradlew macosArm64Test cliTest e2eTest` / `assemble`) when any of these hold:
  - shared build config changed: `settings.gradle.kts`, root `build.gradle.kts`, `gradle.properties`,
    `gradle/libs.versions.toml`, `gradle/wrapper/`, `build-logic/`, `buildSrc/`, `mise.toml`, `scripts/smart.py`;
  - many modules changed: more than `SMART_MAX_MODULES` (default 3) or more than `SMART_MAX_SHARE`
    percent of all modules (default 40);
  - the diff base cannot be determined.
- Otherwise it runs **AFFECTED**: the changed modules plus every module that depends on them.
- Diff base: `--base <ref>`, else `$SMART_BASE`, else `git merge-base HEAD origin/main`; uncommitted
  and untracked files count too. `mise run test-affected` / `build-affected` force the affected run.
- **Always run a full run before a release or a merge**: `mise run test`
  (and `mise run release` for a release binary).

## Testing
- Packages/libraries contain only tests of the package itself. Tests that verify the app
  (rtok) through a package live in the app next to its other tests. Applies to the whole
  codebase, including snapshot tests.
- Snapshot tests use `pyrlyn.snapshot:snapshot` (`../../packages/pyrlyn-snapshot`); see
  docs/testing.md "Snapshot tests".

## Native C
- Keep [docs/c-code.md](docs/c-code.md) current: update it whenever own C code or a C library is added or removed.

## Host plugins and binary resolution
- Never bind or fall back to `$HOME/.ketch/bin/rtok` (or Windows `.ketch\bin\rtok.exe` or any other
  installer-specific binary path) in hooks, launcher scripts, MCP configs, or installers. Invoke `rtok`
  via `PATH` (leave `rtok`).

## Higher-level rules
- If an `AGENTS.md` or `CLAUDE.md` exists higher in the tree, follow it too; on conflict, ask the creator.

## Language
- Documentation, comments and user-facing strings are English only.

## Git
- Commit locally in small green steps. Do not push `main` and never force-push; every change ends in a PR.
