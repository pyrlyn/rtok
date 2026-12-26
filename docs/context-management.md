---
title: "Anthropic context management"
tags:
  - rtok
  - reference
---

# Anthropic context management

Code: `rtok-provider-wire/src/commonMain/kotlin/rtok/proxy/AnthropicWire.kt` (`applyContextEdits`), `Shape.kt`.

## How it works

When `[proxy] context_management` is true and the agent lane's policy allows it, a `/v1/messages`
request that does not already set `context_management` gains:

```json
{"edits":[{"type":"clear_tool_uses_20250919"}]}
```

The type string is `AnthropicWire.CLEAR_TOOL_USES_EDIT`. The beta header is
`context-management-2025-06-27`. The caller’s own `context_management` object is never overwritten.
On the Anthropic wire, `Shape` then makes `archive` stand down: the platform is expected to clear
old tool uses, so rtok does not also replace them.

## Enable / disable

The default stays **false**. Measured (`AnthropicUsageTest`):

- The edit adds 69 bytes to every request: `,"context_management":{"edits":[{"type":"clear_tool_uses_20250919"}]}`
  (`contextManagementStaysOffBecauseTheRequestGrows`, bounded by `CONTEXT_EDIT_ADDED_BYTES_MAX` = 120).
- Anthropic clears nothing until the prompt passes the edit's `trigger`, 100,000 input tokens by default,
  and then keeps the last 3 tool uses ([context editing docs](https://docs.claude.com/en/docs/build-with-claude/context-editing),
  checked 2026-12-03). The six-turn agent fixture `proxy/anthropic_messages_6turns.json` (103,730 bytes)
  estimates under that trigger (`sixTurnFixtureIsBelowTheDefaultClearTrigger`), so on it the provider
  saves nothing.
- With the switch on, `Shape` makes local `archive` stand down on the Anthropic wire. On the same fixture
  local archive saves at least 8,000 estimated JSON tokens once `proxy.mode = "compress"` (PR #310,
  `ProxyModeDefaultTest`). That saving is lost.
- A clear also invalidates the prompt-cache prefix at the cleared point (same docs).

So on the measured fixture the switch makes the request larger and gives up the local saving. It only
pays on sessions past 100,000 input tokens where cache writes are acceptable.

Recommended profile when you want the provider to clear tool uses instead of local archive:

```toml
[proxy]
context_management = true
```

`context_management = false` is the built-in default. Other lanes stay off until
`[proxy.lanes.<lane>] context_management = true`. The agent lane policy already allows the switch;
the global flag is what gates it.

## Test

`./gradlew :rtok:macosArm64Test --tests rtok.proxy.AnthropicUsageTest` (Linux: `linuxX64Test` with `-Prtok.allTargets=true`).

## Limitations

- Anthropic `/v1/messages` only. OpenAI and Gemini bodies are unchanged.
- The clear happens after the request leaves rtok. A provider that ignores the beta still receives
  the extra object and does not shrink the prompt.
- Do not add this on top of local archive and expect both. On Anthropic they are alternatives.
