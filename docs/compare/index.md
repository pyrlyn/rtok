---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok comparisons

Pairwise token-economy pages from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) (seed 1414, tiktoken o200k_base).

Every page is generated from `scripts/compare` (see `scripts/compare/README.md`). Rerun `python3 scripts/compare/run_all.py` to overwrite these files deterministically. Hand-written better/worse prose lives in `scripts/compare/data/tools/` and survives regen.

Primary tables use only this campaign's rtok 0.19.0-pre.1 numbers. Rust rtok c14 figures are background only and are not mixed in. If a competitor could not be run offline on this corpus, the page says **not measured** and gives the reason; no numbers are invented.

Research background: [research.md](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md) · [c14](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14) · [old comparison pages](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison).

## Summary charts

### Shell output tokens: raw vs rtok vs rtk vs sqz

![Shell output tokens: raw vs rtok vs rtk vs sqz](charts/shell-tokens.svg)

### JSON fixtures: rtok vs official TOON

![JSON fixtures: rtok vs official TOON](charts/json-toon.svg)

### Source outline: raw vs rtok vs ctags

![Source outline: raw vs rtok vs ctags](charts/outline.svg)

### Repository maps and packers

![Repository maps and packers](charts/repo-map.svg)

### rtok graph queries vs git grep and diff

![rtok graph queries vs git grep and diff](charts/graph-queries.svg)

## Pages

