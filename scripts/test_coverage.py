"""Regression tests for the coverage helper; run with python3 -m unittest discover -s scripts."""
import re
import unittest
from pathlib import Path

import coverage
import smart

ROOT = Path(__file__).resolve().parents[1]


class CoverageTest(unittest.TestCase):
    def test_modules_come_from_gradle_properties(self):
        properties = (ROOT / "gradle.properties").read_text(encoding="utf-8")
        listed = re.search(r"^rtok\.coverage\.modules=(.+)$", properties, re.MULTILINE).group(1)
        self.assertEqual(listed.split(","), coverage.modules())
        self.assertTrue(coverage.modules())
