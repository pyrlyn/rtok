# rtok

When the `rtok` MCP server is available, prefer its token-saving tools for exploration and recall:

- Use `rtok` `read` (`mode: "map"` or `"signatures"` first, then `"lines"` with a range) instead of dumping large files repeatedly.
- Use `rtok` `search`, `tree`, `outline`, `symbol`, and `callers` for repository navigation.
- When command output is shortened with an archive id, retrieve only the needed slice with `rtok` `expand` instead of re-running the command.
- Keep `rtok` hooks enabled so `run_command` automatically routes through `rtok run` and duplicate file reads are caught before spending tokens.
