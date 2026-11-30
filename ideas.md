# rtok ideas

Ideas the creator has not approved yet. Nothing here is a task: an idea moves to `roadmap.md`
or `plan/` only with the creator's approval.

Ideas here are about the rtok tree itself: build, tests, docs, layout, and product gaps.

## How to add an idea

One `I-N` row: the area, what is missing, and the evidence (a path, a commit or a command
output). No task, no Check, no branch.

## Open

An idea the creator approved keeps its row, marked **Promoted to T<n>**; the task lives in `plan/`.

### Build and CI

| Id | Area | Idea | Evidence |
|---|---|---|---|
| I-1 | CI | **Promoted to T1.** Add CI for every PR: macOS arm64 and Linux x86_64 jobs running `./gradlew macosArm64Test cliTest e2eTest` (Linux: the matching targets). Today every test run is local and manual, so Linux-only bugs are found by hand. | `gh api repos/pyrlyn/rtok/actions/workflows` returns `total_count: 0`; no `.github/` in the repo; an earlier review listed a missing Linux CI job and four Linux-only bugs. |
| I-2 | detekt | **Promoted to T5.** Keep detekt baselines shrink-only (fail when an entry is added), tune `MagicNumber` (tests ignored, named constants allowed), then cut the baseline file by file starting with the most complex files. | `rtok/detekt-baseline.xml` has 1199 entries: 681 `MagicNumber`, 213 `ReturnCount`, 90 `CyclomaticComplexMethod`, 73 `TooManyFunctions`. Largest files: `plugins/cmd/Rules.kt` 921 lines, `plugins/graph/Diff.kt` 844. |
| I-3 | binary size | **Promoted to T6.** Measure what the release binary is made of (tree-sitter grammars, bundled SQLite, the rest) and add a size budget check; consider making grammars optional. | `rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe` is 108,768,408 bytes; there were 34 grammars in `libs/treesitter-native`. |
| I-4 | modules | **Promoted to T4.** Split the `:rtok` module by area (`graph`, `agents`, `cmd`, `memory`, `proxy`) so incremental builds and `scripts/smart.py` affected runs touch less. Not the linking split already measured in `docs/experiments/binary-split.md`. | `:rtok` holds about 70k lines of non-test Kotlin; all other modules together about 25k. Any change in it makes the affected run test the whole app. |

### Shared code

| Id | Area | Idea | Evidence |
|---|---|---|---|
| I-5 | libs / pyrlyn-kit | **Promoted to T2.** Depend on `packages/pyrlyn-kit` through `includeBuild` (as with `pyrlyn-snapshot` and `pyrlyn-wasm`) and delete the copies in `libs/`. Land local fixes in pyrlyn-kit first where the copies diverged. | pyrlyn-kit's README says its modules started as this project's `libs/`. `diff -rq` of `src/`: `semver`, `yaml-aot`, `toml-aot` identical; `toml`, `http`, `db-room` differ. Fix #246 (ktoml escaped quotes) landed here only. |
| I-6 | CLI / fs | **Promoted to T2.** Compare `pyrlyn.kit:cli` (clap 4.6 semantics, completions, man pages) with the Clikt adapter and `cli/Spec.kt`, and `pyrlyn.kit:fs` with `rtok-sys` `Fs.kt`; adopt the kit modules where they cover rtok’s needs. | `packages/pyrlyn-kit/README.md` module table; see `cli/Mod.kt` + `CliktAdapter.kt` and `rtok-sys/nativeMain/Fs.kt`. |

### Docs and targets

| Id | Area | Idea | Evidence |
|---|---|---|---|
| I-7 | tests | **Withdrawn.** A second-implementation comparison harness is not needed now that this tree is rtok. | — |
| I-8 | docs | **Withdrawn.** The old per-file status table is no longer kept. | — |
| I-9 | docs | **Promoted to T3.** Bring `README.md` up to date: the TUI and web UI are no longer excluded, and fixed items were still listed as open. | Before T3, `README.md` said TUI and web UI were excluded, but `libs/tui` and `rtok-web*` modules exist; items fixed by #246, #248 and #249 were still listed as open. |
| I-10 | plan layout | **Promoted to T3.** Move open work into `roadmap.md` and `plan/<id>/task.md` folders, and move `docs/toolchain.md` to the project root, as the workspace layout requires. | Before T3 the repo root had no `plan/`, `roadmap.md` or `toolchain.md`. |
| I-11 | targets | Windows `mingwX64` target. Easier after I-5 and I-6: `pyrlyn.kit:fs` already supports Win32. | The Windows `mingwX64` target is absent. |
