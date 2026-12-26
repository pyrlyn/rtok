---
title: "Guard plugin"
tags:
  - rtok
  - module
---

# Guard plugin

Code: `rtok/src/nativeMain/kotlin/rtok/plugins/guard/`.

## How it works
- **Duplicate deny.** `postTool` archives each Read/Bash result (≤ 256 KiB, `ARCHIVE_CAP_BYTES`) and stores a
  read-cache key → archive id. A repeat inside `window_turns` calls is denied in `preTool` with
  `duplicate; rtok expand <id8>` and a `guard` measurement (`before_bytes` = archive size, `est_before` = bytes/4).
  The deny reads archive metadata only and fails open when the archive is missing.
- **Keys.** Read: `read\t<path>[\t<offset>:<limit>:<pages>]`, the path resolved lexically against the hook cwd
  (`..` or a relative path without cwd → no key). Bash: `bash\t[<cwd>\t]<command>` for read-only commands only
  (ls, cat, head, tail, grep, rg, find, tree, wc, jq, print-only sed, awk without writers, listing git forms,
  `cargo metadata`); whitespace is normalised, the `rtok run --` wrap and the legacy POSIX run guard are stripped,
  absolute `cd … &&` hops are kept verbatim, relative hops are never keyed. A sub-agent's key carries its id.
- **Invalidation.** A mutating Bash clears every `bash` and `read` key; Edit/Write clear `bash` keys and that
  file's `read\t<path>` keys (all reads when the path has no identity); a `cd` hop clears `bash` keys.
- **Native Grep/Glob redirect (T50.4)**, opt-in (`deny_grep_glob`): denies pointing at MCP `search`/`tree`
  while `read` is on. The measurement row records 0 bytes (`before_bytes` and `after_bytes`), so the default
  stays off. Recommended profile, when `plugins.read` is enabled: `deny_grep_glob = true`.
- **Symbol Grep (T369).** `grep_symbol` (opt-in, default off) answers a Grep whose pattern is one identifier from the
  graph index: one to five definitions, no glob/type/multiline, path either empty or the index root. The deny
  carries `answered from the rtok index, Grep not run`, the definition text, and a reference count. A miss
  returns null and the Grep runs. The stored measurement is 0 tokens on purpose (the Grep output was never
  produced); the fixture below compares the answer with the lines a content grep would have returned.
- **Skills (T62.1, T392).** With `skills = true`, a `SKILL.md` over `skill_max_bytes` is archived and the deny
  reason carries its heading map (`rtok.plugins.read.markdownDigest`) and the expand pointer. Skills whose
  frontmatter names `allowed-tools`, `model`, `context` or `agent` always load whole. A repeat load before a
  compaction gets a one-line note; `PreCompact` / `SessionStart(compact)` forget the loads.
- `check(tool, rawInput, host)` is the body of `rtok guard check --tool T --json INPUT [--session S] [--host H]`
  (`cli/GuardCmd.kt`; prints JSON `{"allow":…,"reason":…}`).

## Enable / disable
On by default. `[plugins.guard] enabled = false` turns it off; `window_turns` (8), `deny_grep_glob` (false),
`grep_symbol` (false), `skills` (false), `skill_max_bytes` (8192). `grep_symbol = true` turns the symbol
answer on; `false` lets every Grep through.

**Why `grep_symbol` stays off (measured).** In 3,915 local Claude Code transcripts there are 4 native `Grep`
calls and none has a symbol-shaped pattern, so the switch would have answered 0 calls and saved 0 tokens.
The answer also replaces the matching lines with definitions and a reference count, which drops the call
sites a usage search asks for. The fixture gain in `GrepSymbolTest.anAnswerIsShorterThanAContentGrepOnAManyReferenceName`
(40 call sites in one file) is real but synthetic. `deny_grep_glob = true` is the recommended redirect, and it does nothing while the read plugin is off.

## Test
`./gradlew :rtok:macosArm64Test` — `GuardTest` (36 tests, including the `check` cases), `SkillTest` (10), plus the
Copilot `view` → guard key assertion in `TypesTest`. `GuardCheckE2eSpec` (`./gradlew e2eTest`) runs the guard-check cases against the binary: allow, repeat deny with a guard measurement, `find -delete`, `sed -i`; `GuardCliSpec` (`./gradlew cliTest`) keeps the in-process cases (bad JSON, usage errors).

## Limitations
- `grep_symbol` is implemented in `GrepSymbol.kt`. It needs a warm graph index (tree-sitter tags or whatever
  `[plugins.graph] backend` last wrote). It does not index on the hook. More than five definitions, a scoped
  path that is not a directory under the root, or a stale row that no longer names the symbol all fall
  through. On a file with one mention the answer can be longer than that one line; the saving shows up when
  the name is referenced many times (see `GrepSymbolTest.anAnswerIsShorterThanAContentGrepOnAManyReferenceName`). The deny drops the call-site
  lines themselves, so a caller that wanted usages has to search another way.
- The frontmatter check uses a small own parser (`frontmatterKeys`): block
  mappings with plain/quoted keys and single-line flow mappings. Anything it cannot read counts as exempt
  (fail open). No new dependency.
- The `rtok guard check` CLI command is wired.
- Windows paths (drive letters) are recognised in `cd` hops only; path identity is POSIX.
