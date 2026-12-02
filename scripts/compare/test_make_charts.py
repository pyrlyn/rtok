#!/usr/bin/env python3
"""Checks: one SVG per page, no PNG, style-token paints/fonts, determinism.

Run from the repo root or as `python3 scripts/compare/test_make_charts.py`.
Does not need tiktoken. The determinism check uses a temporary directory.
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
from make_charts import (  # noqa: E402
    FONT_MONO,
    FONT_SANS,
    KIND_MEASURED,
    KIND_NOT_MEASURED,
    STYLE_COLORS,
    STYLE_FONTS,
    SUMMARY_CHARTS,
    build_all,
    chart_stem,
)

DEFAULT_ROOT = HERE.parents[1]
IMAGE_RE = re.compile(r"!\[[^\]]*\]\((charts/[^)]+)\)")
PAINT_RE = re.compile(r'(?:fill|stroke)="([^"]*)"')
FONT_RE = re.compile(r'font-family="([^"]*)"')


class ChartContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.root = Path(getattr(cls, "root_override", DEFAULT_ROOT)).resolve()
        cls.compare = cls.root / "docs" / "compare"
        cls.charts = cls.compare / "charts"
        cls.pages = sorted(cls.compare.glob("rtok_vs_*.md"))
        cls.tools = load_tools(HERE / "data")
        cls.ids = [t["id"] for t in cls.tools]

    def test_one_page_per_tool(self) -> None:
        page_ids = [p.stem[len("rtok_vs_") :] for p in self.pages]
        self.assertEqual(sorted(page_ids), sorted(self.ids))
        self.assertEqual(len(self.pages), 47)

    def test_no_png_in_charts_or_markdown(self) -> None:
        pngs = list(self.charts.glob("*.png"))
        self.assertEqual(pngs, [], f"PNG files remain in charts/: {[p.name for p in pngs]}")
        for path in [self.compare / "index.md", *self.pages]:
            text = path.read_text(encoding="utf-8")
            self.assertNotIn(
                ".png",
                text,
                f"{path.relative_to(self.root)} still mentions .png",
            )

    def test_every_page_and_index_embed_svg(self) -> None:
        for page in self.pages:
            text = page.read_text(encoding="utf-8")
            tool_id = page.stem[len("rtok_vs_") :]
            matches = IMAGE_RE.findall(text)
            self.assertTrue(matches, f"{page.name} has no chart image link")
            rel = f"charts/{chart_stem(tool_id)}.svg"
            self.assertIn(rel, matches, f"{page.name} does not embed {rel}")
            for ref in matches:
                self.assertTrue(ref.endswith(".svg"), f"{page.name} links non-SVG {ref}")
                target = self.compare / ref
                self.assertTrue(target.is_file(), f"{page.name} links missing {ref}")
        index = (self.compare / "index.md").read_text(encoding="utf-8")
        for stem in SUMMARY_CHARTS:
            rel = f"charts/{stem}.svg"
            self.assertIn(rel, index, f"index.md does not embed {rel}")
            self.assertTrue((self.charts / f"{stem}.svg").is_file(), f"missing {rel}")

    def test_chart_svg_exists_for_every_tool(self) -> None:
        for tool_id in self.ids:
            path = self.charts / f"{chart_stem(tool_id)}.svg"
            self.assertTrue(path.is_file(), f"missing {path.relative_to(self.root)}")
            self.assertGreater(path.stat().st_size, 32)
            self.assertFalse((self.charts / f"{chart_stem(tool_id)}.png").exists())

    def test_svg_uses_only_style_token_colors_and_fonts(self) -> None:
        svgs = sorted(self.charts.glob("*.svg"))
        self.assertGreaterEqual(len(svgs), 47 + len(SUMMARY_CHARTS))
        allowed_paint = {c.lower() for c in STYLE_COLORS} | {"none"}
        allowed_fonts = set(STYLE_FONTS)
        for path in svgs:
            text = path.read_text(encoding="utf-8")
            self.assertNotIn("prefers-color-scheme", text)
            self.assertNotIn("<style", text)
            self.assertNotIn(".png", text)
            for raw in PAINT_RE.findall(text):
                val = raw.strip()
                self.assertIn(
                    val.lower(),
                    allowed_paint,
                    f"{path.name} uses non-token paint {raw!r}",
                )
            for fam in FONT_RE.findall(text):
                self.assertIn(
                    fam,
                    allowed_fonts,
                    f"{path.name} uses non-token font-family {fam!r}",
                )
            # Root font must be the mono stack (numbers and identifiers).
            self.assertIn(f'font-family="{FONT_MONO}"', text)
            self.assertIn(FONT_SANS, text)  # titles / captions

    def test_determinism_temp_rebuild(self) -> None:
        """Two builds into a fresh tree must produce identical SVG bytes."""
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
            self.assertEqual(len(w1), len(self.ids) + len(SUMMARY_CHARTS))
            self.assertEqual(
                [(i, k) for i, k, _s in w1],
                [(i, k) for i, k, _s in w2],
            )
            kinds = {k for _i, k, _s in w1}
            self.assertTrue({KIND_MEASURED, KIND_NOT_MEASURED, "summary"} <= kinds)
            for (_i, _k, svg1), (_j, _kk, svg2) in zip(w1, w2):
                self.assertTrue(svg1.suffix == ".svg")
                self.assertTrue(filecmp.cmp(svg1, svg2, shallow=False), f"SVG differs: {svg1.name}")
                self.assertEqual(
                    hashlib.sha256(svg1.read_bytes()).digest(),
                    hashlib.sha256(svg2.read_bytes()).digest(),
                )
            # No PNG produced in either tree.
            self.assertEqual(list((first / "docs" / "compare" / "charts").glob("*.png")), [])
            self.assertEqual(list((second / "docs" / "compare" / "charts").glob("*.png")), [])


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=DEFAULT_ROOT)
    args, _rest = parser.parse_known_args(argv)
    ChartContractTests.root_override = args.root.resolve()
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(ChartContractTests)
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    return 0 if result.wasSuccessful() else 1


if __name__ == "__main__":
    sys.exit(main())
