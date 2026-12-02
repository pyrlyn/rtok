---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: not recorded (tool not run in this campaign)
tool_url: https://github.com/yvgude/lean-ctx
docs_url: https://github.com/yvgude/lean-ctx
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs lean-ctx

lean-ctx is a read/search/context helper with multiple read modes. This page records that it was not re-measured in the 2026-12-02 Kotlin rtok campaign, and still reports rtok 0.19.0-pre.1 on the closest shell/source surfaces.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

The archived c14/Docker path is research background only.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

**This campaign did not measure lean-ctx.** Reason: The rust rtok c14 / related Docker harnesses that previously exercised this tool were not re-run: Docker is not available on the measurement box. No offline CLI measurement was taken in this campaign. Rust rtok c14 token counts exist as dated 2026-10-14 background in the archive but are not copied into this page's primary table. The RAW block still reports rtok 0.19.0-pre.1 on the closest measured surface(s).

## Measurement

### rtok on the closest measured surface(s)

| Case | Raw | rtok | lean-ctx | Notes |
| --- | ---: | ---: | ---: | --- |
| Shell (12 first-round cases) | 163,497 | 14,460 | not measured |  |
| Source file src/plugins/cmd/rules.rs (cat) | 20,433 | 1,909 | not measured |  |
| Log cat app.log (repetitive) | 48,211 | 1,643 | not measured |  |

## Chart

![rtok vs lean-ctx token comparison](charts/rtok-vs-lean-ctx.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Shell (12 first-round cases):** raw 163,497 tokens → rtok 14,460 (8.8% kept).
- **Source file src/plugins/cmd/rules.rs (cat):** raw 20,433 tokens → rtok 1,909 (9.3% kept).
- **Log cat app.log (repetitive):** raw 48,211 tokens → rtok 1,643 (3.4% kept).

- **lean-ctx:** not measured (The rust rtok c14 / related Docker harnesses that previously exercised this tool were not re-run: Docker is not available on the measurement box. No offline CLI measurement was taken in this campaign. Rust rtok c14 token counts exist as dated 2026-10-14 background in the archive but are not copied into this page's primary table.).

## rtok vs lean-ctx: where rtok is better / where rtok is worse

### Where rtok is better

- rtok has a measured 8.8% kept rate on the 12 shell cases (raw 163,497 → 14,460) and shrinks `rules.rs` 20,433 → 1,909 and `app.log` 48,211 → 1,643. lean-ctx has no number on this campaign to put next to those.
- rtok is a local CLI that does not require Docker to measure command-output filters on this corpus.

### Where rtok is worse

- lean-ctx is described in earlier research as having more read modes and a learned mode predictor. Those capabilities were not scored here, so this page cannot claim rtok wins on read-mode coverage.
- Without a fresh offline run, any size comparison would be invented; none is made.

## Links

- lean-ctx repository: https://github.com/yvgude/lean-ctx
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
