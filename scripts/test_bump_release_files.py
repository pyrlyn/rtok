"""Run the release bump on the real shipped plugin tree without changing it."""

from datetime import date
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
SCRIPT = runpy.run_path(str(ROOT / "scripts/ci/bump-release-files.py"))
bump = SCRIPT["bump"]
PINNED_DOCS = SCRIPT["PINNED_DOCS"]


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

    def copy_docs(self):
        docs = [self.scratch / p for p in PINNED_DOCS]
        for source, copy in zip(PINNED_DOCS, docs):
            copy.parent.mkdir(exist_ok=True)
            shutil.copy2(ROOT / source, copy)
        return docs

    def test_stable_release_moves_every_pinned_install_command(self):
        docs = self.copy_docs()
        bump(self.version_file, self.plugins, "42.20.0", docs)
        for doc in docs:
            with self.subTest(doc=doc.name):
                text = doc.read_text(encoding="utf-8")
                pins = re.findall(r"rtok-v([^\]\s]+?)-(?:macosArm64|linuxX64|mingwX64)\.tar\.gz\]@([^\s'`]+)", text)
                self.assertTrue(pins)
                self.assertEqual({("42.20.0", "42.20.0")}, set(pins))
                self.assertRegex(text, r'(to pin version |version = ")42\.20\.0')

    def test_status_page_names_the_new_release_and_its_date(self):
        docs = self.copy_docs()
        bump(self.version_file, self.plugins, "42.20.0", docs, date(2027, 1, 5))
        text = (self.scratch / "docs/Status.md").read_text(encoding="utf-8")
        self.assertIn("\nrelease_tag: v42.20.0\n", text)
        self.assertIn("[rtok 42.20.0](https://github.com/pyrlyn/rtok/releases/tag/v42.20.0) (January 5, 2027)", text)

    def test_stable_release_preserves_crlf_in_status_page(self):
        docs = self.copy_docs()
        status = self.scratch / "docs/Status.md"
        status.write_bytes(status.read_bytes().replace(b"\r\n", b"\n").replace(b"\n", b"\r\n"))
        bump(self.version_file, self.plugins, "42.20.0", docs, date(2027, 1, 5))
        content = status.read_bytes()
        self.assertIn(b"\r\nrelease_tag: v42.20.0\r\n", content)
        self.assertIn(
            b"[rtok 42.20.0](https://github.com/pyrlyn/rtok/releases/tag/v42.20.0) (January 5, 2027)",
            content,
        )
        self.assertNotIn(b"\n", content.replace(b"\r\n", b""))

    def test_prerelease_keeps_the_stable_install_commands(self):
        docs = self.copy_docs()
        before = [d.read_bytes() for d in docs]
        bump(self.version_file, self.plugins, "42.20.1-alpha.1", docs)
        self.assertEqual(before, [d.read_bytes() for d in docs])

    def test_a_doc_without_a_pin_fails_before_any_update(self):
        docs = self.copy_docs()
        docs[1].write_text("# no pins here\n", encoding="utf-8")
        version_before = self.version_file.read_bytes()
        with self.assertRaisesRegex(ValueError, "no pinned install command"):
            bump(self.version_file, self.plugins, "42.20.0", docs)
        self.assertEqual(version_before, self.version_file.read_bytes())

    def test_the_release_patch_carries_every_file_the_bump_changes(self):
        workflow = (ROOT / ".github/workflows/release.yml").read_text(encoding="utf-8")
        paths = re.search(r"git diff --binary -- (.+) > ", workflow)[1].split()
        for doc in PINNED_DOCS:
            self.assertIn(doc.as_posix(), paths)


if __name__ == "__main__":
    unittest.main()
