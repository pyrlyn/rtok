---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 1.3.0
tool_url: https://github.com/rtk-ai/rtk
docs_url: https://github.com/rtk-ai/rtk
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs rtk

rtk is a CLI of many output filters (`rtk git`, `rtk read`, `rtk json`, `rtk pipe`, …). This page measures rtk 1.3.0 against rtok 0.19.0-pre.1 on the 12 first-round shell cases plus an extended set of read/json/log/diff/pipe modes on the same corpus.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

First-round mapping follows the old rust harness: `rtk git …` for git, `rtk read` for `cat`, otherwise `rtk <stem>`. The extended suite also runs `rtk read` (default / minimal / aggressive), `rtk smart`, `rtk json` and `rtk json --keys-only`, `rtk` on `app.log`, `rtk diff -`, and `rtk pipe -f cargo-test` on the golden fixture. rtk has no graph, memory, proxy, archive, inject, guard, or MCP-wrap surface in 1.3.0.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Shell (12 first-round cases, default rtk mapping)

| Case | Raw | rtok | rtk | Notes |
| --- | ---: | ---: | ---: | --- |
| git status (dirty) | 548 | 281 (74% of 50) | 399 (100% of 50) |  |
| git log -n 100 | 41,337 | 2,718 (89% of 114) | 7,241 (89% of 114) |  |
| git log --stat -n 20 | 6,169 | 2,833 (99% of 128) | 6,169 (100% of 128) |  |
| git diff HEAD~5 HEAD | 30,586 | 2,038 (56% of 57) | 8,757 (68% of 57) |  |
| git diff (worktree) | 2,775 | 870 (100% of 30) | 1,761 (100% of 30) |  |
| find src -name *.rs | 2,251 | 602 (0% of 327) | 160 (0% of 327) |  |
| ls -la src/plugins/cmd | 296 | 82 | 112 |  |
| ls -laR src/plugins | 3,739 | 952 | 483 |  |
| grep -rn fn src/plugins/cmd | 7,101 | 491 (100% of 7) | 3,268 (100% of 7) |  |
| grep -rn TODO src | 51 | 41 (100% of 1) | 51 (100% of 1) |  |
| cat rules.rs | 20,433 | 1,909 (0% of 7) | 20,433 (100% of 7) |  |
| cat app.log (repetitive) | 48,211 | 1,643 (18% of 154) | 48,211 (100% of 154) |  |
| **Total** | **163,497** | **14,460 (8.8% kept)** | **97,045 (59.4% kept)** |  |

### Extended rtk modes (read / smart / log / diff / json / pipe)

| Case | Raw | rtok | rtk | Notes |
| --- | ---: | ---: | ---: | --- |
| read:default | 10,154 | 1,247 (0% of 2) | 10,154 (100% of 2) |  |
| read:minimal | 10,154 | 1,247 (0% of 2) | 10,029 (100% of 2) |  |
| read:aggressive | 10,154 | 1,247 (0% of 2) | 3,337 (0% of 2) |  |
| smart | 10,154 | 1,247 (0% of 2) | 35 (0% of 2) |  |
| rules.rs:read:none | 20,433 | 1,909 (0% of 7) | 20,433 (100% of 7) |  |
| rules.rs:read:minimal | 20,433 | 1,909 (0% of 7) | 19,601 (100% of 7) |  |
| rules.rs:read:aggressive | 20,433 | 1,909 (0% of 7) | 5,123 (0% of 7) |  |
| log:app.log | 48,211 | 1,643 (18% of 154) | 506 (10% of 154) |  |
| diff:git diff HEAD~5 HEAD | 30,586 | 2,038 (56% of 57) | 23,427 (91% of 57) |  |
| diff:git diff (worktree) | 2,775 | 870 (100% of 30) | 665 (100% of 30) |  |
| json:deep_config.json | 976 | 634 (100% of 93) | 501 (59% of 93) |  |
| json:mixed_array.json | 3,906 | 248 (23% of 143) | 37 (8% of 143) |  |
| json:nested_api.json | 11,414 | 1,248 (27% of 273) | 113 (13% of 273) |  |
| json:uniform_table.json | 15,302 | 357 (10% of 1205) | 50 (2% of 1205) |  |
| json:web/package.json | 613 | 526 (100% of 83) | 584 (100% of 83) |  |
| pipe:cargo-test | 67 | 20 | 51 |  |

