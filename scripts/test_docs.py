"""Check local documentation references without requiring network access."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class DocumentationTest(unittest.TestCase):
    def test_local_markdown_links_resolve(self):
        for page in [ROOT / "README.md", ROOT / "toolchain.md", *(ROOT / "docs").rglob("*.md")]:
            for link in re.findall(r"\]\(([^\s)#]+)", page.read_text(encoding="utf-8")):
                if ":" not in link and not link.startswith("/"):
                    with self.subTest(page=page.relative_to(ROOT), link=link):
                        self.assertTrue((page.parent / link).exists())
