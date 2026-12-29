---
title: "Cmd plugin"
tags:
  - rtok
  - module
---

# Cmd plugin

Code: `rtok/src/nativeMain/kotlin/rtok/plugins/cmd/`.

## How it works
1. **Rewrite** (`Hook.kt`, `CmdPlugin.preTool`): a Bash `PreToolUse` command becomes
   `<leading cd hops> <absolute path of this rtok> run [--agent <id>] -- '<cmd>'`. It is left alone for:
   `never_wrap` stems (`rtok`, `sudo`), heredocs, background `&`, interactive `-i`/`--interactive`
   (per-stem table), commands that change shell state (`cd`, `export`, `source`, bare `A=1`, …), and
   any git command from a sub-agent or in a linked worktree. The absolute path means the shell needs no `rtok` on `PATH`; when
   the path cannot be run, the command stays unwrapped.
2. **Run** (`Run.kt`): `rtok run` runs the command in the configured shell (config, then a POSIX
   `$SHELL`, then `/bin/sh`; on Windows `%ComSpec%`, and an MSYS `$SHELL` such as `/usr/bin/bash` is
   looked up by name on `PATH`), with stderr merged into stdout. Capture stops at 32 MiB and a notice is
   appended. The command's exit code is kept.
3. **Filter** (`Formatters.compress`): dedicated formatters (cargo, git, gh, pytest, python tracebacks,
   jest/vitest, go test, tree, docker/podman/kubectl/ps/df/sqlite3 tables, wc, mise, shell loops,
   terraform plan, xcodebuild, rust_trace, yarn warnings) or the
   TOML rule engine (`Rules.kt`, builtin `rules/default.toml` plus `~/.rtok/rules.toml` and `rules.d/`).
   Wrappers (`mise exec`, `just`, `uv run`, env assignments) are peeled when the inner command is
   visible. A mixed chain uses the `[script]` rule.
4. **Emit** (`emitFilteredTo`): output that is identical to an earlier one in the same agent window becomes
   a dedup pointer. A bounded read, a body that is tiny or not shorter, and `rtok expand` output print raw.
   Otherwise the original is archived and `[rtok <id> · N lines]` is appended when anything was dropped.
   Each run records one `cmd` measurement row, estimated on the host-visible prefix (30 000 chars).
5. **`rtok filter <cmd>`** (`Filter.kt`) does the same for text on stdin.

## CLI
- `rtok run [--agent ID] [--no-ref] -- <cmd…>`: runs the command and exits with its code.
- `rtok filter [--cmd CMD] [--archive [--exit N]] [--no-ref] < text`: filters stdin. `--cmd` defaults to `[filter] cmd`; `--archive` archives and records like `run`.

## Enable / disable
- `[plugins.cmd] enabled = false` turns the plugin off; `rewrite = false` keeps `rtok run` but stops the
  PreToolUse rewrite.
- `trailer`, `trailer_min_lines`, `fail_tail_lines`, `shell`, `rules`, `rules_dir`, `never_wrap`,
  `interactive_stems` are the config keys for this plugin.
- `rtok config validate` checks the rule files (wired in `main` through `Rules.installValidateCheck`).

## Test
`./gradlew --no-daemon :rtok:macosArm64Test --tests 'rtok.plugins.cmd.*'`. The golden tests read
`rtok/src/commonTest/fixtures/cmd_golden/*.in|.out`.
`TokenSavingsTest` runs the same fixtures through `emitFilteredTo`, so the trailer and the fallbacks count:
at least 70% saved overall (73% measured over 102 fixtures), no fixture larger than its raw output, each
ledger row equal to what was printed, every pointer backed by the archive. `TokenSavingsE2eSpec` checks
the real binary up to `report --ai`.

`Plans.kt` formats four families that `rtok discover` left uncovered and that already have a golden
fixture (nothing was invented): `terraform` plan (refresh count, change headers, one attribute line,
the `Plan:` line), `xcodebuild` (compile count, errors, the build result), `rust_trace` (ranges of
`ok N` around the panic), and `yarn` (a run of three or more warnings that share a peer-dependency
suffix). `DiscoverTest.ranksUncoveredFamiliesByOutputTokens` now expects `ping` and `du` only.
Golden fixtures, bytes (`rtok/src/commonTest/fixtures/cmd_golden`), before = the rule engine's output on `main`:

| Fixture | Input | Before | After |
| --- | --- | --- | --- |
| `terraform_plan` | 3,239 | 830 | 441 |
| `xcodebuild_build` | 8,148 | 807 | 539 |
| `rust_trace` | 526 | 321 | 251 |
| `yarn_install` | 3,874 | 3,185 | 423 |
| total | 15,787 | 5,143 | 1,654 (-68% vs before) |

There is no per-formatter switch: `[plugins.cmd] enabled = false` (or `rewrite = false`, then run the
command without `rtok run`) is the off switch, as for the other formatters. Test:
`./gradlew :rtok:macosArm64Test --tests rtok.plugins.cmd.FormattersTest --tests rtok.measure.DiscoverTest`
(Linux: `linuxX64Test` with `-Prtok.allTargets=true`).

## Limitations
- `terraform`: attribute lines without `->` (new values on create) are dropped, changed attributes are
  deduplicated across resources, and `-/+` replace lines are not kept (the `# … must be replaced` header and
  the `Plan:` line are). `yarn`: a collapsed run names the peer dependency, not each package that wants it.
  `rust_trace` is the golden fixture's own command stem.
- `cat <code file>` uses the `[cat]` rule instead of a tree-sitter outline, and the re-read delta for
  `cat` is skipped.
- Windows-only paths (cmd.exe raw args, PowerShell runs) are unit-tested as pure functions; Windows CI
  checks only a plain `rtok run -- echo` on the built `rtok.exe`.
- The spinner is a simple stderr spinner drawn from the capture loop; parsed progress bars are not
  drawn.
