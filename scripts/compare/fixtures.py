"""Deterministic corpus fixtures. Seed 1414, matching rust rtok bench/c14.

JSON fixtures are identical to bench/c14/fixtures.py in
pyrlyn-archive/rtok-experimental. The worktree seed (dirty files, untracked
notes, app.log, pinned mtimes) matches bench/c14/run_b2_shell.py:seed_worktree
as reused by this campaign's 2026-12-02 harness.
"""
from __future__ import annotations

import json
import random
import subprocess
from pathlib import Path

SEED = 1414


def write_json_fixtures(out: Path) -> dict[str, Path]:
    rng = random.Random(SEED)
    out.mkdir(parents=True, exist_ok=True)
    data = {
        "uniform_table": [
            {
                "id": i,
                "name": f"user{i}",
                "email": f"user{i}@example.com",
                "role": rng.choice(["admin", "dev", "viewer"]),
                "active": rng.random() > 0.3,
                "score": round(rng.random() * 100, 2),
            }
            for i in range(1, 301)
        ],
        "nested_api": {
            "status": "ok",
            "page": 1,
            "total": 120,
            "items": [
                {
                    "id": i,
                    "repo": {"owner": "pyrlyn", "name": "rtok", "private": False},
                    "labels": [
                        rng.choice(["bug", "docs", "perf"])
                        for _ in range(rng.randint(1, 3))
                    ],
                    "author": {"login": f"dev{rng.randint(1, 8)}", "type": "User"},
                    "title": f"Issue number {i}",
                    "state": rng.choice(["open", "closed"]),
                }
                for i in range(1, 121)
            ],
        },
        "mixed_array": [
            rng.choice(
                [
                    {"kind": "event", "t": rng.randint(0, 10**6)},
                    rng.randint(0, 999),
                    f"s{rng.randint(0, 99)}",
                    {
                        "kind": "log",
                        "msg": "retry",
                        "n": rng.randint(1, 5),
                        "tags": ["a", "b"],
                    },
                ]
            )
            for _ in range(200)
        ],
        "deep_config": {
            "server": {
                "http": {
                    "port": 8080,
                    "tls": {"cert": "/etc/c.pem", "key": "/etc/k.pem"},
                },
                "limits": {
                    f"route{i}": {"rps": 100 + i, "burst": 20} for i in range(40)
                },
            }
        },
    }
    paths: dict[str, Path] = {}
    for name, value in data.items():
        path = out / f"{name}.json"
        path.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8")
        paths[name] = path
    return paths


def seed_worktree(work: Path, seed: int = SEED) -> None:
    rng = random.Random(seed)
    files = sorted(p for p in (work / "src").rglob("*.rs"))
    for path in rng.sample(files, 30):
        with path.open("a", encoding="utf-8") as handle:
            handle.write(f"\n// bench edit {rng.randint(0, 10**6)}\n")
    for i in range(20):
        (work / f"untracked_{i:02}.txt").write_text(f"note {i}\n", encoding="utf-8")
    levels = ["INFO", "INFO", "INFO", "WARN", "DEBUG", "ERROR"]
    lines = []
    for i in range(2000):
        lvl = rng.choice(levels)
        msg = rng.choice(
            [
                "request served path=/api/items status=200",
                "cache miss key=user:42",
                "retrying connection to db attempt=1",
                "heartbeat ok",
                f"slow query took {rng.randint(100, 900)}ms",
            ]
        )
        lines.append(
            f"2026-10-14T12:{i // 60 % 60:02}:{i % 60:02}Z {lvl} "
            f"worker-{rng.randint(1, 4)} {msg}"
        )
    (work / "app.log").write_text("\n".join(lines) + "\n", encoding="utf-8")
    subprocess.run(
        [
            "find",
            str(work),
            "-path",
            str(work / ".git"),
            "-prune",
            "-o",
            "-exec",
            "touch",
            "-h",
            "-d",
            "2026-10-14 12:00:00",
            "{}",
            "+",
        ],
        check=True,
        capture_output=True,
    )
