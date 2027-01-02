---
title: Remaining work
tags:
  - rtok
  - reference
---

# Remaining work

As of 2026-12-31, rtok 0.21.0 is the latest stable release on GitHub and Homebrew. The npm packages are not
published yet. The terminal UI runs on [Tessera](https://github.com/pyrlyn/tessera) on macOS, Linux and Windows.

This page is a map in priority order. The detail stays in the [plan cards](../plan/README.md) and in the
[roadmap](../roadmap.md); unapproved ideas are in [ideas](../ideas.md).

## P1: next

- [ ] **Finish npm publishing.** `npm i -g rtok` installs the current release. Done when the four packages are in
  the npm registry at the release version and the install command is back in the README.
  Source: [npm packages](npm.md), [#417](https://github.com/pyrlyn/rtok/pull/417).

## P2: planned

- [ ] **Finish the task board (T8).** `rtok task` works on a file-based board, with one API for the CLI and MCP and
  two-way sync with remote trackers. Done when the open cards are closed, in this order:
  - [ ] [T8.2](../plan/T8.2/task.md): CLI and MCP task API
  - [ ] [T8.9](../plan/T8.9/task.md): JSON-RPC
  - [ ] [T8.3](../plan/T8.3/task.md): sync engine and GitHub
  - [ ] [T8.4](../plan/T8.4/task.md) GitLab, [T8.5](../plan/T8.5/task.md) Linear, [T8.6](../plan/T8.6/task.md) Jira
  - [ ] [T8.7](../plan/T8.7/task.md): skills and docs

  Source: [T8](../plan/T8/task.md), [task board design](design/task-board.md).
- [ ] **Compare TUI screens with `tessera-snapshot`.** A changed screen fails its test and shows the difference,
  colours and cursor included; today the tests compare plain text. Done when the screen tests use
  `assertSnapshot` on all three systems.
  Source: [Screens.kt](../rtok/src/nativeTest/kotlin/rtok/tui/Screens.kt),
  [Tessera testing guide](https://github.com/pyrlyn/tessera/blob/main/docs/testing.md).
- [ ] **Use Tessera's widgets.** The TUI still draws its own blocks, tabs, tables and sparklines on Tessera's canvas.
  Done when `libs/tui` holds no widget that `tessera-widgets` provides.
  Source: [libs/tui](../libs/tui), [Web UI, dashboard and TUI](web.md).
- [x] **Close the Windows gaps.** Done when the duplicate-read guard understands drive paths and CI runs the full
  `:rtok` test suite on `mingwX64`.
  Source: [review notes](../plan/review/2026-12-27-review-notes.md), [roadmap](../roadmap.md).
- [ ] **Finish the test and docs backlog.** Every subcommand has a spec and an e2e case, every feature has a page,
  and skills are synced for all hosts. Done when the "Remaining work" list of the roadmap is empty.
  Source: [roadmap](../roadmap.md).

## P3: polish

- [x] **Fix the small defects from the December review and the Linux list.** Resolved in `#430` except the `/tmp`
  fallback tracked in [roadmap](../roadmap.md).
  Source: [review notes](../plan/review/2026-12-27-review-notes.md), [roadmap](../roadmap.md).
- [ ] **Decide on the detekt baselines and the `:rtok` module split.** Done when ideas I-2 and I-4 have plan cards or
  are dropped. Source: [ideas](../ideas.md).

## In progress

- [#417](https://github.com/pyrlyn/rtok/pull/417) (draft): restores the npm install command in the README; waits for
  the npm packages.
