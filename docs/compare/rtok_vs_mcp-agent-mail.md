---
date: 2026-12-02
rtok_version: 0.19.0-pre.1
tool_version: not recorded (tool not run in this campaign)
tool_url: https://github.com/Dicklesworthstone/mcp_agent_mail
docs_url: https://github.com/Dicklesworthstone/mcp_agent_mail
corpus_sha: 12ebeb972e2bea88bec939a9ca9b436db884de13
seed: 1414
tokenizer: tiktoken o200k_base
---

# rtok vs mcp_agent_mail

mcp_agent_mail is a task, session-sync, or process tool, not a token compressor. It was not measured as one. This page exists so the old comparison set is covered from scratch, and so rtok still has a RAW before/after on the campaign's general token-economy surface (shell, 12 cases).

## Method

This page is generated from the 2026-12-02 campaign: official Kotlin [rtok](https://github.com/pyrlyn/rtok) **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) run on the rust rtok corpus pinned at [12ebeb97](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) in the archived research repo [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental). Seed **1414**, tokenizer **tiktoken o200k_base**. Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted.

Fidelity, when a cell includes an anchors figure, is **anchors-kept**: the share of distinct expected substrings still present in the tool output. For shell/git cases those anchors are SHAs (first 7 hex chars), `src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. For JSON, anchors are leaf keys and values. This is not an LLM eval. Path-list cases can report 0% anchors even when the listing is still useful, because filters rewrite paths (directory grouping, split dir/file).

Research background only (not this campaign's numbers): [research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md), [c14 harness @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14), [old comparison pages @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/docs/comparison). Do not mix rust rtok c14 token counts into the tables below.

**This campaign did not measure mcp_agent_mail.** Reason: This is a task, session-sync, or process tool, not a payload compressor or code graph. There is no fair offline token-reduction measurement on the pinned rust rtok corpus. Not run as a compressor. The RAW block still reports rtok 0.19.0-pre.1 on the closest measured surface(s).

## Measurement

### rtok on the closest measured surface(s)

| Case | Raw | rtok | mcp_agent_mail | Notes |
| --- | ---: | ---: | ---: | --- |
| Shell (12 first-round cases) | 163,497 | 14,460 | not measured |  |

## Chart

![rtok vs mcp_agent_mail token comparison](charts/rtok-vs-mcp-agent-mail.svg)

## RAW before / after

Figures below are from this campaign's Kotlin rtok 0.19.0-pre.1 on the pinned corpus. Percentages are tokens kept (output / raw × 100). They are not rust rtok c14 token counts.

- **Shell (12 first-round cases):** raw 163,497 tokens → rtok 14,460 (8.8% kept).

- **mcp_agent_mail:** not measured (This is a task, session-sync, or process tool, not a payload compressor or code graph. There is no fair offline token-reduction measurement on the pinned rust rtok corpus. Not run as a compressor.).

## rtok vs mcp_agent_mail: where rtok is better / where rtok is worse

### Where rtok is better

- rtok has measured local token reduction on this corpus (shell 12 cases: raw 163,497 → 14,460, 8.8% kept). This tool is not a compressor and has no token-reduction number in this campaign.

### Where rtok is worse

- mcp_agent_mail addresses tasks, session hand-off, or process tracking. rtok does not replace that workflow.
- Shell-token savings do not make rtok a better project or session tool.

## Links

- mcp_agent_mail repository: https://github.com/Dicklesworthstone/mcp_agent_mail
- rtok product: https://github.com/pyrlyn/rtok
- rtok 0.19.0-pre.1: https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1
- Pinned corpus: https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13
- Research write-up (archive): https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md
