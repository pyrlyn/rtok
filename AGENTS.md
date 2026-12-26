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

## Documentation

Docs and specs are kept in Obsidian format. The repository root is the vault (`.obsidian/`);
notes live in `docs/` and start from `docs/Home.md`.

- Every note starts with YAML frontmatter: `title` and `tags` (the repository name plus the note
  type: `moc`, `overview`, `architecture`, `module`, `guide`, `reference`, `spec`, `research` or
  `adr`).
- Link notes with relative Markdown links (`[text](Other.md#heading)`), not wiki-links:
  `scripts/test_docs.py` (run by `mise run test-scripts` and the CI gate) checks that every
  relative Markdown link under `docs/` resolves, and the README and source comments link to these
  paths. `.obsidian/app.json` sets `useMarkdownLinks` so Obsidian writes them this way.
- Every new note is linked from `docs/Home.md` or from a note it links to. No orphan notes and no
  broken wiki-links.
- `README.md`, `AGENTS.md`, `CONTRIBUTING.md`, the changelog and the plan files stay plain GitHub
  Markdown.
- A change that alters behavior a note describes updates that note in the same pull request.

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

## Documentation (Obsidian vault)
- Keep the documentation current in the same PR as user-visible changes to CLI, MCP, proxy,
  hosts/plugins, configuration, installation, supported platforms or release behavior.
  Update the relevant vault notes under `docs/` and connect new notes to [Home](docs/Home.md).
- Use YAML properties and relative Markdown links that work in Obsidian and GitHub. Maintain
  code and test links, distinguish implemented behavior from plans, and never commit private
  Obsidian workspace state. See [vault conventions](docs/vault.md).
- Run `mise run test-scripts` to validate documentation links and vault navigation.

## CI workflows

`.github/workflows/*.yml` are generated from the CUE package in `ci/cue`, which takes the shared
rules from [pyrlyn/ci](https://github.com/pyrlyn/ci). Edit the CUE, never the YAML:

```bash
bash ci/cue/gen.sh         # write the workflows
bash ci/cue/gen.sh check   # fail when they differ
bash ci/cue/gen.sh update  # take the newest pyrlyn/ci, then write them
```
