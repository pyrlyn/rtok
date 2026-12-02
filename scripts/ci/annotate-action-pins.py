#!/usr/bin/env python3
"""Rewrite generated GitHub Actions YAML so each pinned uses: line is:

    uses: <repo>@<sha> # <tag>

Reads a JSON object of pins ({name: {repo, sha, tag}, ...}) and a YAML file.
If cue export quoted a 'repo@sha # tag' string, it is unquoted into a real comment.
Bare `uses: repo@sha` lines gain ` # tag` when the sha is in the pin map.
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path


USES_QUOTED = re.compile(
    r"""^(\s+-?\s*uses:\s+)['"]([^'"\s]+@[0-9a-f]{40}) # ([^'"]+)['"]\s*$"""
)
USES_BARE = re.compile(
    r"""^(\s+-?\s*uses:\s+)(?P<repo>[^'"\s#]+@(?P<sha>[0-9a-f]{40}))(?P<rest>\s*(?:#.*)?)?\s*$"""
)

USES_QUOTED_BARE = re.compile(
    r"""^(\s+-?\s*uses:\s+)['"]([^'"\s]+@[0-9a-f]{40})['"]\s*$"""
)


def annotate(text: str, pins: dict) -> str:
    sha_to_tag = {}
    for pin in pins.values():
        if not isinstance(pin, dict):
            continue
        sha, tag = pin.get("sha"), pin.get("tag")
        if sha and tag:
            sha_to_tag[sha] = tag if str(tag).startswith("v") or not str(tag)[0].isdigit() else tag

    out_lines = []
    for line in text.splitlines(keepends=True):
        nl = ""
        if line.endswith("\n"):
            nl = "\n"
            body = line[:-1]
            if body.endswith("\r"):
                body = body[:-1]
                nl = "\r\n"
        else:
            body = line
        m = USES_QUOTED.match(body)
        if m:
            out_lines.append(f"{m.group(1)}{m.group(2)} # {m.group(3)}{nl}")
            continue
        m = USES_QUOTED_BARE.match(body)
        if m:
            sha = m.group(2).rsplit("@", 1)[-1]
            tag = sha_to_tag.get(sha)
            if tag:
                out_lines.append(f"{m.group(1)}{m.group(2)} # {tag}{nl}")
                continue
        m = USES_BARE.match(body)
        if m:
            sha = m.group("sha")
            tag = sha_to_tag.get(sha)
            if tag and "#" not in (m.group("rest") or ""):
                out_lines.append(f"{m.group(1)}{m.group('repo')} # {tag}{nl}")
                continue
        out_lines.append(line if line.endswith("\n") or line == body else body + nl)
    text = "".join(out_lines)
    text = re.sub(
        r'^(\s+version:\s+)2026\.11\.14\s*$',
        r'\1"2026.11.14"',
        text,
        flags=re.M,
    )
    return text


def main(argv: list[str]) -> int:
    if len(argv) != 3:
        print("usage: annotate-action-pins.py <pins.json> <workflow.yml>", file=sys.stderr)
        return 2
    pins = json.loads(Path(argv[1]).read_text())
    target = Path(argv[2])
    target.write_text(annotate(target.read_text(), pins))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
