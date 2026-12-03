# Memory plugin

Notes are recalled by title without an LLM extraction step.

## How it works
- **SessionStart**: a capped title index (`<id> <title> (<n>t body)`), pinned first, then by retention score. Bodies stay out; `mem_get` fetches one.
- **UserPromptSubmit**: `remember: <text>` saves a `user` note. Otherwise prompt recall searches notes (FTS5, or the stored hybrid vectors when `[plugins.memory.embed] enabled + hybrid`), re-ranks notes linked to files the session read (RRF), adds up to two notes linked to files the prompt names, and appends up to two observation lines. An unchanged index is not injected twice.
- **PostToolUse**: one scrubbed observation per tool call (≤ 400 chars, secrets redacted by `Scrub.kt`). No measurement row (T927).
- **SubagentStart**: the spawn brief (`Handoff.kt`): files read or edited, their enclosing symbol ranges when the graph index has them, archive pointers.
- **PreCompact**: `compactContext` (title index + this session's observations).
- `mem_save` goes through the admission gate (`Admit.kt`: too short, or a trigram-Jaccard duplicate).

## CLI
`rtok memory import|export|extract|retire|forget|pin|unpin|history|revise|sync`. `sync` writes a managed block into CLAUDE.md / AGENTS.md with a per-file hand-edit guard and a `.backup_configs/` copy (`rtok-agent-sdk` Backup.kt).

## Enable / disable
`[plugins.memory] enabled` (default on). Knobs: `recall_titles`, `recall_tokens`, `prompt_recall` (0 = off), `admit`, `admit_min_chars`, `admit_similarity`, `forget_after_days`, `spawn_brief`, `handoff`, `sync_tokens`, `[plugins.memory.extract]` (off by default; runs the configured `command`).

`[plugins.memory.embed] enabled` stays false. `hybrid` stays true, so once embeddings are on, `mem_search` and prompt recall use RRF of FTS5 and KNN (`rtok-store` `Embed.kt`). `provider = "local"` (the default) embeds with the offline hash. `provider = "http"` posts to `{url}/embeddings` (OpenAI shape: `{"model","input"}` in, `data[0].embedding` out) through the existing Ktor client (`libs/http`, `libs/http-ktor`). No new C library: Linux keeps libcurl via that client (`docs/c-code.md`), macOS keeps the Darwin engine. A text longer than `max_chars` (8000), a non-2xx response, or a vector whose length is not `dimensions` returns null and the search stays FTS5. `api_key_env` names the env var for `Authorization: Bearer`; empty sends no key.

```toml
[plugins.memory.embed]
enabled = true
provider = "http"
url = "http://127.0.0.1:11434/v1"
model = "nomic-embed-text"
dimensions = 768
```

`HttpEmbedTest` covers the URL, the local default, a 3-float vector, a note over `max_chars`, and a wrong-length vector. `./gradlew :rtok:macosArm64Test --tests rtok.plugins.memory.HttpEmbedTest` (Linux: `linuxX64Test` with `-Prtok.allTargets=true`). Turn it off with `enabled = false` or `provider = "local"`.

## Test
`./gradlew :rtok:macosArm64Test --tests 'rtok.plugins.memory.*'` (126 tests).

## Limitations
- `memory status` is not implemented yet.
- `sync --dry-run` prints the unified diff; the `--stat` view and totals line are not implemented yet.
- Lines print plain (no TTY styling yet).
- The MCP tools are declared; dispatch lands with `rtok mcp`.
- The handoff test with indexed symbol ranges waits for graph (tree-sitter) symbol ranges.
- `provider = "http"` makes one blocking request per saved note and per search query (10 s connect, 30 s
  request timeout), with no batching, retry or cache. The endpoint receives the note text, so point it at a
  local server (for example Ollama) unless the notes may leave the machine.
- The vector length must equal `dimensions`; a model that returns another length is ignored and search stays FTS5.
