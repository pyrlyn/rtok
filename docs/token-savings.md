# Token savings

One overview of the 15 mechanisms that reduce the tokens an agent sends or reads: what each does,
its default, the saving that was measured, and where the code is. Each mechanism has its own page
or config section for details; this page is the map.

## How to read this page

Most of the 15 items are delivered by pull requests that are **not merged yet**. This page is
written against `origin/main` at `b8d9bd65` plus those open PRs, and every section says which is
which:

- **On main today** is what a build of `main` does.
- **Proposed in #N** is what the PR changes. It applies only once that PR is merged. Until then the
  PR's behavior, defaults and docs files (`docs/proxy.md`, `docs/read.md`, and so on) do not exist
  on `main`.

When a PR merges, update that section's *Status* and *Default* lines and the summary table. The
sections share one layout so each is a local edit.

**Where the numbers come from.** Only from PR descriptions, the tests they name, and local runs
recorded there. Estimated tokens use the rtok estimator ([tokens.md](tokens.md)), not a billed
count. A number marked *approx.* or *derived* is arithmetic on those figures. Anything without a
measurement says *Not measured*. A test "floor" is the lowest saving the test accepts, not the
measured saving.

## Summary

Saving is the measured result named in the section, not a promise for every workload.

| Rank | # | Mechanism | Default on main today | Default after its PR | Saving | Measured |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 7 | [Read auto mode](#7-read-auto-mode) | `full` | `auto` (#316) | -89%: 2,203,479 -> 236,427 tokens on 1,390 files (first read only) | 2026-12-03 |
| 2 | 14 | [cmd formatters](#14-cmd-formatters) | on, four families uncovered | on, four families added (#323) | 5,143 -> 1,654 bytes (-68%) on 4 fixtures | 2026-12-03 |
| 3 | 3 | [Tools rewrite and compact schema](#3-tools-rewrite-and-compact-schema) | off | on (#311) | at least 30% of the `tools[]` JSON on the GitHub catalog fixture (test floor) | 2026-12-03 |
| 4 | 1 | [Proxy compress mode](#1-proxy-compress-mode) | `passthrough` | `compress` (#310) | at least 8,000 estimated tokens on a 103,730-byte fixture (approx. 23-29% of it) | 2026-12-03 |
| 5 | 8 | [Pleasantry strip](#8-pleasantry-strip-compressprose) | not wired | on with compress mode (#317) | about 0: 20 characters in 3,915 transcripts | 2026-12-03 |
| 6= | 2 | [Semantic cache](#2-semantic-cache) | off | off (#314) | none measured: 0 semantic hits, 0 false hits on 6 requests / 30 pairs | 2026-12-03 |
| 6= | 13 | [Guard symbol Grep](#13-guard-symbol-grep) | off | off (#322) | 0 tokens: no matching call in 3,915 transcripts | 2026-12-03 |
| 8 | 12 | [Anthropic context management](#12-anthropic-context-management) | off | off (#321) | none: adds 69 bytes per request and gives up at least 8,000 estimated tokens of local archive saving | 2026-12-03 |
| n/a | 4 | [JSON tree folding](#4-json-tree-folding) | off | on (#312) | 170 estimated tokens on two folds of the design-tree fixture | 2026-12-03 |
| n/a | 5 | [Archive live blobs and skills](#5-archive-live-blobs-and-skills) | off | on (#313) | 10,296 tokens (six JSON dumps), 8,514 tokens (six skill bodies) | 2026-12-03 |
| n/a | 6 | [SessionStart repo map](#6-sessionstart-repo-map) | off (`map_tokens = 0`) | off (#315) | Not measured; the map adds tokens | 2026-12-03 |
| n/a | 9 | [Hook links](#9-hook-links) | no-ops | wired (#318) | Not measured | 2026-12-03 |
| n/a | 10 | [HTTP embeddings for memory](#10-http-embeddings-for-memory) | `local`, off | `http` provider available, off (#319) | Not measured | 2026-12-03 |
| n/a | 11 | [LLM summaries in compress](#11-llm-summaries-in-compress) | off | off (#320) | Not measured | 2026-12-03 |
| n/a | 15 | [Stats calibrate](#15-stats-calibrate) | stub, prints `skipped` | fits `[estimator]` (#324) | Not measured (no real-key run) | 2026-12-03 |

Pull requests: #310 (1), #314 (2), #311 (3), #312 (4), #313 (5), #315 (6), #316 (7), #317 (8),
#318 (9), #319 (10), #320 (11), #321 (12), #322 (13), #323 (14), #324 (15), all in
`pyrlyn/rtok`.

**Rank** orders the items by measured % saving, highest first. Each percent is against that item's own
baseline (read tokens, tool-output bytes, request tokens, `tools[]` tokens), so the rank compares
measured effects and is not a share of one session. Where the saving is a floor or derived, the
percent is marked (`>=`, `~`). Items measured only in absolute units with no stated baseline (4, 5)
get no percent and no rank; items with no measurement (6, 9, 10, 11, 15) are listed as not measured,
never as zero. Item 12 is ranked last of the percent items because it makes the request about 0.07%
larger (69 bytes on the 103,730-byte fixture, derived) and gives up item 1's saving. Ties share a rank (`6=`).

**Measured** is the date of the PR's description: the merge date if the PR merged, else the opening date,
in Europe/Kyiv. No PR description states its own measurement date (#321 names 2026-12-03 only as the day it
checked Anthropic's context-editing docs). All 15 PRs were opened on 2026-12-03, so every date is the same;
#310 and #311 are dated by their merge.

## Charts

The charts are drawn with the [pyrlyn-charts](https://github.com/pyrlyn/benchcharts) library in its own
style. The generator and every figure behind them are in
[`charts/make_token_savings_charts.py`](charts/make_token_savings_charts.py); see its header for how to
run it. Each chart has a light and a dark variant (`<picture>` picks one by the reader's theme), and every
row has a tooltip with its source and date.

### Ranking

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="charts/token-savings-ranking-dark.svg">
  <img alt="Token-saving methods ranked by percent saved; items without a measurement are marked not measured" src="charts/token-savings-ranking-light.svg">
</picture>

### Where each method saves

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="charts/token-savings-items-dark.svg">
  <img alt="All 15 token-saving methods by stage, with percent or absolute saving and measurement date" src="charts/token-savings-items-light.svg">
</picture>

## Estimated stage-by-stage reduction

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="charts/token-savings-estimate-dark.svg">
  <img alt="Estimated stage-by-stage reduction in four chains; an estimate, not an end-to-end measurement" src="charts/token-savings-estimate-light.svg">
</picture>

**This is an estimate, not a measurement.** No run measured all the stages together, so there is no
measured end-to-end figure and none is claimed. The chart chains stages only where they act on the same
data, and only with figures measured in the PRs:

- **A, command output (bytes).** The four golden fixtures of #323: 15,787 bytes of raw output, 5,143
  after the rule engine on main, 1,654 after the #323 formatters. Shares of the raw output are derived
  from those bytes: 5,143 / 15,787 is 32.6% (stage -67.4%), 1,654 / 15,787 is 10.5% (stage -22.1
  points; -68% of the previous stage, as #323 states).
- **B, proxy request (estimated tokens).** The six-turn fixture of #310: about 34.6k estimated tokens
  (#321) less at least 8,000 (the #310 test floor), so at most about 77% remains (1 - 8,000 / 34,600
  is 76.9%). Approx.: the baseline is an estimate and 8,000 is a floor.
- **C, `tools[]` JSON.** The GitHub catalog fixture of #311: at least 30% fewer estimated tokens (the
  test floor), so at most 70% remains. The exact saving is not measured.
- **D, reading files (estimated tokens).** The first read of 1,390 files with #316: 2,203,479 tokens
  with `full`, 236,427 with `auto`; 10.7% remains (derived). Follow-up reads are not counted.

**Why the four chains are not added up.** They are measured on different data in different units (bytes
and estimated tokens), and no measurement says how much of a real session each one is. A total would
need a session mix that was never measured, so the chart stops at the four chains.

**Left out, and why:** items 2, 8 and 13 saved about nothing where measured; 12 makes the request
larger and, on the Anthropic wire, replaces stage B (local archive stands down), so it is an alternative
to B, not an addition; 4 and 5 are measured in absolute tokens with no stated baseline (and the six-turn
row of #313 repeats stage B's archive saving, so adding it would count that saving twice); 6, 9, 10, 11
and 15 are not measured.

Two switches decide whether several of these run at all:

- The proxy rewrites requests only on the **agent lane** (the lane policy in `Lane.kt` allows every
  rewrite there). Other lanes stay off until `[proxy.lanes.<lane>]` turns a switch on, and `batch`
  and `files` are never rewritten.
- The archive-based items (1, 4, 5, 8, 11) run in the `compress` step, which runs only when
  `[proxy] mode = "compress"`. Tools rewrite (3), context management (12) and the semantic cache
  (2) do not depend on the mode (`Shape.providerShaping`, `ProxyHandler.kt`); they need only the
  proxy and the plugin switch on the agent lane.

## 1. Proxy compress mode

- **Status:** On main: the mode exists, default `passthrough`. Proposed in #310: default becomes
  `compress`.
- **What it does:** `[proxy] mode` picks what the agent lane may change before a request goes
  upstream. `compress` runs the enabled proxy filters (archive, toon, compress) and then strips
  terminal noise. `passthrough` forwards the bytes unchanged; bookkeeping still records the call.
  Archive decisions are stored per tool use id, so a replay of the same block is byte-identical.
- **Default:** `passthrough` on main (`mode: String = "passthrough"`). `compress` after #310.
  `rtok proxy --mode passthrough` overrides the file for one process.
- **Config:** `[proxy] mode = "passthrough" | "compress"` (`rtok config validate` rejects other
  values). Live zone and floor come from `[plugins.archive]`: `keep_turns = 4`,
  `min_tokens = 1500`.
- **Saving:** On `rtok/src/commonTest/fixtures/proxy/anthropic_messages_6turns.json` (6 user turns,
  each a 400-line tool result, 103,730 bytes) the two oldest results become head/tail pointers.
  `ProxyModeDefaultTest.sixTurnFixtureSavesTokensWhenTheAgentLaneCompresses` requires at least
  8,000 fewer estimated JSON tokens. A rough count of the two dropped bodies is about 32,000
  characters, about 10,000 tokens (the PR's own figure). The same fixture is estimated at about
  34.6k tokens (#321), so this is approx. 23-29% (derived). Savings below `min_tokens` or inside
  `keep_turns` are zero; a one-turn chat is unchanged.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/proxy/Shape.kt` (`state.mode == "compress" &&
  policy.compress`), `Lane.kt` (lane policy), `Noise.kt` (terminal noise);
  `rtok-config/src/commonMain/kotlin/rtok/config/Sections.kt` (`Proxy.mode`); validation in
  `rtok-config/src/nativeMain/kotlin/rtok/config/Validate.kt`.
- **Limits:** The first compressed request no longer matches a prompt-cache prefix cached under
  passthrough. With `[proxy] context_management = true` on the Anthropic wire, archive stands down
  (see [section 12](#12-anthropic-context-management)). #310 was tested on Linux without lint.

## 2. Semantic cache

- **Status:** On main: exists, off. Proposed in #314: adds the `hash2` backend and an audit path;
  default unchanged.
- **What it does:** Two tiers. The direct tier keys the canonical prompt (provider, model, tools,
  system, messages) and replays a stored 2xx response within `ttl_s`. The semantic tier embeds the
  last user message and hits when cosine similarity reaches `threshold`. A hit skips the upstream
  call. Error statuses (429, 500, 529) are not stored. On main `embed_backend = "hash"` means the
  direct tier only. #314 adds `"hash2"` (`EMBED_BACKEND_P29`), which turns the semantic tier on
  with the P29 `hashEmbed` (256 dimensions).
- **Default:** `enabled = false`, `embed_backend = "hash"` on main and after #314.
- **Config:** `[plugins.proxy.semantic_cache]`: `enabled = false`, `threshold = 0.99`,
  `ttl_s = 300`, `max_messages = 1`, `require_empty_tools = true`, `embed_backend = "hash"`
  (main accepts only `hash`; `hash2` after #314), `cache_by_model = true`,
  `cache_by_provider = true`. Per-lane switch: `[proxy.lanes.<lane>] semantic_cache`.
- **Saving:** None measured. Audit on the P9 corpus
  (`rtok/src/commonTest/fixtures/p9_semantic_cache_corpus`, threshold 0.99): 6 requests, 30 ordered
  pairs, 0 semantic hits, 0 false hits, for both stored vectors and P29 `hashEmbed`. Zero false
  hits meets the safety bar; zero hits means no saving, so the default stays off. Real-traffic hit
  rate: Not measured.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/proxy/SemanticCache.kt` (`DIMS = 256u`),
  `CacheAudit.kt`, `CacheKey.kt`; `Sections.kt` (`SemanticCache`); `Validate.kt`.
- **Limits:** The corpus is six prompts with different answers and has no paraphrases. `hashEmbed`
  is a feature hash, not a trained model. A hit can be up to `ttl_s` old. The cache is consulted
  on the agent lane whenever the proxy and `[plugins.proxy]` are enabled, whatever `[proxy] mode`
  says. #314 adds `docs/semantic-cache.md`.

## 3. Tools rewrite and compact schema

- **Status:** On main: exists, off. Proposed in #311: both switches on by default.
- **What it does:** Shortens `tools[]` before the request goes upstream. Tool descriptions are cut
  at a sentence boundary under `max_description_tokens`. `compact_schema` keeps the first sentence
  of each property description and drops `default` / `examples` that only restate the schema; names,
  `type`, `required` and `enum` stay. The original catalog is archived and the measurement's
  `ref_id` expands to it. `allow` / `deny` drop tools from the catalog; a later call to a denied
  name still forwards.
- **Default:** `enabled = false`, `compact_schema = false` on main. Both `true` after #311.
- **Config:** `[proxy.tools_rewrite]`: `enabled`, `compact_schema`, `max_description_tokens = 60`
  (estimator Prose class; `0` = no cut), `allow = []`, `deny = []`. Per-lane switch:
  `[proxy.lanes.<lane>] tools_rewrite`.
- **Saving:** `ToolsRewriteTest.builtInDefaultsCutTheGithubCatalogBy30Percent` runs the defaults on
  `rtok/src/commonTest/fixtures/mcp_catalog_github.json` (10 or more tools) and requires at least
  30% fewer estimated `tools[]` JSON tokens (`CATALOG_SAVED_PERCENT_FLOOR`). That is a floor; the
  exact saving is Not measured. A catalog already at one short sentence per tool saves nothing and
  is not recorded.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/proxy/ToolsRewriter.kt`, `SchemaCompact.kt`,
  `Shape.kt` (`rewriteTools`); `Sections.kt` (`ToolsRewrite`).
- **Limits:** The tools prefix no longer matches a cache entry built from the full catalog.
  `compact_schema` does not rewrite a property that is itself named `description`.

## 4. JSON tree folding

- **Status:** On main: exists, off. Proposed in #312: on by default.
- **What it does:** Folds repeated nested JSON in old tool results into a compact tree. It runs
  only when it estimates fewer tokens than the original, and only outside the archive live zone
  (`[plugins.archive] keep_turns`). A fold that would grow is skipped.
- **Default:** `enabled = false` on main. `true` after #312 (catalogue, plugin manifest and config).
- **Config:** `[plugins.json_tree] enabled`. A result under `MIN_BYTES = 256` is not considered.
- **Saving:** `JsonTreeTest.theBuiltInDefaultFoldsOldDesignJson` sends six copies of the design-tree
  fixture; two turns sit outside `keep_turns` and their folds save 170 estimated tokens together
  (`JSON_TREE_OLD_TURN_SAVED_TOKENS_FLOOR`, a floor). Percent: Not measured.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/jsontree/JsonTree.kt`
  (`MIN_BYTES = 256`); `Sections.kt` (`JsonTree`). Details: [json-tree.md](json-tree.md).
- **Limits:** One user turn, or a result inside `keep_turns`, is not folded. A uniform table is
  left for `toon`.

## 5. Archive live blobs and skills

- **Status:** On main: both flags exist, off. Proposed in #313: both on; `tiers` stays off.
- **What it does:** `live_blobs` shrinks JSON dumps, `data:` URIs and base64 runs in user blocks
  from turn 2 on (never results, system, tools, or the last two turns; code and prose stay
  inline). `skills` archives skill bodies outside `keep_turns`. `tiers` adds L0/L1/L2 depth and is
  recommended only for long histories.
- **Default:** `live_blobs = false`, `skills = false`, `tiers = false` on main. `live_blobs = true`,
  `skills = true`, `tiers = false` after #313.
- **Config:** `[plugins.archive]`: `keep_turns = 4`, `min_tokens = 1500`, `head_lines = 8`,
  `tail_lines = 4`, `tiers`, `live_blobs`, `skills`.
- **Saving** (`ArchiveFlagsTest`, estimated tokens saved):

  | Case | Tokens saved |
  | --- | ---: |
  | Six user turns, `tiers` off | 9,214 |
  | Six user turns, `tiers` on | 8,920 |
  | Ten user turns, `tiers` off | 27,642 |
  | Ten user turns, `tiers` on | 27,924 |
  | Six JSON dumps, built-in `live_blobs` | 10,296 |
  | Six skill bodies, built-in `skills` | 8,514 |
  | `anthropic_messages_6turns.json`, built-in flags | 9,214 |

  Percent of the input: Not measured. `tiers` loses 294 tokens at six turns and wins 282 at ten,
  so it is the long-history profile, not the default. There is no paired transcript that walks
  `measure/jsonl` before and after.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/archive/Archive.kt`
  (`rewriteBlobs`: `turn >= 2`; `rewriteSkills`: `turn >= keepTurns`); `Sections.kt` (`Archive`).
  Details: [archive.md](archive.md).
- **Limits:** Archive acts only in `compress` mode on proxied requests. #313 does not include the
  `keep_turns` window fix from #309; normal `keep_turns` (4) does not need it.

## 6. SessionStart repo map

- **Status:** On main: exists, off. Proposed in #315: names the recommended cap and documents it;
  default unchanged.
- **What it does:** On `SessionStart`, `RepoMap.inject` reads symbols already in the index (no tree
  walk on the hook) and injects a ranked listing, dropping lines from the end until the text
  estimates at or under `map_tokens`. It counts toward `[plugins.inject] budget_tokens` (800) next
  to `[plugins.memory] recall_tokens` (200).
- **Default:** `map_tokens = 0` (off) on main and after #315.
- **Config:** `[plugins.graph] map_tokens`, `map_rank = "pagerank"` (or `refs`). #315 adds
  `const val RECOMMENDED_MAP_TOKENS = 200u` in `RepoMap.kt`; the recommended setting is
  `map_tokens = 200`.
- **Saving:** Not measured. The map is added text on every session start; the later reads it might
  avoid cannot be measured with the fixtures or bench in this repo. `RepoMapTest` only checks the
  cap: 80 indexed symbols, the uncapped map is over the cap, the capped map is at or under 200.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/graph/RepoMap.kt`; `Sections.kt`
  (`Graph.mapTokens`).
- **Limits:** The map is as fresh as the index. A cap of 200 keeps only the first few symbols.

## 7. Read auto mode

- **Status:** On main: not available (`default_mode` accepts `full`, `lines`, `map`,
  `signatures`). Proposed in #316: adds `auto` and makes it the default.
- **What it does:** An unranged `read` with no `mode` returns the signature (or markdown heading)
  outline when it is shorter than the file, else the numbered full file. A ranged read is never
  swapped for an outline. Explicit modes behave as before. Markdown becomes its heading list.
- **Default:** `default_mode = "full"` on main. `"auto"` after #316 (`READ_MODE_AUTO`); pin
  `default_mode = "full"` to keep the old behavior.
- **Config:** `[plugins.read] default_mode = "auto" | "full" | "lines" | "map" | "signatures"`.
  Other read keys are unchanged (`max_chars = 20000`, `range_max_lines = 300`, ...).
- **Saving:** First read of every tracked source and doc file at `b8d9bd6`, 1,390 files, code-class
  estimator, `full` against `auto` (from #316):

  | Files | Count | Outlined by auto | `full` tokens | `auto` tokens |
  | --- | ---: | ---: | ---: | ---: |
  | all | 1,390 | 1,279 | 2,203,479 | 236,427 (-89%) |
  | `.kt` | 1,157 | 1,137 | 1,963,786 | 175,013 |
  | `.md` | 119 | 119 | 144,648 | 5,462 |
  | `.py` | 13 | 13 | 29,083 | 3,001 |
  | `.kts` | 34 | 5 | 18,162 | 8,390 |
  | `.json` / `.toml` / `.yml` / `.sh` | 62 | 0 | 43,932 | 43,932 |

  This is the first read only. A caller that then needs the body pays the outline plus a `range` or
  `full` read, so `auto` saves only while fewer than about 89% of outlined reads are followed by a
  body read. That follow-up rate is Not measured.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/read/Read.kt`, `Outline.kt`
  (`signatureView`); `Sections.kt` (`Read.defaultMode`); `Validate.kt` (`READ_MODES`).
- **Limits:** Compares character length. Unknown languages and files with no definitions stay full.

## 8. Pleasantry strip (compressProse)

- **Status:** On main: `compressProse` exists in `rtok/modes/Compress.kt` but has no caller in the
  proxy or hooks. Proposed in #317: wires a narrower `stripPleasantries` into both. The PR
  description recommends closing it, since the saving is near zero.
- **What it does:** `stripPleasantries` removes leading pleasantries such as `Sure! I'd be happy to
  help.` and returns the same string object otherwise, so a clean body is forwarded byte for byte.
  `Noise.strip` runs it on every string in tool results and user text blocks after terminal-noise
  cleaning, and the Cursor `PostToolUse` MCP path runs it before `shorten_result`. #317 does not
  call `compressProse` itself: even at `Lite` it collapses runs of spaces and leading indentation,
  which would flatten Python, YAML and Makefile text (55% of the 455,189 tool results in the local
  corpus carry such whitespace).
- **Default:** No separate switch. Active whenever the proxy runs in `compress` mode or the hook
  host is Cursor, once #317 is merged. Nothing runs on main.
- **Config:** None. `[proxy] mode = "passthrough"` turns the proxy path off.
- **Saving:** About 0. In 3,915 local Claude Code transcripts (455,189 tool-result texts, 805.7 M
  characters) one text began with a pleasantry; stripping it saves 20 characters.
- **Where in code:** `rtok/src/commonMain/kotlin/rtok/modes/Compress.kt` (`compressProse`; #317
  adds `stripPleasantries` and its `PLEASANTRIES` list), `rtok/src/nativeMain/kotlin/rtok/proxy/Noise.kt`,
  `rtok/src/nativeMain/kotlin/rtok/hooks/Dispatch.kt`.
- **Limits:** English phrases only, only at the start of a string. Assistant turns are not
  rewritten.

## 9. Hook links

- **Status:** On main: three `HookLinks` callbacks default to no-ops. Proposed in #318: wires them.
- **What it does:** `completePendingWorktree` completes a pending worktree claim on `SessionStart`
  (`ClaimStore.completePending`). `unlockEndedWorktree` unlocks a worktree whose lock names the
  ending agent on `SessionEnd` (`Git.unlockEnded`; fail-open). `shortenMcpResult` shortens a foreign
  MCP result under Cursor through `Wrap.shortenResult` with the `[mcp]` cmd rule (plugin `archive`,
  kind `mcp`), leaving an `rtok expand` pointer.
- **Default:** No-ops on main. After #318 they run whenever their event does; there is no switch
  and no config key. The MCP shortening reuses the existing `[mcp]` rule thresholds.
- **Config:** None.
- **Saving:** Not measured. `DispatchTest.cursorMcpResultIsShortenedThroughHookLinks` shows a
  200-line result is cut and a 1-line result is not.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/hooks/Dispatch.kt` (`object HookLinks`;
  #318 adds `shortenForeignMcpResult`). Details: [hooks.md](hooks.md).
- **Limits:** The worktree links save no tokens; they keep session bookkeeping consistent.

## 10. HTTP embeddings for memory

- **Status:** On main: the config keys exist but the runtime keeps the offline embedder
  (`embedSettings` in `rtok/plugin/Runtime.kt`: `remote = null`). Proposed in #319: an HTTP provider.
- **What it does:** With `provider = "http"` and a non-empty `url`, #319 attaches `HttpEmbedder`:
  `POST {url}/embeddings` in the OpenAI shape (`{"model","input"}` in, `data[0].embedding` out),
  with an optional `Authorization: Bearer` from the env var named by `api_key_env`. A text over
  `max_chars`, a transport error, a non-2xx response or a bad vector gives null and search stays
  FTS5 (fail open). It uses the Ktor client already in the repo (`libs/http`, `libs/http-ktor`): no
  new dependency, no new C library.
- **Default:** Off: `[plugins.memory.embed] enabled = false`, `provider = "local"`, on main and
  after #319.
- **Config:** `[plugins.memory.embed]`: `enabled`, `provider = "local" | "http"`,
  `model = "all-MiniLM-L6-v2"`, `dimensions = 384`, `hybrid = true`, `url`, `api_key_env`,
  `max_chars = 8000`.
- **Saving:** Not measured. There is no offline measurement of recall quality for a remote model.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/memory/HttpEmbed.kt` (added by
  #319), `rtok/src/nativeMain/kotlin/rtok/plugin/Runtime.kt`. Details: [memory.md](memory.md).
- **Limits:** One blocking request per note or query, no batching, retry or cache. The endpoint
  receives note text.

## 11. LLM summaries in compress

- **Status:** On main: exists, off. Proposed in #320: docs, a recommended profile and a test that
  locks the off state. No default change.
- **What it does:** With `[plugins.compress.llm] enabled = true`, a stored model summary replaces
  the extractive summary of an archived tool result; a missing one is queued for the background
  compressor, which posts through the internal lane. A summary that drops a must-keep span (paths,
  identifiers, errors, numbers, commands, ids) is rejected.
- **Default:** `enabled = false`, `code = false` on main and after #320.
- **Config:** `[plugins.compress.llm]`: `enabled`, `url = ""` (empty = this proxy), `model =
  "claude-haiku-4-5"`, `max_input_bytes = 65536`, `max_output_tokens = 512`, `max_spans = 64`,
  `max_in_flight = 2`, `timeout_s = 60`, `code = false`. Needs `[proxy] mode = "compress"`.
- **Saving:** Not measured. A summary is a paid model call and its size is unknown until the call
  returns, so it cannot be measured offline.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/compress/Llm.kt`, `Compressor.kt`,
  `MustKeep.kt`; `Sections.kt` (`CompressLlm`). Details: [compress.md](compress.md).
- **Limits:** Costs money per summary; see compress.md for the queue and fallbacks.

## 12. Anthropic context management

- **Status:** On main: exists, off. Proposed in #321: docs, a named constant and two tests that pin
  the measurement. No default change.
- **What it does:** With `[proxy] context_management = true`, an Anthropic `/v1/messages` request
  that does not already set `context_management` gains `{"edits":[{"type":"clear_tool_uses_20250919"}]}`
  and the beta header `context-management-2025-06-27`. The provider then clears old tool uses. On
  the Anthropic wire, local archive stands down for that request.
- **Default:** `false` on main and after #321.
- **Config:** `[proxy] context_management = false`. Per-lane switch:
  `[proxy.lanes.<lane>] context_management`.
- **Saving:** None on the measured fixture. The edit adds 69 bytes to every request. The provider
  clears nothing until the prompt passes 100,000 input tokens (its default, per Anthropic's
  context-editing docs as checked in #321), and the six-turn fixture is estimated at about 34.6k
  tokens. With the switch on, local archive stands down and gives up at least 8,000 estimated
  tokens (see section 1). A clear also invalidates the prompt cache from the cleared point. It
  can pay only on sessions past 100,000 input tokens.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/proxy/AnthropicWire.kt` (`applyContextEdits`,
  `CONTEXT_BETA = "context-management-2025-06-27"`; #321 adds `CLEAR_TOOL_USES_EDIT =
  "clear_tool_uses_20250919"`), `Shape.kt` (`contextEdits`).
- **Limits:** Anthropic only; OpenAI and Gemini bodies are unchanged. Archive and context
  management are alternatives on that wire, not additive.

## 13. Guard symbol Grep

- **Status:** On main: exists, off. Proposed in #322: docs, config comments and a test; the WIP
  that turned it on is reverted.
- **What it does:** With `[plugins.guard] grep_symbol = true`, a native `Grep` for one identifier
  is answered from the graph index with its definitions and a reference count instead of running
  the search. `deny_grep_glob = true` denies native Grep/Glob and points at MCP `search`/`tree`;
  it does nothing while the read plugin is off.
- **Default:** `grep_symbol = false`, `deny_grep_glob = false` on main and after #322.
- **Config:** `[plugins.guard]`: `enabled = true`, `window_turns = 8`, `deny_grep_glob`,
  `grep_symbol`.
- **Saving:** 0 tokens. In 3,915 local Claude Code transcripts there are 4 native `Grep` calls and
  0 with a symbol-shaped pattern, so enabling it would answer no call. The answer also replaces
  matching lines with definitions plus a count, dropping the call sites a usage search wants.
  `deny_grep_glob` records 0 bytes.
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/guard/GrepSymbol.kt`
  (`MAX_DEFS = 5`, `MAX_IDENT = 64`), `Guard.kt`; `Sections.kt` (`Guard`). Details:
  [guard.md](guard.md).
- **Limits:** Needs the graph plugin and its index.

## 14. cmd formatters

- **Status:** On main: the cmd rule engine and its formatters are on. Proposed in #323: dedicated
  formatters for four more families.
- **What it does:** `rtok run` filters command output through rules and formatters. #323 adds
  formatters for `terraform plan` (refresh count, change headers, one attribute line, the `Plan:`
  line), `xcodebuild` (compile count, errors, build result), `rust_trace` (ranges of `ok N` around
  the panic) and `yarn` (three or more warnings sharing a peer-dependency suffix collapse to one
  line). They were the families `rtok discover` reported as uncovered and that already had golden
  fixtures.
- **Default:** On whenever `[plugins.cmd] enabled = true` (the default); there is no per-formatter
  switch.
- **Config:** `[plugins.cmd] enabled`, `rewrite = true`; turn off with `enabled = false`, or
  `rewrite = false` and run the command without `rtok run`.
- **Saving** (golden fixtures, bytes; "before" is the rule engine's output on main):

  | Fixture | Input | Before | After |
  | --- | ---: | ---: | ---: |
  | `terraform_plan` | 3,239 | 830 | 441 |
  | `xcodebuild_build` | 8,148 | 807 | 539 |
  | `rust_trace` | 526 | 321 | 251 |
  | `yarn_install` | 3,874 | 3,185 | 423 |
  | total | 15,787 | 5,143 | 1,654 |

  That is -68% against the output on main and, derived from the same table, about -90% against the
  raw input. For the formatters already on main, [cmd.md](cmd.md) records at least 70% saved overall
  (73% measured over 102 fixtures).
- **Where in code:** `rtok/src/nativeMain/kotlin/rtok/plugins/cmd/Formatters.kt`; #323 adds
  `Plans.kt` (`WARN_RUN = 3`). Details: [cmd.md](cmd.md).
- **Limits:** `terraform` drops attribute lines without `->` and `-/+` replace lines (the header
  and `Plan:` line stay); `yarn` names the peer dependency, not each package; `rust_trace` matches
  the golden fixture's command stem.

## 15. Stats calibrate

- **Status:** On main: `rtok stats --calibrate` is a stub that prints `skipped`. Proposed in #324: a
  working calibration.
- **What it does:** #324 posts `calibrate_samples` probes, split across the code, prose, JSON and
  CJK classes, to `POST https://api.anthropic.com/v1/messages/count_tokens` through the existing
  HTTP client (no new dependency) and fits the chars-per-token rate of each class with an inverse
  least-squares slope that cancels the fixed per-message overhead. It prints the current and fitted
  `[estimator]` table and a restated `plugins.archive.min_tokens` with the same character floor. It
  does not write the config; paste the table into `config.toml`. It needs `ANTHROPIC_API_KEY`;
  without it the command reports `skipped`.
- **Default:** `[estimator]` rates stay Code 3.5, Prose 4.2, Json 3.0, Cjk 1.0 (chars per token).
- **Config:** `[stats] calibrate_samples = 30` (per class); the model is the
  `[plugins.compress.llm]` default, `claude-haiku-4-5`.
- **Saving:** Not measured. No run with a real key was made, so there are no fitted rates to
  justify changing the defaults. Calibration only makes the estimate, and so the thresholds built on
  it, closer to billed counts.
- **Where in code:** `rtok/src/commonMain/kotlin/rtok/Tokens.kt` (`calibrateOrSkip`; #324 adds
  `fitClassRate`), `rtok/src/nativeMain/kotlin/rtok/cli/StatsCmd.kt`; #324 adds
  `rtok/cli/CalibrateClient.kt`. Details: [tokens.md](tokens.md).
- **Limits:** Manual command, one network call per probe, estimates only for the measured model.
