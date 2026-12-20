"""Check version selection used by the manual GitHub release workflow."""

import runpy
from pathlib import Path
import unittest


next_version = runpy.run_path(str(Path(__file__).parent / "ci" / "release-version.py"))["next_version"]


class ReleaseVersionTest(unittest.TestCase):
    def test_stable_minor_from_already_tagged_prerelease(self):
        self.assertEqual("0.20.0", next_version("0.19.0-pre.1", "minor", "stable", "", {"v0.19.0-pre.1"}))

    def test_explicit_stable_bumps(self):
        for bump, expected in [("major", "1.0.0"), ("minor", "0.20.0"), ("patch", "0.19.1")]:
            with self.subTest(bump=bump):
                self.assertEqual(expected, next_version("0.19.0", bump, "stable", "", set()))

    def test_prerelease_defaults_continue_tagged_cycle(self):
        tags = {"v0.19.0-pre.1", "v0.19.0-alpha.8", "v0.19.0-alpha.12"}
        self.assertEqual("0.19.0-alpha.13", next_version("0.19.0-pre.1", "minor", "prerelease", "alpha", tags))

    def test_prerelease_opens_a_cycle_from_stable(self):
        self.assertEqual("0.20.0-alpha.1", next_version("0.19.0", "minor", "prerelease", "alpha", {"v0.19.0"}))

    def test_prerelease_patch_retains_untagged_cycle(self):
        self.assertEqual("0.19.0-alpha.1", next_version("0.19.0-pre.1", "patch", "prerelease", "alpha", set()))

    def test_existing_tag_fails(self):
        with self.assertRaisesRegex(ValueError, "tag v0.20.0 already exists"):
            next_version("0.19.0-pre.1", "minor", "stable", "", {"v0.20.0"})

    def test_invalid_inputs_fail(self):
        for args in [
            ("not-a-version", "minor", "stable", ""),
            ("0.19.0", "something", "stable", ""),
            ("0.19.0", "minor", "preview", ""),
            ("0.19.0", "minor", "prerelease", "UpCase"),
        ]:
            with self.subTest(args=args), self.assertRaises(ValueError):
                next_version(*args, set())


if __name__ == "__main__":
    unittest.main()
