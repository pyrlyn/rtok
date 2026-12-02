---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 0.2.1-alpha
tool_url: https://github.com/fkenmar/atlas
docs_url: https://github.com/fkenmar/atlas
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs atlas

atlas builds a budgeted signature map of a repository. This page measures atlas 0.2.1-alpha at budgets 1024, 2048, and 4096 against rtok `graph export --level overview` (158 tokens) on the same rust rtok tree. Raw is tiktoken o200k_base over every `src/**/*.rs` file (1,465,404 tokens), which is a size reference, not a claim that either tool is a packer.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

rtok overview and atlas maps are different artifacts: rtok's 158-token overview is a short orientation from the code graph; atlas is a budgeted signature map. Compare them as repo-orientation aids, not as interchangeable encodings.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Repo orientation vs rust-sources raw

| Case | Raw | rtok | atlas | Notes |
| --- | ---: | ---: | ---: | --- |
| atlas:budget=1024 | 1,465,404 | — | 1,032 | raw = tiktoken o200k_base over every src/**/*.rs file |
| atlas:budget=2048 | 1,465,404 | — | 2,067 | raw = tiktoken o200k_base over every src/**/*.rs file |
| atlas:budget=4096 | 1,465,404 | — | 4,122 | raw = tiktoken o200k_base over every src/**/*.rs file |
| rtok graph export --level overview | 1,465,404 | 158 | — (rtok surface) | Short orientation from the code graph, not a budgeted signature map |

## Chart

![rtok vs atlas token comparison](charts/rtok-vs-atlas.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview):** raw 1,465,404 tokens → rtok 158 (0.011% kept).

- **atlas:** Raw `src/**/*.rs` is 1,465,404 tokens. rtok overview is 158 tokens. atlas maps: 1,032 tokens (budget 1024), 2,067 (budget 2048), 4,122 (budget 4096). atlas slightly overshoots the 2048 and 4096 budgets.

## rtok vs atlas: where rtok is better / where rtok is worse

### Where rtok is better

- rtok's overview is much smaller (158 tokens) than any atlas budget measured here (1,032–4,122) when you only need a short orientation.
- rtok's graph also supports impact, review, dead-code, and symbol export on the same index. atlas in this campaign was measured only as a budgeted map.
- rtok is a local CLI/MCP stack with filters and memory; atlas is a specialized repo-map tool.

### Where rtok is worse

- atlas lets you pick a token budget and produces a signature map of that scale. rtok overview is not budget-parameterized; 158 tokens may be too small if you wanted a ~2k or ~4k map.
- A budgeted signature map and a graph overview are not the same artifact. If you want atlas-style signatures, rtok overview is not a substitute.
- rtok `graph export --level symbols` on this corpus is 8,091,111 tokens and was omitted from map charts because it is not an orientation map. atlas has no equivalent blow-up in this suite.

### Caveats

- Raw counts only `.rs` under `src/`. atlas may describe a broader file set in its map.

## Links

- atlas repository: https://github.com/fkenmar/atlas
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
