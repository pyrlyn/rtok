"""Run the release bump on the real shipped plugin tree without changing it."""

import json
from pathlib import Path
import re
import runpy
import shutil
from tempfile import TemporaryDirectory
import unittest


ROOT = Path(__file__).resolve().parent.parent
VERSION_FILE = Path("rtok/src/commonMain/kotlin/rtok/Version.kt")
PARITY_TEST = Path("rtok/src/nativeTest/kotlin/rtok/agents/PluginManifestsTest.kt")
bump = runpy.run_path(str(ROOT / "scripts/ci/bump-release-files.py"))["bump"]


class ReleaseFileBumpTest(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.scratch = Path(tmp.name)
        shutil.copytree(ROOT / "plugins", self.scratch / "plugins")
        shutil.copy2(ROOT / VERSION_FILE, self.scratch / "Version.kt")
        self.version_file = self.scratch / "Version.kt"
        self.plugins = self.scratch / "plugins"
        self.before = {p.relative_to(self.plugins): p.read_bytes() for p in self.plugins.rglob("*") if p.is_file()}

    def test_stable_and_prerelease_sync_all_paths_used_by_the_kotlin_gate(self):
        source = (ROOT / PARITY_TEST).read_text(encoding="utf-8")
        paths = {Path(p).relative_to("plugins") for p in re.findall(r'"(plugins/[^"]+\.json)"', source.split("for (name in plugins)")[0])}
        paths.update(p for p in self.before if p.name == ".rtok-plugin-version")
        for new in ("42.20.0", "42.20.1-alpha.1"):
            with self.subTest(version=new):
                self.assertEqual(len(paths), bump(self.version_file, self.plugins, new))
                self.assertIn(f'const val VERSION = "{new}"', self.version_file.read_text(encoding="utf-8"))
                for relative, original in self.before.items():
                    with self.subTest(path=str(relative)):
                        content = (self.plugins / relative).read_bytes()
                        if relative in paths:
                            self.assertEqual({**json.loads(original), "version": new}, json.loads(content))
                        else:
                            self.assertEqual(original, content)

    def test_mismatched_plugin_fails_before_any_other_update(self):
        path = self.plugins / "zcode" / ".rtok-plugin-version"
        path.write_text('{"schema":1,"plugin":"zcode","version":"0.0.0"}', encoding="utf-8")
        version_before = self.version_file.read_bytes()
        with self.assertRaisesRegex(ValueError, "must match"):
            bump(self.version_file, self.plugins, "42.20.0")
        self.assertEqual(version_before, self.version_file.read_bytes())
        for rel, original in self.before.items():
            if self.plugins / rel != path:
                self.assertEqual(original, (self.plugins / rel).read_bytes())


if __name__ == "__main__":
    unittest.main()
