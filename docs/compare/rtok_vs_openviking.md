---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: not recorded (tool not run in this campaign)
tool_url: https://github.com/volcengine/OpenViking
docs_url: https://github.com/volcengine/OpenViking
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs OpenViking

OpenViking (volcengine) is a memory/context product. It was not measured offline in this campaign. The RAW block reports rtok memory on the 20-note offline bench (the same bench used versus engram).

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

**This campaign did not measure OpenViking.** Reason: This memory product was not installed as a runnable offline store on the measurement box, and/or it needs a hosted API, Docker, or third-party keys. No fair offline memory bench was taken in this campaign (the offline memory bench was run only for rtok and engram). The RAW block still reports rtok 0.19.0-pre.1 on the closest measured surface(s).

## Measurement

### rtok on the closest measured surface(s)

| Case | Raw | rtok | OpenViking | Notes |
| --- | ---: | ---: | ---: | --- |
| Memory (20 notes, 698 body tokens; 20 keyword searches, tokens = sum of rtok mem_search replies; hits = expected title present) | 698 | 355 | not measured | 20 fact bodies: 698 tokens. rtok mem_search over 20 queries produced 355 tokens of replies and hit the expected title in 10 of 20 queries. |

## Chart

![rtok vs OpenViking token comparison](charts/rtok-vs-openviking.png)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Memory (20 notes, 698 body tokens; 20 keyword searches, tokens = sum of rtok mem_search replies; hits = expected title present):** 20 fact bodies: 698 tokens. rtok mem_search over 20 queries produced 355 tokens of replies and hit the expected title in 10 of 20 queries.

- **OpenViking:** not measured (This memory product was not installed as a runnable offline store on the measurement box, and/or it needs a hosted API, Docker, or third-party keys. No fair offline memory bench was taken in this campaign (the offline memory bench was run only for rtok and engram).).

## rtok vs OpenViking: where rtok is better / where rtok is worse

### Where rtok is better

- rtok memory ran offline on 20 notes (698 body tokens): import in 46 ms, 10/20 keyword hits, 355 tokens of search replies, 576,617-byte home. This tool has no this-campaign number.
- rtok memory is built into the same local CLI as graph, filters, and hooks; it does not require a hosted memory API for the bench we ran.

### Where rtok is worse

- OpenViking may offer hosted recall, multi-agent memory, or integrations that rtok's built-in store does not. Those were not scored.
- A 10/20 hit rate on rtok's keyword bench is modest; this page does not claim rtok wins a recall contest against a product that was not run.

## Links

- OpenViking repository: https://github.com/volcengine/OpenViking
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
