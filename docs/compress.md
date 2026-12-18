---
title: "compress plugin"
tags:
  - rtok
  - module
---

# compress plugin

Proxy filter, default on. It runs when `proxy.mode = "compress"`, which is the built-in default (see [proxy](proxy.md)).
and `[plugins.compress] enabled = true`. After the lossless `archive` lane has replaced an old tool result
with an `[archived …]` pointer, compress swaps that pointer (only if it equals the stored decision and the
result is shorter) for a deterministic extractive summary:

```
[compress <id8>]
type: tool_output
title: <first line, 80 chars>
narrative: <next 3 lines, 60 chars each, "; "-joined>
facts:      (≤ 3, error lines first, then "key: value" lines)
files:      (≤ 3 path-like lines)
expand(<id8>)
```

The archive row is unchanged; `expand <id>` returns the original bytes. The live zone
(`[plugins.archive] keep_turns`) is never touched.

## Model summaries (`[plugins.compress.llm]`)
`enabled` stays false. A summary is a paid call to `model` (default `claude-haiku-4-5`) and the bytes it
returns are not known until the call returns, so there is no offline saving to turn the default on.
`code` stays false: `isCode` treats a `diff --git` / `@@` body and a source-shaped body as code, and those
keep the extractive view so the agent still has the lines it edits against.

Recommended profile when a proxy credential is already on the internal lane and the spend is acceptable:

```toml
[plugins.compress.llm]
enabled = true
code = false   # true also summarises diffs and source
```

`enabled = false` is the built-in default. `LlmTest.llmStaysOffAndDiffsStayOutUntilCodeIsSet` locks both flags
and the diff classification.

With `llm.enabled = true` a stored model summary (`archive_summaries`, keyed by archive id and
`version = sha256(prompt.toml)[..12] + "+" + model`) replaces the extractive view; a missing one is offered
to the background queue. `prompt.toml` is embedded byte-for-byte (`PromptToml.kt`) so the version key stays stable. `must_keep` spans (paths, identifiers, errors, numbers, commands, ids) guard a summary: one that
drops a span is rejected.

### Compressor and queue
`Compressor` POSTs `{model, max_tokens, system, messages:[{role:user, content}]}` to
`[plugins.compress.llm] url` (default: the local proxy `http://<bind>:<port>`) + `/v1/messages` with
`content-type`, `x-rtok-lane: internal`, `anthropic-version: 2023-06-01` (unless forwarded) and the
agent's Anthropic credential headers (`Auth`; other providers' keys never cross). Timeouts: connect 10 s,
request/socket `timeout_s`. Outcomes: Cached, Skipped (not text, too large, diff/source, too many spans,
not shorter), Rejected (dropped a must-keep span; warned), Failed (`upstream status 503 Service
Unavailable`, `summary cut off at max_output_tokens`, transport errors; warned), Stored.
`Queue` launches jobs on a supervisor coroutine scope, at most `max_in_flight`, each
id once per process (CAS reservation, T655). The proxy calls `Queue.submit`.

HTTP goes through rtok's own interface `libs/http` (`rtok.http.HttpClient`); `libs/http-ktor` is the Ktor
3.3.3 adapter (Darwin engine on macOS, Curl on Linux), unit-tested with `ktor-client-mock`.

## Tests
`CompressTest` 6, `MustKeepTest` 3, `LlmTest` 6, `QueueTest` 3 (queue.rs), `CompressorTest` 5; `KtorHttpTest` 4 in `:http-ktor`.
Run them with `./gradlew :rtok:macosArm64Test --tests 'rtok.plugins.compress.*'`.

## Limitations
- Model summaries have no offline measurement: the saving depends on what the model returns, so
  `[plugins.compress.llm] enabled` stays false and the cost of each summary call is the operator's.
- A summary that drops a `must_keep` span is rejected, so a short model answer can still fall back to the
  extractive view.
