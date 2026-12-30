---
title: Usage
tags:
  - rtok
  - guide
---

# Usage

[Home](Home.md) · [Overview](Overview.md) · [Operator workflows](operator-workflows.md)

## Install

- **Native scripts (no administrator required)**: see the [macOS/Linux guide](install-posix.md) and [Windows guide](install-windows.md) for one-line install, detection and uninstall commands.
- **Homebrew (Apple Silicon macOS and Linux x86-64)**: `brew tap pyrlyn/tap`, then `brew install pyrlyn/tap/rtok`.
- **With [mise](mise-install.md)**: use the GitHub backend with explicit platform archive patterns.
- **From a [GitHub release](https://github.com/pyrlyn/rtok/releases)**: check the archive against
  `SHA256SUMS`. The archive `rtok-<tag>-<target>.tar.gz` holds the binary, host packages in
  `plugins/` and skills in `skills/` (see [build](Build.md#release)). Releases target Apple
  Silicon macOS, x86-64 Linux and, after 0.20.1, x86-64 Windows ([Windows guide](install-windows.md)).
- **From source**: `mise install`, then `mise run release`; the binary is
  `rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe` ([build](Build.md)).

Hooks, launcher scripts and MCP entries call `rtok` through `PATH`, so the binary must be on it.

## Linux packages

On x86-64 Linux, download the `rtok-<tag>-linuxX64.deb` or
`rtok-<tag>-linuxX64.rpm` and its release's `SHA256SUMS` from the same
[GitHub release](https://github.com/pyrlyn/rtok/releases). Older releases may only
have a tarball; Homebrew and mise do not require `.deb` or `.rpm` assets.

In the download directory, set `package` to the exact downloaded filename and
verify its entry before installing:

```sh
package=rtok-vX.Y.Z-linuxX64.deb # use the downloaded filename
awk -v name="$package" '$2 == name { print; count++ } END { if (count != 1) exit 1 }' SHA256SUMS > "$package.sha256" &&
  sha256sum --check "$package.sha256"
```

Only after a successful checksum check, use the command for your distribution:

```sh
sudo apt install ./rtok-vX.Y.Z-linuxX64.deb # Debian or Ubuntu
sudo dnf install ./rtok-vX.Y.Z-linuxX64.rpm # Fedora
rtok --version
```

These are individual release assets, not APT or DNF repositories. Install a
verified package from a newer release to upgrade. The packages install the
binary and its shared plugin and skill files; agent integration is a separate step.

## First steps

```sh
rtok config init                 # write the annotated reference file to <home>/config.toml
rtok agents list                 # every known host: where it is and what of rtok is installed
rtok agents install claude       # hooks, MCP and plugin entries for one host
rtok doctor                      # check hooks, MCP servers and the proxy chain
rtok info                        # version, effective paths, disk usage, proxy status
```

`<home>` is `$RTOK_HOME`, else `$HOME/.rtok`. Install flags (`--cli`, `--desktop`, `--proxy`,
`--mcp`, `--dry-run`, ...) and the other `rtok agents` subcommands are in [host install](agents.md).

## Everyday commands

```sh
rtok run -- cargo test           # run a command, print its filtered output, keep its exit code
some-command | rtok filter --cmd "some-command"   # filter text from stdin without executing
rtok expand <id>                 # print an archived payload by the id of an "expand <id>" trailer
rtok expand <id> --grep ERROR --context 2
rtok stats --since 7d            # transcript sizes and API counters
rtok logs                        # rtok's own log
```

A shortened output ends with a pointer such as `[rtok <id> · N lines]`; `rtok expand` with that id
returns the original. `--no-ref` on `run` and `filter` leaves the pointer out.

## Commands

All commands accept the global `--config PATH` (default `<home>/config.toml`). The list is the
subcommand list of the root spec in
[`cli/Mod.kt`](../rtok/src/nativeMain/kotlin/rtok/cli/Mod.kt); the help texts are in the files next
to it. `rtok <command> --help` prints the options.

| Command | Purpose | Page |
| --- | --- | --- |
| `plugins` | list plugins, whether each is on, and where it runs | [plugin runtime](plugin-runtime.md) |
| `config init`, `path`, `validate`, `set` | read, check and edit the configuration | [configuration](config.md) |
| `expand` | print an archived payload by id | [archive](archive.md) |
| `archive rewrite` | rewrite old tool results in a message array to archive pointers | [archive](archive.md) |
| `memory` | notes: import, export, extract, retire, forget, pin, unpin, history, revise, sync, status | [memory](memory.md) |
| `run`, `filter` | run a command, or filter stdin, through the cmd rules and formatters | [cmd](cmd.md) |
| `hook` | run one agent hook event (`--host`, `--serve`) | [hooks](hooks.md) |
| `graph` | code graph: index, dead, status, impact, projects, review, diff, export, affected | [graph](graph.md) |
| `guard check` | duplicate-call verdict for hosts that call it directly | [guard](guard.md) |
| `docs fetch` | download rustdoc JSON for a `Cargo.lock` dependency | [docs plugin](docs-plugin.md) |
| `mcp` | serve the MCP tools on stdio or `--http`, run one tool with `--call`, wrap a foreign server with `--`, `mcp ping` | [MCP server](MCP.md) |
| `info` | version, effective paths, disk usage, error count, proxy status | [log](log.md) |
| `agents` | install rtok into hosts and inspect them: install, uninstall, update, outdated, list, info, sessions, whoami, show, status, send, inbox, usage, junk | [host install](agents.md) |
| `worktree` | git worktrees of this repository: add, whoami, claim, adopt, remove, finish, list, gc, clean, migrate | [operator workflows](operator-workflows.md) |
| `task` | this project's tasks: init, create, list, show, status, next, ready, claim, release, dep, priority, conflict, parallel, sync, export, board, migrate | [task board design](design/task-board.md) |
| `batch` | provider Batch jobs sent through the proxy: submit, status, fetch | [operator workflows](operator-workflows.md) |
| `proxy` | local API proxy (`--port`, `--upstream`, `--mode`, `--dry-run`) | [proxy mode](proxy.md) |
| `web` | local web UI (`--host`, `--port`) | [web UI and TUI](web.md) |
| `tui` | terminal UI over the same data (`--tab`, `--tick-secs`) | [web UI and TUI](web.md) |
| `doctor` | check hooks, MCP servers and the proxy chain; `--fix` cleans up | [operator workflows](operator-workflows.md) |
| `stats` | transcript sizes and API counters; `--calibrate` fits the token estimator | [token estimator](tokens.md) |
| `discover` | shell commands the agents ran that have no rule or formatter | [discover](discover.md) |
| `otel flush`, `otel status` | OpenTelemetry export | [tracing](tracing.md) |
| `logs`, `logs export`, `logs watch` | rtok's own log | [log](log.md) |
| `report` | the operator model as one document: Markdown, HTML and PDF | [operator workflows](operator-workflows.md) |
| `completions` | print, install or remove the shell completion script | |
| `man` | print the `rtok(1)` man page, or write every page with `--dir` | |
| `demon` | keep rtok's long-running surfaces up | [operator workflows](operator-workflows.md) |
| `bench` | A/B benchmark of host configurations | [operator workflows](operator-workflows.md) |
| `setup`, `dashboard` | deprecated spellings of `agents install` and `web` | |

Commands without a page have no feature page yet; [roadmap.md](../roadmap.md) lists those docs as
remaining work.

## MCP server

A host starts `rtok mcp --host <host>`; `rtok agents install` writes that entry. To try a tool from
a shell:

```sh
rtok mcp --call read --json '{"path":"README.md"}'
```

Tool groups: `read`, `search` and `tree` ([read](read.md)); `mem_save`, `mem_search`,
`mem_get`, `mem_pack`, `mem_update` and `handoff` ([memory](memory.md)); `symbol`, `callers`,
`impact`, `outline`, `explore`, `graph_diff`, `graph_export` ([graph](graph.md)); `docs_resolve`,
`docs_query`, `docs_get` ([docs plugin](docs-plugin.md)); `expand`, `ping`, `whoami`; and the
`agent_*`, `task_*` and `worktree_*` tools ([host install](agents.md)). See the [MCP server guide](MCP.md) for stdio versus
authenticated Streamable HTTP, identity limits, and the foreign-server wrapper.

## Proxy

```sh
rtok proxy --dry-run             # print the effective [proxy] settings and exit
rtok proxy                       # serve until killed; default bind 127.0.0.1, port 8790
```

Point the agent's API base URL (`ANTHROPIC_BASE_URL`) at the proxy. `[proxy] mode` is `compress` by default;
`passthrough` forwards request bytes unchanged ([proxy mode](proxy.md)).

## Configuration

Settings are TOML, merged from the embedded defaults, `<home>/config.toml`, a checkout's
`.rtok.toml`, `.env` files, `RTOK_*` environment variables and CLI flags
([configuration](config.md)). The commented reference of every key is
[`rtok-config/default.toml`](../rtok-config/default.toml), which `rtok config init` writes out.

```sh
rtok config set proxy.mode passthrough    # edit one key in the user file; prints a diff
rtok config validate                      # reject unknown keys, wrong types, out-of-range values
```

Which mechanisms are on by default, and what each saves, is in [token savings](token-savings.md).

## Web UI and TUI

```sh
rtok web                         # http://127.0.0.1:3333 by default; /ws needs the token file
rtok tui
```

Both render the same data ([web UI and TUI](web.md)). The TUI runs on
[Tessera](web.md#the-terminal-ui-on-tessera).

## Debugging

`RTOK_TRACE` turns on self-tracing with OpenTelemetry ([tracing](tracing.md)). `rtok logs` and
`rtok info` are described in [log](log.md).
