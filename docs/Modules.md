---
title: Modules
tags:
  - rtok
  - module
---

# Modules

The Gradle build ([`settings.gradle.kts`](../settings.gradle.kts), root project `rtok-kotlin`) has
the application, its `rtok-*` modules at the repository root, and leaf libraries under
[`libs/`](../libs/). Each section gives the purpose, the main entry points and the project
dependencies declared in the module's `build.gradle.kts`. Where a module already has its own page,
this note links it instead of repeating it.

```mermaid
flowchart LR
    rtok[":rtok"] --> web[":rtok-web"]
    rtok --> mcpc[":rtok-mcp"]
    rtok --> store[":rtok-store"]
    rtok --> config[":rtok-config"]
    rtok --> log[":rtok-log"]
    rtok --> asdk[":rtok-agent-sdk"]
    rtok --> shaping[":rtok-shaping"]
    rtok --> wire[":rtok-provider-wire"]
    rtok --> psdk[":rtok-plugin-sdk"]
    rtok --> sys[":rtok-sys"]
    mcpc --> asdk
    mcpc --> config
    config --> hookp[":rtok-hook"]
    config --> sys
    store --> psdk
    store --> sys
    asdk --> sys
    web --> sys
    webc[":rtok-web-compose"] --> webm[":rtok-web-model"]
    webui[":rtok-web-ui"] --> webm
    web -. "embeds the built UI" .-> webc
```

## Application

### `:rtok`

The binary. Sources in [`rtok/src/nativeMain/kotlin/rtok/`](../rtok/src/nativeMain/kotlin/rtok/),
with pure code shared across targets in `commonMain`. It depends on every other module below.

| Package | Role |
| --- | --- |
| `rtok` (`Main.kt`) | process entry: driver install, trace span, exit code |
| `rtok.cli` | the `CommandSpec` tree, one file per subcommand, and the Clikt adapter in `cli/clikt` |
| `rtok.hooks` | hook dispatcher, deadline watchdog, resident server ([hooks](hooks.md)) |
| `rtok.mcp` | MCP server, JSON-RPC protocol, tool sets, HTTP transport, the foreign-server wrapper |
| `rtok.proxy` | proxy server, lanes, wire adapters, tools rewrite, semantic cache ([proxy](proxy.md), [tools rewrite](tools-rewrite.md), [semantic cache](semantic-cache.md)) |
| `rtok.plugin` | `Runtime`, the host side of the plugin contract ([plugin runtime](plugin-runtime.md)) |
| `rtok.plugins` | the registry and the compiled-in plugins: [archive](archive.md), checkpoint and inject ([page](checkpoint-inject.md)), [cmd](cmd.md), [compress](compress.md), [docs](docs-plugin.md), [graph](graph.md), [guard](guard.md), [json_tree](json-tree.md), [memory](memory.md), [read](read.md), [toon](toon.md) |
| `rtok.agents` | host descriptors and the install, update and remove logic behind `rtok agents` ([host install](agents.md)) |
| `rtok.worktree` | `rtok worktree`: create, claim, finish, list, gc, clean, migrate; `Git.kt` is the only place that spawns git for the inventory |
| `rtok.tasks` | task domain types and adapters behind `rtok task` ([task board design](design/task-board.md)) |
| `rtok.model`, `rtok.tui`, `rtok.web` | the operator model and its terminal and web wiring ([web UI and TUI](web.md)) |
| `rtok.measure` | `rtok stats`, usage readers and reports ([token estimator](tokens.md)) |
| `rtok.demon` | `rtok demon`: supervision of rtok's own long-running surfaces |
| `rtok.doctor`, `rtok.report`, `rtok.bench` | `rtok doctor`, `rtok report`, `rtok bench` |
| `rtok.otel`, `rtok.trace` | OpenTelemetry export and self-tracing ([tracing](tracing.md)) |
| `rtok.completions`, `rtok.man` | shell completion scripts and the man page |

The source sets `wasmPlugins` and `noWasmPlugins` hold the two variants of the WASM plugin wiring;
`-Prtok.wasm=true` picks one ([WASM plugins](wasm-plugins.md)).

### `:rtok-e2e`

End-to-end tests only: Kotest specs that run the linked `rtok.kexe` as a subprocess in temporary
directories with real git repositories. Run with `./gradlew e2eTest` ([testing](testing.md)).

## Product modules

### `:rtok-plugin-sdk`

The plugin contract, common code only: `Plugin`, `Manifest`, `Surface`, `Measurement`, the hook
event types and `ToolDef` in
[`Lib.kt`](../rtok-plugin-sdk/src/commonMain/kotlin/rtok/plugin/sdk/Lib.kt); what a plugin may ask
of the host in `Host.kt`; a provider request seen through its wire adapter in `Wire.kt`; test
helpers in `Testing.kt`. Depends on `:json-strict`.

### `:rtok-shaping`

Pure [schema compaction](../rtok-shaping/src/commonMain/kotlin/rtok/shaping/SchemaCompact.kt)
and [sentence boundaries](../rtok-shaping/src/commonMain/kotlin/rtok/shaping/SentenceBoundaries.kt).
Keeps wire routing and token-policy ownership outside these helpers.

### `:rtok-provider-wire`

Common [provider request adapters](../rtok-provider-wire/src/commonMain/kotlin/rtok/proxy/Wire.kt)
for Anthropic Messages, OpenAI Chat, OpenAI Responses and Gemini. They read and
replace tool/message structures for each format; the app owns proxy routing,
upstream HTTP, the local store and lane policy. See [proxy mode](proxy.md).

### `:rtok-config`

