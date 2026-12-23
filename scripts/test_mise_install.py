"""Keep the published mise example in sync with the release archive contract."""

from pathlib import Path
import re
import tomllib
import unittest


ROOT = Path(__file__).resolve().parents[1]


class MiseInstallContractTest(unittest.TestCase):
    def test_example_tracks_stable_release_archive_names_on_supported_targets(self):
        with (ROOT / "docs/mise-install.toml").open("rb") as source:
            tool = tomllib.load(source)["tools"]["github:pyrlyn/rtok"]
        self.assertEqual("latest", tool["version"])
        targets = {"macos-arm64": "macosArm64", "linux-x64": "linuxX64", "windows-x64": "mingwX64"}
        workflow = (ROOT / ".github/workflows/release.yml").read_text(encoding="utf-8")
        matrix = set(re.findall(r"(?m)^ +target: '([^']+)'$", workflow))
        self.assertEqual(set(targets.values()), matrix)
        self.assertIn('name="rtok-$TAG-$TARGET"', workflow)
        self.assertIn('(cd "$RUNNER_TEMP/stage" && tar -czf "../dist/$name.tar.gz" "$name")', workflow)
        self.assertEqual(set(tool["platforms"]), set(targets))
        for platform, target in targets.items():
            with self.subTest(platform=platform):
                self.assertEqual(
                    "rtok-v{{ version }}-" + target + ".tar.gz",
                    tool["platforms"][platform]["asset_pattern"],
                )


if __name__ == "__main__":
    unittest.main()
