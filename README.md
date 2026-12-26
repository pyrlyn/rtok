<h1><picture><source media="(prefers-color-scheme: dark)" srcset="brand/logo-dark.svg"><img src="brand/logo.svg" width="32" height="32" alt="" align="absmiddle"></picture> rtok</h1>

Token-reduction CLI for AI coding agents, written in Kotlin Multiplatform / Kotlin/Native.

rtok sits between coding agents and their tools: it installs host hooks, can run as an MCP server,
and can proxy model APIs so prompts and tool results use fewer tokens. It includes a TUI
(`rtok tui`) and a web UI (`rtok web`, `rtok dashboard`); see [docs/web.md](docs/web.md).

## Install RTOK

Install a prebuilt release without cloning this repository or building from source.

### Homebrew (Apple Silicon macOS and Linux x86-64)

```sh
brew tap pyrlyn/tap
brew install pyrlyn/tap/rtok
rtok --version
```

### mise (Apple Silicon macOS and Linux x86-64)

Copy [this starter configuration](docs/mise-install.toml) into your project's `mise.toml`
to follow stable releases. Or run the line for your platform to pin version 0.20.1:

```sh
# macOS / Apple Silicon
mise use 'github:pyrlyn/rtok[asset_pattern=rtok-v0.20.1-macosArm64.tar.gz]@0.20.1'
# Linux / x86-64
mise use 'github:pyrlyn/rtok[asset_pattern=rtok-v0.20.1-linuxX64.tar.gz]@0.20.1'
mise exec -- rtok --version
```

See the [mise guide](docs/mise-install.md) for archive selection and lockfiles, or
download an archive from [GitHub Releases](https://github.com/pyrlyn/rtok/releases).

### Linux packages (x86-64)

If a [GitHub release](https://github.com/pyrlyn/rtok/releases) includes `.deb` and `.rpm` assets,
follow the [Linux package guide](docs/Usage.md#linux-packages) to verify and install one.
Older releases without native packages still support the tarball, Homebrew, and mise.

## Token savings

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/charts/token-savings-ranking-dark.svg">
  <img alt="Token-saving methods ranked by percent saved; items without a measurement are marked not measured" src="docs/charts/token-savings-ranking-light.svg">
</picture>

Top 5 by measured % saved (each % is against that method's own baseline, not a share of one session; all merged 2026-12-03):

1. **Proxy compress mode** (#310): -92.2%, 10,054 -> 784 estimated tokens of tool results on the replay fixture (`ProxyBenchTest`, measured 2026-12-03); on a whole request at least 8,000 of about 34.6k tokens (approx. 23-29%)
2. **Read auto mode** (#316): -89%, 2,203,479 -> 236,427 tokens on the first read of 1,390 files
3. **cmd formatters** (#323): -68%, 5,143 -> 1,654 bytes of command output on 4 fixtures
4. **Tools rewrite + compact schema** (#311): at least 30% fewer `tools[]` tokens (test floor on the GitHub catalog fixture)
5. **Pleasantry strip** (#317): about 0%: 20 of 805.7 M characters in 3,915 transcripts

Only the first four have a real measured saving; the fifth is about nothing. Two more methods (JSON tree
folding, archive live blobs and skills) are measured in absolute tokens only, and five are not measured at all.

**How the pieces fit together.** Reads, command formatters, the session repo map, memory and hooks shrink what enters the context. For a request on the agent lane, `Shape.request` then runs in this order:

1. Route and record the call (every mode).
2. **Compress step**, only when `[proxy] mode = "compress"` (the default): `proxy_filter` plugins in registry order — `json_tree`, `archive`, `toon`, `compress` — then pleasantry strip (`Noise.strip`).
3. **Provider shaping**, not gated by the mode: Anthropic context edits, then the `tools[]` rewrite.
4. **Semantic cache**: after shaping, a cache hit skips the upstream call.

With `[proxy] context_management = true`, context management replaces `archive` on Anthropic requests; they are alternatives, not additive. The per-stage estimate chart in the docs is five independent cards (command output, proxy tool results, whole request, `tools[]`, file reads) with no combined measurement: the stages were measured on different data in different units.

How the 15 methods fit together, their defaults on `main`, the full ranking, the per-stage chart and an
estimated stage-by-stage reduction are in [docs/token-savings.md](docs/token-savings.md).

## Documentation

All pages, grouped, are listed in [docs/README.md](docs/README.md); the Obsidian vault starts at
[docs/Home.md](docs/Home.md). The main ones:

- [Token savings](docs/token-savings.md): the 15 mechanisms, defaults and measured savings
- [Configuration](docs/config.md) and [project root](docs/config-root.md)
- [Hooks](docs/hooks.md) and [host install (`rtok agents`)](docs/agents.md)
- [Plugin runtime](docs/plugin-runtime.md) and [WASM plugins](docs/wasm-plugins.md)
- [Testing](docs/testing.md) and [build speed](docs/build-speed.md)
- [Debugging with OpenTelemetry (`RTOK_TRACE`)](docs/tracing.md)

## Development

### Build from source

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

### CI is defined in CUE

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
- Output: `.github/workflows/ci.yml` and `ci-command.yml`. They are generated; never edit them by hand.
- Regenerate after changing the CUE or the pinned pyrlyn/ci commit: `mise run ci:gen` (it fetches
  the shared module, runs `cue vet` and `cue export` for each workflow in `ci/cue`; see `scripts/ci/cue-ci.sh`).
  Commit the source and the output.
- The `check_yaml_consistency` job runs `mise run ci:check` and fails when a generated file does
  not match the CUE source.

A standalone, table-driven illustration of the same Linux-gate then macOS+Windows pipeline lives in
[`ci/cue-example/`](ci/cue-example/). It is its own CUE module, takes its
steps from the same shared module, and is not used to generate `ci.yml`.

Details: [toolchain.md](toolchain.md#ci).