Layered configuration: sections and defaults (`Sections.kt`, embedded
[`default.toml`](../rtok-config/default.toml)), layer merging (`Layers.kt`), loading (`Config.kt`),
validation (`Validate.kt`), project root discovery (`Root.kt`) and `--since` parsing (`Since.kt`).
Depends on `:rtok-hook`, `:rtok-sys`, `:toml-ktoml`. Pages: [configuration](config.md),
[project root and `--since`](config-root.md), [TOML reading](toml.md).

### `:rtok-store`

The SQLite store: `Store.kt` plus one file per area as extension functions (`Agents.kt`,
`Messages.kt`, `Symbols.kt`, `Tasks.kt`, ...), migrations in `Migrations.kt`. Depends on
`:rtok-plugin-sdk`, `:rtok-sys`, `:humantime` and the `pyrlyn.kit` database modules. Page:
[store](store.md).

### `:rtok-sys`

Operating-system access for the rest of the code: files and directories (`Fs.kt`, `Walk.kt`,
`Remove.kt`), process spawn and capture (`Proc.kt`, `StreamedChild.kt`, own C helpers around
`posix_spawn`), file locks, file-system watching, trash, plus pure helpers in `commonMain`
(`Gitignore.kt`, `Sha1.kt`, `Sha256.kt`, `Shlex.kt`). Platform code is split into `macosMain` and
`linuxMain`. No project dependencies. Its C code is listed in [native C dependencies](c-code.md).

### `:rtok-hook`

The thin hook-client wire protocol: length-prefixed frames, the environment fingerprint and the
default deadline in `Hook.kt`, the Unix-socket half in `Connect.kt`. No project dependencies.
Page: [hook client protocol](hook-protocol.md).

### `:rtok-log`

Append-only file log with size rotation (`Log.kt`) and the file lock it needs. No project
dependencies. Page: [log](log.md).

### `:rtok-mcp`

Not the MCP server (that is `rtok.mcp` in `:rtok`): this module writes rtok's own MCP entry into a
host's configuration file, with format-preserving JSONC and TOML editors. Depends on
`:rtok-agent-sdk`, `:rtok-config`, `:rtok-sys`. Page: [MCP config](mcp-config.md).

### `:rtok-agent-sdk`

Helpers the host installers share: ownership checks for entries rtok wrote (`Owned.kt`), backups
(`Backup.kt`), strict host JSON (`HostJson.kt`), plugin linking and owned copies (`PluginLink.kt`,
`PluginCache.kt`), skill copies (`SkillCopy.kt`). Depends on `:json-strict`, `:rtok-sys`.

### `:rtok-wasm`

The WASM plugin host (`WasmPlugin.kt`) over the engine-neutral `pyrlyn.wasm` interface. Part of the
build only with `-Prtok.wasm=true`. Page: [WASM plugins](wasm-plugins.md).

### `:rtok-web`, `:rtok-web-model`, `:rtok-web-ui`, `:rtok-web-compose`

- `:rtok-web` (native): the server core of `rtok web`: token file, origin check, WebSocket, SPA
  serving and the embedded UI assets. Depends on `:http-server`, `:rtok-sys`, `:zstd-native`.
- `:rtok-web-model` (common): UI logic shared by the frontends, with no DOM and no Compose.
- `:rtok-web-ui` (Kotlin/JS): the frontend written with kotlinx.html and kotlin-css.
- `:rtok-web-compose` (wasmJs): the frontend in Compose Multiplatform, with the graph view on
  WebGL.

The build embeds the Compose distribution: `:rtok-web` takes `:rtok-web-compose:webDist` as its
`EMBEDDED_UI` ([`rtok-web/build.gradle.kts`](../rtok-web/build.gradle.kts)). Page:
[web UI and TUI](web.md).

## Libraries (`libs/`)

Interface modules hold rtok's own API; the adapter next to each binds one library to it.

| Module | Purpose | Depends on |
| --- | --- | --- |
| `:http`, `:http-ktor` | HTTP client interface; Ktor adapter (Darwin engine on Apple, Curl on Linux) | `:http-ktor` on `:http` |
| `:http-server`, `:http-server-ktor` | HTTP server interface; Ktor CIO adapter | `:http-server`, `:http-ktor` |
| `:treesitter`, `:treesitter-native` | tree-sitter interface (parse trees, queries, tags); cinterop adapter over the C runtime and the vendored grammars ([tree-sitter](tree-sitter.md)) | `:treesitter` |
| `:zstd`, `:zstd-native` | zstd decode interface; cinterop adapter over the vendored decoder | `:zstd` |
| `:toml-ktoml` | TOML backend over ktoml ([TOML reading](toml.md)) | `pyrlyn.kit:toml` |
| `:globset` | glob matching with the semantics of Rust's globset 0.4.20 | none |
| `:humantime` | duration grammar of Rust's humantime 2.x | none |
| `:json-strict` | strict JSON tree reader (`StrictJson`) | none |
| `:tui` | layout, widgets and the full-screen node `rtok tui` draws with | `io.github.pyrlyn:tessera-ui` |

## Build logic and packaging

- [`buildSrc/`](../buildSrc/): `CrossCc` (a C compiler and archiver per Kotlin/Native target),
  `EmbedText` and `EmbedDir` (embed files into generated Kotlin sources).
- [`plugins/`](../plugins/README.md): one host package per agent host; installed by
  `rtok agents install`.
- [`skills/`](../skills/): the `rtok`, `rtok-tasks` and `rtok-worktrees` skills shipped with a
  release.
- [`scripts/`](../scripts/): `smart.py` (full or affected Gradle runs), coverage, size checks, the
  comparison pipeline in `scripts/compare`, CI helpers in `scripts/ci`.
- [`ci/cue/`](../ci/cue/): the CUE source of the CI workflow.
