#!/usr/bin/env python3
"""Generate docs/compare/rtok_vs_<tool>.md and index.md from a template.

Numbers come from docs/compare/results/*.jsonl (this campaign) and
scripts/compare/data/surfaces.json. Hand-written better/worse prose lives in
scripts/compare/data/tools/<id>.json so regenerating pages does not lose it.

Idempotent: each output file is overwritten deterministically.
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

_HERE = Path(__file__).resolve().parent
if str(_HERE) not in sys.path:
    sys.path.insert(0, str(_HERE))

from const import (
    ARCHIVE_CORPUS_SHA,
    ARCHIVE_REPO,
    C14_DIR,
    COMPARISON_DIR,
    CORPUS_TREE,
    DATE_DEFAULT,
    RESEARCH_MD,
    RTOK_PRODUCT,
    RTOK_RELEASE,
    RTOK_VERSION_DEFAULT,
    SEED_DEFAULT,
    SKIPPED_BY_OWNER,
    TOKENIZER_DEFAULT,
)

HERE = Path(__file__).resolve().parent
DEFAULT_ROOT = HERE.parents[1]  # repo root when this tree is copied into pyrlyn/rtok


def load_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def load_jsonl(path: Path) -> list[dict]:
    rows = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line:
            rows.append(json.loads(line))
    return rows


def fmt_int(n) -> str:
    if n is None:
        return "—"
    return f"{int(n):,}"


def kept_pct(tool, raw) -> str:
    if tool is None or raw in (None, 0):
        return "—"
    return f"{100.0 * tool / raw:.1f}%"


def tool_entry(row: dict, name: str | None):
    if not name:
        return None
    aliases = {name}
    # Allow exact tool field match only; callers may pass a list via comma.
    for item in row.get("results") or []:
        if item.get("tool") == name:
            return item
    return None


def first_tool(row: dict, names: list[str]):
    for name in names:
        item = tool_entry(row, name)
        if item is not None:
            return item
    return None


def raw_of(row: dict) -> int | None:
    if row.get("raw") is not None:
        return row["raw"]
    for item in row.get("results") or []:
        if item.get("tool") in {"raw", "git", "cat", "find", "ls", "grep"}:
            if item.get("tokens") is not None:
                return item["tokens"]
    return None


def cell_for_competitor(item, reason: str | None) -> str:
    if item is None:
        if reason:
            return f"not measured ({reason})"
        return "—"
    if item.get("error"):
        return f"error: {item['error']}"
    tok = item.get("tokens")
    if tok is None:
        return "not measured"
    anc = item.get("anchors")
    base = f"{fmt_int(tok)}"
    if anc and anc not in ("n/a", "100%"):
        return f"{base} ({anc})"
    if anc and anc != "n/a":
        return f"{base} ({anc})"
    return base


def render_table(spec: dict, results_dir: Path, reason: str | None) -> str:
    lines: list[str] = []
    title = spec.get("title")
    if title:
        lines.append(f"### {title}")
        lines.append("")
    note = spec.get("note")
    if note:
        lines.append(note)
        lines.append("")

    if spec.get("markdown"):
        lines.append(spec["markdown"].rstrip())
        lines.append("")
        return "\n".join(lines)

    competitor = spec.get("competitor")
    competitor_label = spec.get("competitor_label") or competitor or "tool"
    extra_cols_note = spec.get("notes_from")  # unused; keep simple

    rows_out: list[list[str]] = []
    header = ["Case", "Raw", "rtok", competitor_label, "Notes"]

    if "source" in spec:
        path = results_dir / spec["source"]
        if not path.exists():
            lines.append(
                f"Results file `{spec['source']}` is missing; this table was not generated."
            )
            lines.append("")
            return "\n".join(lines)
        data = load_jsonl(path)
        cases = spec.get("cases")
        prefix = spec.get("case_prefix")
        contains = spec.get("case_contains")
        exclude = set(spec.get("exclude_cases") or [])
        selected = []
        for row in data:
            case = row.get("case") or ""
            if case in exclude:
                continue
            if cases is not None and case not in cases:
                continue
            if prefix and not case.startswith(prefix):
                continue
            if contains and contains not in case:
                continue
            selected.append(row)
        rtok_names = spec.get("rtok_tools") or ["rtok"]
        comp_names = spec.get("competitor_tools") or ([competitor] if competitor else [])
        notes_field = spec.get("notes_field")
        for row in selected:
            case = row.get("case") or ""
            raw = raw_of(row)
            rtok_item = first_tool(row, rtok_names)
            # Some graph rows use a long tool name
            if rtok_item is None:
                for item in row.get("results") or []:
                    t = item.get("tool") or ""
                    if t.startswith("rtok"):
                        rtok_item = item
                        break
            comp_item = first_tool(row, comp_names) if comp_names else None
            if comp_item is None and comp_names:
                for item in row.get("results") or []:
                    t = item.get("tool") or ""
                    if any(t == n or t.startswith(n) for n in comp_names):
                        # avoid matching rtok
                        if t.startswith("rtok"):
                            continue
                        comp_item = item
                        break
            notes = row.get("note") or ""
            if notes_field and row.get(notes_field):
                notes = str(row[notes_field])
            rtok_cell = cell_for_competitor(rtok_item, None) if rtok_item else "—"
            # Prefer a short tokens+anchors form for rtok
            if rtok_item and rtok_item.get("tokens") is not None:
                anc = rtok_item.get("anchors")
                rtok_cell = fmt_int(rtok_item["tokens"])
                if anc and anc != "n/a":
                    rtok_cell = f"{rtok_cell} ({anc})"
            if spec.get("status") == "not_measured" or not comp_names:
                comp_cell = "not measured" if reason else "—"
            else:
                # Long reasons belong in Method / RAW, not in every table cell.
                comp_cell = cell_for_competitor(comp_item, None)
                if comp_item is None and reason:
                    comp_cell = "not measured"
            rows_out.append(
                [case, fmt_int(raw), rtok_cell, comp_cell, notes]
            )
            # additional competitor variants in the same row? keep one column;
            # extra variants can be extra tables.

        # optional totals for numeric rows
        if selected and spec.get("totals", True):
            raw_sum = rtok_sum = comp_sum = 0
            n_raw = n_rtok = n_comp = 0
            for row in selected:
                raw = raw_of(row)
                if isinstance(raw, int):
                    raw_sum += raw
                    n_raw += 1
                rtok_item = first_tool(row, rtok_names)
                if rtok_item is None:
                    for item in row.get("results") or []:
                        if (item.get("tool") or "").startswith("rtok") and item.get("tokens") is not None:
                            rtok_item = item
                            break
                if rtok_item and rtok_item.get("tokens") is not None:
                    rtok_sum += rtok_item["tokens"]
                    n_rtok += 1
                comp_item = first_tool(row, comp_names) if comp_names else None
                if comp_item is None and comp_names:
                    for item in row.get("results") or []:
                        t = item.get("tool") or ""
                        if t.startswith("rtok"):
                            continue
                        if any(t == n or t.startswith(n) for n in comp_names) and item.get("tokens") is not None:
                            comp_item = item
                            break
                if comp_item and comp_item.get("tokens") is not None:
                    comp_sum += comp_item["tokens"]
                    n_comp += 1
            if n_raw == len(selected) and n_rtok == len(selected):
                comp_total = (
                    f"{fmt_int(comp_sum)} ({kept_pct(comp_sum, raw_sum)} kept)"
                    if n_comp == len(selected)
                    else ("not measured" + (f" ({reason})" if reason else ""))
                )
                rows_out.append(
                    [
                        "**Total**",
                        f"**{fmt_int(raw_sum)}**",
                        f"**{fmt_int(rtok_sum)} ({kept_pct(rtok_sum, raw_sum)} kept)**",
                        f"**{comp_total}**" if n_comp == len(selected) else comp_total,
                        "",
                    ]
                )

    for row in spec.get("extra_rows") or []:
        raw = row.get("raw")
        rtok = row.get("rtok")
        tool = row.get("tool")
        tool_cell = (
            fmt_int(tool)
            if tool is not None
            else (
                row.get("tool_cell")
                or ("not measured" if reason and row.get("tool_not_measured", True) else "—")
            )
        )
        rtok_cell = fmt_int(rtok) if rtok is not None else row.get("rtok_cell") or "—"
        if rtok is not None and raw not in (None, 0) and not row.get("rtok_cell"):
            if row.get("rtok_fid"):
                rtok_cell = f"{fmt_int(rtok)} ({row['rtok_fid']})"
        if tool is not None and row.get("tool_fid"):
            tool_cell = f"{fmt_int(tool)} ({row['tool_fid']})"
        rows_out.append(
            [
                row.get("case", ""),
                fmt_int(raw) if raw is not None else row.get("raw_cell", "—"),
                rtok_cell,
                tool_cell,
                row.get("notes", ""),
            ]
        )

    if not rows_out:
        if reason:
            lines.append(
                f"No measured competitor rows. Competitor status: not measured ({reason})."
            )
            lines.append("")
        return "\n".join(lines)

    lines.append("| " + " | ".join(header) + " |")
    lines.append("| " + " | ".join(["---", "---:", "---:", "---:", "---"]) + " |")
    for row in rows_out:
        # pad to 5
        while len(row) < 5:
            row.append("")
        lines.append("| " + " | ".join(row) + " |")
    lines.append("")
    return "\n".join(lines)


def render_raw_block(tool: dict, surfaces: dict, reason: str | None) -> str:
    surf_map = surfaces["surfaces"]
    lines = [
        "Figures below are from this campaign's Kotlin rtok "
        f"{surfaces.get('rtok_version', RTOK_VERSION_DEFAULT)} on the pinned corpus. "
        "Percentages are tokens kept (output / raw × 100). "
        "They are not rust rtok c14 token counts."
    ]
    lines.append("")
    for key in tool.get("surfaces") or []:
        s = surf_map[key]
        if s.get("prose"):
            lines.append(f"- **{s['label']}:** {s['prose']}")
            continue
        raw, rtok, pct = s["raw"], s["rtok"], s.get("kept_pct")
        if pct is None and raw:
            pct = round(100.0 * rtok / raw, 1)
        lines.append(
            f"- **{s['label']}:** raw {fmt_int(raw)} tokens → rtok {fmt_int(rtok)}"
            + (f" ({pct}% kept)" if pct is not None else "")
            + "."
        )
    lines.append("")
    name = tool.get("name") or tool["id"]
    if tool.get("status") == "measured":
        extra = tool.get("raw_competitor")
        if extra:
            lines.append(f"- **{name}:** {extra}")
        else:
            lines.append(
                f"- **{name}:** see the measurement table(s) above for per-case "
                "raw → tool tokens and kept % on the same corpus."
            )
    else:
        lines.append(
            f"- **{name}:** not measured ({reason or 'no offline measurement in this campaign'})."
        )
    lines.append("")
    return "\n".join(lines)


def bullets(items: list[str]) -> str:
    return "\n".join(f"- {item}" for item in items)


def frontmatter(tool: dict, date: str) -> str:
    version = tool.get("tool_version") or "not recorded"
    return "\n".join(
        [
            "---",
            f"date: {date}",
            f"rtok_version: {RTOK_VERSION_DEFAULT}",
            f"tool_version: {version}",
            f"tool_url: {tool.get('tool_url') or ''}",
            f"docs_url: {tool.get('docs_url') or tool.get('tool_url') or ''}",
            f"corpus_sha: {ARCHIVE_CORPUS_SHA}",
            f"seed: {SEED_DEFAULT}",
            f"tokenizer: {TOKENIZER_DEFAULT}",
            "---",
            "",
        ]
    )


def render_page(tool: dict, surfaces: dict, results_dir: Path, date: str, charts_dir: Path) -> str:
    name = tool.get("name") or tool["id"]
    reason = tool.get("not_measured_reason")
    parts: list[str] = [frontmatter(tool, date)]
    parts.append(f"# rtok vs {name}")
    parts.append("")
    if tool.get("intro"):
        parts.append(tool["intro"].rstrip())
        parts.append("")
    parts.append("## Method")
    parts.append("")
    parts.append(
        "This page is generated from the 2026-12-02 campaign: official Kotlin "
        f"[rtok]({RTOK_PRODUCT}) **{RTOK_VERSION_DEFAULT}** "
        f"([release]({RTOK_RELEASE})) run on the rust rtok corpus pinned at "
        f"[{ARCHIVE_CORPUS_SHA[:8]}]({CORPUS_TREE}) in the archived research "
        f"repo [pyrlyn-archive/rtok-experimental]({ARCHIVE_REPO}). "
        f"Seed **{SEED_DEFAULT}**, tokenizer **{TOKENIZER_DEFAULT}**. "
        "Each tool invocation uses a fresh `HOME` when the harness starts a subprocess. "
        "rtok command filters are invoked with `--no-ref` so the archive-pointer line is not counted."
    )
    parts.append("")
    parts.append(
        "Fidelity, when a cell includes an anchors figure, is **anchors-kept**: "
        "the share of distinct expected substrings still present in the tool output. "
        "For shell/git cases those anchors are SHAs (first 7 hex chars), "
        "`src|crates|tests|docs` paths, `untracked_NN.txt` names, and `ERROR`/`WARN` lines. "
        "For JSON, anchors are leaf keys and values. This is not an LLM eval. "
        "Path-list cases can report 0% anchors even when the listing is still useful, "
        "because filters rewrite paths (directory grouping, split dir/file)."
    )
    parts.append("")
    if tool.get("method_extra"):
        parts.append(tool["method_extra"].rstrip())
        parts.append("")
    parts.append(
        "Research background only (not this campaign's numbers): "
        f"[research.md @ 33bcb6f]({RESEARCH_MD}), "
        f"[c14 harness @ a031611]({C14_DIR}), "
        f"[old comparison pages @ a031611]({COMPARISON_DIR}). "
        "Do not mix rust rtok c14 token counts into the tables below."
    )
    parts.append("")
    if tool.get("status") != "measured":
        parts.append(
            f"**This campaign did not measure {name}.** Reason: {reason} "
            "The RAW block still reports rtok 0.19.0-pre.1 on the closest measured surface(s)."
        )
        parts.append("")

    parts.append("## Measurement")
    parts.append("")
    if tool.get("tables"):
        for spec in tool["tables"]:
            parts.append(render_table(spec, results_dir, reason))
    elif tool.get("status") != "measured":
        # Surface-based table so every page has a measurement section.
        extra_rows = []
        surf_map = surfaces["surfaces"]
        for key in tool.get("surfaces") or ["shell_12"]:
            s = surf_map[key]
            extra_rows.append(
                {
                    "case": s["label"],
                    "raw": s.get("raw"),
                    "rtok": s.get("rtok"),
                    "tool": None,
                    "notes": s.get("prose") or "",
                }
            )
        parts.append(
            render_table(
                {
                    "title": "rtok on the closest measured surface(s)",
                    "competitor_label": name,
                    "extra_rows": extra_rows,
                    "totals": False,
                },
                results_dir,
                reason,
            )
        )
    else:
        parts.append("See RAW before / after.")
        parts.append("")

    chart = f"rtok-vs-{tool['id']}.svg"
    svg = charts_dir / chart
    if not svg.exists():
        raise FileNotFoundError(
            f"missing chart {svg}; run scripts/compare/make_charts.py first"
        )
    parts.append("## Chart")
    parts.append("")
    parts.append(f"![rtok vs {name} token comparison](charts/{chart})")
    parts.append("")

    parts.append("## RAW before / after")
    parts.append("")
    parts.append(render_raw_block(tool, surfaces, reason))

    parts.append(f"## rtok vs {name}: where rtok is better / where rtok is worse")
    parts.append("")
    parts.append("### Where rtok is better")
    parts.append("")
    parts.append(bullets(tool.get("better") or ["Not stated."]))
    parts.append("")
    parts.append("### Where rtok is worse")
    parts.append("")
    parts.append(bullets(tool.get("worse") or ["Not stated."]))
    parts.append("")
    if tool.get("caveats"):
        parts.append("### Caveats")
        parts.append("")
        parts.append(bullets(tool["caveats"]))
        parts.append("")

    parts.append("## Links")
    parts.append("")
    url = tool.get("tool_url")
    docs = tool.get("docs_url") or url
    if url:
        parts.append(f"- {name} repository: {url}")
    if docs and docs != url:
        parts.append(f"- {name} docs: {docs}")
    parts.append(f"- rtok product: {RTOK_PRODUCT}")
    parts.append(f"- rtok {RTOK_VERSION_DEFAULT}: {RTOK_RELEASE}")
    parts.append(f"- Pinned corpus: {CORPUS_TREE}")
    parts.append(f"- Research write-up (archive): {RESEARCH_MD}")
    parts.append("")
    # trailing newline only
    text = "\n".join(parts)
    if not text.endswith("\n"):
        text += "\n"
    return text


# Cross-tool summary charts shown on index.md, in display order.
SUMMARY_CHARTS = [
    ("shell-tokens", "Shell output tokens: raw vs rtok vs rtk vs sqz"),
    ("json-toon", "JSON fixtures: rtok vs official TOON"),
    ("outline", "Source outline: raw vs rtok vs ctags"),
    ("repo-map", "Repository maps and packers"),
    ("graph-queries", "rtok graph queries vs git grep and diff"),
]


def render_summary_charts(charts_dir: Path | None) -> list[str]:
    """Return markdown lines for the summary charts that exist in charts_dir."""
    if charts_dir is None:
        return []
    present = [(stem, title) for stem, title in SUMMARY_CHARTS if (charts_dir / f"{stem}.svg").exists()]
    if not present:
        return []
    lines = ["## Summary charts", ""]
    for stem, title in present:
        lines += [f"### {title}", "", f"![{title}](charts/{stem}.svg)", ""]
    return lines


def render_index(tools: list[dict], date: str, charts_dir: Path | None = None) -> str:
    by_cat: dict[str, list[dict]] = {}
    for tool in tools:
        by_cat.setdefault(tool.get("category") or "other", []).append(tool)
    cat_order = [
        "command-output-filters",
        "formats",
        "compressing-proxies",
        "read-search-shell",
        "repo-maps",
        "code-graphs",
        "memory",
        "gateways",
        "platform",
        "tasks-session-sync",
        "other",
    ]
    cats = [c for c in cat_order if c in by_cat] + [c for c in sorted(by_cat) if c not in cat_order]

    lines = [
        "---",
        f"date: {date}",
        f"rtok_version: {RTOK_VERSION_DEFAULT}",
        f"corpus_sha: {ARCHIVE_CORPUS_SHA}",
        f"seed: {SEED_DEFAULT}",
        f"tokenizer: {TOKENIZER_DEFAULT}",
        "---",
        "",
        "# rtok comparisons",
        "",
        "Pairwise token-economy pages from the 2026-12-02 campaign: official Kotlin "
        f"[rtok]({RTOK_PRODUCT}) **{RTOK_VERSION_DEFAULT}** on the rust rtok corpus "
        f"pinned at [{ARCHIVE_CORPUS_SHA[:8]}]({CORPUS_TREE}) "
        f"(seed {SEED_DEFAULT}, {TOKENIZER_DEFAULT}).",
        "",
        "Every page is generated from `scripts/compare` (see `scripts/compare/README.md`). "
        "Rerun `python3 scripts/compare/run_all.py` to overwrite these files deterministically. "
        "Hand-written better/worse prose lives in `scripts/compare/data/tools/` and survives regen.",
        "",
        "Primary tables use only this campaign's rtok 0.19.0-pre.1 numbers. "
        "Rust rtok c14 figures are background only and are not mixed in. "
        "If a competitor could not be run offline on this corpus, the page says "
        "**not measured** and gives the reason; no numbers are invented.",
        "",
        f"Research background: [research.md]({RESEARCH_MD}) · [c14]({C14_DIR}) · "
        f"[old comparison pages]({COMPARISON_DIR}).",
        "",
    ]
    lines += render_summary_charts(charts_dir)
    lines += [
        "## Pages",
        "",
        "| Tool | Category | Status | Page |",
        "| --- | --- | --- | --- |",
    ]
    measured = not_measured = 0
    for cat in cats:
        for tool in sorted(by_cat[cat], key=lambda t: t["id"]):
            name = tool.get("name") or tool["id"]
            slug = f"rtok_vs_{tool['id']}.md"
            if tool.get("status") == "measured":
                status = "measured"
                measured += 1
            else:
                status = "not measured"
                not_measured += 1
            lines.append(f"| {name} | {cat} | {status} | [{slug}]({slug}) |")
    lines += [
        "",
        f"{measured} measured, {not_measured} not measured, "
        f"{len(tools)} pages in total.",
        "",
        "## Skipped by owner",
        "",
        "The following tools were excluded from this campaign by the owner "
        "(2026-12-02). There is **no** comparison page and **no** measurement "
        "(including no carry-over of earlier probes).",
        "",
        "| Tool | Reason |",
        "| --- | --- |",
    ]
    for item in SKIPPED_BY_OWNER:
        url = item.get("url")
        name = f"[{item['name']}]({url})" if url else item["name"]
        lines.append(f"| {name} | {item['reason']} |")
    lines.append("")
    return "\n".join(lines)


def load_tools(data_dir: Path) -> list[dict]:
    tools = []
    for path in sorted((data_dir / "tools").glob("*.json")):
        if path.name.startswith("_"):
            continue
        tool = load_json(path)
        tool.setdefault("id", path.stem)
        tools.append(tool)
    return tools


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=DEFAULT_ROOT, help="Repo root (contains docs/ and scripts/)")
    parser.add_argument("--date", default=DATE_DEFAULT, help="Frontmatter date (default 2026-12-02)")
    parser.add_argument("--out", type=Path, default=None, help="Output directory (default <root>/docs/compare)")
    args = parser.parse_args(argv)

    root = args.root.resolve()
    out = (args.out or (root / "docs" / "compare")).resolve()
    results_dir = out / "results"
    charts_dir = out / "charts"
    data_dir = HERE / "data"
    surfaces = load_json(data_dir / "surfaces.json")
    tools = load_tools(data_dir)
    if not tools:
        print("No tool data files in scripts/compare/data/tools/", file=sys.stderr)
        return 1

    out.mkdir(parents=True, exist_ok=True)
    charts_dir.mkdir(parents=True, exist_ok=True)

    # Remove previous generated pair pages so a shorter tool list cannot leave stale files.
    # Keep results/, charts/, and hand-written files that are not rtok_vs_*.md / index.md.
    existing = list(out.glob("rtok_vs_*.md"))
    written: set[Path] = set()
    for tool in tools:
        text = render_page(tool, surfaces, results_dir, args.date, charts_dir)
        path = out / f"rtok_vs_{tool['id']}.md"
        path.write_text(text, encoding="utf-8")
        written.add(path)
        print(f"wrote {path.relative_to(root)}")
    index = out / "index.md"
    index.write_text(render_index(tools, args.date, charts_dir), encoding="utf-8")
    print(f"wrote {index.relative_to(root)}")
    for stale in existing:
        if stale not in written:
            stale.unlink()
            print(f"removed stale {stale.relative_to(root)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
