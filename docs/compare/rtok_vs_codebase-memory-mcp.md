---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 0.12.1
tool_url: https://github.com/DeusData/codebase-memory-mcp
docs_url: https://github.com/DeusData/codebase-memory-mcp
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs codebase-memory-mcp

codebase-memory-mcp (CBM, DeusData, 0.12.1) is a code graph (tree-sitter + SQLite), not session memory. This page compares CBM queries to rtok graph on the same corpus. The CBM index for this tree was 25,547 nodes and 133,280 edges (database 121,110,528 bytes, ~116 MB). The rtok graph home was 110,631,661 bytes.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Index wall time was not captured (`/usr/bin/time` is missing on the measurement box). That figure is not invented. Path anchors for callers are the `.rs` files from `git grep -w <sym>`. CBM has no `review` equivalent in this run. Catalog sizes are compact `tools/list` JSON: rtok 41 tools / 4,517 tokens; CBM 17 tools / 4,843 tokens.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Graph queries vs rtok

| Case | Raw | rtok | codebase-memory-mcp | Notes |
| --- | ---: | ---: | ---: | --- |
| callers:estimate | 6,003 | 1,475 (83% of 42) | 209 (5% of 42) |  |
| callers:register_mcp | 4,526 | 1,055 (44% of 41) | 1,545 (78% of 41) |  |
| review:HEAD~5 | 30,586 | 959 (51% of 57) | — |  |
| export:overview | — | 158 | 2,479 |  |
| outline:json_tree/mod.rs | 10,154 | 1,247 (0% of 2) | 2,604 (0% of 2) |  |
| search:estimate | 6,003 | 1,475 (83% of 42) | 508 (7% of 42) |  |

### Catalog size (compact tools/list)

| Case | Raw | rtok | codebase-memory-mcp | Notes |
| --- | ---: | ---: | ---: | --- |
| catalog:rtok | 4,517 | 4,517 | — |  |
| catalog:codebase-memory-mcp | 4,843 | — | 4,843 |  |

## Chart

![rtok vs codebase-memory-mcp token comparison](charts/rtok-vs-codebase-memory-mcp.png)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Graph callers:estimate (raw = git grep -n -w estimate -- src; rtok = graph impact --depth 1):** raw 6,003 tokens → rtok 1,475 (24.6% kept).
- **Graph callers:register_mcp (raw = git grep -n -w register_mcp -- src; rtok = graph impact --depth 1):** raw 4,526 tokens → rtok 1,055 (23.3% kept).
- **Graph review HEAD~5 (raw = git diff HEAD~5 HEAD; rtok = graph review --since HEAD~5):** raw 30,586 tokens → rtok 959 (3.1% kept).
- **Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview):** raw 1,465,404 tokens → rtok 158 (0.011% kept).
- **Source file src/plugins/json_tree/mod.rs:** raw 10,154 tokens → rtok 1,247 (12.3% kept).

- **codebase-memory-mcp:** callers:estimate — raw grep 6,003 tokens; rtok impact 1,475 (83% of 42 path anchors); CBM 209 (5% of 42). callers:register_mcp — raw 4,526; rtok 1,055 (44% of 41); CBM 1,545 (78% of 41). review HEAD~5 — raw diff 30,586; rtok graph review 959 (51% of 57); CBM not measured (no review equivalent in this run). overview — rtok 158 vs CBM architecture 2,479. outline `json_tree/mod.rs` — rtok 1,247 vs CBM 2,604. search:estimate — rtok 1,475 (83%) vs CBM 508 (7%).

## rtok vs codebase-memory-mcp: where rtok is better / where rtok is worse

### Where rtok is better

- rtok's overview is much smaller (158 vs CBM architecture 2,479) as an orientation artifact.
- rtok has a `graph review` for `HEAD~5` at 959 tokens (51% of 57 anchors). CBM had no review equivalent in this run.
- On `callers:register_mcp` rtok is smaller (1,055 vs 1,545) though at lower path-anchor kept (44% vs 78%).
- rtok's compact tools/list is slightly smaller for more tools (41 tools / 4,517 tokens vs 17 tools / 4,843).
- On this box CBM is a graph, not a memory store. Comparing it to rtok memory would be a category error; this page compares it to rtok graph.

### Where rtok is worse

- On `callers:estimate`, CBM is much smaller (209 vs 1,475) but keeps only 5% of 42 path anchors versus rtok 83%. The smaller CBM answer misses most of the grep-defined files. If you want a tiny hop snippet, CBM wins on size; if you want those paths, rtok keeps far more of them.
- The same pattern appears on `search:estimate` (CBM 508 at 7% vs rtok 1,475 at 83%).
- CBM's index is a rich tree-sitter graph with many query tools aimed at code intelligence. rtok's graph is a smaller, agent-oriented surface. Feature depth (beyond these queries) was not scored.
- Index wall time is unknown for CBM in this campaign, so this page does not claim rtok indexes faster or slower.

### Caveats

- Do not treat rust c14 CBM numbers as this campaign's figures.
- Database sizes are on-disk totals from this run, not token counts.

## Links

- codebase-memory-mcp repository: https://github.com/DeusData/codebase-memory-mcp
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
