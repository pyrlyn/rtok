---
title: RTOK documentation index
tags:
  - rtok
  - moc
---

# rtok documentation

## Install

- [Install on macOS and Linux](install-posix.md)
- [Install with mise](mise-install.md)
- [Install on Windows](install-windows.md)
- [npm packages](npm.md)

## Build and develop

- [Toolchain](../toolchain.md)
- [Build speed](build-speed.md)
- [Release binary size](binary-size.md)
- [Testing (kotlin.test, Kotest, e2e)](testing.md)
- [Native C dependencies](c-code.md)
- [tree-sitter](tree-sitter.md)
- [TOML reading](toml.md)
- [API docs (Dokka)](api-docs.md)

## Plan

- [Remaining work](remaining-work.md)

## Configure and run

- [Open the Obsidian vault](vault.md)
- [MCP server and transports](MCP.md)
- [Operator workflows](operator-workflows.md)
- [Token savings (the 15 mechanisms and how they fit together)](token-savings.md)
- [Configuration](config.md)
- [Proxy mode](proxy.md)
- [Tools rewrite](tools-rewrite.md)
- [Project root and `--since`](config-root.md)
- [MCP config](mcp-config.md)
- [Prompt modes](modes.md)
- [Token estimator](tokens.md)
- [File log, `rtok logs`, `rtok info`](log.md)
- [Web UI, dashboard and TUI](web.md)
- [`rtok discover`](discover.md)
- [Debugging with OpenTelemetry (`RTOK_TRACE`)](tracing.md)

## Hooks and agent hosts

- [Hooks (`rtok hook`)](hooks.md)
- [Hook client protocol](hook-protocol.md)
- [Host install (`rtok agents`)](agents.md)

## Storage

- [Store](store.md)

## Plugins

- [Plugin runtime](plugin-runtime.md)
- [WASM plugins](wasm-plugins.md)
- [archive](archive.md) · [toon](toon.md) · [compress](compress.md) · [checkpoint and inject](checkpoint-inject.md) ·
  [guard](guard.md) · [cmd](cmd.md) · [docs](docs-plugin.md) · [json_tree](json-tree.md) · [memory](memory.md) ·
  [semantic cache](semantic-cache.md) · [graph](graph.md) · [read](read.md) · [context management](context-management.md)


## Comparisons

- [rtok compared with other tools](compare/README.md)

## Design and experiments

- [Task board](design/task-board.md)
- [Binary split experiment](experiments/binary-split.md)
