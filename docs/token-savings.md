---
title: "Token savings"
tags:
  - rtok
  - reference
---

# Token savings

rtok reduces the tokens a coding agent sends and reads with 15 mechanisms. They sit at different
points of one pipeline: file reads, command output, session start, memory, and the request the
proxy forwards upstream. This page is the map: how they fit together, what each one does by default
on `main`, and the saving that was measured. Each mechanism has its own page for the details; the
sections below link to it instead of repeating it.

All 15 mechanisms were merged on 2026-12-03 (pull requests #310 to #324 of `pyrlyn/rtok`). This
page describes `main` at `7d42ac5` and later.

## How to read the numbers

- **Defaults** are the defaults of `main`, read from `rtok-config` (`Sections.kt`) and
  `rtok-config/default.toml`.
- **Saving** is the measured result for the fixture or corpus named next to it, not a promise for
  every workload. A percent is against that mechanism's own baseline (read tokens, tool-result
  tokens, tool-output bytes, `tools[]` tokens), so ranks compare measured effects; they are not
  shares of one session.
- **Estimated tokens** come from the rtok estimator ([tokens.md](tokens.md); `[estimator]` chars per
  token: code 3.5, prose 4.2, json 3.0, cjk 1.0), not from billed counts.
- A figure marked *approx.* or *derived* is arithmetic on measured figures. A *floor* is the lowest
  value a test accepts, not the measured value. Anything else is *Not measured*; it is never shown as
  zero.
- **Merged** is the squash-merge date of the pull request in Europe/Kyiv. No pull request states its
  own measurement date; the one figure measured for this page (item 1, replay bench) was run on
  2026-12-03.

## Ranking

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="charts/token-savings-ranking-dark.svg">
  <img alt="Token-saving methods ranked by percent saved; items without a measurement are marked not measured" src="charts/token-savings-ranking-light.svg">
</picture>

