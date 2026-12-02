---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: Universal Ctags 5.9.0
tool_url: https://github.com/universal-ctags/ctags
docs_url: https://docs.ctags.io/
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs universal-ctags

universal-ctags emits a symbol index (and can be used as a poor-man's outline). This page measures Universal Ctags 5.9.0 on two surfaces: a `src/` tags index, and a symbol table for `src/plugins/json_tree/mod.rs`, versus rtok graph overview / cmd-read filter.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

The outline case uses rtok's command/read filter on `cat` of that file, not `graph outline`. ctags is a symbol table, not a compressed source view — a smaller ctags outline is a different artifact.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Symbol index of `src/` vs rust-sources raw and rtok overview

| Case | Raw | rtok | universal-ctags | Notes |
| --- | ---: | ---: | ---: | --- |
| ctags:index:src | 1,465,404 | — | 156,628 | raw = tiktoken o200k_base over every src/**/*.rs file |
| rtok graph export --level overview | 1,465,404 | 158 | — (rtok surface) | Orientation map, not a tags file |

### Outline of `src/plugins/json_tree/mod.rs`

| Case | Raw | rtok | universal-ctags | Notes |
| --- | ---: | ---: | ---: | --- |
| outline:src/plugins/json_tree/mod.rs | 10,154 | 1,247 | 617 | raw = full file; rtok = cmd/read filter on cat; ctags = symbol table |

## Chart

![rtok vs universal-ctags token comparison](charts/rtok-vs-universal-ctags.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Repo orientation (raw = all src/**/*.rs; rtok = graph export --level overview):** raw 1,465,404 tokens → rtok 158 (0.011% kept).
- **Source file src/plugins/json_tree/mod.rs:** raw 10,154 tokens → rtok 1,247 (12.3% kept).

- **universal-ctags:** Raw `src/**/*.rs` is 1,465,404 tokens; rtok overview is 158; ctags index of `src/` is 156,628 tokens. File `json_tree/mod.rs`: raw 10,154 → rtok filter 1,247; ctags symbol table 617.

## rtok vs universal-ctags: where rtok is better / where rtok is worse

### Where rtok is better

- rtok overview (158 tokens) is a much smaller orientation aid than a 156,628-token ctags index of `src/`.
- rtok's graph can answer callers/impact and review; a tags file cannot.
- rtok's source filter is a model-oriented view of a file, not only a symbol list.

### Where rtok is worse

- On the single-file outline, ctags is smaller (617 vs rtok 1,247) because it is a symbol table, not a filtered source view. If you only need names, ctags wins on size.
- ctags is the standard, editor-native tags format. rtok does not replace ctags in an editor or `goto tag` workflow.
- A tags index is lossless for symbol names in a way a 158-token overview is not.

## Links

- universal-ctags repository: https://github.com/universal-ctags/ctags
- universal-ctags docs: https://docs.ctags.io/
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
