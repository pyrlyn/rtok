#!/usr/bin/env python3
"""One-command compare pipeline: run benches, then draw one chart per tool, then generate every rtok_vs_*.md and index.md.

From the repository root:

    python3 scripts/compare/run_all.py

Add --skip-bench to redraw charts and regenerate pages from the committed
(or previously written) docs/compare/results/ without re-invoking tools. Add --date to override the
frontmatter date (default 2026-12-02).
"""
from __future__ import annotations

import argparse
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))

from const import DATE_DEFAULT  # noqa: E402


def run_script(script: Path, args: list[str]) -> int:
    cmd = [sys.executable, str(script), *args]
    print("+", " ".join(cmd), flush=True)
    p = subprocess.run(cmd)
    return p.returncode


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=HERE.parents[1], help="Repo root")
    parser.add_argument("--date", default=DATE_DEFAULT, help="Frontmatter date (default 2026-12-02)")
    parser.add_argument("--skip-bench", action="store_true", help="Only generate pages from existing results")
    parser.add_argument("--force-fetch", action="store_true", help="Re-download the pinned corpus")
    parser.add_argument(
        "--suites",
        default=None,
        help="Passed to run_bench.py (default: shell,json,outline,pack,graph)",
    )
    args = parser.parse_args(argv)

    root = args.root.resolve()
    bench = HERE / "run_bench.py"
    charts = HERE / "make_charts.py"
    gen = HERE / "generate_pages.py"

    if not args.skip_bench:
        bench_args = ["--root", str(root)]
        if args.force_fetch:
            bench_args.append("--force-fetch")
        if args.suites:
            bench_args.extend(["--suites", args.suites])
        rc = run_script(bench, bench_args)
        if rc != 0:
            print("run_bench.py failed; not generating pages from a partial run.", file=sys.stderr)
            return rc

    # Charts run under --skip-bench too: pages always embed a freshly written pair chart.
    rc = run_script(charts, ["--root", str(root)])
    if rc != 0:
        return rc

    rc = run_script(gen, ["--root", str(root), "--date", args.date])
    if rc != 0:
        return rc
    print("done: docs/compare/charts/rtok-vs-<id>.{svg,png}, docs/compare/rtok_vs_*.md, index.md", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
