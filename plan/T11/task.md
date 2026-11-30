---
status: in progress
priority: P1
complexity: 4
readiness: 100%
agent: Claude Code / claude-opus-5-5
---

# T11. Second bug review: the parts T7 left out and a fresh pass over the core

The creator asked for another review of the project: find bugs and fix them. T7 (#289) reviewed most
of the codebase a week earlier, and its report names what it did not read in depth: the three web
modules, the TUI key and row files, the model pages, the PDF report sections and the bench suite. It
also left a short list of smaller bugs for later.

Done means:

- The parts T7 skipped were read for bugs, and the core (store, sys, config, tasks, worktree, MCP,
  proxy, demon, plugins, agents, doctor, graph, CLI) got a second, independent pass.
- The diff of #289 itself was read for regressions.
- Every finding was re-read against the code before it was fixed; only confirmed bugs are fixed, each
  with a regression test where the code can be tested without a real host.
- Findings that need a product decision, and the ones T7 already handed to the creator, are not
  touched; new ones are listed in `done.md`.

## Execution plan

1. Review in units with read-only reviewers (no builds), five at a time: first the skipped parts and
   the #289 diff, then the core.
2. Verify every reported finding by reading the code; drop what is refuted, already known or a
   product decision.
3. Fix the confirmed bugs in small commits, one concern each, with tests.
4. Run the full suite, open the PR, write `done.md`.

Check: `./gradlew macosArm64Test cliTest e2eTest` passes on the PR head.
