---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: 3.7.2
tool_url: https://github.com/Gentleman-Programming/engram
docs_url: https://github.com/Gentleman-Programming/engram
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs engram

engram (Gentleman-Programming) is an agent memory store (Go, SQLite + FTS5). This page measures engram 3.7.2 (linux amd64) against rtok memory on a shared set of 20 fact notes (698 body tokens) and 20 keyword searches. Both stores were filled offline with the same notes; no API keys were required.

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

A hit means the expected note title appears in the search reply. Search token totals are the sum of reply tokens over the 20 queries, not a compression of the 698 body tokens. engram tried a GitHub update check that returned 403; save and search still worked. Store sizes: rtok memory home 576,617 bytes; engram data dir 3,243,889 bytes.

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

## Measurement

### Offline memory bench (20 notes, 20 queries)

| Case | Raw | rtok | engram | Notes |
| --- | ---: | ---: | ---: | --- |
| import 20 facts | 698 | 46 ms, 0 errors | 2,341 ms, 0 errors | fact bodies total 698 tokens |
| search hits (expected title present) | 20 queries | 10/20 | 11/20 | engram uniquely hit a query about “pyrlyn rtok 0.19.0-pre.1” |
| sum of search reply tokens | — | 355 | 1,014 | not a kept-% of the 698 body tokens |
| on-disk store size | — | 576,617 bytes | 3,243,889 bytes | homes after import |

## Chart

![rtok vs engram token comparison](charts/rtok-vs-engram.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Memory (20 notes, 698 body tokens; 20 keyword searches, tokens = sum of rtok mem_search replies; hits = expected title present):** 20 fact bodies: 698 tokens. rtok mem_search over 20 queries produced 355 tokens of replies and hit the expected title in 10 of 20 queries.

- **engram:** 20 fact bodies: 698 tokens. rtok imported in 46 ms; engram in 2,341 ms (0 errors either side). Search: rtok 10/20 hits and 355 reply tokens; engram 11/20 hits and 1,014 reply tokens. On-disk: rtok 576,617 bytes vs engram 3,243,889 bytes.

## rtok vs engram: where rtok is better / where rtok is worse

### Where rtok is better

- rtok search replies were smaller in aggregate (355 vs 1,014 tokens) at almost the same hit rate (10/20 vs 11/20).
- rtok imported the same 20 notes much faster (46 ms vs 2,341 ms) and used a smaller on-disk home (577 KB vs 3.2 MB).
- rtok memory sits next to graph, filters, hooks, and MCP in one CLI. engram is a standalone memory service.

### Where rtok is worse

- engram had one more hit (11/20 vs 10/20), including a unique hit on a query about “pyrlyn rtok 0.19.0-pre.1” that rtok missed.
- engram is a dedicated FTS memory service with its own plugin/agent integrations. rtok memory is a smaller, built-in store and is not a drop-in engram replacement for those integrations.
- A 10/20 and 11/20 hit rate on exact keyword queries is modest for both tools; this bench does not claim strong recall for either.

## Links

- engram repository: https://github.com/Gentleman-Programming/engram
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
