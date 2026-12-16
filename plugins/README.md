# Host plugins

Packaged integrations that wire **rtok** into a host IDE/CLI: hooks, MCP, and (where the host allows) a single plugin unit (D21: one `rtok mcp` per store; D33: MCP registered in the host's MCP file outside the plugin whenever the host supports both, so every host gets a single resolved binary and zero duplicate servers).

Each subdirectory is a **host marketplace / local plugin package** that the matching `rtok agents install <host>` path links, copies, or installs via the host's plugin CLI.

## When to use what

| Path | Role |
| --- | --- |
| `plugins/<host>/` | Host-facing package (manifest + hooks/scripts or a TS extension) |
| `rtok/src/nativeMain/kotlin/rtok/agents/` | Installer / doctor / remove logic that edits the host's config |
| `rtok/src/nativeMain/kotlin/rtok/hooks/`, `rtok hook` | Shared hook I/O used by all hook hosts |
| `rtok mcp` | Shared MCP server |

## Writing a new host plugin

1. **Read an existing peer** closest to the host's model:
   - Native Antigravity plugin (root `hooks.json` + `rules/` + `plugin.json`, D33 MCP in `~/.gemini/config/mcp_config.json`) → `antigravity/`
   - Manifest + `hooks/hooks.json` (no MCP: D33) → `claude/`, `codex/`, `cursor/`, `codebuddy/`, `zcode/`
   - Single JSON manifest (hooks only, no MCP: D33) → `kimi/`
   - Extension manifest + hooks → `gemini/`, `qwen/`
   - TypeScript extension API → `opencode/` or `pi/`
2. **Keep D21 & D33**: while a plugin serves hooks, strip standalone file hooks so every event fires once; keep a single `rtok mcp --host <host>` server per host.
3. **Prefer `rtok hook --host <host>` / `rtok mcp --host <host>` / `rtok guard check` / `rtok filter`** over reimplementing logic in the package.
4. **Fail open** when `rtok` is missing (resolve `PATH`, `$HOME/.ketch/bin/rtok`, `/usr/local/bin/rtok`, `/opt/homebrew/bin/rtok`), emitting a single install note on `SessionStart` (`ketch install pyrlyn/rtok`).
5. **Keep versions in sync**: update `"version"` in every manifest and `.rtok-plugin-version` to match `rtok.VERSION` (verified by `PluginManifestsTest`).

## Packages in this tree

| Directory | Host | Shape |
| --- | --- | --- |
| [`antigravity/`](antigravity/) | Antigravity CLI (`agy`) + Desktop | `plugin.json` + root `hooks.json` (`--host antigravity`) + `rules/AGENTS.md` + `assets/logo.svg`; MCP in `~/.gemini/config/mcp_config.json` (D33) |
| [`claude/`](claude/) | Claude Code | `.claude-plugin` manifest + `hooks/hooks.json` (incl. `mcp__rtok__.*`) + `scripts/`; MCP in `~/.claude.json` (D33) |
| [`cline/`](cline/) | Cline | file-per-event hook launcher (`--host cline`) |
| [`codebuddy/`](codebuddy/) | CodeBuddy Code + WorkBuddy | `.codebuddy-plugin` manifest + `hooks/hooks.json` (`--host codebuddy`); MCP in host file (D33) |
| [`codex/`](codex/) | Codex (CLI + app) | `.codex-plugin` manifest + `hooks/hooks.json` (`--host codex`) + marketplace; MCP in `config.toml` (D33) |
| [`commandcode/`](commandcode/) | Command Code | file-per-event hook launcher (`--host commandcode`) + `scripts/mcp.sh` (`--host commandcode`) |
| [`copilot/`](copilot/) | GitHub Copilot CLI | `plugin.json` + camelCase `hooks/hooks.json` (`--host copilot`); MCP in host file (D33) |
| [`cursor/`](cursor/) | Cursor | `.cursor-plugin/plugin.json` + `hooks/hooks.json` (`--host cursor`); MCP in `~/.cursor/mcp.json` (D33) |
| [`devin/`](devin/) | Devin (CLI + Desktop) | `.devin-plugin` manifest + root `hooks.json` (`--host devin`) + `.mcp.json` (`--host devin`) |
| [`gemini/`](gemini/) | Gemini CLI | `gemini-extension.json` (`--host gemini`) + `hooks/hooks.json` (`--host gemini`) |
| [`grok/`](grok/) | Grok Build | `.grok-plugin` manifest + `hooks/hooks.json` (`--host grok`); MCP in host file (D33) |
| [`kimi/`](kimi/) | Kimi Code | `kimi.plugin.json` (`--host kimi`); MCP in host file (D33) |
| [`opencode/`](opencode/) | OpenCode (+ Kilo) | `rtok.ts` plugin (bash rewrite, guard, filter, compaction; fail-open when `rtok` missing) |
| [`pi/`](pi/) | pi (+ oh my pi) | `extensions/rtok.ts` (bash rewrite, guard, filter, compaction, optional tools) |
| [`qwen/`](qwen/) | Qwen Code | `qwen-extension.json` + `hooks/hooks.json` (`--host qwen`); MCP in `settings.json` (D33) |
| [`zcode/`](zcode/) | ZCode | `.zcode-plugin` manifest + `hooks/hooks.json` + `scripts/hook.sh` (`--host zcode`); MCP in host file (D33) |

## Further reading

- [`AGENTS.md`](AGENTS.md) — rules for agents working in this tree
- [`docs/agents.md`](../docs/agents.md) — host install & sessions guide
