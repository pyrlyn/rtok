---
title: "Proxy mode"
tags:
  - rtok
  - reference
---

# Proxy mode

Code: `rtok/src/nativeMain/kotlin/rtok/proxy/Shape.kt`, `Lane.kt`, `Noise.kt`.

## Run and verify

```sh
rtok proxy --dry-run
rtok proxy
```

The first command prints effective settings without opening a listener. The
server defaults to `127.0.0.1:8790`. Anthropic Messages, OpenAI Chat/Responses
and Gemini use separate wire adapters; provider authentication and the
app's normal request credentials still apply. Use the
[configuration reference](../rtok-config/default.toml) for upstream URLs,
per-lane policy and timeout settings. The [MCP server](MCP.md) is a different
surface and is not a provider API endpoint.

## How it works
`[proxy] mode` chooses what the agent lane may change before a request goes upstream.

- `compress` (the built-in default) runs the enabled proxy filters, then strips terminal noise.
  On the agent lane the lane policy already allows `compress` and `toon`, so `archive`, `toon`,
  `compress` and `Noise.strip` run. Other lanes stay off unless `[proxy.lanes.<lane>]` turns a
  switch on. `batch` and `files` are never rewritten.
- `passthrough` forwards the request bytes unchanged. Bookkeeping still records the call when
  the proxy is enabled.

Archive decisions are stored per tool use id, so a later replay of the same block is byte-identical.
The last `[plugins.archive] keep_turns` user turns (default 4) and results under `min_tokens`
(default 1500) stay live.

Measured on `rtok/src/commonTest/fixtures/proxy/anthropic_messages_6turns.json` (6 user turns,
each a 400-line tool result, 103,730 bytes). With the built-in archive settings the two oldest
results are replaced by head/tail pointers. The Kotlin test
`ProxyModeDefaultTest.sixTurnFixtureSavesTokensWhenTheAgentLaneCompresses` checks the
re-encoded body and requires at least 8,000 fewer estimated JSON tokens
(`ceil(code points / estimator.json)`, default 3.0 characters per token). A rough count of the
two dropped bodies is about 32,000 characters, about 10,000 tokens at that rate.

## Enable / disable
```toml
[proxy]
mode = "passthrough"   # pin the old byte-identical default
# mode = "compress"    # built-in default; delete the key to follow it
```

`rtok proxy --mode passthrough` overrides the file for one process. `[proxy] enabled = false`
is a plain reverse proxy and does not apply either mode.

## Test
`./gradlew :rtok-config:linuxX64Test :rtok:linuxX64Test` (on macOS, `macosArm64Test`) covers
`ConfigTest.defaultTomlIsTheDefaults`, `LayersTest`, `ProxyModeDefaultTest` and the proxy
server health check. The health payload reports `mode` from the config when the proxy is
enabled, and `passthrough` when the proxy is disabled.

## Limitations
- The first compressed request no longer matches a prefix that was cached under passthrough.
  Replays of a decided block stay stable.
- Savings below `min_tokens` or inside `keep_turns` are zero. A one-turn chat is unchanged.
- `context_management` on the Anthropic wire makes `archive` stand down for that request;
  clearing then happens at the provider. See [archive](archive.md) and [compress](compress.md).
