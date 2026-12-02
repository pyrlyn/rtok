---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 4.2.0
tool_url: https://github.com/mufeedvh/code2prompt
docs_url: https://github.com/mufeedvh/code2prompt
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs code2prompt

code2prompt packs a repository into a prompt. This page measures the `code2prompt` 4.2.0 CLI on `src/` against rtok's 158-token graph overview. The conventional upstream is github.com/mufeedvh/code2prompt; the binary itself did not print a repository URL.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Packing `src/` vs rtok overview

| Case | Raw | rtok | code2prompt | Notes |
| --- | ---: | ---: | ---: | --- |
| code2prompt:src | 1,465,404 | — | 1,548,125 | raw = tiktoken o200k_base over every src/**/*.rs file |
| rtok graph export --level overview | 1,465,404 | 158 | — (rtok surface) | Orientation map, not a source pack |

## Chart

![rtok vs code2prompt token comparison](charts/rtok-vs-code2prompt.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview):** raw 1,465,404 tokens → rtok 158 (0.011% kept).

- **code2prompt:** Raw `src/**/*.rs` is 1,465,404 tokens. rtok overview is 158 tokens. code2prompt `src` is 1,548,125 tokens (larger than rust-only raw because of non-`.rs` files and wrappers).

## rtok vs code2prompt: where rtok is better / where rtok is worse

### Where rtok is better

- rtok overview (158 tokens) is the smaller orientation aid by a very large margin.
- rtok can answer graph queries instead of packing the tree into the prompt.
- A full pack at ~1.55M tokens is not an agent-context bargain on this corpus; rtok's filters and graph are the token-economy path.

### Where rtok is worse

- code2prompt exists to dump source into a prompt. rtok overview will not give the model file bodies.
- code2prompt includes more than `src/**/*.rs` in the pack. If you need that dump, rtok does not replace it.

### Caveats

- Upstream repository was not printed by the CLI banner; the URL is the conventional crate/repo for this CLI name and version.

## Links

- code2prompt repository: https://github.com/mufeedvh/code2prompt
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
