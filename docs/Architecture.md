---
title: Architecture
tags:
  - rtok
  - architecture
---

# Architecture

rtok is one Kotlin/Native executable (`:rtok`) built from a set of Gradle modules. Every entry
point is a subcommand of that binary: a hook call, the MCP server, the proxy, the web server and
the TUI are the same program started with different arguments, and they share one configuration
and one SQLite store.

## Components

```mermaid
flowchart TD
    host["Agent host (Claude Code, Cursor, Codex, ...)"]
    upstream["Model API (Anthropic, OpenAI, Gemini)"]
    operator["Operator (terminal or browser)"]

    subgraph bin["rtok binary"]
        cli["CLI: CommandSpec tree (rtok.cli)"]
        hook["Hook dispatcher (rtok.hooks)"]
        mcp["MCP server (rtok.mcp)"]
        proxy["Proxy (rtok.proxy)"]
        plugins["Plugins + Registry (rtok.plugins)"]
        runtime["Plugin runtime (rtok.plugin.Runtime)"]
        model["Operator model (rtok.model)"]
        web["Web server (:rtok-web) and TUI (rtok.tui)"]
    end

    config["Config layers (:rtok-config)"]
    store[("SQLite store (:rtok-store)")]

    host -- "rtok hook EVENT, JSON on stdin" --> hook
    host -- "MCP stdio or HTTP" --> mcp
    host -- "API requests" --> proxy
    proxy --> upstream
    operator --> cli
    operator --> web
    hook --> plugins
    mcp --> plugins
    proxy --> plugins
    cli --> plugins
    plugins --> runtime
    runtime --> store
    runtime --> config
    model --> store
    web --> model
```

## Control flow

**Start.** [`Main.kt`](../rtok/src/nativeMain/kotlin/rtok/Main.kt) installs the SQLite driver,
registers the `config validate` rules check, and runs the CLI inside a trace span. The command tree
is rtok's own `CommandSpec` model ([`cli/Spec.kt`](../rtok/src/nativeMain/kotlin/rtok/cli/Spec.kt),
root in [`cli/Mod.kt`](../rtok/src/nativeMain/kotlin/rtok/cli/Mod.kt)); the argument parser (Clikt)
is an adapter behind the `CliParser` interface, so commands and their tests never see it.

**Hook call.** A host runs `rtok hook <Event> [--host H]` with JSON on stdin. The dispatcher
([`hooks/Dispatch.kt`](../rtok/src/nativeMain/kotlin/rtok/hooks/Dispatch.kt)) adapts the host's
payload to Claude's shape, opens the store with a 5 ms lock wait, runs every enabled plugin for the
event, and writes the answer in the host's own output shape. Any error prints `{}`. A watchdog
answers `{}` when the call outlives `RTOK_HOOK_DEADLINE_MS`. An optional resident process
(`rtok hook --serve`) answers the same requests over a Unix socket. Details: [hooks](hooks.md),
[hook client protocol](hook-protocol.md).

**MCP call.** `rtok mcp` serves JSON-RPC on stdio until EOF, or over Streamable HTTP with `--http`
([`mcp/Server.kt`](../rtok/src/nativeMain/kotlin/rtok/mcp/Server.kt)). Tools come from the plugins
(`read`, `search`, `tree`, `mem_*`, the graph tools, `docs_*`) and from the server itself (`expand`,
`ping`, `whoami`, agent, task and worktree tools). `rtok mcp -- <server>` wraps a foreign stdio MCP
server instead. The [MCP server guide](MCP.md) distinguishes direct calls, stdio,
HTTP, and the host config editor.

**Proxy request.** `rtok proxy` binds `[proxy] bind:port` and forwards to the configured upstream
([`proxy/ProxyServer.kt`](../rtok/src/nativeMain/kotlin/rtok/proxy/ProxyServer.kt)). Each request
gets a lane ([`Lane.kt`](../rtok/src/nativeMain/kotlin/rtok/proxy/Lane.kt)); the lane policy and
`[proxy] mode` decide which rewrites run. Wire adapters exist for the Anthropic messages format,
OpenAI chat and responses, and Gemini. [Provider wire adapters](Modules.md#rtok-provider-wire)
and [shaping helpers](Modules.md#rtok-shaping) are separate leaf modules; request routing,
HTTP, policy and storage remain in the app. The order of the rewrite stages is drawn in
[token savings](token-savings.md#how-the-pieces-fit-together); the modes are in
[proxy mode](proxy.md).

**Operator surfaces.** `rtok web` and `rtok tui` render one operator model
([`model/Snapshot.kt`](../rtok/src/nativeMain/kotlin/rtok/model/Snapshot.kt)) built from the store.
The web server sends it over a WebSocket to a frontend embedded in the binary; the TUI draws it in
the terminal. See [web UI and TUI](web.md).

## Plugins

A token-reduction method is a `Plugin`
([`rtok-plugin-sdk`](../rtok-plugin-sdk/src/commonMain/kotlin/rtok/plugin/sdk/Lib.kt)): a manifest
(id, surfaces, default on or off), a dashboard page, and optional handlers for the hook events
(`preTool`, `postTool`, `sessionStart`, `promptSubmit`, `preCompact`, `subagentStart`), a list of
MCP tools (`mcpTools`) and a proxy filter (`proxyFilter`). The compiled-in plugins and their dispatch order are the list in
[`plugins/Registry.kt`](../rtok/src/nativeMain/kotlin/rtok/plugins/Registry.kt): measure, cmd, read,
json_tree, archive, proxy, inject, guard, memory, graph, toon, compress, docs. Each is switched by
`[plugins.<id>] enabled`.

A plugin never touches SQLite. It sees the host through capability interfaces on `Ctx`, and
`rtok.plugin.Runtime` implements them over the config and the store
([plugin runtime](plugin-runtime.md)).

## Data

- **Configuration** is merged from ordered layers: embedded defaults, the user file
  `<home>/config.toml`, the project file `.rtok.toml`, `.env` files, `RTOK_*` environment variables,
  and CLI flags. The home directory is `$RTOK_HOME`, else `$HOME/.rtok`. See
  [configuration](config.md).
- **Store**: one SQLite file (`[core] db_path`), opened in WAL mode, with raw-SQL migrations
  embedded at build time. See [store](store.md).
- **Log**: an append-only file log with size rotation, optionally mirrored into the store. See
  [log](log.md).
- **Archive**: a shortened output ends with an `expand <id>` trailer; `rtok expand <id>` prints the
  stored original. See [archive](archive.md).

## Design decisions stated in the code and docs

- **Fail open.** A hook error answers `{}`; a throwing plugin is logged and skipped; `rtok run`
  falls back to default config when the config does not parse; a wrapped foreign MCP server starts
  even then. A broken rtok must not block the agent.
- **A saving must be measured.** The plugin contract says a saving that is not a `Measurement` row
  does not exist, and rewrites are lossless by default: the handle to the original goes into the
  measurement.
- **Libraries sit behind rtok's own interfaces.** HTTP client and server, tree-sitter, zstd, TOML,
  SQLite and the CLI parser each have an interface module or type and a separate adapter (`:http`
  and `:http-ktor`, `:treesitter` and `:treesitter-native`, `db.Db` and `db-room`), so the rest of
  the code does not import the library. See [modules](Modules.md).
- **Compatibility with the Rust build.** Wire and file formats shared with the earlier Rust rtok
  are kept byte-identical (hook frames, log lines, sorted-key JSON in the store).
- **Project config is restricted.** Security-sensitive keys in a checkout's `.rtok.toml` are
  dropped, so a repository cannot redirect the proxy or the hooks ([configuration](config.md)).
