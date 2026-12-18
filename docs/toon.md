---
title: "toon plugin"
tags:
  - rtok
  - module
---

# toon plugin

Proxy filter (and MCP surface): an old tool result whose text is a JSON array
of uniform scalar objects (≥ 3 keys, ≥ `min_rows` rows) becomes

```
[toon <id8>]
[N]{a,b,c}:
  1,x,true
```

only when pointer + TOON estimates fewer tokens than the JSON. A `min_rows` above the
maximum array size skips new encodings. The original text is archived and the
decision persisted per `tool_use_id`, so replays are byte-identical and an expanded id stays original.
Cells with delimiters or leading or trailing Unicode whitespace are quoted, as are
empty strings and strings such as `123`, `true` and `null`.
Never touches the last `[plugins.archive] keep_turns` turns, nor blocks `archive`/`json_tree` decided.

## Enable / disable
```toml
[plugins.toon]
enabled = true
min_rows = 5
```

## Test
`./gradlew :rtok:macosArm64Test` — `ToonTest` (12; the decode oracle lives in the test),
`AnthropicWireTest` (2) for the Anthropic Messages view the proxy filter walks.

## Limitations
- Runs inside the proxy; it is also exercised through the wire directly.
- Number cells print the JSON literal as received; non-integers are not re-formatted through f64
  (`-1.5e3` → `-1500.0`).
- The `expand` → `toon/expand` measurement row is checked with `rtok expand`.
