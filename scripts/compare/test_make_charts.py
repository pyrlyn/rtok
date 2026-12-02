#!/usr/bin/env python3
"""Checks: one pair chart per page, every Markdown image exists, determinism.

Run from the repo root or as `python3 scripts/compare/test_make_charts.py`.
Does not need tiktoken. Does not write into docs/compare/ unless --write is
passed; the determinism check uses a temporary directory.
"""
from __future__ import annotations

import argparse
import filecmp
import hashlib
import re
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))

from generate_pages import load_tools  # noqa: E402
from make_charts import KIND_MEASURED, KIND_NOT_MEASURED, build_all, chart_stem  # noqa: E402

DEFAULT_ROOT = HERE.parents[1]
IMAGE_RE = re.compile(r"!\[[^\]]*\]\((charts/rtok-vs-([^.)]+)\.png)\)")


class ChartContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.root = Path(getattr(cls, "root_override", DEFAULT_ROOT)).resolve()
        cls.pages = sorted((cls.root / "docs" / "compare").glob("rtok_vs_*.md"))
        cls.tools = load_tools(HERE / "data")
        cls.ids = [t["id"] for t in cls.tools]

    def test_one_page_per_tool(self) -> None:
        page_ids = [p.stem[len("rtok_vs_") :] for p in self.pages]
        self.assertEqual(sorted(page_ids), sorted(self.ids))
        self.assertEqual(len(self.pages), 47)

    def test_every_page_embeds_its_chart(self) -> None:
        charts_dir = self.root / "docs" / "compare" / "charts"
        for page in self.pages:
            text = page.read_text(encoding="utf-8")
            tool_id = page.stem[len("rtok_vs_") :]
            matches = IMAGE_RE.findall(text)
            self.assertTrue(matches, f"{page.name} has no pair-chart image link")
            stems = [stem for _path, stem in matches]
            self.assertIn(tool_id, stems, f"{page.name} does not embed rtok-vs-{tool_id}.png")
            for rel, stem in matches:
                target = self.root / "docs" / "compare" / rel
                self.assertTrue(target.is_file(), f"{page.name} links missing {rel}")
                svg = charts_dir / f"rtok-vs-{stem}.svg"
                self.assertTrue(svg.is_file(), f"missing SVG sibling {svg.name}")

    def test_chart_files_exist_for_every_tool(self) -> None:
        charts_dir = self.root / "docs" / "compare" / "charts"
        for tool_id in self.ids:
            stem = chart_stem(tool_id)
            for suffix in (".png", ".svg"):
                path = charts_dir / f"{stem}{suffix}"
                self.assertTrue(path.is_file(), f"missing {path.relative_to(self.root)}")
                self.assertGreater(path.stat().st_size, 32)

    def test_determinism_temp_rebuild(self) -> None:
        """Two builds into a fresh tree must produce identical SVG and PNG bytes."""
        with tempfile.TemporaryDirectory(prefix="rtok-charts-") as td:
            first = Path(td) / "a"
            second = Path(td) / "b"
            for dest in (first, second):
                (dest / "docs" / "compare").mkdir(parents=True)
                shutil.copytree(
                    self.root / "docs" / "compare" / "results",
                    dest / "docs" / "compare" / "results",
                )
            w1 = build_all(first)
            w2 = build_all(second)
            self.assertEqual(len(w1), len(self.ids))
            self.assertEqual([(i, k) for i, k, _s, _p in w1], [(i, k) for i, k, _s, _p in w2])
            kinds = {k for _i, k, _s, _p in w1}
            self.assertEqual(kinds, {KIND_MEASURED, KIND_NOT_MEASURED})
            for (_i, _k, svg1, png1), (_j, _kk, svg2, png2) in zip(w1, w2):
                self.assertTrue(filecmp.cmp(svg1, svg2, shallow=False), f"SVG differs: {svg1.name}")
                self.assertTrue(filecmp.cmp(png1, png2, shallow=False), f"PNG differs: {png1.name}")
                # No PNG tIME / tEXt chunks.
                data = png1.read_bytes()
                self.assertTrue(data.startswith(b"\x89PNG\r\n\x1a\n"))
                self.assertNotIn(b"tIME", data)
                self.assertEqual(
                    hashlib.sha256(svg1.read_bytes()).digest(),
                    hashlib.sha256(svg2.read_bytes()).digest(),
                )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=DEFAULT_ROOT)
    args, rest = parser.parse_known_args(argv)
    ChartContractTests.root_override = args.root.resolve()
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(ChartContractTests)
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    return 0 if result.wasSuccessful() else 1


if __name__ == "__main__":
    sys.exit(main())
