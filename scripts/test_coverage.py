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

    def test_modules_are_common_only_projects(self):
        dirs, listed = smart.modules(), coverage.modules()
        needs = smart.deps(dirs)
        for name in listed:
            with self.subTest(module=name):
                self.assertIn(":" + name, dirs)
                sets = {d.name for d in (ROOT / dirs[":" + name] / "src").iterdir() if d.is_dir()}
                self.assertLessEqual(sets, {"commonMain", "commonTest"})
                # A JVM target resolves only against projects that have one too.
                self.assertLessEqual({d[1:] for d in needs[":" + name]}, set(listed))
