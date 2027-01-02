---
title: Overview
tags:
  - rtok
  - overview
---

# Overview

rtok is a token-reduction CLI for AI coding agents. It sits between a coding agent and the things
the agent talks to (its tools, its shell, the model API) and makes the prompts and tool results
smaller. It is one native binary, written in Kotlin Multiplatform and built with Kotlin/Native.

## Who it is for

People who run coding agents (Claude Code, Cursor, Codex, Gemini CLI, Copilot CLI and the other
hosts under [`plugins/`](../plugins/)) and want them to spend fewer tokens, and who want one place
to see what the agents did: calls, sessions, usage, worktrees and tasks.

## How it reaches the agent

rtok has four surfaces. A plugin (one token-reduction method) declares which of them it uses
(`Surface` in [`rtok-plugin-sdk`](../rtok-plugin-sdk/src/commonMain/kotlin/rtok/plugin/sdk/Lib.kt)):

| Surface | Command | What it does |
| --- | --- | --- |
| hook | `rtok hook <Event>` | The host runs it on its hook events with JSON on stdin; plugins may rewrite or deny a tool call, add context, or shorten a result. See [hooks](hooks.md). |
| mcp | `rtok mcp` | A [stdio or Streamable HTTP MCP server](MCP.md) with local tools; HTTP applies its own allow-list and identity limits. |
| proxy | `rtok proxy` | A local API proxy the agent uses as its base URL; it rewrites requests before they go upstream. See [proxy mode](proxy.md). |
| cli | `rtok run`, `rtok filter`, `rtok expand`, ... | Commands a host or a person calls directly. See [usage](Usage.md). |

`rtok agents install <host>` writes the hook, MCP, proxy and plugin entries into a host's own
configuration ([host install](agents.md)).

## What works today

[`Version.kt`](../rtok/src/commonMain/kotlin/rtok/Version.kt) is the source of
truth for the version in the tree.

- The 15 token-saving mechanisms described in [token savings](token-savings.md) are merged. That
  page states each default and which savings were measured; several are off by default and several
  have no measurement.
- The CLI has 32 top-level commands, two of them deprecated spellings (`setup`, `dashboard`); the
  list is in [usage](Usage.md#commands).
- Built and tested targets: `macosArm64` (the local host target) and `linuxX64`; `linuxArm64` is
  cross-built and run in a Lima VM ([testing](testing.md#linux)). `mingwX64` builds a native Windows
  `rtok.exe`: Windows CI runs the full `:rtok` test suite (`mingwX64Test` and `cliTest`, with
  POSIX-only tests isolated under `posixAppTest`), the library tests, and checks the executable end
  to end. The release workflow packages `macosArm64`, `linuxX64` (also as `.deb` and `.rpm`) and
  `mingwX64`; releases up to 0.20.1 have no Windows archive.
- The web UI and the TUI read one shared operator model. [web.md](web.md) lists which steps of that
  work are done and which are in progress. The TUI runs on
  [Tessera](web.md#the-terminal-ui-on-tessera).
- WASM plugins are opt-in at build time (`-Prtok.wasm=true`); see [WASM plugins](wasm-plugins.md).

## Planned, not done

Universal host skill sync and Linux hardening remain tracked in the [roadmap](../roadmap.md). The implemented
`rtok doctor`, task, worktree, batch, demon and bench commands are described
in [operator workflows](operator-workflows.md); support varies by host and surface. Tasks that were claimed live in [`plan/`](../plan/README.md); unapproved ideas are
in [ideas.md](../ideas.md).

## Origin

The Kotlin code is a port of an earlier Rust implementation: source files name the Rust file they
were ported from (for example `// Port of src/cli/mod.rs`). Formats that both builds touch are kept
byte-compatible on purpose: the [hook client protocol](hook-protocol.md), the log file layout
([log](log.md)) and the JSON written to the [store](store.md).

## Related pyrlyn projects

rtok depends on these at build time; all are resolved as Gradle included builds from a
`packages/` checkout above the repository (see [build](Build.md#shared-builds)):

| Project | Used for |
| --- | --- |
| [pyrlyn/packages](https://github.com/pyrlyn/packages) `pyrlyn-kit` | semver, TOML and YAML reading and editing, the SQLite driver interface and its Room and SQLDelight adapters |
| `pyrlyn-taskboard` | the task board engine and file store behind `rtok task` ([design](design/task-board.md)) |
| `pyrlyn-snapshot` | snapshot assertions in tests ([testing](testing.md#snapshot-tests)) |
| `pyrlyn-webgl` | WebGL2 wrapper, Compose host and the graph cloud of the Compose web UI |
| `pyrlyn-wasm` | the WebAssembly interface and its Chasm adapter, only with `-Prtok.wasm=true` |
| `shared-settings` | shared Gradle settings: repositories, build cache, ktlint, detekt, native targets |
| [pyrlyn/ci](https://github.com/pyrlyn/ci) | shared CUE steps and pinned actions for the generated CI workflow |

Host packages tell a user without rtok to install it with `ketch install pyrlyn/rtok`
([`skills/rtok/SKILL.md`](../skills/rtok/SKILL.md)).
