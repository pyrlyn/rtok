# Anthropic context management

Code: `rtok/src/nativeMain/kotlin/rtok/proxy/AnthropicWire.kt` (`applyContextEdits`), `Shape.kt`.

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

The default stays **false**. `AnthropicUsageTest.contextManagementStaysOffBecauseTheRequestGrows`
measures the edit on `{"model":"m"}`: the re-encoded body grows, and that growth is under 120 bytes.
The tokens the provider would drop are not in the response we can see offline. The six-turn fixture
measured for `proxy.mode = compress` (see the proxy-mode PR) saves on the order of 8,000 estimated
JSON tokens by archiving locally. Turning this switch on disables that local archive for Anthropic
and adds the edit object, so the bytes we send get larger. The default therefore stays off.

Recommended profile when you want the provider to clear tool uses instead of local archive:

```toml
[proxy]
context_management = true
```

`context_management = false` is the built-in default. Other lanes stay off until
`[proxy.lanes.<lane>] context_management = true`. The agent lane policy already allows the switch;
the global flag is what gates it.

## Test

`./gradlew :rtok:linuxX64Test --tests rtok.proxy.AnthropicUsageTest` (macOS: `macosArm64Test`).

## Limitations

- Anthropic `/v1/messages` only. OpenAI and Gemini bodies are unchanged.
- The clear happens after the request leaves rtok. A provider that ignores the beta still receives
  the extra object and does not shrink the prompt.
- Do not add this on top of local archive and expect both. On Anthropic they are alternatives.
