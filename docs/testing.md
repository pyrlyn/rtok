---
title: "Testing"
tags:
  - rtok
  - guide
---

# Testing

## Windows process smoke test

The standard Windows CI job builds and executes a small native Kotlin/Native
process smoke executable, not the full RTOK CLI. It builds the production
[Win32 adapter](../rtok-sys/src/mingwX64Main/kotlin/rtok/sys/win32/WindowsProcess.kt)
in isolation. The child asserts exact argument boundaries, Unicode, and working
directory, and the parent checks timed waiting, the full DWORD exit status, and
handle cleanup. It checks that a nonexistent or invalid executable fails rather
than falling back to a shell. Separate cases exercise distinct stdout and
stderr streams, a shared capture cap, timeout cleanup, file-backed stdin, and a
case-insensitive Unicode environment override.

From a Windows checkout with the pinned tools installed:

```powershell
$env:KOTLIN_VERSION = mise current kotlin
.\gradlew.bat -p scripts/ci/windows-process-smoke win32Smoke
```

The native API contract is documented by Microsoft for
[CreateProcessW](https://learn.microsoft.com/en-us/windows/win32/api/processthreadsapi/nf-processthreadsapi-createprocessw),
[WaitForSingleObject](https://learn.microsoft.com/en-us/windows/win32/api/synchapi/nf-synchapi-waitforsingleobject)
and [GetExitCodeProcess](https://learn.microsoft.com/en-us/windows/win32/api/processthreadsapi/nf-processthreadsapi-getexitcodeprocess).
The test does not verify an installer or a packaged release. The fixture is not
a Windows build of the RTOK CLI.

To compile and test the `rtok-sys` MinGW library variant after downloading the
compiler and sysroot through the smoke build, use
`-Prtok.sysWindows=true` with the repository's Gradle wrapper. The option
isolates the existing POSIX sources and spawn interop from `mingwX64`; it does
not enable a Windows executable in `:rtok`. For Windows x64 C-library work,
`CrossCc` uses Kotlin/Native's host clang and MinGW sysroot. The macOS/Linux
defaults remain unchanged. Enable the first group of portable libraries' MinGW
variants with `-Prtok.windowsLibraries=true`: plugin SDK, shaping, provider
wire, humantime, globset, strict JSON, the Zstd interface and native decoder,
and the tree-sitter interface. Windows CI runs those opt-in `mingwX64Test` suites (plus `compileKotlinMingwX64`
for `:zstd` and `:treesitter`) after the Win32 smoke build. Adding
`-Prtok.storeWindows=true` (alongside `-Prtok.sysWindows=true` and
`-Prtok.windowsLibraries=true`) enables `:rtok-store:mingwX64Test` backed by
`pyrlyn.kit:db-native` (static FTS5-enabled SQLite built via Conan). Passing
`-Prtok.windowsExe=true` enables the full `mingwX64` dependency graph, builds
`:rtok:linkDebugExecutableMingwX64` (`rtok.exe`), and runs `:rtok:mingwX64Test`
and `:rtok:cliTest` (POSIX-only tests live under `rtok/src/posixAppTest`).
Windows CI then runs
`scripts/ci/verify-windows-exe.ps1` against that built `rtok.exe` to verify PE
headers, `--version`, `--help`, isolated CLI/SQLite persistence, MCP stdio
`initialize`/`tools/list`, and PowerShell 5.1 installer install/update/checksum
rejection using an archive built from the CI executable.

## How it works
Two test styles live side by side in every module, configured once in the root `build.gradle.kts`
(`subprojects {}` convention):
- **kotlin.test** (`@Test` classes): existing unit tests keep this form.
- **Kotest 6.2.6** (`io.kotest` Gradle plugin, `kotest-framework-engine` and
  `kotest-assertions-core` in `commonTest`): new specs (`FunSpec`, `shouldBe`, …). KSP generates the
  native launcher for specs; both kinds run in the same `macosArm64Test` binary and report to the
  same JUnit XML (`build/test-results/macosArm64Test`).

Kotest is a test-only dependency, so it is not wrapped in an adapter.

The [root build](../build.gradle.kts) pins Kotlin `2.4.21` and KSP `2.3.12`.
After a Kotlin upgrade, run `mise exec -- ./gradlew clean` once to clear stale native
caches that can fail at link time with `knifunptr_platform_posix…`. The root
buildscript forces `org.jetbrains:annotations:23.0.0` on the plugin classpath (Dokka vs Gradle's
embedded-Kotlin pin once KSP joins).

## Enable / disable
On by default for every module. To drop Kotest: remove the two plugin lines, their `apply`
lines and the two `io.kotest` dependencies in the root `build.gradle.kts` (kotlin.test tests are
unaffected). End-to-end CLI tests are a separate task (below).

## Test
- Unit + spec tests: `./gradlew macosArm64Test` (or `:module:macosArm64Test`).
- Report per module from the Gradle test results under `build/test-results/`.
- Smart task selection regressions: `python3 -B -m unittest discover -s scripts -p test_smart.py`.
  Smart tasks enable `-Prtok.wasm=true` when files in `rtok-wasm/` change, including in a full run;
  other changes keep the plugin host opt-in.
  Edits confined to `rtok-e2e/` run `:rtok-e2e:e2eTest` directly.
  Changes to the embedded Compose UI also select the web server and its CLI consumers.
  Git paths can contain Unicode and line breaks. A move affects both the source and destination modules.

Measured on the Mac (one edit, warm daemon, seconds):

| task | before Kotest | with Kotest |
| --- | --- | --- |
| `:rtok:macosArm64Test` | 7.9, 5.0 | 16.3 (first), then 2.4–2.6 |
| `:rtok-store:macosArm64Test` | 13.6 | 15.4–16.4 |

KSP adds roughly 1.5–3 s per changed test compilation; a full clean `macosArm64Test` took 65 s
(with the build cache).

## CLI tests
- In-process: `rtok/src/nativeTest/kotlin/rtok/cli/CliSpec.kt` (Kotest, 17) drives `run(args, io)` with a captured `CliIo`; covers parsing (incl. `--since` through a toy spec), usage errors (exit 2), `Error: …` (exit 1), log/project root/config integration. Tests target our `CommandSpec` layer, not Clikt.
- End-to-end: `mise exec -- ./gradlew e2eTest` links `:rtok:linkDebugExecutableMacosArm64` and runs the `rtok-e2e` Kotest suite against the real `rtok.kexe`. The suite checks stdout, stderr, exit codes and files in isolated environments with real Git checkouts, worktrees and submodules. The Kotest summary in `rtok-e2e/build/e2e/output.txt` gives the current test count.
- Timing (Mac, one edit in `rtok/cli`): `:rtok:macosArm64Test` 7.7–8.8 s, `e2eTest` 7.7 s.

- Native Kotest has no annotation-based config (Kotlin/Native has no runtime annotations).
- The Kotest native launcher exits 0 on failures; `e2eTest` parses the `Tests: N passed, M failed` line and fails the build.
- Usage-error texts come from Clikt and differ from clap's wording (exit codes match).
- `--since` against a real repo in e2e is not added yet; `plugins --json` and `config show/get` wait for the model.
- Native incremental caches must be cleaned once after a Kotlin version change.

## Test groups
Each group is its own Gradle task and can run alone:

| Group | Command | What runs |
|---|---|---|
| unit | `./gradlew macosArm64Test` (one module: `./gradlew :rtok:macosArm64Test`) | kotlin.test + Kotest unit tests of every module; in `:rtok` the CLI specs are excluded (`filter.excludeTestsMatching("rtok.cli.*")`, `KOTEST_TAGS=!Cli`) |
| CLI | `./gradlew cliTest` | `:rtok` Kotest CLI specs (tag `Cli`) and `rtok.cli.*` tests, same test binary, `KOTEST_TAGS=Cli` |
| e2e | `./gradlew e2eTest` | `:rtok-e2e` Kotest specs against the linked `rtok.kexe` |
| wasm | `./gradlew wasmTest -Prtok.wasm=true` | `:rtok-wasm` (WASM plugin host behind our `WasmRuntime` interface; the Chasm adapter joins it) |

`./gradlew build` runs unit + CLI (`check` depends on `cliTest`); e2e and wasm stay explicit.
Kotest on Native ignores Gradle's test filter, so a new CLI spec must call `tags(Cli)`.

## Snapshot tests

Snapshot assertions come from the pyrlyn-snapshot package (`pyrlyn.snapshot:snapshot`, an included
build at `../../packages/pyrlyn-snapshot`, overridden by `KOTLIN_SNAPSHOT_DIR`).
It reads and writes insta's `.snap` format.

- File snapshots: `assertSnapshot(name, actual)`, files in `rtok/src/commonTest/snapshots`
  (`SNAPSHOT_DIR`), named `<prefix>__<name>.snap` like insta.
- Inline snapshots: `assertInlineSnapshot(actual, """ ... """)`.
- A changed snapshot fails with a line diff and writes `<name>.snap.new` (ignored by git). Review
  it and rename it, or rerun with `SNAPSHOT_UPDATE=always` to accept. With `CI` set nothing is
  written.

Snapshot coverage today: `CompressSnapshotTest` and the inline snapshots of removal preview,
worktree list and checkpoint. Report HTML/Markdown and worktree clean snapshots are not added yet.

### TUI screen snapshots (`tessera-snapshot`)

TUI screen tests compare the full rendered screen (characters, colours, attributes and cursor) with
`assertSnapshot` from `io.github.pyrlyn:tessera-snapshot` (resolved from the pinned Tessera
checkout via `KOTLIN_TESSERA_DIR`):

- Expected `.snap` files live in `rtok/src/commonTest/snapshots/tui/`.
- A mismatch fails with the changed rows and writes `<name>.actual.snap` and `<name>.diff.svg`
  under `rtok/build/snapshots/`.
- To record or accept intentional visual changes, run with `TESSERA_UPDATE_SNAPSHOTS=1` and
  `--rerun`:

```sh
TESSERA_UPDATE_SNAPSHOTS=1 mise exec -- ./gradlew :rtok:macosArm64Test --tests "rtok.tui.*" --rerun
```

The helpers `screenBuffer` and `assertScreenSnapshot` live in
`rtok/src/nativeTest/kotlin/rtok/tui/Screens.kt` and freeze the clock at `00:00:00` so snapshots
stay identical across macOS, Linux and Windows.

Where tests live: packages and libraries contain only tests of the package itself. Tests that verify the app (rtok) through a package live in the app next to its other tests. Applies to the whole codebase, including snapshot tests.

## Linux

`-Prtok.allTargets=true` adds linuxX64/linuxArm64; every C library is cross-compiled per target (buildSrc `CrossCc`).

- On a Linux x64 host the usual tasks run there: `linuxX64Test`, `cliTest` and `e2eTest` pick the host target.
- From the Mac, `-Prtok.test.target=linuxArm64` makes `e2eTest` link for that target; run the binaries in a Lima VM
  with `scripts/lima-test.sh` (Kotlin/Native has no Linux arm64 host):

```
./gradlew -Prtok.allTargets=true linkDebugTestLinuxArm64 :rtok:linkDebugExecutableLinuxArm64
LIMA_VM=rtok-linux LIMA_MOUNT=~/lima-rtok scripts/lima-test.sh            # all modules, or name some
```

Results land in the `build/lima-results/` directory created by `scripts/lima-test.sh`.

## MCP restart end-to-end checks

The `mcp -- <server> wrapper` tests in `rtok-e2e/src/nativeTest/kotlin/rtok/e2e/CliE2eSpec.kt`
wait for markers from the test server before sending the next request and before closing the client.
One case delays server startup by 1.5 seconds to cover slow runners. If a marker never appears, the
wait stops after 10 seconds and the test fails with the captured output. Run the suite with
`mise exec -- ./gradlew e2eTest`.
