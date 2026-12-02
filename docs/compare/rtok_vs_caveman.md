---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: bin-v5.1.0
tool_url: https://github.com/JuliusBrussee/caveman
docs_url: https://github.com/JuliusBrussee/caveman
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs caveman

caveman offers catalog shrink and an engine compressor. This page measures caveman bin-v5.1.0 two ways: shrinking compact `tools/list` JSON for rtok (41 tools) and codebase-memory-mcp (17 tools), and running the engine on the same log, diff, JSON, and source fixtures used for rtok filters.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

rtok `mcp` wrap is a lossless passthrough of a foreign catalog, so catalog shrink is compared to the raw `tools/list` JSON, not to an rtok-shrunk catalog. Two catalog token counts appear in this campaign (4,517 vs 4,519 for rtok, 4,843 vs 4,845 for CBM) because compact JSON was serialized twice; the caveman run used 4,519 and 4,845.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Catalog shrink (raw tools/list → caveman-shrink)

| Case | Raw | rtok | caveman-shrink | Notes |
| --- | ---: | ---: | ---: | --- |
| catalog:rtok | 4,519 | — | 4,291 | rtok mcp wrap is a lossless passthrough of foreign catalogs; shrink is compared to the raw tools/list JSON. |
| catalog:cbm | 4,845 | — | 4,634 | rtok mcp wrap is a lossless passthrough of foreign catalogs; shrink is compared to the raw tools/list JSON. |

### Engine vs rtok filters

| Case | Raw | rtok | caveman-engine | Notes |
| --- | ---: | ---: | ---: | --- |
| log:app.log | 48,211 | 1,643 (18% of 154) | 28,012 (100% of 154) |  |
| diff:HEAD~5 | 30,586 | 2,038 (56% of 57) | 30,448 (100% of 57) |  |
| diff:worktree | 2,775 | 870 (100% of 30) | 2,775 (100% of 30) |  |
| json:deep_config.json | 976 | 634 (100% of 93) | 976 (100% of 93) |  |
| json:mixed_array.json | 3,906 | 248 (23% of 143) | 615 (50% of 143) |  |
| json:nested_api.json | 11,414 | 1,248 (27% of 273) | 348 (21% of 273) |  |
| json:uniform_table.json | 15,302 | 357 (10% of 1205) | 577 (9% of 1205) |  |
| code:json_tree/mod.rs | 10,154 | 1,247 (0% of 2) | 2,615 (0% of 2) |  |
| **Total** | **123,324** | **8,285 (6.7% kept)** | **66,366 (53.8% kept)** |  |

## Chart

![rtok vs caveman token comparison](charts/rtok-vs-caveman.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Log cat app.log (repetitive):** raw 48,211 tokens → rtok 1,643 (3.4% kept).
- **git diff HEAD~5 HEAD:** raw 30,586 tokens → rtok 2,038 (6.7% kept).
- **git diff (dirty worktree):** raw 2,775 tokens → rtok 870 (31.4% kept).
- **JSON (5 fixtures, including web/package.json):** raw 32,211 tokens → rtok 3,013 (9.4% kept).
- **Source file src/plugins/json_tree/mod.rs:** raw 10,154 tokens → rtok 1,247 (12.3% kept).
- **rtok MCP tools/list (compact JSON):** raw 4,517 tokens → rtok 4,517 (100.0% kept).

- **caveman:** Catalog: rtok tools/list 4,519 → caveman-shrink 4,291 (~5% off); CBM tools/list 4,845 → 4,634 (~4.4% off). Engine on `app.log`: raw 48,211 → caveman 28,012 (100% of 154 anchors) vs rtok 1,643 (18%). Engine on `HEAD~5` diff: 30,448 vs rtok 2,038; worktree diff and `deep_config` are engine no-ops. Engine on `json_tree/mod.rs`: 2,615 vs rtok 1,247.

## rtok vs caveman: where rtok is better / where rtok is worse

### Where rtok is better

- On logs and large diffs, rtok shrinks far more than the caveman engine (`app.log` 1,643 vs 28,012; `HEAD~5` 2,038 vs 30,448). The engine left worktree diff and `deep_config` untouched.
- On `json_tree/mod.rs`, rtok is smaller (1,247 vs 2,615), both at 0% of the two file-level anchors.
- rtok is a broader local stack (graph, memory, hooks, measurement). caveman as measured here is catalog shrink plus an engine compressor.
- A ~5% catalog shrink does not change the fact that rtok already has 41 tools in ~4.5k tokens; the engine's payload reductions are the more important comparison, and rtok wins those on this corpus.

### Where rtok is worse

- On `app.log`, caveman keeps 100% of 154 anchors at 28,012 tokens while rtok keeps 18% at 1,643. If those log anchors must survive, caveman (or raw) is safer.
- On `nested_api` and `uniform_table`, caveman-engine can be in the same size ballpark as rtok with different leaf-kept rates (`nested_api` 348 at 21% leaves vs rtok 1,248 at 27%; `uniform_table` 577 at 9% vs rtok 357 at 10%). caveman is smaller on `nested_api`; rtok is smaller on `uniform_table`.
- caveman's product story is a compressing proxy / catalog shrink in front of an agent. This page measured offline shrink + engine only, not a live proxy loop.

### Caveats

- Catalog wrap in rtok is lossless; do not describe rtok as shrinking foreign tools/list in this run.

## Links

- caveman repository: https://github.com/JuliusBrussee/caveman
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
