<h1><picture><source media="(prefers-color-scheme: dark)" srcset="brand/logo-dark.svg"><img src="brand/logo.svg" width="32" height="32" alt="" align="absmiddle"></picture> rtok</h1>

Token-reduction CLI for AI coding agents, written in Kotlin Multiplatform / Kotlin/Native.

rtok sits between coding agents and their tools: it installs host hooks, can run as an MCP server,
and can proxy model APIs so prompts and tool results use fewer tokens. It includes a TUI
(`rtok tui`) and a web UI (`rtok web`, `rtok dashboard`); see [docs/web.md](docs/web.md).

## Top token-saving methods

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/charts/token-savings-ranking-dark.svg">
  <img alt="Token-saving methods ranked by percent saved; items without a measurement are marked not measured" src="docs/charts/token-savings-ranking-light.svg">
</picture>

Top 5 by measured % saved (each % is against that method's own baseline, not a share of one session):

1. **Read auto mode** (#316): -89%, 2,203,479 -> 236,427 tokens over the first read of 1,390 files; measured 2026-12-03
2. **cmd formatters** (#323): -68%, 5,143 -> 1,654 bytes of command output on 4 fixtures; measured 2026-12-03
3. **Tools rewrite + compact schema** (#311): >=30%, floor: the test requires at least 30% fewer `tools[]` tokens; measured 2026-12-03
4. **Proxy compress mode** (#310): ~23-29%, approx.: at least 8,000 of about 34.6k estimated tokens on the 6-turn fixture; measured 2026-12-03
5. **Pleasantry strip** (#317): ~0%, about nothing: 20 of 805.7 M characters in 3,915 transcripts; measured 2026-12-03

Only the first four have a real measured saving; the fifth is about nothing. Two more methods (JSON tree
folding, archive live blobs and skills) are measured in absolute tokens only, and five are not measured at all. The full ranking, the per-stage chart and
an estimated stage-by-stage reduction are in [docs/token-savings.md](docs/token-savings.md).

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

## Token savings

rtok has 15 token-saving mechanisms across the proxy, the hooks, the MCP tools and the `rtok run`
output filters. [docs/token-savings.md](docs/token-savings.md) has one section for each: what it
does, its default, the measured saving, and where the code is. Most are proposed in open pull
requests that are not merged yet; each section says which PR and what `main` does today.

| Rank | # | Mechanism | Default on main | Measured saving |
| --- | --- | --- | --- | --- |
| 1 | 7 | [Read auto mode](docs/token-savings.md#7-read-auto-mode) | `full`; `auto` in #316 | -89% on first reads (2,203,479 -> 236,427 tokens, 1,390 files) |
| 2 | 14 | [cmd formatters](docs/token-savings.md#14-cmd-formatters) | on; four families added in #323 | 5,143 -> 1,654 bytes (-68%) on 4 fixtures |
| 3 | 3 | [Tools rewrite and compact schema](docs/token-savings.md#3-tools-rewrite-and-compact-schema) | off; on in #311 | at least 30% of the `tools[]` JSON on one fixture (test floor) |
| 4 | 1 | [Proxy compress mode](docs/token-savings.md#1-proxy-compress-mode) | `passthrough`; `compress` in #310 | at least 8,000 estimated tokens on a 103,730-byte fixture |
| 5 | 8 | [Pleasantry strip](docs/token-savings.md#8-pleasantry-strip-compressprose) | not wired; #317 | about 0 (20 characters in 3,915 transcripts) |
| 6= | 2 | [Semantic cache](docs/token-savings.md#2-semantic-cache) | off; off in #314 | none: 0 semantic hits, 0 false hits (6 requests, 30 pairs) |
| 6= | 13 | [Guard symbol Grep](docs/token-savings.md#13-guard-symbol-grep) | off; off in #322 | 0 tokens (no matching call in 3,915 transcripts) |
| 8 | 12 | [Anthropic context management](docs/token-savings.md#12-anthropic-context-management) | off; off in #321 | none: +69 bytes per request |
| n/a | 4 | [JSON tree folding](docs/token-savings.md#4-json-tree-folding) | off; on in #312 | 170 estimated tokens on the design-tree fixture |
| n/a | 5 | [Archive live blobs and skills](docs/token-savings.md#5-archive-live-blobs-and-skills) | off; on in #313 | 10,296 / 8,514 tokens on six JSON dumps / six skill bodies |
| n/a | 6 | [SessionStart repo map](docs/token-savings.md#6-sessionstart-repo-map) | off; off in #315 | Not measured |
| n/a | 9 | [Hook links](docs/token-savings.md#9-hook-links) | no-ops; wired in #318 | Not measured |
| n/a | 10 | [HTTP embeddings for memory](docs/token-savings.md#10-http-embeddings-for-memory) | off; off in #319 | Not measured |
| n/a | 11 | [LLM summaries in compress](docs/token-savings.md#11-llm-summaries-in-compress) | off; off in #320 | Not measured |
| n/a | 15 | [Stats calibrate](docs/token-savings.md#15-stats-calibrate) | stub; works in #324 | Not measured |

Savings are measured on the fixtures and corpora named in the linked sections, not promised for
every workload.

## Documentation

All pages, grouped, are listed in [docs/README.md](docs/README.md). The main ones:

- [Token savings](docs/token-savings.md): the 15 mechanisms, defaults and measured savings
- [Configuration](docs/config.md) and [project root](docs/config-root.md)
- [Hooks](docs/hooks.md) and [host install (`rtok agents`)](docs/agents.md)
- [Plugin runtime](docs/plugin-runtime.md) and [WASM plugins](docs/wasm-plugins.md)
- [Testing](docs/testing.md) and [build speed](docs/build-speed.md)
- [Debugging with OpenTelemetry (`RTOK_TRACE`)](docs/tracing.md)
