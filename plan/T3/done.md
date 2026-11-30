# T3. Docs and plan layout: done

PR: https://github.com/pyrlyn/rtok/pull/254

- `README.md`: the TUI and web UI are described as they are (docs/web.md).
- #242 to #249 were confirmed in `git log`; the remaining open items moved to the new `roadmap.md`.
- `toolchain.md` moved to the root with `git mv`; links in README, `mise.toml`, `build.gradle.kts` and `gradle.properties` fixed.
- Added `plan/README.md`, `plan/T3/`, `roadmap.md`, `ideas.md` (I-1 to I-6, I-9, I-10 marked promoted) and the higher-level `AGENTS.md` rule.

Checked: `git grep 'docs/toolchain'` finds nothing outside `ideas.md`. Docs only, so no test run.

The extra ticks for #242 to #245 and #247 go beyond the three PRs named in the task; their commit messages match the items.
