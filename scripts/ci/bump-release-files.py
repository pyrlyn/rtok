"""Bump the CLI, every shipped host plugin and, for a stable release, the pinned install commands together."""

from datetime import datetime, timezone
import json
from pathlib import Path
import re
import sys


RELEASE_VERSION = r"(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){2}(?:-[0-9A-Za-z.-]+)?"
CONSTANT = re.compile(r'(^const val VERSION = ")(' + RELEASE_VERSION + r')("(?=\r?$))', re.MULTILINE)
MANIFEST_NAMES = {"plugin.json", "package.json", "gemini-extension.json", "kimi.plugin.json", "qwen-extension.json"}
STAMP_NAME = ".rtok-plugin-version"
STABLE = r"(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){2}"
# Install commands that pin a published stable release: the archive name with its version, and the prose around it.
ARCHIVE_PIN = re.compile(r"(rtok-v)" + STABLE + r"(-[A-Za-z0-9]+\.tar\.gz\]@)" + STABLE + r"(?![0-9.-])")
PROSE_PIN = re.compile(r'(to pin version |`version = ")' + STABLE + r"(?![0-9.-])")
PINNED_DOCS = (Path("README.md"), Path("docs/mise-install.md"), Path("docs/Status.md"))
STATUS_NAME = "Status.md"
STATUS_FIELDS = (
    (re.compile(r"^release_tag: v" + STABLE + r"(?=\r?$)", re.MULTILINE), "release_tag: v{version}"),
    (
        re.compile(r"\[rtok " + STABLE + r"\]\((https://\S+/releases/tag/)v" + STABLE + r"\) \([A-Z][a-z]+ [0-9]{1,2}, [0-9]{4}\)"),
        r"[rtok {version}](\1v{version}) ({date})",
    ),
)


def repin(path, new, date):
    """The text of [path] with every pinned stable version replaced by [new], released on [date].

    Existing LF and CRLF line endings are preserved.
    """
    text = path.read_bytes().decode("utf-8")
    text, archives = ARCHIVE_PIN.subn(lambda m: m[1] + new + m[2] + new, text)
    text, prose = PROSE_PIN.subn(lambda m: m[1] + new, text)
    if not archives or not prose:
        raise ValueError(f"{path}: no pinned install command found")
    if path.name == STATUS_NAME:
        for field, template in STATUS_FIELDS:
            text, count = field.subn(template.format(version=new, date=date), text)
            if count != 1:
                raise ValueError(f"{path}: expected one line like {template}")
    return text


def bump(version_file, plugins, new, docs=(), today=None):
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
    plugin_files = len(pending) - 1
    # The install commands point at published stable releases, so a prerelease leaves them alone.
    if re.fullmatch(STABLE, new):
        today = today or datetime.now(timezone.utc).date()
        date = f"{today:%B} {today.day}, {today.year}"
        pending.update({path: repin(path, new, date) for path in docs})
    # Validate every input before updating any file.
    for path, updated in pending.items():
        path.write_bytes(updated.encode("utf-8"))
    return plugin_files


if __name__ == "__main__":
    try:
        print(f"Updated CLI and {bump(Path(sys.argv[1]), Path('plugins'), sys.argv[2], PINNED_DOCS)} plugin version files")
    except (OSError, ValueError) as e:
        raise SystemExit(str(e)) from e
