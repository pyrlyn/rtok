#!/usr/bin/env python3
"""Fetch the pinned corpus, run rtok and every available competitor, write results.

Idempotent: each results file is overwritten only when that suite actually ran.
Tools that are missing or not offline-measurable are recorded in
docs/compare/results/not_measured.json with a reason — never with invented numbers.

Requires Python 3.10+ and the `tiktoken` package (o200k_base). No other
third-party packages are required. Competitor CLIs are optional.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shlex
import shutil
import subprocess
import sys
import tarfile
import tempfile
import time
import urllib.request
from dataclasses import asdict, dataclass
from datetime import datetime
from pathlib import Path

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))

from const import (  # noqa: E402
    ARCHIVE_CORPUS_SHA,
    ARCHIVE_REPO,
    DATE_DEFAULT,
    RTOK_RELEASE,
    RTOK_VERSION_DEFAULT,
    SEED_DEFAULT,
    SKIPPED_BY_OWNER,
    TOKENIZER_DEFAULT,
)
from fixtures import seed_worktree, write_json_fixtures  # noqa: E402

ENC_NAME = "o200k_base"
TIMEOUT = 180
PACK_TIMEOUT = 420
INDEX_TIMEOUT = 600
TARBALL_URL = f"{ARCHIVE_REPO}/archive/{ARCHIVE_CORPUS_SHA}.tar.gz"

ANCHOR = re.compile(
    r"\b[0-9a-f]{40}\b|(?:src|crates|tests|docs)/[\w./-]+\.\w+|untracked_\d\d\.txt|\b(?:ERROR|WARN)\b.*$",
    re.M,
)

SHELL_CASES = [
    ("git status (dirty)", ["git", "status"]),
    ("git log -n 100", ["git", "log", "-n", "100"]),
    ("git log --stat -n 20", ["git", "log", "--stat", "-n", "20"]),
    ("git diff HEAD~5 HEAD", ["git", "diff", "HEAD~5", "HEAD"]),
    ("git diff (worktree)", ["git", "diff"]),
    ("find src -name *.rs", ["find", "src", "-name", "*.rs"]),
    ("ls -la src/plugins/cmd", ["ls", "-la", "src/plugins/cmd"]),
    ("ls -laR src/plugins", ["ls", "-laR", "src/plugins"]),
    ("grep -rn fn src/plugins/cmd", ["grep", "-rn", "fn ", "src/plugins/cmd"]),
    ("grep -rn TODO src", ["grep", "-rn", "TODO", "src"]),
    ("cat rules.rs", ["cat", "src/plugins/cmd/rules.rs"]),
    ("cat app.log (repetitive)", ["cat", "app.log"]),
]


@dataclass
class RunResult:
    tool: str
    tokens: int | None
    ms: float | None
    bytes: int | None
    error: str | None
    anchors: str | None = None
    sample: str = ""
    wall_ns: int | None = None


def ntok(text: str, enc) -> int:
    return len(enc.encode(text, disallowed_special=()))


def now_iso() -> str:
    return datetime.now().astimezone().isoformat(timespec="seconds")


def version_of(argv: list[str]) -> str:
    exe = shutil.which(argv[0])
    if exe is None:
        return "not found on PATH"
    try:
        p = subprocess.run(argv, capture_output=True, text=True, timeout=30)
        out = (p.stdout or p.stderr or "").strip().splitlines()
        return (out[0] if out else f"exit {p.returncode}")[:200]
    except Exception as e:
        return f"error: {e}"


def which_or_none(name: str) -> str | None:
    return shutil.which(name)


def dump_jsonl(path: Path, rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8") as f:
        for row in rows:
            f.write(json.dumps(row, ensure_ascii=False) + "\n")


def dump_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def result_dict(r: RunResult) -> dict:
    d = asdict(r)
    d["sample"] = (r.sample or "")[:240]
    return d


def fresh_env(home: Path) -> dict[str, str]:
    env = os.environ.copy()
    env["HOME"] = str(home)
    env["XDG_CACHE_HOME"] = str(home / ".cache")
    env["XDG_CONFIG_HOME"] = str(home / ".config")
    env["XDG_DATA_HOME"] = str(home / ".local" / "share")
    env["RTOK_HOME"] = str(home / ".rtok")
    # Avoid rustup 'no default toolchain' noise if a tool shells out to cargo.
    env.setdefault("RUSTUP_TOOLCHAIN", "")
    return env


def anchors_kept(raw: str, out: str) -> str:
    want = set()
    for m in ANCHOR.findall(raw):
        want.add(m[:7] if re.fullmatch(r"[0-9a-f]{40}", m) else m)
    if not want:
        return "n/a"
    got = sum(1 for w in want if w in out)
    return f"{100 * got / len(want):.0f}% of {len(want)}"


def leaves(value):
    if isinstance(value, dict):
        for k, v in value.items():
            yield str(k)
            yield from leaves(v)
    elif isinstance(value, list):
        for item in value:
            yield from leaves(item)
    else:
        yield str(value)


def fidelity_json(path: Path, text: str) -> str:
    src = json.loads(path.read_text(encoding="utf-8"))
    want = set(leaves(src))
    if not want:
        return "n/a"
    got = sum(1 for w in want if w in text)
    return f"{100 * got / len(want):.0f}% of {len(want)}"


def run_cmd(argv: list[str], cwd: Path, stdin: bytes | None, timeout: int, enc) -> RunResult:
    if which_or_none(argv[0]) is None:
        return RunResult(argv[0], None, None, None, f"{argv[0]} not found on PATH")
    with tempfile.TemporaryDirectory() as td:
        env = fresh_env(Path(td))
        t0 = time.perf_counter_ns()
        try:
            p = subprocess.run(
                argv, cwd=cwd, env=env, input=stdin, capture_output=True, timeout=timeout
            )
        except subprocess.TimeoutExpired:
            return RunResult(argv[0], None, None, None, f"timeout after {timeout}s")
        dt = time.perf_counter_ns() - t0
        if p.returncode != 0:
            err = (p.stderr or p.stdout or b"").decode("utf-8", "replace")[:400].strip()
            if Path(argv[0]).name != "rtok" or not p.stdout:
                return RunResult(
                    Path(argv[0]).name,
                    None,
                    dt / 1e6,
                    None,
                    f"exit {p.returncode}: {err}",
                    wall_ns=dt,
                )
        text = p.stdout.decode("utf-8", "replace")
        return RunResult(
            Path(argv[0]).name,
            ntok(text, enc),
            dt / 1e6,
            len(p.stdout),
            None,
            sample=text[:300],
            wall_ns=dt,
        )


def capture(argv: list[str], cwd: Path, stdin: bytes | None, timeout: int) -> tuple[int, str]:
    with tempfile.TemporaryDirectory() as td:
        env = fresh_env(Path(td))
        p = subprocess.run(
            argv, cwd=cwd, env=env, input=stdin, capture_output=True, timeout=timeout
        )
        return p.returncode, p.stdout.decode("utf-8", "replace")


def rtk_argv(argv: list[str]) -> list[str] | None:
    head, rest = argv[0], argv[1:]
    if head not in {"cargo", "git", "ls", "find", "grep", "rg", "cat", "tree", "wc"}:
        return None
    if head == "cat":
        return ["rtk", "read", *rest]
    return ["rtk", head, *rest]


# ---------------------------------------------------------------------------
# Corpus
# ---------------------------------------------------------------------------


def corpus_sha(clean: Path) -> str | None:
    marker = clean / "CORPUS_SHA.txt"
    if (clean / ".git").exists():
        try:
            return subprocess.check_output(
                ["git", "rev-parse", "HEAD"], cwd=clean, text=True
            ).strip()
        except subprocess.CalledProcessError:
            pass
    if marker.exists():
        return marker.read_text(encoding="utf-8").strip()
    return None


def fetch_corpus(work: Path, force: bool = False) -> Path:
    """Return the clean checkout of ARCHIVE_CORPUS_SHA under work/corpus-clean."""
    clean = work / "corpus-clean"
    current = corpus_sha(clean) if clean.exists() else None
    if clean.exists() and current == ARCHIVE_CORPUS_SHA and not force:
        print(f"corpus already pinned at {ARCHIVE_CORPUS_SHA[:8]}", flush=True)
        return clean
    if clean.exists():
        shutil.rmtree(clean)
    work.mkdir(parents=True, exist_ok=True)
    print(f"fetching corpus {ARCHIVE_REPO}@{ARCHIVE_CORPUS_SHA[:8]}", flush=True)

    git = shutil.which("git")
    if git:
        clean.mkdir(parents=True)
        subprocess.run([git, "init"], cwd=clean, check=True, capture_output=True)
        subprocess.run(
            [git, "remote", "add", "origin", ARCHIVE_REPO],
            cwd=clean,
            check=True,
            capture_output=True,
        )
        fetch = subprocess.run(
            [git, "fetch", "--depth", "1", "origin", ARCHIVE_CORPUS_SHA],
            cwd=clean,
            capture_output=True,
            text=True,
        )
        if fetch.returncode == 0:
            subprocess.run(
                [git, "checkout", "--force", "FETCH_HEAD"],
                cwd=clean,
                check=True,
                capture_output=True,
            )
            (clean / "CORPUS_SHA.txt").write_text(ARCHIVE_CORPUS_SHA + "\n", encoding="utf-8")
            got = corpus_sha(clean)
            if got and not got.startswith(ARCHIVE_CORPUS_SHA[:8]):
                raise RuntimeError(f"corpus SHA mismatch: {got}")
            return clean
        print("git fetch failed, falling back to tarball:", fetch.stderr[-400:], flush=True)
        shutil.rmtree(clean)

    tar_path = work / f"{ARCHIVE_CORPUS_SHA}.tar.gz"
    urllib.request.urlretrieve(TARBALL_URL, tar_path)
    extract = work / "extract"
    if extract.exists():
        shutil.rmtree(extract)
    extract.mkdir()
    with tarfile.open(tar_path, "r:gz") as tf:
        tf.extractall(extract)
    kids = [p for p in extract.iterdir() if p.is_dir()]
    if len(kids) != 1:
        raise RuntimeError(f"unexpected tarball layout: {kids}")
    shutil.move(str(kids[0]), str(clean))
    shutil.rmtree(extract)
    (clean / "CORPUS_SHA.txt").write_text(ARCHIVE_CORPUS_SHA + "\n", encoding="utf-8")
    return clean


def prepare_seeded(clean: Path, seeded: Path) -> Path:
    if seeded.exists():
        shutil.rmtree(seeded)
    shutil.copytree(clean, seeded, symlinks=True)
    seed_worktree(seeded, seed=SEED_DEFAULT)
    return seeded


# ---------------------------------------------------------------------------
# Suites
# ---------------------------------------------------------------------------


def run_shell(seeded: Path, enc, tools_present: dict[str, bool]) -> list[dict]:
    rows = []
    for name, argv in SHELL_CASES:
        print(f"  shell: {name}", flush=True)
        raw_r = run_cmd(argv, seeded, None, TIMEOUT, enc)
        code, raw_text = capture(argv, seeded, None, TIMEOUT)
        if code == 0:
            raw_r.tokens = ntok(raw_text, enc)
            raw_r.bytes = len(raw_text.encode())
            raw_r.anchors = "100%"
        items = [raw_r]
        raw_r.tool = argv[0]

        planned: list[tuple[str, list[str], bytes | None]] = []
        if tools_present.get("rtok"):
            planned.append(("rtok", ["rtok", "run", "--no-ref", "--", shlex.join(argv)], None))
        if tools_present.get("sqz"):
            planned.append(
                ("sqz", ["sqz", "compress", "--cmd", argv[0]], raw_text.encode() if raw_text else None)
            )
        rtk = rtk_argv(argv)
        if tools_present.get("rtk") and rtk:
            planned.append(("rtk", rtk, None))

        for tool, cmd, stdin in planned:
            r = run_cmd(cmd, seeded, stdin, TIMEOUT, enc)
            r.tool = tool
            if r.error is None and raw_text:
                try:
                    _code, text = capture(cmd, seeded, stdin, TIMEOUT)
                    r.anchors = anchors_kept(raw_text, text)
                except Exception as e:
                    r.anchors = f"score-error: {e}"
            items.append(r)

        rows.append(
            {
                "suite": "shell",
                "case": name,
                "argv": argv,
                "raw": raw_r.tokens,
                "results": [result_dict(x) for x in items],
            }
        )
    return rows


def run_json(clean: Path, fixtures: dict[str, Path], enc, tools_present: dict[str, bool]) -> list[dict]:
    rows = []
    cases = list(fixtures.items())
    pkg = clean / "web" / "package.json"
    if pkg.exists():
        cases.append(("web/package.json", pkg))
    for name, path in cases:
        print(f"  json: {name}", flush=True)
        raw_text = path.read_text(encoding="utf-8")
        raw_bytes = raw_text.encode()
        raw_tok = ntok(raw_text, enc)
        items = [
            RunResult("raw", raw_tok, 0.0, len(raw_bytes), None, fidelity_json(path, raw_text), raw_text[:300], 0)
        ]
        cmd_label = f"cat {path.name}" if name != "web/package.json" else "cat web/package.json"
        if tools_present.get("rtok"):
            r = run_cmd(["rtok", "filter", "--no-ref", "--cmd", cmd_label], clean, raw_bytes, TIMEOUT, enc)
            r.tool = "rtok"
            if r.error is None:
                _c, text = capture(
                    ["rtok", "filter", "--no-ref", "--cmd", cmd_label], clean, raw_bytes, TIMEOUT
                )
                r.anchors = fidelity_json(path, text)
            items.append(r)
        if tools_present.get("toon"):
            t = run_cmd(["toon", str(path)], path.parent, None, TIMEOUT, enc)
            t.tool = "toon"
            if t.error is None:
                _c, text = capture(["toon", str(path)], path.parent, None, TIMEOUT)
                t.anchors = fidelity_json(path, text)
            items.append(t)
        rows.append(
            {
                "suite": "json_toon",
                "case": f"json:{name}",
                "raw": raw_tok,
                "results": [result_dict(x) for x in items],
            }
        )
    return rows


def run_outline(clean: Path, enc, tools_present: dict[str, bool]) -> list[dict]:
    target = "src/plugins/json_tree/mod.rs"
    path = clean / target
    print(f"  outline: {target}", flush=True)
    raw_text = path.read_text(encoding="utf-8", errors="replace")
    raw_tok = ntok(raw_text, enc)
    items = [RunResult("raw", raw_tok, 0.0, len(raw_text.encode()), None, None, raw_text[:300], 0)]
    if tools_present.get("rtok"):
        r = run_cmd(
            ["rtok", "filter", "--no-ref", "--cmd", f"cat {target}"],
            clean,
            raw_text.encode(),
            TIMEOUT,
            enc,
        )
        r.tool = "rtok"
        items.append(r)
    if tools_present.get("ctags"):
        c = run_cmd(["ctags", "-x", "--_xformat=%N %K %n", target], clean, None, TIMEOUT, enc)
        c.tool = "universal-ctags"
        items.append(c)
    return [
        {
            "suite": "outline",
            "case": f"outline:{target}",
            "raw": raw_tok,
            "note": "raw = full file; rtok = cmd/read filter on cat; ctags = symbol table",
            "results": [result_dict(x) for x in items],
        }
    ]


def src_rust_tokens(root: Path, enc) -> int:
    total = 0
    for path in (root / "src").rglob("*.rs"):
        total += ntok(path.read_text(encoding="utf-8", errors="replace"), enc)
    return total


def run_pack(clean: Path, enc, tools_present: dict[str, bool]) -> list[dict]:
    raw_src = src_rust_tokens(clean, enc)
    print(f"  pack: raw src/**/*.rs tokens = {raw_src}", flush=True)
    cases: list[tuple[str, list[str], str]] = [
        ("atlas:budget=1024", ["atlas", "--color", "never", "--budget", "1024", "src"], "atlas"),
        ("atlas:budget=2048", ["atlas", "--color", "never", "--budget", "2048", "src"], "atlas"),
        ("atlas:budget=4096", ["atlas", "--color", "never", "--budget", "4096", "src"], "atlas"),
        ("repomix:src", ["repomix", "src", "--stdout", "--quiet"], "repomix"),
        ("repomix:src --compress", ["repomix", "src", "--compress", "--stdout", "--quiet"], "repomix"),
        ("code2prompt:src", ["code2prompt", "src", "-O", "-"], "code2prompt"),
        ("files-to-prompt:src", ["files-to-prompt", "src"], "files-to-prompt"),
        ("gitingest:src", ["gitingest", "src", "-o", "-"], "gitingest"),
        ("ctags:index:src", ["ctags", "-R", "-x", "--_xformat=%N %K %F:%n", "src"], "ctags"),
    ]
    rows = []
    for name, argv, need in cases:
        print(f"  pack: {name}", flush=True)
        if not tools_present.get(need):
            rows.append(
                {
                    "suite": "repo_pack",
                    "case": name,
                    "raw": raw_src,
                    "note": "raw = tiktoken o200k_base over every src/**/*.rs file",
                    "results": [
                        result_dict(
                            RunResult(name, None, None, None, f"{need} not found on PATH")
                        )
                    ],
                }
            )
            continue
        r = run_cmd(argv, clean, None, PACK_TIMEOUT, enc)
        r.tool = name
        rows.append(
            {
                "suite": "repo_pack",
                "case": name,
                "raw": raw_src,
                "note": "raw = tiktoken o200k_base over every src/**/*.rs file",
                "results": [result_dict(r)],
            }
        )
    return rows


def run_with_home(argv: list[str], cwd: Path, home: Path, timeout: int, enc) -> RunResult:
    env = fresh_env(home)
    env["HOME"] = str(home)
    env["RTOK_HOME"] = str(home / ".rtok")
    t0 = time.perf_counter_ns()
    try:
        p = subprocess.run(argv, cwd=cwd, env=env, capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        return RunResult(argv[0], None, None, None, f"timeout after {timeout}s")
    dt = time.perf_counter_ns() - t0
    if p.returncode != 0:
        err = (p.stderr or p.stdout or b"").decode("utf-8", "replace")[:400].strip()
        return RunResult(Path(argv[0]).name, None, dt / 1e6, None, f"exit {p.returncode}: {err}", wall_ns=dt)
    text = p.stdout.decode("utf-8", "replace")
    return RunResult(Path(argv[0]).name, ntok(text, enc), dt / 1e6, len(p.stdout), None, sample=text[:300], wall_ns=dt)


def index_rtok_graph(clean: Path, work: Path, out: Path) -> Path:
    home = work / "rtok-graph-home"
    if home.exists():
        shutil.rmtree(home)
    home.mkdir(parents=True)
    print("  graph: rtok graph index…", flush=True)
    env = fresh_env(home)
    p = subprocess.run(
        ["rtok", "graph", "index", str(clean)],
        cwd=clean,
        env=env,
        capture_output=True,
        timeout=INDEX_TIMEOUT,
    )
    log = (p.stdout + p.stderr).decode("utf-8", "replace")
    (out / "graph-index.log").write_text(log, encoding="utf-8")
    if p.returncode != 0:
        raise RuntimeError(f"rtok graph index failed ({p.returncode}): {log[-800:]}")
    return home


def run_graph(clean: Path, home: Path, enc) -> list[dict]:
    rows = []
    for level in ("overview", "symbols"):
        print(f"  graph: export --level {level}", flush=True)
        r = run_with_home(["rtok", "graph", "export", "--level", level], clean, home, TIMEOUT, enc)
        r.tool = f"rtok graph export --level {level}"
        rows.append(
            {
                "suite": "graph",
                "case": f"export:{level}",
                "raw": None,
                "note": "no raw baseline; graph export size in tokens",
                "results": [result_dict(r)],
            }
        )
    for sym in ("estimate", "register_mcp"):
        print(f"  graph: impact {sym}", flush=True)
        raw_p = subprocess.run(
            ["git", "grep", "-n", "-w", sym, "--", "src"],
            cwd=clean,
            capture_output=True,
            text=True,
        )
        raw_tok = ntok(raw_p.stdout, enc)
        r = run_with_home(
            ["rtok", "graph", "impact", sym, str(clean), "--depth", "1"],
            clean,
            home,
            TIMEOUT,
            enc,
        )
        r.tool = "rtok graph impact"
        rows.append(
            {
                "suite": "graph",
                "case": f"callers:{sym}",
                "raw": raw_tok,
                "note": "raw = git grep -n -w <sym> -- src",
                "results": [result_dict(r)],
            }
        )
    print("  graph: review HEAD~5", flush=True)
    diff = subprocess.run(
        ["git", "diff", "HEAD~5", "HEAD"],
        cwd=clean,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    ).stdout
    r = run_with_home(["rtok", "graph", "review", "--since", "HEAD~5"], clean, home, TIMEOUT, enc)
    r.tool = "rtok graph review"
    f = run_cmd(
        ["rtok", "filter", "--no-ref", "--cmd", "git diff HEAD~5 HEAD"],
        clean,
        diff.encode(),
        TIMEOUT,
        enc,
    )
    f.tool = "rtok filter (git diff)"
    rows.append(
        {
            "suite": "graph",
            "case": "review:HEAD~5..HEAD",
            "raw": ntok(diff, enc),
            "note": "raw = git diff HEAD~5 HEAD",
            "results": [result_dict(f), result_dict(r)],
        }
    )
    print("  graph: dead", flush=True)
    d = run_with_home(["rtok", "graph", "dead", str(clean)], clean, home, TIMEOUT, enc)
    d.tool = "rtok graph dead"
    rows.append(
        {
            "suite": "graph",
            "case": "dead-code",
            "raw": None,
            "note": "no raw baseline; absolute tokens",
            "results": [result_dict(d)],
        }
    )
    return rows


def collect_versions(clean: Path, tools_present: dict[str, bool]) -> dict:
    files = None
    sha = corpus_sha(clean)
    if (clean / ".git").exists():
        try:
            files = int(
                subprocess.check_output(["git", "ls-files"], cwd=clean, text=True).count("\n")
            )
        except subprocess.CalledProcessError:
            files = None
    return {
        "generated_at": now_iso(),
        "tz": "Europe/Kiev",
        "date": DATE_DEFAULT,
        "tokenizer": TOKENIZER_DEFAULT,
        "seed": SEED_DEFAULT,
        "rtok_version_expected": RTOK_VERSION_DEFAULT,
        "rtok_release": RTOK_RELEASE,
        "corpus": {
            "sha": sha,
            "source": ARCHIVE_REPO,
            "files": files,
        },
        "tools": {
            "rtok": version_of(["rtok", "--version"]),
            "sqz": version_of(["sqz", "--version"]),
            "rtk": version_of(["rtk", "--version"]),
            "atlas": version_of(["atlas", "--version"]),
            "code2prompt": version_of(["code2prompt", "--version"]),
            "repomix": version_of(["repomix", "--version"]),
            "toon": version_of(["toon", "--version"]),
            "ctags": version_of(["ctags", "--version"]),
            "files-to-prompt": version_of(["files-to-prompt", "--version"]),
            "gitingest": version_of(["gitingest", "--version"]),
            "headroom": (
                "importable" if tools_present.get("headroom") else "not importable"
            ),
            "caveman": version_of(["caveman", "--version"]) if which_or_none("caveman") else "not found on PATH",
            "engram": version_of(["engram", "--version"]) if which_or_none("engram") else "not found on PATH",
        },
        "tools_present": tools_present,
        "host": {
            "os": os.uname().sysname,
            "release": os.uname().release,
            "machine": os.uname().machine,
        },
        "methodology": (
            "Pinned rust rtok corpus at 12ebeb97 from pyrlyn-archive/rtok-experimental, "
            "seed 1414, tiktoken o200k_base, fresh HOME per invocation, anchors-kept scorer. "
            "rtok is invoked as `rtok run --no-ref -- <cmd>` / `rtok filter --no-ref`. "
            "sqz reads captured raw stdout (`sqz compress --cmd <stem>`). "
            "rtk uses `rtk git …`, `rtk read` for cat, otherwise `rtk <stem>`."
        ),
    }


def load_tool_catalog() -> list[dict]:
    tools = []
    for path in sorted((HERE / "data" / "tools").glob("*.json")):
        tools.append(json.loads(path.read_text(encoding="utf-8")))
    return tools


def write_not_measured(out: Path, catalog: list[dict], tools_present: dict[str, bool], ran: set[str]) -> None:
    rows = []
    for skipped in SKIPPED_BY_OWNER:
        rows.append(
            {
                "id": skipped["id"],
                "name": skipped["name"],
                "status": "skipped_by_owner",
                "reason": skipped["reason"],
            }
        )
    for tool in catalog:
        if tool.get("status") == "measured" and tool["id"] in ran:
            continue
        if tool.get("status") == "measured":
            # Measured in the committed campaign, but this process did not re-run it.
            # Do not downgrade committed numbers; just note the re-run status.
            rows.append(
                {
                    "id": tool["id"],
                    "name": tool.get("name") or tool["id"],
                    "status": "not_rerun",
                    "reason": (
                        "Not re-executed in this process. Committed docs/compare/results/ "
                        "from the 2026-12-02 campaign are left in place. "
                        + (
                            "Binary/library was not available."
                            if not tools_present.get(tool["id"])
                            else "Suite was skipped or has no adapter in this runner."
                        )
                    ),
                }
            )
            continue
        rows.append(
            {
                "id": tool["id"],
                "name": tool.get("name") or tool["id"],
                "status": "not_measured",
                "reason": tool.get("not_measured_reason") or "no offline measurement in this campaign",
            }
        )
    dump_json(out / "not_measured.json", {"generated_at": now_iso(), "entries": rows})


def detect_tools() -> dict[str, bool]:
    present = {
        "rtok": which_or_none("rtok") is not None,
        "sqz": which_or_none("sqz") is not None,
        "rtk": which_or_none("rtk") is not None,
        "toon": which_or_none("toon") is not None,
        "atlas": which_or_none("atlas") is not None,
        "repomix": which_or_none("repomix") is not None,
        "code2prompt": which_or_none("code2prompt") is not None,
        "files-to-prompt": which_or_none("files-to-prompt") is not None,
        "gitingest": which_or_none("gitingest") is not None,
        "ctags": which_or_none("ctags") is not None,
        "caveman": which_or_none("caveman") is not None,
        "engram": which_or_none("engram") is not None,
        "universal-ctags": which_or_none("ctags") is not None,
    }
    try:
        import headroom  # noqa: F401

        present["headroom"] = True
    except Exception:
        present["headroom"] = False
    return present


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=HERE.parents[1], help="Repo root")
    parser.add_argument(
        "--work",
        type=Path,
        default=None,
        help="Scratch dir for corpus fetch (default <root>/.compare-work)",
    )
    parser.add_argument(
        "--out",
        type=Path,
        default=None,
        help="Results directory (default <root>/docs/compare/results)",
    )
    parser.add_argument(
        "--suites",
        default="shell,json,outline,pack,graph",
        help="Comma-separated suites to run",
    )
    parser.add_argument("--force-fetch", action="store_true", help="Re-download the corpus")
    parser.add_argument("--skip-fetch", action="store_true", help="Use an already-fetched corpus in --work")
    args = parser.parse_args(argv)

    try:
        import tiktoken
    except ImportError:
        print(
            "tiktoken is required (o200k_base). Install it in a venv: pip install tiktoken",
            file=sys.stderr,
        )
        return 1
    enc = tiktoken.get_encoding(ENC_NAME)

    root = args.root.resolve()
    work = (args.work or (root / ".compare-work")).resolve()
    out = (args.out or (root / "docs" / "compare" / "results")).resolve()
    out.mkdir(parents=True, exist_ok=True)
    work.mkdir(parents=True, exist_ok=True)

    if args.skip_fetch:
        clean = work / "corpus-clean"
        if not clean.exists():
            print(f"--skip-fetch given but {clean} does not exist", file=sys.stderr)
            return 1
    else:
        clean = fetch_corpus(work, force=args.force_fetch)

    suites = [s.strip() for s in args.suites.split(",") if s.strip()]
    tools_present = detect_tools()
    print("tools_present:", json.dumps(tools_present), flush=True)
    versions = collect_versions(clean, tools_present)
    dump_json(out / "versions.json", versions)

    seeded = work / "corpus-seeded"
    need_seeded = any(s in suites for s in ("shell",))
    if need_seeded:
        print("seeding worktree (seed 1414)", flush=True)
        prepare_seeded(clean, seeded)

    fx_dir = work / "json-fixtures"
    fixtures = write_json_fixtures(fx_dir)

    ran: set[str] = set()
    all_rows: list[dict] = []

    if "shell" in suites:
        print("== shell ==", flush=True)
        rows = run_shell(seeded, enc, tools_present)
        dump_jsonl(out / "shell.jsonl", rows)
        all_rows.extend(rows)
        if tools_present.get("rtok"):
            ran.add("rtok")
        if tools_present.get("sqz"):
            ran.add("sqz")
        if tools_present.get("rtk"):
            ran.add("rtk")

    if "json" in suites:
        print("== json ==", flush=True)
        rows = run_json(clean, fixtures, enc, tools_present)
        dump_jsonl(out / "json_toon.jsonl", rows)
        all_rows.extend(rows)
        if tools_present.get("rtok"):
            ran.add("rtok")
        if tools_present.get("toon"):
            ran.add("toon")

    if "outline" in suites:
        print("== outline ==", flush=True)
        rows = run_outline(clean, enc, tools_present)
        dump_jsonl(out / "outline.jsonl", rows)
        all_rows.extend(rows)
        if tools_present.get("ctags"):
            ran.add("universal-ctags")
        if tools_present.get("rtok"):
            ran.add("rtok")

    if "pack" in suites:
        print("== repo pack / maps ==", flush=True)
        rows = run_pack(clean, enc, tools_present)
        dump_jsonl(out / "repo_pack.jsonl", rows)
        all_rows.extend(rows)
        for key in ("atlas", "repomix", "code2prompt", "files-to-prompt", "gitingest", "universal-ctags"):
            if tools_present.get(key) or (key == "universal-ctags" and tools_present.get("ctags")):
                ran.add(key)

    if "graph" in suites:
        print("== graph ==", flush=True)
        if not tools_present.get("rtok"):
            print("  skip graph: rtok not on PATH (leaving any existing graph.jsonl)", flush=True)
        else:
            try:
                home = index_rtok_graph(clean, work, out)
                rows = run_graph(clean, home, enc)
                dump_jsonl(out / "graph.jsonl", rows)
                all_rows.extend(rows)
                ran.add("rtok")
            except Exception as e:
                print(f"  graph failed: {e}", flush=True)
                dump_jsonl(
                    out / "graph.jsonl",
                    [
                        {
                            "suite": "graph",
                            "case": "index",
                            "raw": None,
                            "note": "index failed",
                            "results": [result_dict(RunResult("rtok graph index", None, None, None, str(e)))],
                        }
                    ],
                )

    catalog = load_tool_catalog()
    write_not_measured(out, catalog, tools_present, ran)
    dump_json(out / "all.json", all_rows)
    dump_json(
        out / "run_status.json",
        {
            "generated_at": now_iso(),
            "suites": suites,
            "ran_tool_ids": sorted(ran),
            "tools_present": tools_present,
        },
    )
    print(f"wrote {len(all_rows)} new case rows to {out}", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
