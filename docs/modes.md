# Prompt modes helpers (`rtok.modes`)

**How it works.** `compressProse(text, intensity)` strips English fluff deterministically:
fenced code blocks (CommonMark rules: ``` or ~~~, ≤3 spaces indent, closer at least as long)
and backtick spans are copied verbatim; outside them it drops leading pleasantries (all
intensities), filler words and articles (Full/Ultra), and "and then / and also / as well as"
(Ultra). Negations (`not`, `never`, `no`, `only`, `except`) and words glued to names/paths
are never dropped. `evaluateLadder` climbs the YAGNI ladder
(skip → reuse → stdlib → native → dep → one-liner → minimum; `mustNotSimplify` forces Minimum).

**Enable / disable.** Library helpers, used by benches/hooks; no config switch.
**Test.** `./gradlew :rtok:macosArm64Test` (CompressTest, LadderTest).
**Limitations.** Kotlin strings are UTF-16; byte-level checks are mapped to char
checks (`code >= 0x80` for non-ASCII).

## Proxy and hooks

`PROXY_PROSE_INTENSITY` is `Lite`. `Noise.strip` runs it on tool results and user text after terminal-noise
cleaning, and only when the string gets shorter, so a clean body keeps its bytes and the prompt cache still
hits. The Cursor `PostToolUse` path runs the same strip on MCP `content[].text` before `shorten_result`.
Assistant turns are not rewritten. Full and Ultra are not applied on this path: they drop articles and
filler, which changes code comments that are not inside fences.

`NoiseTest.leadingPleasantriesLeaveTheToolResult` checks `Sure! I'd be happy to help. The bug is in auth.`
becomes `The bug is in auth.` `./gradlew :rtok:linuxX64Test --tests rtok.proxy.NoiseTest` (macOS:
`macosArm64Test`). A host that is not Cursor does not rewrite the hook tool response; the next proxied
request is where that text is shortened.
