---
title: "Project root & --since (rtok.config)"
tags:
  - rtok
  - reference
---

# Project root & `--since` (`rtok.config`)

**How it works.** `ProjectRoot.find(cwd)` walks up to the first `.git`: a directory → main checkout;
a `gitdir:` file → linked worktree (main resolved via `commondir`) or submodule (its own project).
`contain(root, path)` resolves the deepest existing ancestor with realpath and refuses anything that
lands outside `root` (symlink escapes included). `parseSince` accepts `<n>`, `<n>d`, `<n>h`.
**Enable / disable.** Always on; used by the commands that need a project root or a `--since` window.
**Test.** `./gradlew :rtok-config:macosArm64Test`.
