---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 4.4.0
tool_url: https://github.com/toon-format/toon
docs_url: https://github.com/toon-format/toon
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs TOON

Official TOON is a lossless encoding for JSON-like data (tabular/structured text). This page measures the `toon` 4.4.0 CLI against rtok's JSON filter on five fixtures, including the corpus `web/package.json`. Leaf keys and values are the fidelity anchors.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

TOON is not a lossy compressor. A fair reading of the table is: rtok may be much smaller because it drops leaves; TOON should stay at 100% leaves. When rtok also stays at 100% leaves, the two can be compared as encodings.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### JSON fixtures (leaf anchors)

| Case | Raw | rtok | toon | Notes |
| --- | ---: | ---: | ---: | --- |
| json:uniform_table | 15,302 | 357 (10% of 1205) | 5,110 (100% of 1205) |  |
| json:nested_api | 11,414 | 1,248 (27% of 273) | 7,570 (100% of 273) |  |
| json:mixed_array | 3,906 | 248 (23% of 143) | 2,687 (100% of 143) |  |
| json:deep_config | 976 | 634 (100% of 93) | 403 (100% of 93) |  |
| json:web/package.json | 613 | 526 (100% of 83) | 566 (100% of 83) |  |
| **Total** | **32,211** | **3,013 (9.4% kept)** | **16,336 (50.7% kept)** |  |

## Chart

![rtok vs TOON token comparison](charts/rtok-vs-toon.png)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **JSON (5 fixtures, including web/package.json):** raw 32,211 tokens → rtok 3,013 (9.4% kept).

- **TOON:** JSON 5 fixtures: raw 32,211 tokens → TOON 16,336 (50.7% kept, 100% leaves on every case), rtok 3,013 (9.4% kept; leaf-kept is 10–100% per case).

## rtok vs TOON: where rtok is better / where rtok is worse

### Where rtok is better

- When a lossy JSON shrink is acceptable, rtok is much smaller on the large fixtures: `uniform_table` 357 vs 5,110, `nested_api` 1,248 vs 7,570, `mixed_array` 248 vs 2,687. Across all five fixtures rtok keeps 9.4% versus TOON 50.7%.
- On `web/package.json`, both stay at 100% leaves and rtok is slightly smaller (526 vs 566).
- rtok is a general agent token stack (shell filters, graph, memory, MCP). TOON is a format.

### Where rtok is worse

- TOON is lossless on every fixture (100% leaves). rtok drops leaves on `uniform_table` (10%), `nested_api` (27%), and `mixed_array` (23%). If every leaf must survive, TOON (or raw JSON) is the correct tool and rtok's smaller counts are not comparable.
- On `deep_config`, both are lossless and TOON wins on size: 403 tokens versus rtok 634.
- TOON is a formal encoding you can parse back. rtok's JSON filter is a view for a model, not a reversible interchange format.

### Caveats

- Do not describe official TOON as a lossy compressor. Earlier informal write-ups sometimes blurred that.

## Links

- TOON repository: https://github.com/toon-format/toon
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
