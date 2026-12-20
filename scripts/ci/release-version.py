"""Resolve a release version from Version.kt and Git tags without modifying Git."""

import os
from pathlib import Path
import re
import subprocess


def next_version(current, bump, kind, pre, tags):
    version_pattern = r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-[0-9A-Za-z.-]+)?"
    match = re.fullmatch(version_pattern, current)
    if match is None:
        raise ValueError(f"invalid version: {current!r}")
    if kind not in ("stable", "prerelease"):
        raise ValueError(f"invalid release kind: {kind!r}")
    if bump not in ("major", "minor", "patch"):
        raise ValueError(f"invalid bump: {bump!r}")
    if kind == "prerelease" and not re.fullmatch(r"[a-z]+", pre):
        raise ValueError(f"invalid pre-id: {pre!r}")

    major, minor, patch = map(int, match.groups()[:3])
    is_prerelease = match[4] is not None
    continuing = kind == "prerelease" and is_prerelease and f"v{current}" in tags
    if not continuing:
        if bump == "major":
            major, minor, patch = major + 1, 0, 0
        elif bump == "minor":
            minor, patch = minor + 1, 0
        elif kind == "stable" or not is_prerelease:
            patch += 1
    core = f"{major}.{minor}.{patch}"
    if kind == "stable":
        result = core
    else:
        prefix = f"v{core}-{pre}."
        previous = [int(t[len(prefix):]) for t in tags if t.startswith(prefix) and re.fullmatch(r"[0-9]+", t[len(prefix):])]
        result = f"{core}-{pre}.{max(previous, default=0) + 1}"
    if f"v{result}" in tags:
        raise ValueError(f"tag v{result} already exists")
    return result


def main():
    source = Path(os.environ["VERSION_FILE"]).read_text(encoding="utf-8")
    match = re.search(r'^const val VERSION = "([^"]+)"$', source, re.MULTILINE)
    if match is None:
        raise SystemExit("missing VERSION constant")
    bump = os.environ["BUMP"]
    kind = os.environ["RELEASE_KIND"]
    tags = set(subprocess.check_output(["git", "tag", "--list"], text=True).splitlines())
    try:
        version = next_version(match[1], bump, kind, os.environ["PRE"], tags)
    except ValueError as e:
        raise SystemExit(str(e)) from e
    with Path(os.environ["GITHUB_OUTPUT"]).open("a", encoding="utf-8") as output:
        output.write(f"version={version}\ntag=v{version}\n")
    with Path(os.environ["GITHUB_STEP_SUMMARY"]).open("a", encoding="utf-8") as summary:
        summary.write(f"### {match[1]} -> {version} ({kind}, bump: {bump})\n")


if __name__ == "__main__":
    main()
