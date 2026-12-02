---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 0.45.0
tool_url: https://github.com/headroomlabs-ai/headroom
docs_url: https://docs.headroomlabs.ai/docs
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs headroom

headroom is a context-compression product (library, proxy, and hosted wrap). This page measures the fairest offline path that does not need an agent or API keys: the published Python `compress()` API (v0.45.0) on Anthropic-style `tool_result` wraps of the same shell, JSON, and source fixtures used for rtok. User-message text is treated as protected. The default minimum size is 250 tokens; large diffs and source files often no-op as protected or `lossy_unrecoverable` / `ratio_too_high`.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

headroom was not measured as a live proxy or wrap around a coding agent. That path needs a running agent and, for the hosted product, API keys. The 13 shell cases include the `cargo test` golden fixture (`tests/cmd_golden/cargo_test.in`) because `cargo` cannot be executed on this box (no rustup default toolchain).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Shell, JSON, and source (headroom `compress()`, rtok `--no-ref` filters)

| Case | Raw | rtok | headroom | Notes |
| --- | ---: | ---: | ---: | --- |
| cat app.log (repetitive) | 48,211 | 1,643 (18% of 154) | 1,442 (10% of 154) |  |
| git log -n 100 | 41,337 | 2,718 (89% of 114) | 41,337 (100% of 114) |  |
| git log --stat -n 20 | 6,169 | 2,833 (99% of 128) | 6,169 (100% of 128) |  |
| git diff HEAD~5 HEAD | 30,586 | 2,038 (56% of 57) | 30,586 (100% of 57) |  |
| git diff (worktree) | 2,775 | 870 (100% of 30) | 2,311 (100% of 30) |  |
| cat rules.rs | 20,433 | 1,909 (0% of 7) | 20,419 (100% of 7) |  |
| grep -rn TODO src | 51 | 41 (100% of 1) | 42 (100% of 1) |  |
| grep -rn fn src/plugins/cmd | 7,101 | 487 (100% of 7) | 4,872 (100% of 7) |  |
| find src -name *.rs | 2,251 | 602 (0% of 327) | 1,569 (0% of 327) |  |
| ls -laR src/plugins | 3,739 | 952 | 3,739 |  |
| git status (dirty) | 548 | 281 (74% of 50) | 548 (100% of 50) |  |
| ls -la src/plugins/cmd | 296 | 82 | 296 |  |
| cargo test (golden fixture) | 67 | 20 | 67 |  |
| json:deep_config.json | 976 | 634 (100% of 93) | 510 (100% of 93) |  |
| json:mixed_array.json | 3,906 | 248 (23% of 143) | 1,786 (68% of 143) |  |
| json:nested_api.json | 11,414 | 1,248 (27% of 273) | 4,114 (100% of 273) |  |
| json:uniform_table.json | 15,302 | 357 (10% of 1205) | 4,820 (100% of 1205) |  |
| json:web/package.json | 613 | 526 (100% of 83) | 481 (100% of 83) |  |
| cat src/plugins/json_tree/mod.rs | 10,154 | 1,247 (0% of 2) | 10,154 (100% of 2) |  |
| **Total** | **205,929** | **18,736 (9.1% kept)** | **135,262 (65.7% kept)** |  |

## Chart

![rtok vs headroom token comparison](charts/rtok-vs-headroom.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Shell (13 cases, including cargo-test golden fixture):** raw 163,564 tokens → rtok 14,476 (8.9% kept).
- **JSON (5 fixtures, including web/package.json):** raw 32,211 tokens → rtok 3,013 (9.4% kept).
- **Source file src/plugins/json_tree/mod.rs:** raw 10,154 tokens → rtok 1,247 (12.3% kept).
- **Log cat app.log (repetitive):** raw 48,211 tokens → rtok 1,643 (3.4% kept).
- **git diff HEAD~5 HEAD:** raw 30,586 tokens → rtok 2,038 (6.7% kept).
- **git diff (dirty worktree):** raw 2,775 tokens → rtok 870 (31.4% kept).

- **headroom:** Shell 13 cases: raw 163,564 tokens → headroom 113,397 (69.3% kept), rtok 14,476 (8.9% kept). JSON 5 fixtures: raw 32,211 tokens → headroom 11,711 (36.4% kept), rtok 3,013 (9.4% kept). Source `json_tree/mod.rs`: raw 10,154 → headroom 10,154 (no-op), rtok 1,247.

## rtok vs headroom: where rtok is better / where rtok is worse

### Where rtok is better

- On the 13 shell cases as a whole, rtok keeps 8.9% of raw tokens versus headroom's 69.3%. Most of that gap is headroom leaving large logs, diffs, and listings untouched under default `compress()`.
- On repetitive `app.log`, rtok reaches 1,643 tokens (18% of 154 anchors) versus headroom 1,442 tokens at only 10% of those anchors — headroom is slightly smaller here but drops more ERROR/WARN/SHA-style anchors. rtok is the better fidelity/size trade on that log.
- On `git diff HEAD~5 HEAD`, rtok shrinks 30,586 → 2,038 (56% of 57 anchors) while headroom is a no-op at 30,586 (100% anchors). On `git log -n 100` and `git log --stat -n 20`, headroom is also a no-op; rtok keeps 2,718 (89% of 114) and 2,833 (99% of 128).
- On JSON, rtok is much smaller on the large fixtures (`uniform_table` 357 vs 4,820, `nested_api` 1,248 vs 4,114, `mixed_array` 248 vs 1,786) when a lossy shrink is acceptable. On the 5 fixtures together rtok keeps 9.4% versus headroom 36.4%.
- rtok is a local CLI/MCP/filter stack that also covers graph, memory, hooks, and measurement. headroom's offline `compress()` is one compression API and does not provide those surfaces.

### Where rtok is worse

- On dirty-worktree `git diff`, headroom is lossless at 2,311 tokens (100% of 30 anchors) while rtok is 870 tokens, also 100% anchors — headroom keeps a larger but fully anchored diff. Prefer headroom (or no filter) when you need the entire patch text and rtok's 870-token view is too tight.
- On `deep_config.json` and `web/package.json`, headroom is smaller than rtok at 100% leaves (510 vs 634, and 481 vs 526). rtok's lossless JSON shrink is weaker on these already-compact objects.
- On `rules.rs` and `json_tree/mod.rs`, headroom barely touches the file (20,419 and 10,154, 100% of the file-level anchors) while rtok's source filter is aggressive (1,909 and 1,247) and keeps 0% of those file anchors. If the model must see the full source, headroom's no-op is the safer default.
- headroom is built as a proxy/wrap with token-budget policy, protected user messages, and a hosted product. rtok does not replace that product surface; this page only compared offline `compress()` to rtok filters.

### Caveats

- find-path anchors are 0% for both tools because path lists are rewritten (directory grouping / split dir+file), not because the listing is empty.
- Do not read these library numbers as a bill from the hosted headroom proxy.

## Links

- headroom repository: https://github.com/headroomlabs-ai/headroom
- headroom docs: https://docs.headroomlabs.ai/docs
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
