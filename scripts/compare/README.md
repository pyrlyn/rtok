# rtok compare pipeline

Reproduce the 2026-12-02 token-economy comparison of official Kotlin
[rtok 0.19.0-pre.1](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)
against analog tools, then regenerate every `docs/compare/rtok_vs_<tool>.md`
page and `docs/compare/index.md`.

Language of this tree is English only.

## One-command run

From the repository root:

```bash
python3 scripts/compare/run_all.py
```

This fetches (or reuses) the pinned corpus, runs the benches it can run,
writes `docs/compare/results/`, draws one `docs/compare/charts/rtok-vs-<id>.svg` per tool (and the five
summary SVGs) and overwrites the Markdown pages deterministically. Charts are
SVG only; there is no PNG output. There are no append-only result files: a rerun replaces
the same paths, and a shorter tool list cannot leave a stale `rtok_vs_*.md`.

Redraw charts and regenerate pages only, using the results already in the tree:

```bash
python3 scripts/compare/run_all.py --skip-bench
```

Override the frontmatter date (default `2026-12-02`):

```bash
python3 scripts/compare/run_all.py --skip-bench --date 2026-12-15
```

Or run the steps separately:

```bash
python3 scripts/compare/run_bench.py
python3 scripts/compare/make_charts.py
python3 scripts/compare/generate_pages.py
```

