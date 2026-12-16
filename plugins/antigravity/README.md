# rtok Antigravity plugin

One plugin directory for both Antigravity surfaces — Antigravity CLI (`agy`) and Antigravity Desktop / IDE
share `~/.gemini/config/`:

- `~/.gemini/config/plugins/rtok` — this plugin (`hooks.json`, `scripts/hook.sh`, `rules/AGENTS.md`).
- `~/.gemini/config/mcp_config.json` — `mcpServers.rtok` → `<abs rtok> mcp --host antigravity` (D33: registered outside the plugin so Antigravity exposes one `rtok` server instead of a second namespaced `rtok_rtok` instance).
- `~/.gemini/config/skills/` — shipped `rtok` skills.

## Install

Recommended (wires plugin, MCP, and skills together, and strips duplicate standalone hooks from `~/.gemini/config/hooks.json` per D21):

```sh
rtok agents install antigravity --yes
```

Standalone via Antigravity CLI:

```sh
agy plugin install <path to this folder>
agy mcp add rtok -- rtok mcp --host antigravity
```

`rtok` must be installed (`ketch install pyrlyn/rtok`). If `rtok` is missing, `scripts/hook.sh` fails open with `{}` and emits a single install note on `SessionStart`.

## Files

- `plugin.json` — Antigravity plugin manifest (validated with `agy plugin validate --strict`).
- `hooks.json` — root hook table (`"rtok"` group: `PreToolUse`, `PostToolUse`, `SessionStart`, `PreInvocation`, `Stop`).
- `scripts/hook.sh` — fail-open launcher resolving `rtok-hook` / `rtok` and passing `--host antigravity`.
- `rules/AGENTS.md` — concise guidance on using rtok's MCP tools and `expand`.
- `assets/logo.svg` — plugin icon.

## Docs

- Antigravity customization & plugin format (`plugin.json`, `hooks.json`, `rules/`, `mcp_config.json`, `skills/`): https://antigravity.google/docs/plugins/
- Antigravity MCP (`~/.gemini/config/mcp_config.json`): https://antigravity.google/docs/mcp/
- Antigravity hooks (`PreToolUse` `overwrite`/`decision`, `SessionStart`/`PreInvocation` `injectSteps`, `PostToolUse`, `Stop`): https://antigravity.google/docs/hooks/
- All host plugins: [`../README.md`](../README.md)