| Tool | Category | Status | Page |
| --- | --- | --- | --- |
| rtk | command-output-filters | measured | [rtok_vs_rtk.md](rtok_vs_rtk.md) |
| sqz | command-output-filters | measured | [rtok_vs_sqz.md](rtok_vs_sqz.md) |
| LLMLingua-2 | formats | not measured | [rtok_vs_llmlingua-2.md](rtok_vs_llmlingua-2.md) |
| TOON | formats | measured | [rtok_vs_toon.md](rtok_vs_toon.md) |
| caveman | compressing-proxies | measured | [rtok_vs_caveman.md](rtok_vs_caveman.md) |
| headroom | compressing-proxies | measured | [rtok_vs_headroom.md](rtok_vs_headroom.md) |
| mcpproxy-go | compressing-proxies | not measured | [rtok_vs_mcpproxy-go.md](rtok_vs_mcpproxy-go.md) |
| lean-ctx | read-search-shell | not measured | [rtok_vs_lean-ctx.md](rtok_vs_lean-ctx.md) |
| token-optimizer | read-search-shell | not measured | [rtok_vs_token-optimizer.md](rtok_vs_token-optimizer.md) |
| token-optimizer-mcp | read-search-shell | not measured | [rtok_vs_token-optimizer-mcp.md](rtok_vs_token-optimizer-mcp.md) |
| atlas | repo-maps | measured | [rtok_vs_atlas.md](rtok_vs_atlas.md) |
| code2prompt | repo-maps | measured | [rtok_vs_code2prompt.md](rtok_vs_code2prompt.md) |
| files-to-prompt | repo-maps | measured | [rtok_vs_files-to-prompt.md](rtok_vs_files-to-prompt.md) |
| gitingest | repo-maps | measured | [rtok_vs_gitingest.md](rtok_vs_gitingest.md) |
| repomix | repo-maps | measured | [rtok_vs_repomix.md](rtok_vs_repomix.md) |
| aider repo map | code-graphs | not measured | [rtok_vs_aider-repo-map.md](rtok_vs_aider-repo-map.md) |
| code-review-graph | code-graphs | not measured | [rtok_vs_code-review-graph.md](rtok_vs_code-review-graph.md) |
| codebase-memory-mcp | code-graphs | measured | [rtok_vs_codebase-memory-mcp.md](rtok_vs_codebase-memory-mcp.md) |
| codegraph | code-graphs | not measured | [rtok_vs_codegraph.md](rtok_vs_codegraph.md) |
| graphify | code-graphs | not measured | [rtok_vs_graphify.md](rtok_vs_graphify.md) |
| serena | code-graphs | not measured | [rtok_vs_serena.md](rtok_vs_serena.md) |
| universal-ctags | code-graphs | measured | [rtok_vs_universal-ctags.md](rtok_vs_universal-ctags.md) |
| claude-mem | memory | not measured | [rtok_vs_claude-mem.md](rtok_vs_claude-mem.md) |
| engram | memory | measured | [rtok_vs_engram.md](rtok_vs_engram.md) |
| graymatter | memory | not measured | [rtok_vs_graymatter.md](rtok_vs_graymatter.md) |
| mem0 | memory | not measured | [rtok_vs_mem0.md](rtok_vs_mem0.md) |
| MemPalace | memory | not measured | [rtok_vs_mempalace.md](rtok_vs_mempalace.md) |
| OpenHuman | memory | not measured | [rtok_vs_openhuman.md](rtok_vs_openhuman.md) |
| OpenViking | memory | not measured | [rtok_vs_openviking.md](rtok_vs_openviking.md) |
| bifrost | gateways | not measured | [rtok_vs_bifrost.md](rtok_vs_bifrost.md) |
| LiteLLM | gateways | not measured | [rtok_vs_litellm.md](rtok_vs_litellm.md) |
| Portkey | gateways | not measured | [rtok_vs_portkey.md](rtok_vs_portkey.md) |
| Anthropic native context | platform | not measured | [rtok_vs_anthropic-native.md](rtok_vs_anthropic-native.md) |
| Backlog.md | tasks-session-sync | not measured | [rtok_vs_backlog-md.md](rtok_vs_backlog-md.md) |
| beads | tasks-session-sync | not measured | [rtok_vs_beads.md](rtok_vs_beads.md) |
| CASR | tasks-session-sync | not measured | [rtok_vs_casr.md](rtok_vs_casr.md) |
| CASS | tasks-session-sync | not measured | [rtok_vs_cass.md](rtok_vs_cass.md) |
| CCPM | tasks-session-sync | not measured | [rtok_vs_ccpm.md](rtok_vs_ccpm.md) |
| continues | tasks-session-sync | not measured | [rtok_vs_continues.md](rtok_vs_continues.md) |
| gas-town | tasks-session-sync | not measured | [rtok_vs_gas-town.md](rtok_vs_gas-town.md) |
| git-bug | tasks-session-sync | not measured | [rtok_vs_git-bug.md](rtok_vs_git-bug.md) |
| mcp_agent_mail | tasks-session-sync | not measured | [rtok_vs_mcp-agent-mail.md](rtok_vs_mcp-agent-mail.md) |
| session-porter | tasks-session-sync | not measured | [rtok_vs_session-porter.md](rtok_vs_session-porter.md) |
| spec-kit | tasks-session-sync | not measured | [rtok_vs_spec-kit.md](rtok_vs_spec-kit.md) |
| SpecStory | tasks-session-sync | not measured | [rtok_vs_specstory.md](rtok_vs_specstory.md) |
| Task Master | tasks-session-sync | not measured | [rtok_vs_task-master.md](rtok_vs_task-master.md) |
| Vibe Kanban | tasks-session-sync | not measured | [rtok_vs_vibe-kanban.md](rtok_vs_vibe-kanban.md) |

13 measured, 34 not measured, 47 pages in total.

## Skipped by owner

The following tools were excluded from this campaign by the owner (2026-12-02). There is **no** comparison page and **no** measurement (including no carry-over of earlier probes).

| Tool | Reason |
| --- | --- |
| [MemOS](https://github.com/MemTensor/MemOS) | Skipped by owner (2026-12-02). No page and no measurement in this campaign. |
| [TokenEconomizer](https://github.com/microsoft/TokenEconomizer) | Skipped by owner (2026-12-02). No page and no measurement in this campaign. |
| [ponytail](https://github.com/dietrichgebert/ponytail) | Skipped by owner (2026-12-02). No page and no measurement in this campaign (including no carry-over of earlier probes). |
