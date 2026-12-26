"""Check local documentation references without requiring network access."""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]



def has_frontmatter(text):
    if not text.startswith("---\n"):
        return False
    fields, closing, _ = text[4:].partition("\n---\n")
    return bool(closing and re.search(r"(?m)^[a-zA-Z_][\w-]*: *\S", fields))


class DocumentationTest(unittest.TestCase):
    def test_testing_guide_matches_gradle_plugins(self):
        build = (ROOT / "build.gradle.kts").read_text(encoding="utf-8")
        guide = (ROOT / "docs/testing.md").read_text(encoding="utf-8")
        for name, plugin in (("Kotlin", 'kotlin("multiplatform")'), ("KSP", 'id("com.google.devtools.ksp")')):
            with self.subTest(plugin=name):
                version = re.search(re.escape(plugin) + r' version "([^"]+)"', build).group(1)
                self.assertIn(f"{name} `{version}`", guide)

    def test_wasm_guide_uses_available_build_inputs(self):
        guide = (ROOT / "docs/wasm-plugins.md").read_text(encoding="utf-8")
        for directory in re.findall(r"^cd (\S+) && .*cargo build", guide, re.MULTILINE):
            self.assertTrue((ROOT / directory / "Cargo.toml").is_file(), directory)
        fixture = ROOT / "rtok-wasm/src/nativeTest/fixtures/wasm-demo.wasm"
        self.assertTrue(fixture.is_file())
        self.assertIn(fixture.name, guide)

    def test_e2e_guide_points_to_the_runtime_summary(self):
        guide = (ROOT / "docs/testing.md").read_text(encoding="utf-8")
        section = next(line for line in guide.splitlines() if line.startswith("- End-to-end:"))
        build = (ROOT / "rtok-e2e/build.gradle.kts").read_text(encoding="utf-8")
        report = re.search(r'val log = layout.buildDirectory.file\("([^"]+)"\)', build).group(1)
        self.assertIn(f"rtok-e2e/build/{report}", section)
        self.assertNotRegex(section, r"Kotest, \d+")

    def test_local_markdown_links_resolve(self):
        for page in [ROOT / "README.md", ROOT / "toolchain.md", *(ROOT / "docs").rglob("*.md")]:
            for link in re.findall(r"\]\(([^\s)#]+)", page.read_text(encoding="utf-8")):
                if ":" not in link and not link.startswith("/"):
                    with self.subTest(page=page.relative_to(ROOT), link=link):
                        self.assertTrue((page.parent / link).exists())


    def test_obsidian_vault_reaches_every_note(self):
        docs = ROOT / "docs"
        notes = set(docs.rglob("*.md"))
        found = {docs / "Home.md"}
        todo = list(found)
        while todo:
            note = todo.pop()
            for ref in re.findall(r"\]\(([^\s)#]+)", note.read_text(encoding="utf-8")):
                if ":" in ref or ref.startswith("/"):
                    continue
                dest = (note.parent / ref).resolve()
                if dest in notes and dest not in found:
                    found.add(dest)
                    todo.append(dest)
        self.assertEqual(set(), {str(p.relative_to(docs)) for p in notes - found})

    def test_obsidian_uses_portable_links(self):
        settings = json.loads((ROOT / ".obsidian/app.json").read_text(encoding="utf-8"))
        self.assertTrue(settings["useMarkdownLinks"])
        self.assertEqual("relative", settings["newLinkFormat"])
        self.assertEqual("docs", settings["newFileFolderPath"])
        home = (ROOT / "docs/Home.md").read_text(encoding="utf-8")
        self.assertRegex(home, r"(?s)^---\ntitle: .+?\ntags:\n")


    def test_obsidian_notes_have_yaml_properties(self):
        for note in (ROOT / "docs").rglob("*.md"):
            with self.subTest(note=note.relative_to(ROOT)):
                self.assertTrue(has_frontmatter(note.read_text(encoding="utf-8")))

    def test_obsidian_frontmatter_validator_rejects_missing_fences(self):
        self.assertTrue(has_frontmatter("---\ntitle: Example\n---\n\n# Note\n"))
        for bad in ("# Note\n", "---\ntitle: Example\n\n# Note\n", "---\n---\n# Note\n"):
            with self.subTest(note=bad):
                self.assertFalse(has_frontmatter(bad))
