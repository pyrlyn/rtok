<h1><picture><source media="(prefers-color-scheme: dark)" srcset="brand/logo-dark.svg"><img src="brand/logo.svg" width="32" height="32" alt="" align="absmiddle"></picture> rtok</h1>

Token-reduction CLI for AI coding agents, written in Kotlin Multiplatform / Kotlin/Native.

rtok sits between coding agents and their tools: it installs host hooks, can run as an MCP server,
and can proxy model APIs so prompts and tool results use fewer tokens. It includes a TUI
(`rtok tui`) and a web UI (`rtok web`, `rtok dashboard`); see [docs/web.md](docs/web.md).

## Quick start

Install [mise](https://mise.jdx.dev), then from the repo root:

```bash
mise install                                              # pins in mise.toml: JDK, Kotlin, Gradle, Python, Rust, cmake, ninja, tree-sitter CLI, CUE
mise exec -- ./gradlew macosArm64Test                     # build and test (macOS arm64)
mise exec -- ./gradlew :rtok:linkReleaseExecutableMacosArm64
# -> rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe
```

Day to day, prefer the mise tasks: `mise run test-smart` and `mise run build-smart` (they pick a
full or an affected Gradle run). `mise run test` is the full host suite. Other targets:
`-Prtok.allTargets=true`. Toolchain details: [toolchain.md](toolchain.md).

## CI is defined in CUE

GitHub Actions CI is written in [CUE](https://cuelang.org), not YAML: the source is typed and
validated against the official GitHub Actions schema (`cue.dev/x/githubactions`), and runners,
timeouts and SHA-pinned actions are named once and reused, so a typo or a wrong type fails before
anything runs.

- Source: `ci/cue/` (`ci.cue` for the workflow, `cue.mod/module.cue` for the module). The CUE CLI
  is pinned in `mise.toml`.
- Shared parts: the checkout, mise install and cache steps and their SHA-pinned actions come from
  the shared module [`github.com/pyrlyn/ci@v0`](https://github.com/pyrlyn/ci) (`import
  "github.com/pyrlyn/ci/steps"`: `#Checkout`, `#MiseInstall`, `#Cache`). Runners, the jobs, the
  Kotlin/Native toolchain, cache keys and tests stay in `ci.cue`. Bump an action in pyrlyn/ci.
- How the shared module is resolved: CUE fetches dependencies from an OCI registry, and the module
  is not published yet. Until then `ci/cue/cue.mod/local-module.cue` replaces it with a checkout of
  pyrlyn/ci at the commit pinned in `scripts/ci/cue-ci.sh`, which the script fetches into
  `ci/cue/.deps/` (git-ignored). Once `v0.1.0` is on GHCR, the replace and the fetch go away and
  `mise.toml` sets `CUE_REGISTRY=github.com/pyrlyn=ghcr.io/pyrlyn,registry.cue.works`.
- Output: `.github/workflows/ci.yml`. It is generated; never edit it by hand.
- Regenerate after changing the CUE or the pinned pyrlyn/ci commit: `mise run ci:gen` (it fetches
  the shared module, runs `cue vet` and `cue export . -e workflows.ci --out yaml` in `ci/cue`; see
  `scripts/ci/cue-ci.sh`). Commit both.
- The `check_yaml_consistency` job runs `mise run ci:check` and fails when `ci.yml` does not match
  the CUE source.

A standalone, table-driven illustration of the same Linux-gate then macOS+Windows pipeline lives in
[`ci/cue-example/`](ci/cue-example/). It is its own CUE module, takes its
steps from the same shared module, and is not used to generate `ci.yml`.

Details: [toolchain.md](toolchain.md#ci).

## Documentation

All pages, grouped, are listed in [docs/README.md](docs/README.md). The main ones:

- [Configuration](docs/config.md) and [project root](docs/config-root.md)
- [Hooks](docs/hooks.md) and [host install (`rtok agents`)](docs/agents.md)
- [Plugin runtime](docs/plugin-runtime.md) and [WASM plugins](docs/wasm-plugins.md)
- [Testing](docs/testing.md) and [build speed](docs/build-speed.md)
- [Debugging with OpenTelemetry (`RTOK_TRACE`)](docs/tracing.md)
