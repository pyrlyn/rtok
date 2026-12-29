---
title: Build and test
tags:
  - rtok
  - guide
---

# Build and test

The build system is Gradle (Kotlin Multiplatform, Kotlin/Native). Every tool that
[mise](https://mise.jdx.dev) can provide is pinned in [`mise.toml`](../mise.toml); the reasons for
each pin, CI, coverage and the release variants are described in [toolchain.md](../toolchain.md).
This note is the short path through them.

## Toolchain

Pinned in `mise.toml`:

| Tool | Version | Used for |
| --- | --- | --- |
| java | `temurin-25.0.5+8.0.LTS` | Gradle and the Kotlin daemon |
| kotlin | `2.5.0` | version of the CI project that prepares the Kotlin/Native toolchain |
| gradle | `9.9.3` | mise-managed `gradle`; `./gradlew` uses the separately pinned [wrapper](../gradle/wrapper/gradle-wrapper.properties) (`9.8.2`) |
| python | `3.12.15` | `scripts/smart.py`, coverage, size check, script tests |
| rust | `1.99.1` | the Rust wasm demo guest used by WASM plugin tests |
| cmake, ninja | `4.5.1`, `1.13.2` | native C builds (tree-sitter grammars, zstd) |
| tree-sitter | `0.27.2` | regenerating a grammar's `parser.c` |
| cue | `0.18.0` | generating `.github/workflows/*.yml` from `ci/cue` |

The Gradle plugins are pinned in the root [`build.gradle.kts`](../build.gradle.kts): Kotlin
Multiplatform `2.4.21`, KSP `2.3.12`, Kotest `6.2.6`, Compose Multiplatform `1.12.2`, Dokka `2.2.0`,
Kover `0.9.11`.

## Shared builds

[`settings.gradle.kts`](../settings.gradle.kts) includes builds from a `packages/` directory found
in any ancestor of the checkout: `shared-settings`, `pyrlyn-snapshot`, `pyrlyn-webgl`, `pyrlyn-kit`,
`pyrlyn-taskboard`, and `pyrlyn-wasm` with `-Prtok.wasm=true`. Each location can be overridden with
an environment variable (`SHARED_SETTINGS_DIR`, `KOTLIN_SNAPSHOT_DIR`, `KOTLIN_WEBGL_DIR`,
`KOTLIN_KIT_DIR`, `KOTLIN_TASKBOARD_DIR`, `KOTLIN_WASM_DIR`). Without them the build stops with
`packages/<name> not found above <dir>; set <ENV>`. They come from
[pyrlyn/packages](https://github.com/pyrlyn/packages); the release workflow checks that repository
out at a pinned commit.

[Tessera](https://github.com/pyrlyn/tessera), the library behind [`rtok tui`](web.md#the-terminal-ui-on-tessera),
is found the same way: a `tessera/` checkout beside any ancestor, or `KOTLIN_TESSERA_DIR`. Use the commit pinned as
`_tesseraRepo` in [`ci/cue/ci.cue`](../ci/cue/ci.cue); the release workflow uses the same one.

## Commands

```sh
mise install                 # every tool pinned in mise.toml
mise run test-smart          # tests: full or affected run, decided from the git diff
mise run build-smart         # build: same rule
mise run test                # full host suite: ./gradlew macosArm64Test cliTest e2eTest
mise run build               # ./gradlew assemble
mise run release             # ./gradlew :rtok:linkReleaseExecutableMacosArm64
```

The release binary is written to `rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe`.

Other tasks defined in `mise.toml`:

| Task | What it runs |
| --- | --- |
| `test-affected`, `build-affected` | force the affected run of `scripts/smart.py` |
| `release-fast` | release link from cached per-library archives; for development and CI, never shipped |
| `size-check` | links the release binary and fails over the size budget ([binary size](binary-size.md)) |
| `coverage` | `scripts/coverage.py --c`: Kover for common-only modules plus llvm-cov for the tree-sitter C |
| `test-scripts` | `python3 -m unittest discover -s scripts` |
| `ci:gen`, `ci:check` | regenerate the workflows from CUE; fail when one differs from the committed file |
| `ci:konan-bootstrap` | download the Kotlin/Native toolchain for the Linux targets |
| `ci:test-linux`, `ci:test-macos` | the suites the CI jobs run |

When `scripts/smart.py` picks a full run and how it finds the diff base is in
[`AGENTS.md`](../AGENTS.md). Run a full run before a merge or a release.

## Test groups

| Group | Command |
| --- | --- |
| unit | `./gradlew macosArm64Test` (one module: `./gradlew :rtok:macosArm64Test`) |
| CLI specs | `./gradlew cliTest` |
| end to end | `./gradlew e2eTest` |
| WASM plugin host | `./gradlew wasmTest -Prtok.wasm=true` |

What each group contains, snapshot tests and the Linux runs are in [testing](testing.md).

## Gradle properties

| Property | Effect |
| --- | --- |
| `-Prtok.allTargets=true` | adds the Linux targets to the build |
| `-Prtok.wasm=true` | builds `:rtok-wasm` and links the WASM engine ([WASM plugins](wasm-plugins.md)) |
| `-Prtok.release.fast=true` | the fast release link |
| `-Prtok.coverage=true` | adds the JVM target Kover measures |
| `-Prtok.e2e.bin=<path>` | runs the e2e suite against another binary |
| `-Prtok.test.target=linuxArm64` or `linuxX64` | links the e2e suite and the binary for that target |

Build performance settings and the remote build cache are in [build speed](build-speed.md).

## Lint and API docs

ktlint and detekt come from the shared settings build and run as part of the test tasks; the Linux
CI suite switches them off (`-x ktlintCheck -x detekt`) and the macOS job lints. API docs are
generated only on request with `./gradlew dokkaGenerate` ([API docs](api-docs.md)).

## CI

[`.github/workflows/ci.yml`](../.github/workflows/ci.yml) is generated from
[`ci/cue/`](../ci/cue/); never edit it by hand. Jobs, in order:

1. `check_yaml_consistency` (`mise run ci:check`).
2. `linux`: `mise run ci:konan-bootstrap`, then `mise run ci:test-linux`.
3. `macos` (`mise run ci:test-macos`) and `windows` (library tests, `rtok.exe` checks, installers,
   `mise run test-scripts`), after `linux`.
4. `gate`, which succeeds only when the three platform jobs did.

A failed job stops the rest of the run. A pull request starts CI once, when it is opened or marked
ready for review; drafts and later pushes start nothing. Comment `/ci` or `run ci` on the pull
request to run it for the last commit.

The Windows job runs the isolated WinHTTP adapter suite and Python scripts, which include documentation checks in
[`scripts/test_docs.py`](../scripts/test_docs.py): relative Markdown links in `README.md`,
`toolchain.md` and every page under `docs/` must resolve. The [Obsidian
vault](vault.md) starts at [Home](Home.md); each note must be reachable from it.

## Isolated Windows HTTP adapter

Build the WinHTTP adapter and its tests without enabling the Windows app target:

```sh
mise exec -- ./gradlew -Prtok.httpWindows=true :http-ktor:linkDebugTestMingwX64
```

Run `:http-ktor:mingwX64Test` with the same property on a Windows x86-64 host.
To build the full native Windows CLI executable instead of only the adapter,
pass `-Prtok.windowsExe=true` to `:rtok:linkDebugExecutableMingwX64` (or
`:rtok:linkReleaseExecutableMingwX64`). The Windows job runs the adapter's hermetic
loopback tests for streaming, response-read timeouts and cancellation. WinHTTP
3.6.0 can label a receive timeout as a connect timeout; the tests require a
bounded transport timeout on Windows without asserting that the labels differ.
A synthetic exception also checks the connect-timeout mapping; it does not
simulate a real TCP connection deadline.

## Release

[`.github/workflows/release.yml`](../.github/workflows/release.yml) is generated from
[`ci/cue/release.cue`](../ci/cue/release.cue) with `mise run ci:gen` and is
started by hand (`workflow_dispatch`). It computes the next version, updates `Version.kt`, the shipped plugin stamps and manifests, `CHANGELOG.md` and, for a
stable release, the pinned install commands in `README.md`, [the mise guide](mise-install.md) and [the status page](Status.md), runs the tests,
links the release binary for `macosArm64`, `linuxX64` and `mingwX64`, smoke-tests it, and packages
`rtok-<tag>-<target>.tar.gz` (the binary, `README.md`, `CHANGELOG.md`, `plugins/`, `skills/`) with a
SHA-256 file. The Linux x86-64 build also ships `.deb` and `.rpm` assets from the same
staged binary, plugins and skills. [The package script](../scripts/ci/package-linux.sh)
checks package metadata, extracts both packages without system installation, compares the
binary and support files, and runs `--version` and `--help` before calculating checksums.
Both formats are included in the release's `SHA256SUMS`; see [Linux installation](Usage.md#linux-packages).
`dry-run` is on by default and makes no GitHub writes. From `main`, select
`release-kind=stable` and `bump=minor` for a new minor release (for example,
`0.19.0-pre.1` → `0.20.0`). The default `release-kind=prerelease` retains the
current cycle when the version in the tree is already tagged. After tests and builds pass,
the release job commits the bump on a release branch and stages a draft. A stable draft
targets the exact release commit; publishing it creates the tag. Prereleases keep their
existing flow and create the tag before staging the draft.
Publishing either draft also publishes the [npm packages](npm.md).

Before publishing, check the draft's target, archive checksums and contents, and confirm the
tag is still unused for a stable release. If staging was interrupted, rerun the same checked
commit: the job reuses an existing release branch only when its parent and tree match. The
changelog includes the release date, so a rerun on a later UTC date may require manual review.
If a draft already exists, verify the target and finish uploading its missing verified assets
without replacing the branch or tag; do not publish an incomplete draft.