| Rank | # | Mechanism | Default on main | Saving | Merged | Details |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 1 | [Proxy compress mode](#1-proxy-compress-mode) | `compress` | -92.2%: 10,054 -> 784 estimated tokens of tool results, replay fixture (whole request: at least 8,000 of about 34.6k tokens, approx. 23-29%) | #310 `c688d61`, 2026-12-03 | [proxy.md](proxy.md) |
| 2 | 7 | [Read auto mode](#7-read-auto-mode) | `auto` | -89%: 2,203,479 -> 236,427 tokens on the first read of 1,390 files | #316 `c4dc893`, 2026-12-03 | [read.md](read.md) |
| 3 | 14 | [cmd formatters](#14-cmd-formatters) | on | -68%: 5,143 -> 1,654 bytes on 4 fixtures | #323 `238e58e`, 2026-12-03 | [cmd.md](cmd.md) |
| 4 | 3 | [Tools rewrite and compact schema](#3-tools-rewrite-and-compact-schema) | on | at least 30% of the `tools[]` JSON on the GitHub catalog fixture (test floor) | #311 `9679b61`, 2026-12-03 | [tools-rewrite.md](tools-rewrite.md) |
| 5 | 8 | [Pleasantry strip](#8-pleasantry-strip) | on with compress mode | about 0%: 20 of 805.7 M characters in 3,915 transcripts | #317 `3c861dd`, 2026-12-03 | [modes.md](modes.md) |
| 6= | 2 | [Semantic cache](#2-semantic-cache) | off | 0%: 0 semantic hits, 0 false hits on 6 requests / 30 pairs | #314 `367fb74`, 2026-12-03 | [semantic-cache.md](semantic-cache.md) |
| 6= | 13 | [Guard symbol Grep](#13-guard-symbol-grep) | off | 0%: no symbol-shaped Grep in 3,915 transcripts | #322 `c17d2d3`, 2026-12-03 | [guard.md](guard.md) |
| 8 | 12 | [Anthropic context management](#12-anthropic-context-management) | off | none: grows the request by 69 bytes (about 0.07%) and gives up at least 8,000 estimated tokens of local archive saving | #321 `95976ad`, 2026-12-03 | [context-management.md](context-management.md) |
| n/a | 4 | [JSON tree folding](#4-json-tree-folding) | on | 170 estimated tokens on two folds (baseline not stated, no percent) | #312 `7b23c79`, 2026-12-03 | [json-tree.md](json-tree.md) |
| n/a | 5 | [Archive live blobs and skills](#5-archive-live-blobs-and-skills) | on (`tiers` off) | 10,296 / 8,514 tokens on six JSON dumps / six skill bodies (baseline not stated, no percent) | #313 `d0c4e68`, 2026-12-03 | [archive.md](archive.md) |
| n/a | 6 | [SessionStart repo map](#6-sessionstart-repo-map) | off (`map_tokens = 0`) | Not measured; the map adds tokens | #315 `8a7eeeb`, 2026-12-03 | [graph.md](graph.md) |
| n/a | 9 | [Hook links](#9-hook-links) | wired, no switch | Not measured | #318 `cec0557`, 2026-12-03 | [hooks.md](hooks.md) |
| n/a | 10 | [HTTP embeddings for memory](#10-http-embeddings-for-memory) | off (`provider = "local"`) | Not measured | #319 `643146d`, 2026-12-03 | [memory.md](memory.md) |
| n/a | 11 | [LLM summaries in compress](#11-llm-summaries-in-compress) | off | Not measured | #320 `47325d3`, 2026-12-03 | [compress.md](compress.md) |
| n/a | 15 | [Stats calibrate](#15-stats-calibrate) | manual command, prints only | Not measured (no real-key run) | #324 `7d42ac5`, 2026-12-03 | [tokens.md](tokens.md) |

**Rank** orders the items by measured % saving, highest first. Where the saving is a floor or
derived, the percent is marked (`>=`, `~`). Items measured only in absolute units with no stated
baseline (4, 5) get no percent and no rank; items with no measurement (6, 9, 10, 11, 15) are
listed as not measured. Item 12 ranks last of the percent items because it makes the request
slightly larger. Ties share a rank (`6=`).

## How the pieces fit together

```text
 agent
   |  native Grep ------------------ 13 guard: symbol Grep answered from the graph index (off)
   |  read (MCP) ------------------- 7  read: auto picks the outline or the full file
   |  rtok run <cmd> --------------- 14 cmd: rules and formatters shrink command output
   |  hooks: SessionStart ---------- 6  repo map + memory recall (10 embeddings), budget 800 tokens
   |         PostToolUse / MCP ----- 9  hook links, 8 pleasantry strip (Cursor host)
   v
 proxy request  ---->  1 compress step --> provider shaping --> 2 semantic cache --> upstream
                       (4, 5, toon, 11, 8)   (12, 3)
 stats / estimator: 15 calibrate fits the [estimator] rates every threshold above is counted in
```

**Before the proxy: what enters the context.**

- **File reads (7, 13).** The `read` tool returns an outline when it is shorter than the file, so the
  first read is the cheapest. Guard (13) is the same idea for native `Grep`: with `grep_symbol` on, a
  one-identifier search is answered from the graph index.
- **Command output (14).** `rtok run` filters what a command prints before the agent sees it. This
  is the largest effect on shell-heavy sessions and is independent of the proxy.
- **Session start and hooks (6, 9, 8, 10).** On `SessionStart` the repo map (6) and memory recall
  share one injection budget: `[plugins.inject] budget_tokens = 800`, of which `map_tokens` (200
  recommended) and `[plugins.memory] recall_tokens` (200) are the two parts. The hook links (9)
  complete worktree claims and, under Cursor, shorten a foreign MCP result. Memory recall can use
  HTTP embeddings (10) instead of the offline embedder when switched on.

**In the proxy: the request path.** For a request on the agent lane, `Shape.request` runs in this
order (`rtok/src/nativeMain/kotlin/rtok/proxy/Shape.kt`):

1. Route and record the call. This happens in every mode.
2. **Compress step**, only when `[proxy] mode = "compress"` (the default) and the lane policy
   allows it. The enabled plugins' `proxy_filter` run in registry order: `json_tree` (4), `archive`
   (1, 5: old tool results, live blobs, skills), `toon` (uniform tables), `compress` (extractive
   summaries, or a stored model summary with 11). Then `Noise.strip` removes terminal noise and,
   in the same pass, pleasantries (8).
3. **Provider shaping**, not gated by the mode: Anthropic context edits (12), then the `tools[]`
   rewrite (3).
4. **Semantic cache (2)**: after shaping, `ProxyHandler` looks the shaped request up. A hit skips
   the upstream call. It is gated by the plugin switch and the lane policy, not by the mode.

Lane policy: the agent lane allows every rewrite; `batch` and `files` are never rewritten; other
lanes stay off until `[proxy.lanes.<lane>]` turns a switch on.

**Interactions to know.**

- *12 replaces archive on the Anthropic wire.* With `[proxy] context_management = true`, `archive`
  stands down (`platformClears`) and the provider clears old tool uses instead. They are
  alternatives, not additive; the local archive saving is at least 8,000 estimated tokens on the
  six-turn fixture.
- *Live zone.* `archive` (and so 4, 5, 11) never touches the last `keep_turns = 4` turns, and skips
  anything under `min_tokens = 1500`. A one-turn chat is unchanged.
- *11 needs the compress step.* `[plugins.compress.llm]` only matters in `compress` mode and after
  `archive` has stored the original.
- *Prompt caching.* The first compressed request, a tools rewrite and a context edit each change the
  prefix that a provider-side prompt cache saw before. That is a cost of 1, 3 and 12, not counted
  in the savings above.
- *Estimator.* Every threshold (`min_tokens`, `budget_tokens`, `max_description_tokens`) is
  measured with the rtok estimator, which is what 15 calibrates.

## Charts

The charts are drawn with the [pyrlyn-charts](https://github.com/pyrlyn/benchcharts) library in its
own style. The generator and every figure behind them are in
[`charts/make_token_savings_charts.py`](charts/make_token_savings_charts.py); see its header for how
to run it. Each chart has a light and a dark variant (`<picture>` picks one by the reader's theme),
and every row has a tooltip with its source and date.

### Where each method saves

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="charts/token-savings-items-dark.svg">
  <img alt="All 15 token-saving methods by stage, with percent or absolute saving and merge date" src="charts/token-savings-items-light.svg">
</picture>

### Estimated stage-by-stage reduction

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="charts/token-savings-estimate-dark.svg">
  <img alt="Estimated stage-by-stage reduction in five chains; an estimate, not an end-to-end measurement" src="charts/token-savings-estimate-light.svg">
</picture>

**This is an estimate, not a measurement.** No run measured all the stages together, so there is no
measured end-to-end figure and none is claimed. The chart chains stages only where they act on the
same data, and only with measured figures:

- **A, command output (bytes).** The four golden fixtures of #323: 15,787 bytes of raw output, 5,143
  after the rule engine before #323, 1,654 after the #323 formatters. Shares of the raw output are
  derived: 5,143 / 15,787 is 32.6% (stage -67.4%), 1,654 / 15,787 is 10.5% (stage -22.1 points;
  -68% of the previous stage, as #323 states).
- **B, proxy: tool results (estimated tokens).** The replay bench (see [item 1](#1-proxy-compress-mode)):
  10,054 estimated tokens in, 784 out; 7.8% remains (derived), measured 2026-12-03.
- **C, proxy: whole request (estimated tokens).** The six-turn fixture: about 34.6k estimated tokens
  (#321) less at least 8,000 (the #310 test floor), so at most about 77% remains (1 - 8,000 / 34,600
  is 76.9%). Approx.: the baseline is an estimate and 8,000 is a floor. This is the same lever as B
  on a different fixture and a different baseline, so B and C are shown side by side, never chained.
- **D, `tools[]` JSON.** The GitHub catalog fixture of #311: at least 30% fewer estimated tokens (the
  test floor), so at most 70% remains. The exact saving is not measured.
- **E, reading files (estimated tokens).** The first read of 1,390 files with #316: 2,203,479 tokens
  with `full`, 236,427 with `auto`; 10.7% remains (derived). Follow-up reads are not counted.

**Why the five cards are not added up.** They are measured on different data in different units
(bytes and estimated tokens), and no measurement says how much of a real session each one is. A total
would need a session mix that was never measured, so the chart stops at the separate chains.

**Left out, and why:** items 2, 8 and 13 saved about nothing where measured; 12 makes the request
larger and replaces the archive part of B and C on the Anthropic wire; 4 and 5 are measured in
absolute tokens with no stated baseline (and the six-turn row of #313 repeats C's archive saving, so
adding it would count that saving twice); 6, 9, 10, 11 and 15 are not measured.

## The 15 mechanisms

Each section has the same layout: when it merged, its default on `main`, what it does in one
paragraph, the saving, where the code is, and the page with the details.

### 1. Proxy compress mode

- **Merged:** #310 (`c688d61`, 2026-12-03). Before it, the default was `passthrough`.
- **Default:** `[proxy] mode = "compress"` (`PROXY_MODE_COMPRESS`). `rtok proxy --mode passthrough`
  overrides it for one process; `rtok config validate` rejects other values.
- **What it does:** Decides whether the agent lane may change a request before it goes upstream.
  `compress` runs the enabled proxy filters (items 4, 5, `toon`, `compress`) and then strips
  terminal noise (8). `passthrough` forwards the bytes unchanged; bookkeeping still records the call.
  Archive decisions are stored per tool use id, so a replay of the same block is byte-identical.
- **Saving, replay bench (measured 2026-12-03):** `ProxyBenchTest.proxySessionSavesOverTheFloor`
  replays `rtok/src/commonTest/fixtures/proxy/messages.json` (19 messages, 10 tool results, 40,212
  bytes) through the proxy in `compress` mode with `archive`, `toon` and `compress` enabled and
  compares the tool-result text before and after with the Code-class estimator: 10,054 -> 784
  estimated tokens, **-92.2%**. The test fails below `FLOOR_PCT = 86.4` (its comment: measured
  2026-09-27 on the Rust side, 91.4%; floor = measured - 5). The bench counts tool results only, not
  the whole request, and a second test shows that disabling `archive` drops the total below the
  floor.
- **Saving, whole request (floor):** On `anthropic_messages_6turns.json` (six user turns, each a
  400-line tool result, 103,730 bytes) the two oldest results become head/tail pointers.
  `ProxyModeDefaultTest.sixTurnFixtureSavesTokensWhenTheAgentLaneCompresses` requires at least 8,000
  fewer estimated JSON tokens (`FIXTURE_SIX_TURN_SAVED_TOKENS_FLOOR`). The fixture is estimated at
  about 34.6k tokens (#321), so this is approx. 23-29% of the request (derived from the floor and a
  rough count of about 10,000 tokens). Savings inside `keep_turns` or below `min_tokens` are zero.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/proxy/Shape.kt`
  (`state.mode == "compress" && policy.compress`), `Lane.kt`, `Noise.kt`;
  `rtok-config/src/commonMain/kotlin/rtok/config/Sections.kt` (`Proxy.mode`). Details:
  [proxy.md](proxy.md).
- **Limits:** The first compressed request no longer matches a prompt-cache prefix cached under
  passthrough. With `context_management = true` on the Anthropic wire, archive stands down (item 12).

### 2. Semantic cache

- **Merged:** #314 (`367fb74`, 2026-12-03): the `hash2` backend, an audit path and the docs. The
  default did not change.
- **Default:** `[plugins.proxy.semantic_cache] enabled = false`, `embed_backend = "hash"`
  (direct tier only). `"hash2"` (`EMBED_BACKEND_P29`) turns the semantic tier on.
- **What it does:** The direct tier keys the canonical prompt (provider, model, tools, system,
  messages) and replays a stored 2xx response within `ttl_s = 300`. The semantic tier embeds the last
  user message (256 dimensions, `DIMS`) and hits at `threshold = 0.99`. A hit skips the upstream
  call. Error statuses (429, 500, 529) are not stored. Per-lane switch:
  `[proxy.lanes.<lane>] semantic_cache`.
- **Saving:** None measured. The audit on the P9 corpus (6 requests, 30 ordered pairs, threshold
  0.99) gives 0 semantic hits and 0 false hits, for stored vectors and for `hashEmbed`. Zero false
  hits meets the safety bar; zero hits means no saving, so the default stays off. Real-traffic hit
  rate: Not measured.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/proxy/SemanticCache.kt`, `CacheAudit.kt`,
  `CacheKey.kt`. Details: [semantic-cache.md](semantic-cache.md).
- **Limits:** The corpus has no paraphrases; `hashEmbed` is a feature hash, not a trained model; a hit
  can be up to `ttl_s` old. The cache is consulted whatever `[proxy] mode` says (`ProxyHandler`).

### 3. Tools rewrite and compact schema

- **Merged:** #311 (`9679b61`, 2026-12-03). Before it, both switches were off.
- **Default:** `[proxy.tools_rewrite] enabled = true`, `compact_schema = true`,
  `max_description_tokens = 60` (estimator prose class; `0` = no cut), `allow = []`, `deny = []`.
- **What it does:** Shortens `tools[]` before the request goes upstream: descriptions are cut at a
  sentence boundary, and `compact_schema` keeps the first sentence of each property description and
  drops `default` / `examples` that only restate the schema. Names, `type`, `required` and `enum`
  stay. The original catalog is archived and the measurement's `ref_id` expands to it. Per-lane
  switch: `[proxy.lanes.<lane>] tools_rewrite`.
- **Saving:** `ToolsRewriteTest.builtInDefaultsCutTheGithubCatalogBy30Percent` runs the defaults on
  `rtok/src/commonTest/fixtures/mcp_catalog_github.json` and requires at least 30% fewer estimated
  tokens (`CATALOG_SAVED_PERCENT_FLOOR = 30.0`). That is a floor; the exact saving is Not measured. A
  catalog already at one short sentence per tool saves nothing.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/proxy/ToolsRewriter.kt`, `SchemaCompact.kt`,
  `Shape.kt` (`rewriteTools`). Details: [tools-rewrite.md](tools-rewrite.md).
- **Limits:** The tools prefix no longer matches a cache entry built from the full catalog.

### 4. JSON tree folding

- **Merged:** #312 (`7b23c79`, 2026-12-03). Before it, the plugin was off.
- **Default:** `[plugins.json_tree] enabled = true`.
- **What it does:** Folds repeated nested JSON in old tool results into a compact tree. It runs only
  when it estimates fewer tokens than the original, only outside the archive live zone, and skips a
  result under `MIN_BYTES = 256`. It runs in the compress step, before `archive`.
- **Saving:** `JsonTreeTest.theBuiltInDefaultFoldsOldDesignJson` sends six copies of the design-tree
  fixture; the two folds outside `keep_turns` save 170 estimated tokens together
  (`JSON_TREE_OLD_TURN_SAVED_TOKENS_FLOOR = 170`, measured 170). Percent: Not measured.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/jsontree/JsonTree.kt`. Details:
  [json-tree.md](json-tree.md).
- **Limits:** One user turn, or a result inside `keep_turns`, is not folded. A uniform table is left
  for `toon`.

### 5. Archive live blobs and skills

- **Merged:** #313 (`d0c4e68`, 2026-12-03). Before it, both flags were off.
- **Default:** `[plugins.archive] live_blobs = true`, `skills = true`, `tiers = false`;
  `keep_turns = 4`, `min_tokens = 1500`, `head_lines = 8`, `tail_lines = 4`.
- **What it does:** `live_blobs` shrinks JSON dumps, `data:` URIs and base64 runs in user blocks from
  turn 2 on (never results, system, tools, or the last two turns). `skills` archives skill bodies
  outside `keep_turns`. `tiers` adds L0/L1/L2 depth and is for long histories only.
- **Saving** (`ArchiveFlagsTest`, estimated tokens saved): six JSON dumps with `live_blobs` 10,296;
  six skill bodies with `skills` 8,514; `anthropic_messages_6turns.json` with the built-in flags
  9,214. `tiers` loses 294 tokens at six turns and wins 282 at ten, so it stays off. Percent: Not
  measured; there is no paired transcript before and after.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/archive/Archive.kt` (`rewriteBlobs`:
  `turn >= 2`; `rewriteSkills`: `turn >= keepTurns`). Details: [archive.md](archive.md).
- **Limits:** Acts only in `compress` mode on proxied requests, and stands down on the Anthropic wire
  when item 12 is on.

### 6. SessionStart repo map

- **Merged:** #315 (`8a7eeeb`, 2026-12-03): names the recommended cap and documents it. The default
  did not change.
- **Default:** `[plugins.graph] map_tokens = 0` (off); `map_rank = "pagerank"` (or `refs`).
  `RECOMMENDED_MAP_TOKENS = 200u` in `RepoMap.kt` is the value to set.
- **What it does:** On `SessionStart`, `RepoMap.inject` reads symbols already in the index (no tree
  walk on the hook) and injects a ranked listing, dropping lines from the end until the text
  estimates at or under `map_tokens`. It counts toward `[plugins.inject] budget_tokens = 800`, next
  to `[plugins.memory] recall_tokens = 200`.
- **Saving:** Not measured. The map is added text on every session start; the later reads it might
  avoid cannot be measured with the fixtures in this repo. `RepoMapTest` only checks the cap.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/graph/RepoMap.kt`. Details:
  [graph.md](graph.md).
- **Limits:** The map is as fresh as the index. A cap of 200 keeps only the first few symbols.

### 7. Read auto mode

- **Merged:** #316 (`c4dc893`, 2026-12-03). Before it, `default_mode` was `full` and `auto` did not
  exist.
- **Default:** `[plugins.read] default_mode = "auto"` (`READ_MODE_AUTO`); other modes: `full`,
  `lines`, `map`, `signatures`. Pin `"full"` for the old behavior. `max_chars = 20000`,
  `range_max_lines = 300`.
- **What it does:** An unranged `read` with no `mode` returns the signature (or markdown heading)
  outline when it is shorter than the file, else the numbered full file. A ranged read is never
  swapped for an outline; explicit modes behave as before.
- **Saving:** First read of every tracked source and doc file at `b8d9bd6`, 1,390 files, code-class
  estimator, `full` against `auto` (from #316): 2,203,479 -> 236,427 tokens (**-89%**); 1,279 files
  were outlined. By type: `.kt` 1,963,786 -> 175,013, `.md` 144,648 -> 5,462, `.py` 29,083 -> 3,001,
  `.kts` 18,162 -> 8,390, JSON/TOML/YAML/shell 43,932 -> 43,932 (never outlined). This is the first
  read only: a caller that then needs the body pays the outline plus a `range` or `full` read, so
  `auto` saves only while fewer than about 89% of outlined reads are followed by a body read. That
  follow-up rate is Not measured.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/read/Read.kt`, `Outline.kt`
  (`signatureView`). Details: [read.md](read.md).
- **Limits:** Compares character length. Unknown languages and files with no definitions stay full.

### 8. Pleasantry strip

- **Merged:** #317 (`3c861dd`, 2026-12-03). The PR description recommended closing it because the
  saving is near zero; it was merged as written.
- **Default:** No switch. `stripPleasantries` runs inside `Noise.strip`, so it is active whenever the
  proxy compress step runs, and in the Cursor `PostToolUse` MCP path before `shorten_result`.
  `[proxy] mode = "passthrough"` turns the proxy path off. (`compressProse` itself has no caller
  outside tests: even at `Lite` it collapses indentation, which would flatten Python, YAML and
  Makefile text.)
- **What it does:** Removes leading pleasantries such as `Sure! I'd be happy to help.` from strings
  in tool results and user text blocks, and returns the same string object otherwise, so a clean body
  is forwarded byte for byte.
- **Saving:** About 0. In 3,915 local Claude Code transcripts (455,189 tool-result texts, 805.7 M
  characters) one text began with a pleasantry; stripping it saves 20 characters.
- **Where in code:** `rtok/src/commonMain/kotlin/rtok/modes/Compress.kt` (`stripPleasantries`,
  `PLEASANTRIES`), `rtok/src/nativeMain/kotlin/rtok/proxy/Noise.kt`,
  `rtok/src/nativeMain/kotlin/rtok/hooks/Dispatch.kt`. Details: [modes.md](modes.md).
- **Limits:** English phrases only, only at the start of a string. Assistant turns are not rewritten.

### 9. Hook links

- **Merged:** #318 (`cec0557`, 2026-12-03). Before it, the three `HookLinks` callbacks were no-ops.
- **Default:** Wired; they run whenever their event does. There is no switch and no config key.
- **What it does:** `completePendingWorktree` completes a pending worktree claim on `SessionStart`.
  `unlockEndedWorktree` unlocks a worktree whose lock names the ending agent on `SessionEnd`
  (fail-open). `shortenMcpResult` shortens a foreign MCP result under Cursor with the `[mcp]` cmd
  rule, leaving an `rtok expand` pointer.
- **Saving:** Not measured. `DispatchTest.cursorMcpResultIsShortenedThroughHookLinks` shows a 200-line
  result is cut and a 1-line result is not. The worktree links save no tokens.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/hooks/Dispatch.kt` (`object HookLinks`).
  Details: [hooks.md](hooks.md).

### 10. HTTP embeddings for memory

- **Merged:** #319 (`643146d`, 2026-12-03). Before it, the config keys existed but the runtime kept
  the offline embedder.
- **Default:** Off: `[plugins.memory.embed] enabled = false`, `provider = "local"`. Other keys:
  `model = "all-MiniLM-L6-v2"`, `dimensions = 384`, `hybrid = true`, `url`, `api_key_env`,
  `max_chars = 8000`.
- **What it does:** With `provider = "http"` and a non-empty `url`, `HttpEmbedder` posts
  `{url}/embeddings` in the OpenAI shape and reads `data[0].embedding`, with an optional bearer
  token from the env var named by `api_key_env`. A text over `max_chars`, a transport error, a
  non-2xx response or a bad vector gives null and search stays FTS5 (fail open). It uses the Ktor
  client already in the repo: no new dependency.
- **Saving:** Not measured. There is no offline measurement of recall quality for a remote model.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/memory/HttpEmbed.kt`,
  `rtok/src/nativeMain/kotlin/rtok/plugin/Runtime.kt`. Details: [memory.md](memory.md).
- **Limits:** One blocking request per note or query, no batching, retry or cache. The endpoint
  receives note text.

### 11. LLM summaries in compress

- **Merged:** #320 (`47325d3`, 2026-12-03): docs, a recommended profile and a test that locks the off
  state. No default change.
- **Default:** `[plugins.compress.llm] enabled = false`, `code = false`; `url = ""` (empty = this
  proxy), `model = "claude-haiku-4-5"`, `max_input_bytes = 65536`, `max_output_tokens = 512`,
  `max_spans = 64`, `max_in_flight = 2`, `timeout_s = 60`. Needs `[proxy] mode = "compress"`.
- **What it does:** A stored model summary replaces the extractive summary of an archived tool
  result; a missing one is queued for the background compressor, which posts through the internal
  lane. A summary that drops a must-keep span (paths, identifiers, errors, numbers, commands, ids)
  is rejected.
- **Saving:** Not measured. A summary is a paid model call and its size is unknown until the call
  returns, so it cannot be measured offline.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/compress/Llm.kt`, `Compressor.kt`,
  `MustKeep.kt`. Details: [compress.md](compress.md).

### 12. Anthropic context management

- **Merged:** #321 (`95976ad`, 2026-12-03): docs, a named constant and two tests that pin the
  measurement. No default change.
- **Default:** `[proxy] context_management = false`. Per-lane switch:
  `[proxy.lanes.<lane>] context_management`.
- **What it does:** An Anthropic `/v1/messages` request that does not already set
  `context_management` gains `{"edits":[{"type":"clear_tool_uses_20250919"}]}`
  (`CLEAR_TOOL_USES_EDIT`) and the beta header `context-management-2025-06-27` (`CONTEXT_BETA`). The
  provider then clears old tool uses, and local archive stands down for that request.
- **Saving:** None on the measured fixture. The edit adds 69 bytes to every request. The provider
  clears nothing until the prompt passes 100,000 input tokens (its default, per Anthropic's
  context-editing docs as checked in #321), and the six-turn fixture is about 34.6k tokens. With the
  switch on, local archive gives up at least 8,000 estimated tokens. It can pay only on sessions past
  100,000 input tokens.
- **Where in code:** `rtok-provider-wire/src/commonMain/kotlin/rtok/proxy/AnthropicWire.kt` (`applyContextEdits`),
  `Shape.kt` (`contextEdits`). Details: [context-management.md](context-management.md).
- **Limits:** Anthropic only; OpenAI and Gemini bodies are unchanged. A clear invalidates the prompt
  cache from the cleared point.

### 13. Guard symbol Grep

- **Merged:** #322 (`c17d2d3`, 2026-12-03): docs, config comments and a test; the earlier WIP that
  turned it on was reverted.
- **Default:** `[plugins.guard] grep_symbol = false`, `deny_grep_glob = false`; `enabled = true`,
  `window_turns = 8`.
- **What it does:** With `grep_symbol = true`, a native `Grep` for one identifier is answered from the
  graph index with its definitions and a reference count instead of running the search.
  `deny_grep_glob = true` denies native Grep/Glob and points at MCP `search`/`tree`; it does nothing
  while the read plugin is off.
- **Saving:** 0 tokens. In 3,915 local Claude Code transcripts there are 4 native `Grep` calls and 0
  with a symbol-shaped pattern, so enabling it would answer no call. The answer also replaces
  matching lines with definitions plus a count, dropping the call sites a usage search wants.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/guard/GrepSymbol.kt` (`MAX_DEFS = 5`,
  `MAX_IDENT = 64`). Details: [guard.md](guard.md).
- **Limits:** Needs the graph plugin and its index.

### 14. cmd formatters

- **Merged:** #323 (`238e58e`, 2026-12-03): dedicated formatters for four more families.
- **Default:** On whenever `[plugins.cmd] enabled = true` (the default); `rewrite = true`. There is no
  per-formatter switch.
- **What it does:** `rtok run` filters command output through rules and formatters. #323 added
  formatters for `terraform plan`, `xcodebuild`, `rust_trace` and `yarn` (three or more warnings
  sharing a peer-dependency suffix collapse to one line, `WARN_RUN = 3`). They were the families
  `rtok discover` reported as uncovered and that already had golden fixtures.
- **Saving** (golden fixtures, bytes; "before" is the rule engine's output before #323):

  | Fixture | Input | Before | After |
  | --- | ---: | ---: | ---: |
  | `terraform_plan` | 3,239 | 830 | 441 |
  | `xcodebuild_build` | 8,148 | 807 | 539 |
  | `rust_trace` | 526 | 321 | 251 |
  | `yarn_install` | 3,874 | 3,185 | 423 |
  | total | 15,787 | 5,143 | 1,654 |

  That is **-68%** against the previous output and, derived from the same table, about -90% against
  the raw input. For the formatters that already existed, [cmd.md](cmd.md) records at least 70% saved
  overall (73% measured over 102 fixtures).
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/cmd/Formatters.kt`, `Plans.kt`.
  Details: [cmd.md](cmd.md).
- **Limits:** `terraform` drops attribute lines without `->` and `-/+` replace lines (the header and
  `Plan:` line stay); `yarn` names the peer dependency, not each package; `rust_trace` matches the
  golden fixture's command stem.

### 15. Stats calibrate

- **Merged:** #324 (`7d42ac5`, 2026-12-03). Before it, `rtok stats --calibrate` was a stub that
  printed `skipped`.
- **Default:** A manual command. The `[estimator]` rates stay code 3.5, prose 4.2, json 3.0, cjk 1.0
  (chars per token); `[stats] calibrate_samples = 30` (per class).
- **What it does:** Posts probes, split across the code, prose, JSON and CJK classes, to
  `POST https://api.anthropic.com/v1/messages/count_tokens` through the existing HTTP client and fits
  the chars-per-token rate of each class with an inverse least-squares slope that cancels the fixed
  per-message overhead. It **prints** the current and fitted `[estimator]` table and a restated
  `plugins.archive.min_tokens`; it does not write the config, so paste the table into `config.toml`.
  It needs `ANTHROPIC_API_KEY`; without it the command reports `skipped`.
- **Saving:** Not measured. No run with a real key was made, so there are no fitted rates to justify
  changing the defaults. Calibration only makes the estimate, and so every threshold built on it,
  closer to billed counts.
- **Where in code:** `rtok/src/commonMain/kotlin/rtok/Tokens.kt` (`calibrateOrSkip`, `fitClassRate`),
  `rtok/src/nativeMain/kotlin/rtok/cli/StatsCmd.kt`, `CalibrateClient.kt`. Details:
  [tokens.md](tokens.md).
- **Limits:** One network call per probe; estimates only for the measured model.

## Offline pilot: avoid the wrong-tool shortlist retry

The first catalog-sizing pilot tested deliberately wrong choices, not model behavior. On the
GitHub fixture a full catalog was 4,863 estimated tokens. Its wrong shortlist was 511; when an
omitted tool forced a second request with the full catalog, the two catalogs cost 5,374
(+10.5%, roughly +11%). With 120 **synthetic** extra tokens retained from the failed exchange,
the comparison is 5,494 (+13.0%). This estimate adds that extra retry history once; it does not
assume earlier tool definitions appear a third time or include normal shared request context,
provider billing, or cache credits.

The [offline guard](../scripts/bench_tool_budget.py) only narrows a **single explicit route supplied
by the caller**. It accepts the declared source-read or pull-request-read scopes, keeps descriptions
and schemas intact, and retains an expansion tool. Missing, unknown, ambiguous, or multiple scopes,
catalog mismatches, and no size gain use the full catalog from the first request. No text classifier
or fixture answer labels are inputs to this decision. A caller falsely claiming one known route can
still omit a needed tool; the negative control charges both catalogs and the extra retry history.
This is a proposed offline policy, not a proxy setting or a changed runtime default.

| Fixture | Full catalog | With explicit-route guard | Outcome |
| --- | ---: | ---: | --- |
| Read source | 4,863 | 814 | Required tools present on first attempt |
| Inspect PR | 4,863 | 1,203 | Required tools present on first attempt |
| Ambiguous/wrong shortlist | 4,863 | 4,863 | Full fallback before any retry |

Before considering a runtime trial, use held-out requests with known, unseen, ambiguous, and
contradictory scopes, plus one intentionally wrong single-route claim, catalog drift, and a
shortlist that is not smaller. Verify first-choice tool availability, byte-for-byte unchanged
schemas and descriptions, full fallback on uncertainty, permission parity, expansion semantics
and successful task completion. Replay full-catalog and guarded modes with the same initial
context. Count the whole input of **each** attempt (including retained messages and catalog),
output tokens, retries and re-reads, cache reads/writes, completion rate, and latency. An ambiguous
or unknown scope should add no retries relative to the full baseline; known-route wins must persist
without reducing completion or increasing retry rate on held-out inputs. Provider-reported usage
and actual charges need separate measurements; synthetic estimates establish neither.
