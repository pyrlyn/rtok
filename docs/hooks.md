---
title: "Hooks (rtok hook)"
tags:
  - rtok
  - module
---

# Hooks (`rtok hook`)

## How it works
Hosts (Claude Code, Cursor, Copilot CLI, Devin, Gemini CLI, CodeWhale, Cline, Command Code, Grok Build)
run `rtok hook <Event> [--host H]` with JSON on stdin. `hooks/Types.kt` parses it into `HookInput`
(unknown keys round-trip in `extra`), each host adapter maps it onto Claude's shape, and the event views
(`preTool`, `postTool`, `sessionStart`, `promptSubmit`, `subagentStart`, `preCompact`) feed the plugins.
The answer is `HookOutput` JSON; `{}` means "no opinion" (fail open).

- **Deadline** (`Deadline.kt`): a watchdog prints `{}` and exits 0 when the call outlives
  `RTOK_HOOK_DEADLINE_MS` (default 3000); a `Gate` makes sure only one answer is written.
- **Resident** (`Resident.kt`, `rtok hook --serve`): optional server on `<home>/hook.sock` (mode 0600,
  bound through a private 0700 directory), one per home (`hook.lock` flock). It answers only clients
  with the same environment fingerprint and version; a different version makes it exit. Wire format:
  see `docs/hook-protocol.md`. Hook clients and the resident interoperate on that wire format.

## Enable / disable
Installed by `rtok agents install`. The resident is optional; stop it by deleting `hook.lock`
or `hook.sock`.

## Dispatcher (`hooks/Dispatch.kt`, `HostOutputs.kt`, `Push.kt`)
`rtok hook <event> [--host <h>]` reads at most `core.hook_max_input_bytes` of stdin, adapts the host's
payload to Claude's shape, opens the store with a 5 ms lock wait, registers the agent, runs every enabled
plugin for the event (a throwing plugin is logged at `error` and skipped), pushes undelivered agent
messages (T288), caps PostToolUse context at `[plugins.inject] budget_tokens` (rest archived behind a
`dropped:post_tool:` marker), and writes the host's stdout shape (copilot, cursor, gemini, codewhale, cline,
codebuddy, codex; Claude as is). Host-specific objects are written with sorted keys, like serde_json.
Slow events warn once per `[hook] slow_warn_s`. A SessionEnd that hits a locked store is re-run detached.
Under Claude, a PreToolUse on one of rtok's own MCP tools (matcher `mcp__rtok__.*`) adds `rtok_caller` to the
tool's input, over anything already there, so a server shared by sessions knows its caller (`docs/agents.md`).
`--serve` runs the resident and answers each request through the same dispatcher.

## Test
`./gradlew :rtok:macosArm64Test` (TypesTest, DeadlineTest, ResidentTest, DispatchTest 26).

## Limitations / status
- `HookLinks` calls the implementations that exist. `SessionStart` completes a pending worktree
  (`ClaimStore.completePending`). `SessionEnd` unlocks a worktree whose lock names the ending agent
  (`Git.unlockEnded`); a missing checkout or a git error stays fail-open inside the dispatcher. Cursor
  `PostToolUse` shortens a foreign MCP result through `Wrap.shortenResult` (plugin `archive`, kind `mcp`)
  when the text is past the `[mcp]` cmd rule. `spawnOtelExport` was already `otel.Export.spawnChild`.
  There is no config switch: the links run whenever the event does. `rtok hook` for worktree host events
  (add/remove) is still not a separate route; the claim and unlock run on SessionStart and SessionEnd.
- `DispatchTest.sessionStartCompletesAPendingWorktree`, `unlockEndedWorktreeReachesGit` (the fake layout
  has no real git repo, so the wired call fails instead of returning), and
  `cursorMcpResultIsShortenedThroughHookLinks` (200 lines, the same size `WrapTest` already cuts).
  `./gradlew :rtok:macosArm64Test --tests rtok.hooks.DispatchTest` (Linux: `linuxX64Test` with `-Prtok.allTargets=true`).
- Bounded stdin read is exact; the panic path maps any Kotlin exception to fail-open `{}`.
- On Windows (`mingwX64`), hooks run directly and `rtok-hook` uses owner-only Win32 named pipes; the optional `rtok hook --serve` resident daemon is POSIX-only (no-op on Windows, fail open).
