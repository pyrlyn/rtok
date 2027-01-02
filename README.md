<h1><picture><source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.svg"><img src="assets/logo.svg" width="32" height="32" align="absmiddle" alt=""></picture> rtok</h1>

[![GitHub release](https://img.shields.io/github/v/release/pyrlyn/rtok?logo=github)](https://github.com/pyrlyn/rtok/releases/latest)
[![CI](https://github.com/pyrlyn/rtok/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/pyrlyn/rtok/actions/workflows/ci.yml)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=pyrlyn_rtok2&metric=alert_status)](https://sonarcloud.io/dashboard?id=pyrlyn_rtok2)
[![npm pending](https://img.shields.io/badge/npm-pending-lightgrey?logo=npm)](https://github.com/pyrlyn/rtok/pull/417)
[![Homebrew](https://img.shields.io/badge/homebrew-pyrlyn%2Ftap-orange?logo=homebrew)](https://github.com/pyrlyn/homebrew-tap/blob/main/Formula/rtok.rb)
[![Documentation](https://img.shields.io/badge/docs-rtok.dev-blue)](https://rtok.dev/docs/)

Installation steps for the latest stable release are in [docs/Status.md](docs/Status.md).

Token-reduction CLI for AI coding agents, written in Kotlin Multiplatform / Kotlin/Native.

rtok sits between coding agents and their tools: it installs host hooks, can run as an MCP server,
and can proxy model APIs so prompts and tool results use fewer tokens. It includes a TUI
(`rtok tui`) and a web UI (`rtok web`, `rtok dashboard`); see [docs/web.md](docs/web.md).

## Install RTOK

Install RTOK from [GitHub Releases](https://github.com/pyrlyn/rtok/releases) without building from source.

### Native installers (no administrator required)

Only run these commands if you trust the RTOK repository and its installers. They select the
latest stable GitHub release for your platform and verify its archive before installing.
If a matching binary is unavailable, nothing is installed. If another package-manager installation is already on PATH, update
that installation instead.

**macOS (Apple Silicon) and Linux (x86-64)**

```sh
curl -fsSL https://rtok.dev/install.sh | bash
```

Open a new terminal, then run `command -v rtok` and `rtok --version`. The script installs
under `$HOME/.local/share/rtok/bin`; a child shell cannot change your existing terminal's PATH.
To uninstall this script installation:

```sh
curl -fsSL https://rtok.dev/uninstall.sh | bash
```

**Windows (x86-64), PowerShell 5.1+**

```powershell
irm https://rtok.dev/install.ps1 | iex
Get-Command rtok
rtok --version
```

The script installs to `%LOCALAPPDATA%\Programs\RTOK\bin`, adds that directory to your user
PATH and makes it available in the current PowerShell session. To uninstall:

```powershell
irm https://rtok.dev/uninstall.ps1 | iex
```

Uninstallers remove only their own script installation and managed PATH entries, not personal
data/config or Homebrew, mise, npm, or other package-manager installations.
See the [macOS/Linux guide](docs/install-posix.md) and [Windows guide](docs/install-windows.md)
for direct GitHub URLs, prerequisites and manual options.

### npm (macOS Apple Silicon, Linux x86-64 and Windows x86-64)

```sh
npm i -g rtok
rtok --version
```

Releases after 0.20.1 are on npm. See the [npm guide](docs/npm.md) for supported platforms and how the packages are published.

### Homebrew (Apple Silicon macOS and Linux x86-64)

```sh
brew tap pyrlyn/tap
brew install pyrlyn/tap/rtok
rtok --version
```

### mise (Apple Silicon macOS and Linux x86-64)

Copy [this starter configuration](docs/mise-install.toml) into your project's `mise.toml`
to follow stable releases. Or run the line for your platform to pin version 0.21.0:

```sh
# macOS / Apple Silicon
mise use 'github:pyrlyn/rtok[asset_pattern=rtok-v0.21.0-macosArm64.tar.gz]@0.21.0'
# Linux / x86-64
mise use 'github:pyrlyn/rtok[asset_pattern=rtok-v0.21.0-linuxX64.tar.gz]@0.21.0'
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

- Source: `ci/cue/` (`ci.cue`, `ci-command.cue` and `release.cue`). The CUE CLI is pinned in `mise.toml`.
- Shared parts: when CI starts, concurrency, the stop and manual-result jobs, the `/ci` comment, the
  checkout, mise install and cache steps and the SHA-pinned actions come from
  [`github.com/pyrlyn/ci`](https://github.com/pyrlyn/ci) (packages `pipeline` and `steps`), the same
  for every repository. Runners, the jobs, the Kotlin/Native toolchain, cache keys and tests stay here.
- `ci/cue/revision` pins the pyrlyn/ci commit, which `ci/cue/gen.sh` fetches into `ci/cue/.deps/`
  (git-ignored). `bash ci/cue/gen.sh update` moves it to the newest commit and regenerates.
- Output: `.github/workflows/*.yml`. They are generated; never edit them by hand.
- Regenerate after changing the CUE: `mise run ci:gen`. Commit the source and the output. The
  `check_yaml_consistency` job fails when a generated file does not match the CUE source.

Details: [toolchain.md](toolchain.md#ci).
