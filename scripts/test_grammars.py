"""Regression tests for the grammar fetcher; run with python3 -m unittest discover -s scripts."""
import contextlib
import io
import json
import tarfile
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import grammars


def tarball(files):
    data = io.BytesIO()
    with tarfile.open(fileobj=data, mode="w:gz") as tf:
        for name, text in files.items():
            info = tarfile.TarInfo("repo-commit/" + name)
            info.size = len(text)
            tf.addfile(info, io.BytesIO(text))
    return data.getvalue()


class GrammarsTest(unittest.TestCase):
    def fetch(self, root, commit, files):
        pins = root / "grammars.json"
        pins.write_text(json.dumps({"repos": [{"repo": "owner/tree-sitter-demo", "commit": commit}]}))
        with patch.object(grammars, "PINS", str(pins)), patch.object(grammars, "VENDOR", str(root / "vendor")), \
                patch.object(grammars.urllib.request, "urlopen", return_value=io.BytesIO(tarball(files))), \
                contextlib.redirect_stdout(io.StringIO()):
            grammars.fetch()
        return root / "vendor" / "tree-sitter-demo"

    def test_new_pin_drops_files_the_new_commit_no_longer_has(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self.fetch(root, "one", {"src/parser.c": b"old", "src/scanner.c": b"scanner"})
            dest = self.fetch(root, "two", {"src/parser.c": b"new"})
            self.assertEqual(b"new", (dest / "src/parser.c").read_bytes())
            self.assertFalse((dest / "src/scanner.c").exists())
            self.assertEqual("two", (dest / ".commit").read_text())

    def test_failed_cleanup_does_not_stamp_the_new_pin(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            dest = self.fetch(root, "one", {"src/parser.c": b"old", "src/scanner.c": b"scanner"})

            def cannot_remove(path, *, ignore_errors=False):
                if not ignore_errors:
                    raise PermissionError(path)

            with patch.object(grammars.shutil, "rmtree", side_effect=cannot_remove):
                with self.assertRaises(PermissionError):
                    self.fetch(root, "two", {"src/parser.c": b"new"})

            self.assertEqual("one", (dest / ".commit").read_text())
            self.assertEqual(b"old", (dest / "src/parser.c").read_bytes())
