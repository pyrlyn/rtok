---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 1.19.0
tool_url: https://github.com/yamadashy/repomix
docs_url: https://github.com/yamadashy/repomix
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs repomix

repomix packs a repository into a prompt-sized dump. This page measures repomix 1.19.0 on `src/` (`repomix` and `repomix --compress`) against rtok's 158-token graph overview. Raw is 1,465,404 tokens over `src/**/*.rs` only — packer output can exceed that because it includes non-`.rs` files and wrapper text.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Packing `src/` vs rtok overview

| Case | Raw | rtok | repomix | Notes |
| --- | ---: | ---: | ---: | --- |
| repomix:src | 1,465,404 | — | 1,539,794 | raw = tiktoken o200k_base over every src/**/*.rs file |
| repomix:src --compress | 1,465,404 | — | 536,774 | raw = tiktoken o200k_base over every src/**/*.rs file |
| rtok graph export --level overview | 1,465,404 | 158 | — (rtok surface) | Orientation map, not a source pack |

## Chart

![rtok vs repomix token comparison](charts/rtok-vs-repomix.png)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview):** raw 1,465,404 tokens → rtok 158 (0.011% kept).

- **repomix:** Raw `src/**/*.rs` is 1,465,404 tokens. rtok overview is 158 tokens. repomix `src` is 1,539,794 tokens; `repomix --compress` is 536,774 tokens. Both packer outputs are larger than rtok overview by orders of magnitude; uncompressed repomix exceeds the rust-only raw because of non-`.rs` files and wrappers.

## rtok vs repomix: where rtok is better / where rtok is worse

### Where rtok is better

- If the goal is a short repo orientation for an agent, rtok overview (158 tokens) is far smaller than repomix (536,774 compressed, 1,539,794 uncompressed).
- rtok can also query a code graph (impact, review) instead of stuffing the tree into the prompt.
- repomix compressed still holds more than half a million tokens on this `src/` — not a substitute for rtok's graph or command filters.

### Where rtok is worse

- repomix's job is to pack source into one prompt. rtok overview is not a source pack and cannot replace a dump when the model must see file bodies.
- `--compress` is a packer feature rtok does not offer as a repo-pack CLI.
- repomix includes non-Rust files under `src/` and formatting wrappers; it is a broader pack than the rust-only raw used as the size reference.

## Links

- repomix repository: https://github.com/yamadashy/repomix
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
