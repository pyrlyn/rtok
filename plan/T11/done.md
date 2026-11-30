# T11. Done

Second bug review of the Kotlin port. Read-only reviewers went over the parts T7 skipped (the three
web modules, the TUI key and row files, the model pages, the PDF report and the bench suite), the
diff of #289, and the core again (store, sys, config, tasks, worktree, MCP, proxy, demon, plugins,
agents, doctor, graph, CLI). Every finding was re-read against the code before it was fixed. Each fix
is one `T11:` commit. Each has a regression test, except where only a browser, a live LSP server or a
signal could show the bug: the sparkline, the compare box, the depth clamp, the LSP close and the
EINTR retry.

## Fixed

- **TUI input and drawing**
  - An escape sequence or UTF-8 character split across two terminal reads is kept whole. Before,
    it decoded as Esc plus stray keys.
  - Overwriting half of a wide character blanks its other half.
  - Combining marks stay in their base character's cell instead of taking a cell of their own.
  - The expand pane stops scrolling at its last line, and a filter pulls the offset back.
- **Web**
  - A shared snapshot build finishes and reaches the other sockets when the socket that started it
    closes.
  - The HTTP server reads a request body before it takes its lock, so a client stalled mid-body no
    longer holds up every other request.
  - The live calls poller hands its role back when a subscribe or the poll loop fails. Before, one
    failure froze the feed for every later socket.
  - A page's `set` writes the file given to `rtok web --config`, and the reload keeps `--host` and
    `--port`.
  - The overview's calls sparkline has a height again; it drew at zero height.
  - The graph page's compare box keeps what was typed when the page re-renders.
  - A negative drill `limit` from the page draws nothing instead of failing the request.
- **Processes**
  - Finished detached children are reaped instead of staying zombies.
  - `StreamedChild.kill` and `demon supervise` stop draining after a bounded time when a grandchild
    still holds the child's pipes. Before, `demon stop` or a restart could wait forever.
  - An LSP server that exits right after `initialize` is closed, so its child and stderr directory
    no longer leak.
  - `rtok mcp` and `rtok mcp wrap` retry a stdin read a signal interrupted, instead of reading it as
    the client hanging up.
- **Files and config**
  - `createNewBytes` fails, and removes the file, when the final flush fails, for example on a full
    disk.
  - `config set` keeps the file mode of the config it replaces, so an owner-only file stays
    owner-only.
- **Worktree clean**: a `CACHEDIR.TAG` at the top of a worktree no longer marks the whole checkout as
  a cache to delete.
- **Command output**: a big diff keeps a hunk line that looks like a file header (`--- old`) in the
  detailed files.
- **Tasks**: a claim or release on the `plan` layout writes the status and the agent in one write.
  Before, a claim failed with "an in-progress task needs an agent".
- **Doctor**: a hook that starts with `exec`, `eval`, `builtin` or `time` is not reported as a broken
  hook. Before, `doctor --fix` would remove it.
- **Graph tools**: a `depth` above `Int.MAX_VALUE` is clamped instead of wrapping to 0 or a negative
  depth.

## Not fixed

Product decisions for the creator:

- `doctor` duplicate-MCP removal also drops copies that are not identical.
- The Aider proxy env overwrites a base URL the user set.
- Skill copies overwrite skills the user edited.
- Codex config: a foreign table with the same name is replaced.

Kept for parity with the Rust goldens:

- `ps aux`: when the program is not an absolute path, the summary names the command's last argument
  instead of the program (`node server.js --port 80` shows `80`). Reading the `COMMAND` column breaks
  the `ps_aux` golden fixture, whose header does not line up with its rows.
- Smaller formatter gaps: `kubectl get` columns, `docker ps`, JSON rules that drop `[]` and `null`,
  and the globset dot rule.

Not confirmed, or not worth a change without a reproducer:

- A `match?` regex the Kotlin engine cannot compile fails the whole file's tags. No bundled query
  is known to hit it.
- `plan/.claim.lock` is not ignored, so `worktree finish` (`git add -A`) could commit it. It has
  never shown up in a commit.
- Also not changed: `HostJson` replacing a value of the wrong shape with `{}`, a CRLF duplicate key
  in `YamlKeyLine`, the temp-file mode window in `Backup.writeAtomic`, escaped quotes in dotenv
  values, `tomlLayer` reading any I/O error as a missing file, `Finish.openPr --fill-first` titles,
  and `Review.kt` quoted paths.
- Still open from T7's list: demon pid reuse (B3), unbounded inbound WebSocket frames, MCP reap
  escalation, and the `ReadFs` cap.

The T7 items that already wait on the creator were left alone: doctor starting MCP servers, the
process-wide SIGPIPE ignore, the `bench check` timeout, `plugins.inject` scoping, the MCP edit-tool
allowlist and guard parity.

## How it was checked

- The snapshot, HTTP lock and plan-claim tests were seen to fail on the code before their fix.
- `./gradlew macosArm64Test cliTest e2eTest` passes on the branch head.
