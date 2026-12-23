#!/usr/bin/env python3
"""Runs `rtok.exe tui` in a Windows pseudoconsole: it draws the tabs, takes keys, follows a resize and quits.

Usage: python scripts/ci/tui-windows-smoke.py path\\to\\rtok.exe

The pseudoconsole comes from Tessera's tools/conpty_smoke.py, found through KOTLIN_TESSERA_DIR.
"""

import os
import sys
import tempfile

sys.path.insert(0, os.path.join(os.environ["KOTLIN_TESSERA_DIR"], "tools"))
from conpty_smoke import Session  # noqa: E402


def main():
    binary = os.path.abspath(sys.argv[1])
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as home:
        os.environ["RTOK_HOME"] = home
        os.environ.pop("RTOK_DB_PATH", None)
        s = Session(binary, "tui", cols=120, rows=30)
        s.wait_for("overview", timeout=30)
        s.send(b"2")
        before = len(s.output)
        s.resize(100, 28)  # repaints the whole screen
        s.wait_for("overview", start=before)
        assert s.running(), "rtok tui ended early"
        s.send(b"q")
        s.expect_exit("q", timeout=10)
    print("PASS: rtok.exe tui draws, takes keys, follows a resize and quits")


if __name__ == "__main__":
    main()
