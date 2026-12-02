---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: not recorded (tool not run in this campaign)
tool_url: https://github.com/microsoft/LLMLingua
docs_url: https://github.com/microsoft/LLMLingua
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs LLMLingua-2

LLMLingua-2 (Microsoft LLMLingua) is a learned prompt compressor. It was not run. rtok's JSON and shell RAW figures are the closest measured local surfaces.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

**This campaign did not measure LLMLingua-2.** Reason: LLMLingua-2 is a learned prompt compressor that typically needs model weights and a GPU/accelerator runtime. It was not installed or run offline on this box, and no token numbers are recorded. The RAW block still reports rtok 0.19.0-pre.1 on the closest measured surface(s).

## Measurement

### rtok on the closest measured surface(s)

| Case | Raw | rtok | LLMLingua-2 | Notes |
| --- | ---: | ---: | ---: | --- |
| JSON (5 fixtures, including web/package.json) | 32,211 | 3,013 | not measured |  |
| Shell (12 first-round cases) | 163,497 | 14,460 | not measured |  |
| Source file src/plugins/json_tree/mod.rs | 10,154 | 1,247 | not measured |  |

## Chart

![rtok vs LLMLingua-2 token comparison](charts/rtok-vs-llmlingua-2.png)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **JSON (5 fixtures, including web/package.json):** raw 32,211 tokens → rtok 3,013 (9.4% kept).
- **Shell (12 first-round cases):** raw 163,497 tokens → rtok 14,460 (8.8% kept).
- **Source file src/plugins/json_tree/mod.rs:** raw 10,154 tokens → rtok 1,247 (12.3% kept).

- **LLMLingua-2:** not measured (LLMLingua-2 is a learned prompt compressor that typically needs model weights and a GPU/accelerator runtime. It was not installed or run offline on this box, and no token numbers are recorded.).

## rtok vs LLMLingua-2: where rtok is better / where rtok is worse

### Where rtok is better

- rtok has measured, dependency-light reductions on this corpus (JSON 32,211 → 3,013, 9.4% kept; shell 8.8% kept) without a compression model or GPU.
- LLMLingua-2 has no this-campaign number.

### Where rtok is worse

- LLMLingua-2 is a general learned compressor for prompts, not only JSON or shell. rtok's rule/filters are not that model.
- Quality of learned compression versus rtok filters was not evaluated.

## Links

- LLMLingua-2 repository: https://github.com/microsoft/LLMLingua
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