`make_charts.py` also runs under `--skip-bench`. It writes a deterministic SVG
for every tool and for the five summary charts (stdlib only). The visual
style is a verbatim mirror of [pyrlyn/benchcharts](https://github.com/pyrlyn/benchcharts)
pyrlyn-charts 0.1.0 (`src/pyrlyn_charts/theme.py` and the card/bar/legend
geometry in `svg.py` / `chart.py` / `bars.py`, commit
`185ae4578c3ce4db594e1494c71e60ecb1d8e8eb`). Tokens are inlined so this
pipeline does not require that package when copied into pyrlyn/rtok.

Measured tools get a raw vs rtok vs competitor bar chart with accent ratio
badges vs the raw baseline. Tools that were not measured get a rtok RAW
before/after chart with the competitor slot a dashed bar labelled
`not measured`, in the same bar geometry. Pages and `index.md` embed the
`.svg` files only.

Check charts and determinism:

```bash
python3 scripts/compare/test_make_charts.py
```

## What is pinned

| Item | Value |
| --- | --- |
| rtok | Kotlin CLI **0.19.0-pre.1** ([release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1)) |
| Corpus | rust rtok at `12ebeb972e2bea88bec939a9ca9b436db884de13` from [pyrlyn-archive/rtok-experimental](https://github.com/pyrlyn-archive/rtok-experimental/tree/12ebeb972e2bea88bec939a9ca9b436db884de13) |
| Seed | `1414` (JSON fixtures and dirty worktree / `app.log`, same as rust bench/c14) |
| Tokenizer | tiktoken `o200k_base` |

Research background only (not this campaign's token counts):
[research.md @ 33bcb6f](https://github.com/pyrlyn-archive/rtok-experimental/blob/33bcb6f2996b862afeb1abc1c86c9ea723030266/research.md),
[c14 @ a031611](https://github.com/pyrlyn-archive/rtok-experimental/tree/a03161182d66d448bd56927c5a550625d36f86c8/bench/c14).

MemOS, TokenEconomizer, and ponytail are skipped by owner: no pages, no
measurements, no carry-over. They are listed in `docs/compare/index.md`.

## Dependencies

Required:

- Python 3.10 or newer
- [`tiktoken`](https://pypi.org/project/tiktoken/) (for `o200k_base`; this is
  the existing tokenizer of the campaign, not a new library)
- `git` (preferred corpus fetch) or network access to the GitHub tarball
- The rtok 0.19.0-pre.1 CLI on `PATH`

Create a virtualenv and install tiktoken:

```bash
python3 -m venv .compare-venv
.compare-venv/bin/pip install tiktoken
export PATH="$PWD/.compare-venv/bin:$PATH"
```

Put the rtok binary on `PATH`. Download the published Linux or macOS build
from the [v0.19.0-pre.1 release](https://github.com/pyrlyn/rtok/releases/tag/v0.19.0-pre.1).
There is no mise package for rtok as of this campaign; install the release
binary (or your own build) yourself.

Optional competitor CLIs, with the versions used on 2026-12-02 when the tool
was actually run. Install via [mise](https://mise.jdx.dev/) when the tool is
packaged there; otherwise use the project's documented install. Do not invent
a version if the CLI does not print one.

| Tool | Version in this campaign | Typical install |
| --- | --- | --- |
| rtok | 0.19.0-pre.1 | release binary, then `export PATH` |
| sqz | 2.2.0 | project's documented install (crates.io `sqz` 0.1.0 has no binaries) |
| rtk | 1.3.0 | project's documented install |
| toon | 4.4.0 | npm / mise node + the TOON CLI |
| atlas | 0.2.1-alpha | project's documented install |
| repomix | 1.19.0 | `mise exec -- npm i -g repomix` (or npm/pnpm) |
| code2prompt | 4.2.0 | project's documented install |
| files-to-prompt | 0.6 | `pip install files-to-prompt` or uv/pipx |
| gitingest | not printed by the CLI | project's documented install |
| universal-ctags | 5.9.0 | `mise install ctags` if packaged, else distro/`universal-ctags` |
| headroom | 0.45.0 | `pip install` the published wheel; used as the `compress()` library |
| caveman | bin-v5.1.0 | project's documented install |
| codebase-memory-mcp | 0.12.1 | project's documented install (index is slow; wall time needs `/usr/bin/time`) |
| engram | 3.7.2 | project's documented linux amd64 (or other) release binary |

`run_bench.py` records whatever `--version` (or import) each tool reports into
`docs/compare/results/versions.json`. If a tool is missing, the suite either
leaves the committed JSONL in place or writes an explicit error / not-measured
reason. It never fills tokens with a guess.

Python packages beyond tiktoken are not required for benches or for charts.
`scripts/compare/make_charts.py` writes SVG only (transparent background, no
clocks, no `prefers-color-scheme`). Pair charts `rtok-vs-<id>.svg` and the
five summary SVGs are overwritten on each run. Leftover `.png` files in
`docs/compare/charts/` are deleted if present.

## Layout

```
scripts/compare/README.md           this how-to
scripts/compare/run_all.py          one-command wrapper
scripts/compare/run_bench.py        fetch corpus, run tools, write results
scripts/compare/make_charts.py      results + tool data → one SVG per tool + summary SVGs
scripts/compare/generate_pages.py   results + tool data → Markdown
scripts/compare/test_make_charts.py one chart per page + byte-identical rerun
scripts/compare/const.py            pins and archive URLs
scripts/compare/fixtures.py         seed 1414 worktree + JSON fixtures
scripts/compare/data/surfaces.json  canonical rtok RAW totals
scripts/compare/data/tools/<id>.json  per-tool metadata and better/worse prose
docs/compare/index.md
docs/compare/rtok_vs_<tool>.md
docs/compare/results/               JSON / JSONL from the campaign (overwritten on a suite rerun)
docs/compare/charts/                rtok-vs-<id>.svg plus summary SVGs (no PNG)
.compare-work/                      local corpus cache (do not commit)
```

Hand-written “where rtok is better / worse” prose lives in
`scripts/compare/data/tools/<id>.json`. Edit those files, then rerun
`generate_pages.py` (or `run_all.py --skip-bench`). Regenerating pages does
not strip the prose.

## Bench coverage in the runner

`run_bench.py` re-executes these suites when the binaries are on `PATH`:

- `shell` — 12 first-round cases: rtok, sqz, rtk
- `json` — five JSON fixtures: rtok, toon
- `outline` — `json_tree/mod.rs`: rtok, ctags
- `pack` — atlas / repomix / code2prompt / files-to-prompt / gitingest / ctags
- `graph` — rtok graph index + export / impact / review / dead

The 2026-12-02 campaign also measured headroom `compress()`, rtk extended
modes, caveman catalog shrink + engine, codebase-memory-mcp queries, and
engram memory. Those results are committed under `docs/compare/results/`
(`headroom.jsonl`, `rtk_extended.jsonl`, `caveman.jsonl`, `cbm_graph.jsonl`,
`memory.jsonl`) and are used by the generator. This runner does not re-invoke
those follow-up adapters; it records them as `not_rerun` in
`not_measured.json` if you only run the suites above. Do not delete those
JSONL files if you have not replaced them with a new honest run.

Tools that cannot be run offline on this corpus (gateways, hosted memory,
Docker-only c14 analogs, task/session products, and so on) are documented in
the per-tool data files as **not measured** plus a reason. The generator
still writes a full page with rtok RAW figures for the closest surface.

## Idempotence and honesty

- Result JSON/JSONL is written with `"w"` (truncate), never appended.
- `generate_pages.py` overwrites each `rtok_vs_<id>.md` and `index.md`, then
  deletes any `rtok_vs_*.md` whose tool id is no longer in the data directory.
- If a competitor is unavailable, the record is `not measured` plus a reason.
  No token count is invented. Rust rtok c14 numbers are not copied into
  primary tables.

## Work directory

Corpus fetch and the seeded worktree live in `.compare-work/` at the repo
root. Add that path to your ignore file if you do not want it committed.
