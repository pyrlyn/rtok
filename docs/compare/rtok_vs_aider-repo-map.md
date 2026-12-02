---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: not recorded (tool not run in this campaign)
tool_url: https://github.com/Aider-AI/aider
docs_url: https://aider.chat/docs/repomap.html
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs aider repo map

Aider's repo map is a relevance-ranked repository map used inside Aider. It was not re-measured here. rtok's closest measured surface is `graph export --level overview` (158 tokens) plus the rust-sources raw of 1,465,404 tokens.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

**This campaign did not measure aider repo map.** Reason: The rust rtok c14 / related Docker harnesses that previously exercised this tool were not re-run: Docker is not available on the measurement box. No offline CLI measurement was taken in this campaign. Rust rtok c14 token counts exist as dated 2026-10-14 background in the archive but are not copied into this page's primary table. Aider repo map also typically needs a configured Aider/LLM environment; it was not run offline as a standalone map CLI in this campaign. The RAW block still reports rtok 0.19.0-pre.1 on the closest measured surface(s).

## Measurement

### rtok on the closest measured surface(s)

| Case | Raw | rtok | aider repo map | Notes |
| --- | ---: | ---: | ---: | --- |
| Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview) | 1,465,404 | 158 | not measured |  |
| Graph callers:estimate (raw = git grep -n -w estimate -- src; rtok = graph impact --depth 1) | 6,003 | 1,475 | not measured |  |

## Chart

![rtok vs aider repo map token comparison](charts/rtok-vs-aider-repo-map.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview):** raw 1,465,404 tokens → rtok 158 (0.011% kept).
- **Graph callers:estimate (raw = git grep -n -w estimate -- src; rtok = graph impact --depth 1):** raw 6,003 tokens → rtok 1,475 (24.6% kept).

- **aider repo map:** not measured (The rust rtok c14 / related Docker harnesses that previously exercised this tool were not re-run: Docker is not available on the measurement box. No offline CLI measurement was taken in this campaign. Rust rtok c14 token counts exist as dated 2026-10-14 background in the archive but are not copied into this page's primary table. Aider repo map also typically needs a configured Aider/LLM environment; it was not run offline as a standalone map CLI in this campaign.).

## rtok vs aider repo map: where rtok is better / where rtok is worse

### Where rtok is better

- rtok overview is a measured 158-token orientation of this tree, produced offline without an LLM.
- Aider repo map has no this-campaign number.

### Where rtok is worse

- Aider repo map is built to rank files for an editing agent and lives inside Aider. rtok overview is a short graph export and is not Aider's map algorithm.
- Without a fresh run, this page cannot say which map is more useful or cheaper inside Aider.

## Links

- aider repo map repository: https://github.com/Aider-AI/aider
- aider repo map docs: https://aider.chat/docs/repomap.html
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
