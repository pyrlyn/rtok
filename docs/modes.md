---
title: "Prompt modes helpers (rtok.modes)"
tags:
  - rtok
  - reference
---

# Prompt modes helpers (`rtok.modes`)

**How it works.** `compressProse(text, intensity)` strips English fluff deterministically:
fenced code blocks (CommonMark rules: ``` or ~~~, ≤3 spaces indent, closer at least as long)
and backtick spans are copied verbatim, including the closing fence's line ending.
Outside them it drops leading pleasantries (all
intensities), filler words and articles (Full/Ultra), and "and then / and also / as well as"
(Ultra). Negations (`not`, `never`, `no`, `only`, `except`) and words glued to names/paths
are never dropped. `evaluateLadder` climbs the YAGNI ladder
(skip → reuse → stdlib → native → dep → one-liner → minimum; `mustNotSimplify` forces Minimum).

**Enable / disable.** Library helpers, used by benches/hooks; no config switch.
**Test.** `./gradlew :rtok:macosArm64Test` (CompressTest, LadderTest).
**Limitations.** Kotlin strings are UTF-16; byte-level checks are mapped to char
checks (`code >= 0x80` for non-ASCII).

## Proxy and hooks

**How it works.** `stripPleasantries` (`rtok/modes/Compress.kt`) removes leading pleasantries such as
`Sure! I'd be happy to help.` and leaves every other byte as it arrived. `Noise.strip` runs it on every
string in tool results and user text blocks after terminal-noise cleaning, so a sub-agent answer that
opens with a pleasantry loses it before the request goes upstream. The Cursor `PostToolUse` path runs the
same strip on a foreign MCP result before `shorten_result`. Assistant turns are not rewritten. A string
that does not start with a pleasantry is returned as the same object, so a clean body is forwarded
byte-for-byte and the prompt cache still hits.

`compressProse` is not used on this path at any intensity: even `Lite` collapses runs of spaces and
leading indentation outside fences, which would flatten Python, YAML and Makefile text in tool results.

**Enable / disable.** On whenever the proxy runs with `proxy.mode = "compress"` (the compress step) or the hook host is
Cursor; there is no separate switch. `proxy.mode = "passthrough"` turns the proxy path off.

**Test.** `./gradlew :rtok:macosArm64Test --tests rtok.modes.CompressTest --tests rtok.proxy.NoiseTest
--tests rtok.hooks.DispatchTest` (`stripPleasantriesKeepsEverythingElse`,
`leadingPleasantriesLeaveTheToolResult`, `indentedCodeInAToolResultIsForwardedAsItArrived`,
`cursorMcpTextLosesALeadingPleasantry`).

**Measurement.** Over 3,915 local Claude Code transcripts (455,189 tool-result texts, 805.7 M characters),
one text started with a pleasantry; stripping it saves 20 characters. In the same corpus 250,885 texts
(55%) carry indentation or runs of spaces that `compressProse` `Lite` would have rewritten. The saving on
tool results is close to zero; the strip is kept only because it is byte-exact everywhere else.

**Limitations.** Only the 17 English phrases in `PLEASANTRIES`, only at the start of a string. A host that
is not Cursor does not rewrite the hook tool response; the next proxied request is where that text is
shortened.
