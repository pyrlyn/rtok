---
title: rtok documentation
aliases:
  - Home
tags:
  - rtok
  - moc
---

# rtok documentation

Map of the documentation vault. The repository root is the vault; notes live in `docs/`. The same
pages are also listed, grouped for readers on GitHub, in [README.md](README.md).

## Start here

- [Open the Obsidian vault](vault.md)
- [Overview](Overview.md): what rtok is, what works today, what is planned
- [Architecture](Architecture.md): components, control flow, data, design decisions
- [Modules](Modules.md): every Gradle module, its entry points and dependencies
- [Build and test](Build.md): toolchain, commands, CI, release
- [Status](Status.md): the latest stable release and how to install it
- [Remaining work](remaining-work.md): what is left to do, in priority order
- [Install on macOS and Linux](install-posix.md) · [Install on Windows](install-windows.md)
- [Usage](Usage.md): install, commands, MCP, proxy, configuration
- [Token savings](token-savings.md): the 15 mechanisms, their defaults and measured savings

## Configure and run

- [Configuration](config.md)
- [Project root and `--since`](config-root.md)
- [Proxy mode](proxy.md)
- [Tools rewrite](tools-rewrite.md)
- [Semantic cache](semantic-cache.md)
- [Anthropic context management](context-management.md)
- [Prompt modes](modes.md)
- [Token estimator](tokens.md)
- [MCP server and transports](MCP.md)
- [MCP config integration](mcp-config.md)
- [Operator workflows: doctor, tasks, worktrees, reports](operator-workflows.md)
- [File log, `rtok logs`, `rtok info`](log.md)
- [Web UI, dashboard and TUI](web.md)
- [`rtok discover`](discover.md)
- [Debugging with OpenTelemetry](tracing.md)

## Hooks and agent hosts

- [Hooks (`rtok hook`)](hooks.md)
- [Hook client protocol](hook-protocol.md)
- [Host install (`rtok agents`)](agents.md)
- [Host packages](../plugins/README.md)

## Plugins

- [Plugin runtime](plugin-runtime.md)
- [WASM plugins](wasm-plugins.md)
- [archive](archive.md)
- [checkpoint and inject](checkpoint-inject.md)
- [cmd](cmd.md)
- [compress](compress.md)
- [docs](docs-plugin.md)
- [graph](graph.md)
- [guard](guard.md)
- [json_tree](json-tree.md)
- [memory](memory.md)
- [read](read.md)
- [toon](toon.md)

## Storage

- [Store](store.md)

## Build and develop

- [Testing](testing.md)
- [Build speed](build-speed.md)
- [Release binary size](binary-size.md)
- [Native C dependencies](c-code.md)
- [tree-sitter](tree-sitter.md)
- [TOML reading](toml.md)
- [API docs (Dokka)](api-docs.md)

## Design and experiments

- [Task board design](design/task-board.md)
- [Binary split experiment](experiments/binary-split.md)

## Comparisons

Generated pages; regenerate them with `scripts/compare`, do not edit by hand.

- [About the comparison pages](compare/README.md)
- [Comparison index](compare/index.md)

## Root files

- [README](../README.md)
- [Toolchain](../toolchain.md)
- [Roadmap](../roadmap.md), [ideas](../ideas.md), [plan](../plan/README.md), [TODO](../TODO.md)
- [Changelog](../CHANGELOG.md)
- [Agent rules](../AGENTS.md)
- [Brand](../brand/README.md) and [brand design](../brand/DESIGN.md)
