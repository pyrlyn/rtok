---
title: "archive plugin"
tags:
  - rtok
  - module
---

# archive plugin

## How it works
Tool results older than `keep_turns` user turns and larger than `min_tokens` become
`[archived <id8>: N lines · T tokens · expand(<id8>)]` plus head/tail lines (each clipped to 200 chars).
If the head and tail overlap, each preview shows each line once. A `keep_turns` value
larger than the conversation keeps all tool results and skill bodies live.
The original goes to the archive store; the decision is persisted per `tool_use_id` (per session), so
every replay is byte-identical and an expanded id is never rewritten again. Decisions written by
`toon` / `json_tree` are left alone. Options: `tiers` (L0 pointer line / L1 extract at the hot boundary),
`live_blobs` (JSON dumps, `data:` URIs, base64 runs in user text, from turn 2), `skills` (skill bodies).
All rewritten blocks of one request are nested under one `plugin_run` call with before/after token rows.

Carriers: the proxy (`proxy.mode = "compress"`) and `rtok archive rewrite --stdin` — the pi
`context` event: message array on stdin, rewritten array on stdout; input that is not an array or has
nothing eligible is echoed byte for byte.

## Enable / disable
`live_blobs` and `skills` are on. `tiers` stays off: on the six-turn shell fixture the hot-boundary
L1 extract is longer than the v0.1 head/tail pointer, and that fixture is the shape of
`anthropic_messages_6turns.json`. A longer history is the case where L0 lines win; set `tiers = true` for that.

```toml
[plugins.archive]
enabled = true      # false: `archive rewrite` echoes its input
keep_turns = 4
min_tokens = 1500
head_lines = 8
tail_lines = 4
tiers = false       # true: recommended once more than one cold block sits behind the hot boundary
live_blobs = true   # false: JSON dumps, data: URIs and base64 runs stay inline
skills = true       # false: skill bodies stay inline
```

`ArchiveFlagsTest` locks the estimated-token deltas. Six user turns of the 400-line shell block save
9214 with `tiers` off and 8920 with `tiers` on (the hot L1 extract costs 294). Ten user turns save
27642 off and 27924 on, so `tiers = true` is the long-history profile. Six JSON dumps save 10296
under the built-in `live_blobs`. Six skill bodies save 8514 under the built-in `skills` (two sit
outside `keep_turns`). `anthropic_messages_6turns.json` saves 9214, the same six-turn shell figure.

## Test
- `./gradlew :rtok:linuxX64Test` (macOS: `macosArm64Test`) — `ArchiveTest`, `ArchiveFlagsTest`, `PiTest`, Kotest `ArchiveCliSpec`.
- `./gradlew e2eTest` — `ArchiveE2eSpec` (3): the built binary over stdin, replay stability, files in `RTOK_HOME`.
- `ProxyCompressTest.proxyCompressArchivesSixTurnsOnEachWire` runs the Anthropic, OpenAI chat and
  OpenAI responses six-turn fixtures through the proxy. `AnthropicWireTest.imageSourceDataIsNeverRewritten`
  keeps `source.data` intact. `ArchiveFlagsTest.anthropicSixTurnFixtureStillShrinks` requires a positive
  estimated-token drop on `anthropic_messages_6turns.json`.

## Limitations
- `tiers` is not the default. The hot boundary (`turn == keep_turns`) is a pointer plus an L1 extract,
  which is longer than the head/tail pointer. Only older blocks become a one-line L0 pointer.
- Code and prose are not live blobs. A dump inside the last two user turns is not either.
- There is no paired transcript fixture that walks `measure/jsonl` CTT before and after archive.
  The wire fixtures above are the gate this tree can close. PR #309 fixes unsigned `keep_turns` and
  overlapping head/tail windows; this branch is based on main and does not include that fix.
  Normal `keep_turns` (4) does not need it.
