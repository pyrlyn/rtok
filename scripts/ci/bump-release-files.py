"""Bump the CLI and every shipped host plugin release version together."""

import json
from pathlib import Path
import re
import sys


RELEASE_VERSION = r"(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){2}(?:-[0-9A-Za-z.-]+)?"
CONSTANT = re.compile(r'(^const val VERSION = ")(' + RELEASE_VERSION + r')("(?=\r?$))', re.MULTILINE)
MANIFEST_NAMES = {"plugin.json", "package.json", "gemini-extension.json", "kimi.plugin.json", "qwen-extension.json"}
STAMP_NAME = ".rtok-plugin-version"


def bump(version_file, plugins, new):
    if not re.fullmatch(RELEASE_VERSION, new):
        raise ValueError(f"invalid release version: {new}")
    source = version_file.read_bytes().decode("utf-8")
    matches = list(CONSTANT.finditer(source))
    if len(matches) != 1:
        raise ValueError(f"expected one VERSION constant in {version_file}")
    old = matches[0][2]
    if old == new:
        raise ValueError(f"version did not change: {new}")
    pending = {version_file: CONSTANT.sub(lambda m: m[1] + new + m[3], source, count=1)}
    hosts = sorted(p for p in plugins.iterdir() if p.is_dir())
    if not hosts:
        raise ValueError(f"no shipped host plugins under {plugins}")
    for host in hosts:
        stamp = host / STAMP_NAME
        paths = [stamp, *sorted(p for p in host.rglob("*.json") if p.name in MANIFEST_NAMES)]
        for path in paths:
            text = path.read_bytes().decode("utf-8")
            obj = json.loads(text)
            if not isinstance(obj, dict) or obj.get("version") != old:
                raise ValueError(f"{path}: release version must match {old}")
            if path == stamp and obj.get("plugin") != host.name:
                raise ValueError(f"{stamp}: plugin must match {host.name}")
            # Change only the matching version string, preserving whitespace and all other fields.
            expected = {**obj, "version": new}
            field = re.compile(r'("version"\s*:\s*)' + re.escape(json.dumps(old)))
            updated, count = field.subn(lambda m: m[1] + json.dumps(new), text)
            if count != 1 or json.loads(updated) != expected:
                raise ValueError(f"{path}: ambiguous release version field")
            pending[path] = updated
    # Validate every input before updating any file.
    for path, updated in pending.items():
        path.write_bytes(updated.encode("utf-8"))
    return len(pending) - 1


if __name__ == "__main__":
    try:
        print(f"Updated CLI and {bump(Path(sys.argv[1]), Path('plugins'), sys.argv[2])} plugin version files")
    except (OSError, ValueError) as e:
        raise SystemExit(str(e)) from e
