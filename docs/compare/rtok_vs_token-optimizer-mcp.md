---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: not recorded (tool not run in this campaign)
tool_url: https://github.com/ooples/token-optimizer-mcp
docs_url: https://github.com/ooples/token-optimizer-mcp
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs token-optimizer-mcp

token-optimizer-mcp (ooples) is an MCP server for token optimization across LLM turns. It cannot be measured fairly on a static corpus without a live client and model. This page still reports rtok's measured catalog and shell surfaces.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

**This campaign did not measure token-optimizer-mcp.** Reason: Needs a live MCP client plus LLM turns. There is no shared offline corpus measurement that would be fair without inventing a transcript. Not run in this campaign. The RAW block still reports rtok 0.19.0-pre.1 on the closest measured surface(s).

## Measurement

### rtok on the closest measured surface(s)

| Case | Raw | rtok | token-optimizer-mcp | Notes |
| --- | ---: | ---: | ---: | --- |
| rtok MCP tools/list (compact JSON) | 4,517 | 4,517 | not measured |  |
| Shell (12 first-round cases) | 163,497 | 14,460 | not measured |  |

## Chart

![rtok vs token-optimizer-mcp token comparison](charts/rtok-vs-token-optimizer-mcp.png)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **rtok MCP tools/list (compact JSON):** raw 4,517 tokens → rtok 4,517 (100.0% kept).
- **Shell (12 first-round cases):** raw 163,497 tokens → rtok 14,460 (8.8% kept).

- **token-optimizer-mcp:** not measured (Needs a live MCP client plus LLM turns. There is no shared offline corpus measurement that would be fair without inventing a transcript. Not run in this campaign.).

## rtok vs token-optimizer-mcp: where rtok is better / where rtok is worse

### Where rtok is better

- rtok's compact tools/list is 4,517 tokens for 41 tools, and rtok has measured shell savings (12 cases: 163,497 → 14,460, 8.8% kept) without requiring a live LLM turn.
- rtok can be measured offline on a pinned corpus; this MCP optimizer cannot, on the rules of this campaign.

### Where rtok is worse

- token-optimizer-mcp is aimed at live MCP/LLM turns. rtok's offline filter numbers do not prove it is better inside that loop.
- No catalog or turn-level comparison was recorded for token-optimizer-mcp.

## Links

- token-optimizer-mcp repository: https://github.com/ooples/token-optimizer-mcp
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
