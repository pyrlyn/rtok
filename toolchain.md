# Toolchain (mise)

Every tool rtok needs that [mise](https://mise.jdx.dev) can provide is pinned in the repo-local
`mise.toml`. Kotlin libraries and klibs (Ktor, ktoml, Room KMP, Chasm, Kotest, ...) stay in Gradle and
come from Maven Central. The build system is Gradle.

| Package | Where | Source | Why here |
|---|---|---|---|
| IBM Plex Mono 2.5.0 (Regular, SemiBold; SIL OFL 1.1) | local (`rtok-web-compose/src/wasmJsMain/resources/fonts`) | https://github.com/IBM/plex | The Web Pyrlyn UI kit's typeface |
| `pyrlyn.kit:semver`, `toml`, `toml-aot`, `yaml-aot`, `db`, `db-room`, `db-sqldelight` | local (included build, `KOTLIN_KIT_DIR` or `packages/pyrlyn-kit` above the checkout) | https://github.com/pyrlyn/packages (`pyrlyn-kit/`) | Version ordering, TOML and YAML reading and editing, the SQLite store driver and SQLDelight adapter, shared with ketch and backend |
| `pyrlyn.taskboard:core`, `files` | local (included build, `KOTLIN_TASKBOARD_DIR` or `packages/pyrlyn-taskboard` above the checkout) | https://github.com/pyrlyn/packages (`pyrlyn-taskboard/`) | The task board engine and file store behind `rtok task`: revisions, leases, batches and the column-folder layout |
| `io.github.pyrlyn:tessera-ui` | local (included build, `KOTLIN_TESSERA_DIR` or `tessera/` above the checkout) | https://github.com/pyrlyn/tessera | The terminal UI library `rtok tui` and the shell picker run on |
| SQLDelight 2.4.1 | Gradle plugin, SQLite 3.38 dialect and runtime via `db-sqldelight` | https://github.com/sqldelight/sqldelight | Generates and checks typed note/file queries; uses the existing SQLite connection |

## Enable
```sh
mise install          # installs every tool pinned in mise.toml
mise exec -- ./gradlew build
# or, with mise activated in the shell: ./gradlew build
mise run test-smart   # day-to-day tests; `mise run test` is the full host suite
```

| Tool | Why |
|---|---|
| java (Temurin LTS) | runs Gradle and the Kotlin daemon |
| kotlin | version of the project that prepares the Kotlin/Native toolchain in CI (`mise current kotlin`); pinned separately from the Gradle plugin |
| gradle | matches `gradle/wrapper/gradle-wrapper.properties` (the wrapper stays the entry point) |
| python | `scripts/smart.py`, `coverage.py`, `size_check.py`, and `mise run test-scripts` |
| rust | builds the Rust wasm demo guest used by WASM plugin tests |
| cmake, ninja | native C builds (tree-sitter grammars, zstd) |
| tree-sitter | CLI to regenerate a grammar's `parser.c` when needed |
| cue | CUE CLI: generates `.github/workflows/*.yml` from `ci/cue/` (`mise run ci:gen`) |

Not in mise: zstd has no mise package; its C sources are built by Gradle cinterop.
mold and rust-lld are not part of this toolchain.

## CI

`.github/workflows/*.yml` are generated from the CUE package in `ci/cue/` with `mise run ci:gen`
(`cue vet`, then `cue export`; do not edit the YAML by hand). The package checks the workflows
against the official `cue.dev/x/githubactions` schema; actions are pinned to commit SHAs in
the shared module [`github.com/pyrlyn/ci`](https://github.com/pyrlyn/ci) (`steps/actions.cue`), which also
provides the CI rules every repository shares and the checkout, mise install and cache steps (see the README's CI section). Each job installs the pinned tools with `jdx/mise-action` (`mise install`)
and runs every command through mise (`mise run ci:*` tasks or `mise exec -- ...`). Gradle itself comes from the wrapper, under the mise environment;
`gradle/actions/setup-gradle` is not used.

Job order:

1. `check_yaml_consistency` (`mise run ci:check`: CUE vet, regenerate, fail on a diff; Linux).
2. `linux` (`ubuntu-latest`): prepares the Kotlin/Native toolchain, then
   `linuxX64Test cliTest e2eTest` with `-Prtok.allTargets=true`. This job is the platform gate.
3. `macos` (`macos-26`) and `windows` (`windows-latest`) start only after `linux` is green, and
   run in parallel. macOS runs `macosArm64Test cliTest e2eTest` (this is also the lint job).
   Windows runs the `mingwX64` library tests, builds `rtok.exe` and checks it end to end
   (`scripts/ci/verify-windows-exe.ps1`), then runs the installer checks and `mise run test-scripts`.
4. `pipeline / gate` succeeds only when `linux`, `macos` and `windows` all succeeded.

A failed job stops the rest. A pull request starts CI once, when it is opened or marked ready for
review, not on drafts or later pushes; the comment `/ci` or `run ci` on it runs CI for the last commit
(`.github/workflows/ci-command.yml`, generated from the same package).

The release workflow is unchanged and still triggered by hand.

## Update
Bump the version in `mise.toml`; for Gradle also run `./gradlew wrapper --gradle-version <v>`.
The global `~/.config/mise/config.toml` is never touched.

## Disable
Without mise, install the same tools by hand; Gradle picks up `JAVA_HOME`.

## Coverage (`mise run coverage`, dev only)
`mise run coverage` runs `scripts/coverage.py --c`. It never changes the product: the switches it uses
(`-Prtok.coverage=true`, `RTOK_TS_COVERAGE=1`) are off in every normal, test and release build.

- **Kotlin**: Kotlin/Native 2.4 has no coverage instrumentation (the old `-Xcoverage` flags are gone), so
  Kover 0.9.11 measures a JVM target that only `-Prtok.coverage=true` adds, for the modules whose sources
  are all common (`rtok.coverage.modules` in `gradle.properties`). Native-only modules (`rtok`, `rtok-sys`,
  `rtok-store`, …) are reported as n/a.
- **C**: the tree-sitter runtime (`lib.c`) is built with `-fprofile-instr-generate -fcoverage-mapping`, the
  `:treesitter-native` test binary is linked with clang's profile runtime, and `llvm-cov` (Xcode) reports it.
- Output: a per-module table plus totals in the terminal; HTML in `build/reports/coverage/jvm-html/`
  and `build/reports/coverage/c-html/`. Without `--c` (`python3 scripts/coverage.py`) only Kover runs.

Sample (2026-10-26):
```
module               lines  covered  line %
humantime               33       30   90.9%
toml-ktoml              72       63   87.5%
wasm-chasm              36       22   61.1%
rtok-plugin-sdk        243       54   22.2%
TOTAL (Kotlin/JVM)     530      176   33.2%
tree-sitter C         9288     5311   57.2%
```

## Affected runs: why scripts/smart.py and not Dropbox affectedmoduledetector
Checked 2026-10-26 with 0.6.2 (latest): the repository was archived on 2026-06-16; its open issues
include Gradle 9.2 and KMP support; with our Gradle 9.8.2 build the `runAffectedUnitTests` task discards
the configuration cache ("incompatible task") and wires only Android test task names
(`testDebugUnitTest`), so it ran nothing for `macosArm64Test`. `scripts/smart.py` stays.

## Release builds: full vs fast

| Command | Gradle | What it builds |
|---|---|---|
| `mise run release` | `./gradlew :rtok:linkReleaseExecutableMacosArm64` | Default, for shipping: whole-program optimization (LTO), no release cache. ~105 s link, 18.0 MB. |
| `mise run release-fast` | same + `-Prtok.release.fast=true` | Dev/CI only, never ship: links cached per-library `.a` (K/N `enableReleaseBinaryCache`, experimental). ~15 s warm link, 21.8 MB, CPU-heavy commands 8–14% slower. |

The flag is read in one place, the root `build.gradle.kts` (`releaseFast`); `gradle.properties` pins `rtok.release.fast=false`,
so the release cache is never on by default. Check either binary end to end with
`./gradlew :rtok-e2e:e2eTest -Prtok.e2e.bin=<path-to-rtok.kexe>`. Details: docs/experiments/binary-split.md.
