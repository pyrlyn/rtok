---
title: "json_tree plugin"
tags:
  - rtok
  - module
---

# json_tree plugin

Folds a large nested JSON tool result (≥ 256 bytes, with a nested
object, not a uniform table) into:

```
[json-tree <id8>]
VARS:
V-1a2b3c4d: {"color":"#C0FFEE","type":"SOLID"}
ELEMENTS:
EL-5e6f7a8b: {"fills":V-1a2b3c4d,"type":"FRAME"}
[FRAME] #root name=Screen note=…
  [FRAME] #child-1 name="Card 1" template=EL-5e6f7a8b
```

Values seen twice become `V-` (SHA-1 content ids, lengthened by 4 hex on a clash), repeated node bodies
become `EL-` templates; key order never changes the text (canonical JSON with byte-ordered keys). A string
shaped like an id is always quoted, so it never reads as a reference. Only used when the fold estimates
fewer tokens; the original is archived and the decision persisted, like `archive`/`toon`.

## Enable / disable
On by default. The fold runs only when it estimates fewer tokens than the original JSON, and only
outside the archive live zone (`keep_turns`).

```toml
[plugins.json_tree]
enabled = false   # pin the previous default
```

## Test
`./gradlew :rtok:macosArm64Test` — `JsonTreeTest` (12, including the 32-case determinism check that
uses a seeded generator; no new dependency). SHA-1 lives in `rtok-sys`
(`Sha1`, 2 vectors in the test).

## Limitations
- One user turn, or a result inside `keep_turns`, is not folded. A uniform table is left for `toon`.
- The MCP `shorten_result` path waits for `cmd`/`mcp`.
- Non-integer numbers print as received.
- The design fixture in `JsonTreeTest` is the measurement: two of six copies fold under the built-in
  `keep_turns` and save 170 estimated tokens together. A body that would grow is left unchanged.