## Chart

![rtok vs rtk token comparison](charts/rtok-vs-rtk.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Shell (12 first-round cases):** raw 163,497 tokens → rtok 14,460 (8.8% kept).
- **JSON (5 fixtures, including web/package.json):** raw 32,211 tokens → rtok 3,013 (9.4% kept).
- **Source file src/plugins/json_tree/mod.rs:** raw 10,154 tokens → rtok 1,247 (12.3% kept).
- **Log cat app.log (repetitive):** raw 48,211 tokens → rtok 1,643 (3.4% kept).
- **git diff HEAD~5 HEAD:** raw 30,586 tokens → rtok 2,038 (6.7% kept).
- **git diff (dirty worktree):** raw 2,775 tokens → rtok 870 (31.4% kept).

- **rtk:** Shell 12 cases (default mapping): raw 163,497 tokens → rtk 97,045 (59.4% kept), rtok 14,460 (8.8% kept). On default `rtk read`, source files are often a passthrough; see the extended table for aggressive / smart / json modes.

## rtok vs rtk: where rtok is better / where rtok is worse

### Where rtok is better

- On the 12 default-mapping shell cases, rtok keeps 8.8% versus rtk 59.4%. Default `rtk read` / `cat` is a passthrough on `rules.rs` and (in the first-round log case) `app.log` was also 48,211 in the first-round mapping — the extended suite is the fairer log comparison.
- In the extended suite, rtok's source filter (1,247 on `json_tree/mod.rs`, 1,909 on `rules.rs`) is smaller than rtk default and minimal reads (passthrough or near-passthrough) and more moderate than `rtk smart` (35 tokens, 0% of 2 file anchors) or `rtk read -- aggressive` (3,337 / 5,123, 0% anchors).
- On `git diff HEAD~5 HEAD`, rtok is 2,038 (56% of 57 anchors) versus first-round `rtk git` 8,757 (68%) and extended `rtk diff -` 23,427 (91%). rtok shrinks the large diff more.
- rtok adds graph, memory, MCP wrap, hooks, and usage measurement. rtk 1.3.0 does not.

### Where rtok is worse

- On `app.log` in the extended suite, rtk reaches 506 tokens at 10% of 154 anchors versus rtok 1,643 at 18%. rtk is smaller; rtok keeps more log anchors. Pick by whether you need those ERROR/WARN lines.
- On dirty-worktree `git diff`, extended `rtk diff -` is 665 tokens at 100% of 30 anchors versus rtok 870 at 100% — rtk is smaller at the same anchors-kept.
- On JSON, `rtk json` is far more aggressive than rtok on the large fixtures (`uniform_table` 50 vs 357 at 2% vs 10% leaves; `nested_api` 113 vs 1,248 at 13% vs 27%). That is a smaller payload but a much lossier one. `--keys-only` is tighter still. rtok is the milder JSON shrink. On already-compact `web/package.json`, both `rtk json` and rtok stay at 100% leaves and rtok is smaller (526 vs 584); rtk `--keys-only` drops to 213 at 58% leaves.
- rtk ships a much larger catalog of named CLI filters than rtok's rule families. This campaign measured tokens and anchors, not filter-coverage counts.

### Caveats

- Do not compare first-round `rtk` on `app.log` (passthrough 48,211 under the `cat`/`read` mapping) to the extended `rtk` log mode (506 tokens) as if they were the same invocation.

## Links

- rtk repository: https://github.com/rtk-ai/rtk
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
