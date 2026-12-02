---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: not recorded (tool not run in this campaign)
tool_url: https://github.com/Graphify-Labs/graphify
docs_url: https://github.com/Graphify-Labs/graphify
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs graphify

graphify is a code-graph product. It was not measured here. The RAW block reports rtok graph on the closest surfaces.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

**This campaign did not measure graphify.** Reason: graphify was not installed or run in this campaign. There is no offline, Docker-free measurement on the pinned corpus. The RAW block still reports rtok 0.19.0-pre.1 on the closest measured surface(s).

## Measurement

### rtok on the closest measured surface(s)

| Case | Raw | rtok | graphify | Notes |
| --- | ---: | ---: | ---: | --- |
| Graph callers:estimate (raw = git grep -n -w estimate -- src; rtok = graph impact --depth 1) | 6,003 | 1,475 | not measured |  |
| Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview) | 1,465,404 | 158 | not measured |  |
| Graph review HEAD~5 (raw = git diff HEAD~5 HEAD; rtok = graph review --since HEAD~5) | 30,586 | 959 | not measured |  |

## Chart

![rtok vs graphify token comparison](charts/rtok-vs-graphify.png)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Graph callers:estimate (raw = git grep -n -w estimate -- src; rtok = graph impact --depth 1):** raw 6,003 tokens → rtok 1,475 (24.6% kept).
- **Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview):** raw 1,465,404 tokens → rtok 158 (0.011% kept).
- **Graph review HEAD~5 (raw = git diff HEAD~5 HEAD; rtok = graph review --since HEAD~5):** raw 30,586 tokens → rtok 959 (3.1% kept).

- **graphify:** not measured (graphify was not installed or run in this campaign. There is no offline, Docker-free measurement on the pinned corpus.).

## rtok vs graphify: where rtok is better / where rtok is worse

### Where rtok is better

- rtok graph has measured overview, impact, and review sizes on this corpus (see RAW).
- graphify has no this-campaign number.

### Where rtok is worse

- graphify may offer graph features rtok does not; they were not scored.
- No size or fidelity comparison is possible without a run.

## Links

- graphify repository: https://github.com/Graphify-Labs/graphify
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
