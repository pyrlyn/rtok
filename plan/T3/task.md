---
status: in progress
priority: P1
complexity: 2
readiness: 80%
agent: Claude Code / claude-sonnet-5-5
---

# T3. Docs and plan layout

The docs drifted from the code: `README.md` said the TUI and web UI were excluded, fixed bugs were still listed as open, and the repo lacked the workspace project layout (`plan/`, `roadmap.md`, `ideas.md`, `toolchain.md` in the root).

Done means:

- `README.md` describes the TUI and web UI as they are.
- Open work lives in `roadmap.md` and `plan/`.
- `roadmap.md`, `ideas.md` and `plan/README.md` exist; `toolchain.md` sits in the root and every link to it works.
- `AGENTS.md` carries the rule to follow a higher-level `AGENTS.md` or `CLAUDE.md`.

Check: `git grep -n 'docs/toolchain'` prints nothing.

## Execution plan

1. Create `plan/README.md` and this task.
2. Fix the `README.md` TUI and web UI statement.
3. Move the open items to `roadmap.md`.
4. `git mv docs/toolchain.md toolchain.md` and fix the links.
5. Add `ideas.md` with the promoted ideas marked; check the `AGENTS.md` rule.
6. Write `done.md` and open the PR.
