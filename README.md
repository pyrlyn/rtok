<h1><picture><source media="(prefers-color-scheme: dark)" srcset="brand/logo-dark.svg"><img src="brand/logo.svg" width="32" height="32" alt="" align="absmiddle"></picture> rtok</h1>

Token-reduction CLI for AI coding agents, written in Kotlin Multiplatform / Kotlin/Native.

rtok sits between coding agents and their tools: it installs host hooks, can run as an MCP server,
and can proxy model APIs so prompts and tool results use fewer tokens. It includes a TUI
(`rtok tui`) and a web UI (`rtok web`, `rtok dashboard`); see [docs/web.md](docs/web.md).

## Quick start

Install [mise](https://mise.jdx.dev), then from the repo root:

```bash
mise install                                              # pins in mise.toml: JDK, Kotlin, Gradle, Python, Rust, cmake, ninja, tree-sitter CLI
mise exec -- ./gradlew macosArm64Test                     # build and test (macOS arm64)
mise exec -- ./gradlew :rtok:linkReleaseExecutableMacosArm64
# -> rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe
```

Day to day, prefer the mise tasks: `mise run test-smart` and `mise run build-smart` (they pick a
full or an affected Gradle run). `mise run test` is the full host suite. Other targets:
`-Prtok.allTargets=true`. Toolchain details: [toolchain.md](toolchain.md).

Translations of the setup docs: [Русский](docs/ru/README.md), [Українська](docs/uk/README.md).

## CUE CI experiment

[`ci/cue/`](ci/cue/) is an illustrative CUE description of the current GitHub Actions CI, built on the mise-based setup. It is not a replacement for the production workflow in [`.github/workflows/ci.main.kts`](.github/workflows/ci.main.kts).

CUE adds a typed `#Workflow` schema ([`cue.dev/x/githubactions`](https://cue.dev/docs/getting-started-with-github-actions-cue/)), a single OS/target table from which the Linux, macOS and Windows jobs are computed (Linux is the platform gate; macOS and Windows then run in parallel), and `cue vet` before a push. Action `with` inputs and `${{ }}` expressions stay untyped strings, and using CUE means another toolchain (`cue`) next to mise.

The hand-written YAML at [`.github/workflows/ci-cue.yml`](.github/workflows/ci-cue.yml) is meant to match `cue export` and only runs on `workflow_dispatch`. It was not generated locally because `cue` is not installed on the authoring machine; a consistency job in that workflow installs CUE via mise on the runner and diffs the export. The expensive platform jobs stay off unless the `run_qa` input is set.

## Documentation

All pages, grouped, are listed in [docs/README.md](docs/README.md). The main ones:

- [Configuration](docs/config.md) and [project root](docs/config-root.md)
- [Hooks](docs/hooks.md) and [host install (`rtok agents`)](docs/agents.md)
- [Plugin runtime](docs/plugin-runtime.md) and [WASM plugins](docs/wasm-plugins.md)
- [Testing](docs/testing.md) and [build speed](docs/build-speed.md)
- [Debugging with OpenTelemetry (`RTOK_TRACE`)](docs/tracing.md)
