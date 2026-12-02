---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 2.2.0
tool_url: https://github.com/ojuschugh1/sqz
docs_url: https://github.com/ojuschugh1/sqz
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs sqz

sqz is a command-output compressor with a large formatter set. This page measures sqz 2.2.0 (`sqz compress --cmd <stem>`) against rtok `run --no-ref` / `filter --no-ref` on the 12 first-round shell cases, same seeded worktree.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

sqz reads captured raw stdout rather than wrapping the command itself in this harness. The earlier rust research registry noted `cargo install sqz` can fail on crates.io crate sqz 0.1.0 (no binaries); this campaign used an installable 2.2.0 CLI that was already on the PATH.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Shell (12 first-round cases)

| Case | Raw | rtok | sqz | Notes |
| --- | ---: | ---: | ---: | --- |
| git status (dirty) | 548 | 281 (74% of 50) | 548 (100% of 50) |  |
| git log -n 100 | 41,337 | 2,718 (89% of 114) | 18,437 (86% of 114) |  |
| git log --stat -n 20 | 6,169 | 2,833 (99% of 128) | 3,303 (18% of 128) |  |
| git diff HEAD~5 HEAD | 30,586 | 2,038 (56% of 57) | 16,978 (93% of 57) |  |
| git diff (worktree) | 2,775 | 870 (100% of 30) | 1,478 (50% of 30) |  |
| find src -name *.rs | 2,251 | 602 (0% of 327) | 2,251 (100% of 327) |  |
| ls -la src/plugins/cmd | 296 | 82 | 296 |  |
| ls -laR src/plugins | 3,739 | 952 | 906 |  |
| grep -rn fn src/plugins/cmd | 7,101 | 491 (100% of 7) | 4,872 (100% of 7) |  |
| grep -rn TODO src | 51 | 41 (100% of 1) | 51 (100% of 1) |  |
| cat rules.rs | 20,433 | 1,909 (0% of 7) | 20,433 (100% of 7) |  |
| cat app.log (repetitive) | 48,211 | 1,643 (18% of 154) | 41,054 (6% of 154) |  |
| **Total** | **163,497** | **14,460 (8.8% kept)** | **110,607 (67.7% kept)** |  |

## Chart

![rtok vs sqz token comparison](charts/rtok-vs-sqz.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Shell (12 first-round cases):** raw 163,497 tokens → rtok 14,460 (8.8% kept).
- **Log cat app.log (repetitive):** raw 48,211 tokens → rtok 1,643 (3.4% kept).
- **git diff HEAD~5 HEAD:** raw 30,586 tokens → rtok 2,038 (6.7% kept).
- **Source file src/plugins/cmd/rules.rs (cat):** raw 20,433 tokens → rtok 1,909 (9.3% kept).

- **sqz:** Shell 12 cases: raw 163,497 tokens → sqz 110,607 (67.7% kept), rtok 14,460 (8.8% kept).

## rtok vs sqz: where rtok is better / where rtok is worse

### Where rtok is better

- Across the 12 shell cases, rtok keeps 8.8% of raw tokens versus sqz 67.7%. The largest gaps are repetitive `app.log` (rtok 1,643 vs sqz 41,054) and `git diff HEAD~5 HEAD` (2,038 vs 16,978).
- On `git log --stat -n 20`, rtok keeps 2,833 tokens at 99% of 128 anchors versus sqz 3,303 at only 18% of those anchors — rtok is both smaller and much more faithful on that case.
- On `cat rules.rs`, sqz is a no-op at 20,433 tokens (100% of 7 file anchors) while rtok shrinks to 1,909 (lossy on those anchors). When a source shrink is wanted, rtok actually fires.
- rtok also ships graph, memory, MCP wrap, hooks, and measurement in the same CLI; sqz is a formatter/compressor for command output.

### Where rtok is worse

- On `git status` (dirty), sqz keeps all 50 anchors at 548 tokens (no-op) while rtok is 281 tokens at 74% of those anchors. sqz is safer if every status path must remain literally present.
- On `find src -name *.rs`, sqz is a lossless 2,251 tokens (100% of 327 path anchors) while rtok is 602 tokens at 0% of those anchors (paths rewritten). Use sqz or raw find when the model must grep for exact paths.
- On worktree `git diff`, sqz is 1,478 tokens at 50% of 30 anchors versus rtok 870 at 100% — here rtok is actually better on both size and anchors; sqz's weaker case is `git log --stat` (18% anchors) as noted above.
- sqz advertises a richer formatter set (dozens of formatters, including stack-trace-safe modes) than rtok's command-filter families. This campaign did not score formatter coverage, only tokens and anchors-kept on these 12 cases.

### Caveats

- `ls` cases have no path-anchor score (`n/a`); compare token counts only.

## Links

- sqz repository: https://github.com/ojuschugh1/sqz
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
