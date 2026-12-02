#!/usr/bin/env python3
"""Draw one token-comparison chart per tool as docs/compare/charts/rtok-vs-<id>.svg.

Also redraws the five cross-tool summary charts (shell-tokens, json-toon,
outline, repo-map, graph-queries) from the same results JSONL, in the same
style. Output is SVG only: this script never writes or renders PNG.

stdlib only. The visual style is a verbatim mirror of pyrlyn/benchcharts
(pyrlyn-charts 0.1.0, commit 185ae4578c3ce4db594e1494c71e60ecb1d8e8eb) —
see the style-token block below. Tokens are inlined so this script stays
stdlib-only when copied into pyrlyn/rtok, which does not vendor benchcharts.
The same inputs always produce identical SVG bytes (no timestamps, no
prefers-color-scheme, no <style> or scripts).

Chart kinds
  measured     grouped horizontal bars: raw vs rtok vs competitor, with
               accent ratio badges vs the raw baseline
  not_measured RAW before/after for rtok on that tool's surfaces; the
               competitor slot is a dashed bar labelled "not measured",
               in the same bar geometry
"""
from __future__ import annotations

import argparse
import math
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))

from const import DATE_DEFAULT, RTOK_VERSION_DEFAULT, SEED_DEFAULT  # noqa: E402
from generate_pages import (  # noqa: E402
    first_tool,
    load_json,
    load_jsonl,
    load_tools,
    raw_of,
)

# ---------------------------------------------------------------------------
# Style tokens
#
# Mirrored from pyrlyn/benchcharts (package pyrlyn-charts 0.1.0),
# git commit 185ae4578c3ce4db594e1494c71e60ecb1d8e8eb
#   https://github.com/pyrlyn/benchcharts
#   src/pyrlyn_charts/theme.py   — palette, type, spacing
#   src/pyrlyn_charts/svg.py     — hairline cards (rx 12, rule opacity 0.32)
#   src/pyrlyn_charts/chart.py   — kicker, title, legend chips
#   src/pyrlyn_charts/bars.py    — bar height/gap, value labels, ratio badges
#   src/pyrlyn_charts/fmt.py     — tick / value / ratio formatting
#
# These mid-tone colours are chosen to read on both #ffffff and #0d1117.
# Do not add prefers-color-scheme: inside an <img> SVG it follows the OS,
# not the GitHub theme.
# ---------------------------------------------------------------------------

# theme.py
COLOR_OURS = "#3B7DF0"  # accent; 3.9:1 on white, 4.9:1 on #0d1117
COLOR_BASE = "#8B949E"  # baseline gray; 3.1:1 on white, 6.2:1 on #0d1117
COLOR_KEY = "#727B87"   # legend-key / text gray
COLOR_TEXT = "#727B87"  # 4.3:1 on #ffffff, 4.4:1 on #0d1117
COLOR_RULE = "#8B949E"  # hairlines and card outlines, always at low opacity
FONT_MONO = (
    "'IBM Plex Mono', 'JetBrains Mono', ui-monospace, 'SF Mono', "
    "SFMono-Regular, Menlo, Consolas, 'DejaVu Sans Mono', 'Liberation Mono', "
    "monospace"
)
FONT_SANS = (
    "Inter, ui-sans-serif, system-ui, -apple-system, 'Segoe UI', Roboto, "
    "'Helvetica Neue', Arial, sans-serif"
)
CHAR = 0.6        # monospace advance, in em (theme.py)
SANS_CHAR = 0.58  # conservative average sans advance, in em
MARGIN = 32       # around the whole chart
PAD = 20          # inside a card
CARD_GAP = 20     # between cards
RX = 3.5          # bar end radius

# svg.py / chart.py / bars.py geometry
CARD_RX = 12
CARD_STROKE_OPACITY = 0.32
LEGEND_CHIP_H = 26
LEGEND_CHIP_RX = 13
LEGEND_STROKE_OPACITY = 0.4
LEGEND_DOT_R = 4.5
LEGEND_OUTLINE_W = 10.5
LEGEND_OUTLINE_H = 8.5
LEGEND_OUTLINE_RX = 2.5
LEGEND_GAP = 8
LEGEND_PAD_X = 0.5
FILL_OPACITY_OUTLINE = 0.16
STROKE_WIDTH_OUTLINE = 1.5
AXIS_ZERO_OPACITY = 0.5
AXIS_GRID_OPACITY = 0.28
AXIS_DASHARRAY = "2 4"
BAR_H = 14
BAR_GAP = 3
GROUP_GAP = 8
LABEL_FS = 12
LINE_H = 15
HEAD_H = PAD + 46
AXIS_H = 52
HEADER_H = 26
TITLE_FS = 24
SUBTITLE_FS = 13
SUBTITLE_LINE = 18
KICKER_FS = 10.5
FOOTNOTE_FS = 12
FOOTNOTE_LINE = 19
CHIP_NOTE_FS = 10.5
CARD_TITLE_FS = 14
UNIT_FS = 10.5
BADGE_FS = 10.5
BADGE_H = 16
BADGE_RX = 8
BADGE_FILL_OPACITY = 0.14
VALUE_GAP = 7
CHART_WIDTH = 960
MIN_BAR_W = 2
MIN_PLOT_W = 60
NOT_MEASURED_BAR_W = 48
NOT_MEASURED_DASHARRAY = "3 3"

# Allowed SVG paint / font values (used by tests).
STYLE_COLORS = frozenset({COLOR_OURS, COLOR_BASE, COLOR_KEY, COLOR_TEXT, COLOR_RULE, "none"})
STYLE_FONTS = frozenset({FONT_MONO, FONT_SANS})

KIND_MEASURED = "measured"
KIND_NOT_MEASURED = "not_measured"
NOT_MEASURED_LABEL = "not measured"
CHART_STEM_PREFIX = "rtok-vs-"
KICKER = "RTOK · COMPARISON"
FOOTNOTE = (
    f"tiktoken o200k_base · corpus rust rtok 12ebeb97 (c14 fixture, seed {SEED_DEFAULT}) · "
    f"rtok {RTOK_VERSION_DEFAULT} · Europe/Kiev, {DATE_DEFAULT}. "
    "Lower tokens is better. Fidelity is in the pair page, not this chart."
)

SURFACE_SHORT = {
    "shell_12": "Shell (12 cases)",
    "shell_13": "Shell (13 cases)",
    "json_5": "JSON (5 fixtures)",
    "source_json_tree": "json_tree/mod.rs",
    "source_rules": "cat rules.rs",
    "log_app": "cat app.log",
    "diff_head5": "git diff HEAD~5",
    "diff_worktree": "git diff (worktree)",
    "repo_overview": "overview vs src/**/*.rs",
    "graph_estimate": "graph impact:estimate",
    "graph_register_mcp": "graph impact:register_mcp",
    "graph_review": "graph review HEAD~5",
    "memory_search": "memory search replies",
    "catalog_rtok": "rtok tools/list",
}

SUMMARY_CHARTS = [
    "shell-tokens",
    "json-toon",
    "outline",
    "repo-map",
    "graph-queries",
]


# ---------------------------------------------------------------------------
# Formatting (fmt.py at the same commit)
# ---------------------------------------------------------------------------


def fmt_value(v, decimals=None) -> str:
    if v is None:
        return "n/a"
    if decimals is not None:
        return f"{v:,.{decimals}f}"
    a = abs(v)
    if a >= 1000:
        return f"{v:,.0f}"
    if a >= 100:
        return f"{v:.0f}"
    if a >= 10:
        return f"{v:.1f}"
    if a >= 0.1:
        return f"{v:.2f}"
    if a == 0:
        return "0"
    return f"{v:.3g}"


def fmt_ratio(r: float) -> str:
    """Ratio to the raw baseline for the accent badge: 0.31× / 1.27× / 12×."""
    if r >= 10:
        return f"{r:.0f}\u00d7"
    if r < 0.01:
        return "<0.01\u00d7"
    return f"{r:.2f}\u00d7"


def fmt_tick(v, tick_max) -> str:
    if v == 0:
        return "0"
    if tick_max >= 1e6:
        return f"{v / 1e6:g}M"
    if tick_max >= 1e4:
        return f"{v / 1e3:g}k"
    if abs(v - round(v)) < 1e-9:
        return f"{v:,.0f}"
    return f"{v:g}"


def nice_ticks(vmax, target=4) -> list[float]:
    if not vmax or vmax <= 0:
        return [0, 1]
    raw = vmax / target
    mag = 10 ** math.floor(math.log10(raw))
    step = next(m * mag for m in (1, 2, 2.5, 5, 10) if m * mag >= raw)
    n = math.ceil(vmax / step - 1e-9)
    return [round(i * step, 10) for i in range(n + 1)]


def esc(s) -> str:
    return (
        str(s)
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace('"', "&quot;")
    )


def mono_w(s, size) -> float:
    return len(str(s)) * CHAR * size


def sans_w(s, size, bold=False) -> float:
    return len(str(s)) * (SANS_CHAR + (0.03 if bold else 0)) * size


def num(x) -> str:
    """Deterministic SVG coordinate: integers unadorned, otherwise one decimal."""
    if isinstance(x, int) or (isinstance(x, float) and x == int(x)):
        return str(int(x))
    return f"{x:.1f}"


# ---------------------------------------------------------------------------
# SVG primitives (svg.py / chart.py at the same commit)
# ---------------------------------------------------------------------------


def txt(x, y, s, size, fill=COLOR_TEXT, anchor="start", bold=False, sans=False, caps=False):
    a = [f'x="{num(x)}"', f'y="{num(y)}"', f'font-size="{size}"']
    if sans:
        a.append(f'font-family="{FONT_SANS}"')
    if bold:
        a.append('font-weight="700"')
    if caps:
        a.append('letter-spacing="0.8"')
        s = str(s).upper()
    if anchor != "start":
        a.append(f'text-anchor="{anchor}"')
    a.append(f'fill="{fill}"')
    return f'<text {" ".join(a)}>{esc(s)}</text>'


def card(out: list[str], x, y, w, h) -> None:
    """Hairline card outline, transparent fill."""
    out.append(
        f'<rect x="{num(x + 0.5)}" y="{num(y + 0.5)}" width="{num(w - 1)}" '
        f'height="{num(h - 1)}" rx="{CARD_RX}" fill="none" stroke="{COLOR_RULE}" '
        f'stroke-opacity="{CARD_STROKE_OPACITY}"/>'
    )


def card_head(out: list[str], x, y, title, note) -> None:
    out.append(txt(x + PAD, y + PAD + 11, title, CARD_TITLE_FS, bold=True, sans=True))
    if note:
        out.append(txt(x + PAD, y + PAD + 30, note, CHIP_NOTE_FS, sans=True, caps=True))


def legend_chip(out: list[str], x, y, name, color, style="solid") -> float:
    """One legend chip; returns its width. style: solid | outline | dashed."""
    cw = 34 + sans_w(name, 12)
    out.append(
        f'<rect x="{num(x + LEGEND_PAD_X)}" y="{num(y + LEGEND_PAD_X)}" width="{cw:.1f}" '
        f'height="{LEGEND_CHIP_H}" rx="{LEGEND_CHIP_RX}" fill="none" '
        f'stroke="{COLOR_RULE}" stroke-opacity="{LEGEND_STROKE_OPACITY}"/>'
    )
    if style == "outline":
        out.append(
            f'<rect x="{num(x + 12.75)}" y="{num(y + 8.75)}" width="{LEGEND_OUTLINE_W}" '
            f'height="{LEGEND_OUTLINE_H}" rx="{LEGEND_OUTLINE_RX}" fill="{color}" '
            f'fill-opacity="{FILL_OPACITY_OUTLINE}" stroke="{color}" '
            f'stroke-width="{STROKE_WIDTH_OUTLINE}"/>'
        )
    elif style == "dashed":
        out.append(
            f'<rect x="{num(x + 12.75)}" y="{num(y + 8.75)}" width="{LEGEND_OUTLINE_W}" '
            f'height="{LEGEND_OUTLINE_H}" rx="{LEGEND_OUTLINE_RX}" fill="none" '
            f'stroke="{color}" stroke-width="{STROKE_WIDTH_OUTLINE}" '
            f'stroke-dasharray="{NOT_MEASURED_DASHARRAY}"/>'
        )
    else:
        out.append(
            f'<circle cx="{num(x + 18)}" cy="{num(y + 13)}" r="{LEGEND_DOT_R}" fill="{color}"/>'
        )
    out.append(txt(x + 30, y + 17.2, name, 12, sans=True))
    return cw


def wrap_label(label: str, limit_px: float, size: int, max_lines: int = 3) -> list[str]:
    label = " ".join(str(label).split())
    if mono_w(label, size) <= limit_px:
        return [label]
    words = label.replace("/", "/ ").replace(":", ": ").split()
    lines: list[str] = []
    cur = ""
    for word in words:
        trial = word if not cur else f"{cur} {word}"
        if cur and mono_w(trial, size) > limit_px:
            lines.append(cur)
            cur = word
        else:
            cur = trial
    if cur:
        lines.append(cur)
    if len(lines) > max_lines:
        head, last = lines[: max_lines - 1], lines[max_lines - 1]
        while last and mono_w(last + "...", size) > limit_px:
            last = last[:-1]
        lines = head + [last + "..."]
    return lines or [label]


def wrap_sans(s: str, limit_px: float, size: int) -> list[str]:
    s = s or ""
    if sans_w(s, size) <= limit_px:
        return [s]
    lines, cur = [], ""
    for word in s.split(" "):
        cand = f"{cur} {word}" if cur else word
        if cur and sans_w(cand, size) > limit_px:
            lines.append(cur)
            cur = word
        else:
            cur = cand
    return lines + ([cur] if cur else [])


# ---------------------------------------------------------------------------
# Data (pair pages)
# ---------------------------------------------------------------------------


def chart_stem(tool_id: str) -> str:
    return f"{CHART_STEM_PREFIX}{tool_id}"


def _tokens(item: dict | None):
    if not item or item.get("error"):
        return None
    tok = item.get("tokens")
    return int(tok) if tok is not None else None


def _match_competitor(row: dict, names: list[str]):
    item = first_tool(row, names) if names else None
    if item is not None:
        return item
    for cand in row.get("results") or []:
        t = cand.get("tool") or ""
        if t.startswith("rtok"):
            continue
        if any(t == n or t.startswith(n) for n in names):
            return cand
    return None


def _match_rtok(row: dict, names: list[str]):
    item = first_tool(row, names)
    if item is not None:
        return item
    for cand in row.get("results") or []:
        if (cand.get("tool") or "").startswith("rtok"):
            return cand
    return None


def rows_from_spec(spec: dict, results_dir: Path) -> list[dict]:
    out: list[dict] = []
    default_rtok = None
    for extra in spec.get("extra_rows") or []:
        if extra.get("rtok") is not None and extra.get("tool") is None:
            if "overview" in (extra.get("case") or ""):
                default_rtok = int(extra["rtok"])
    if "source" in spec:
        path = results_dir / spec["source"]
        if path.exists():
            data = load_jsonl(path)
            cases = spec.get("cases")
            prefix = spec.get("case_prefix")
            contains = spec.get("case_contains")
            exclude = set(spec.get("exclude_cases") or [])
            rtok_names = spec.get("rtok_tools") or ["rtok"]
            competitor = spec.get("competitor")
            comp_names = spec.get("competitor_tools") or ([competitor] if competitor else [])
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
                rtok_item = _match_rtok(row, rtok_names)
                comp_item = _match_competitor(row, comp_names) if comp_names else None
                rec = {
                    "case": case,
                    "raw": raw_of(row),
                    "rtok": _tokens(rtok_item),
                    "competitor": _tokens(comp_item),
                    "competitor_missing": False,
                }
                if rec["rtok"] is None and default_rtok is not None:
                    rec["rtok"] = default_rtok
                if rec["raw"] is None and rec["rtok"] is None and rec["competitor"] is None:
                    continue
                out.append(rec)
    for extra in spec.get("extra_rows") or []:
        if extra.get("tool_cell") and extra.get("tool") is None and extra.get("rtok") is not None:
            if "overview" in (extra.get("case") or ""):
                continue
        raw, rtok, comp = extra.get("raw"), extra.get("rtok"), extra.get("tool")
        if raw is None and rtok is None and comp is None:
            continue
        out.append(
            {
                "case": extra.get("case") or "",
                "raw": int(raw) if raw is not None else None,
                "rtok": int(rtok) if rtok is not None else None,
                "competitor": int(comp) if comp is not None else None,
                "competitor_missing": False,
            }
        )
    return out


def series_for_tool(tool: dict, surfaces: dict, results_dir: Path) -> tuple[str, list[dict]]:
    if tool.get("status") == "measured":
        rows: list[dict] = []
        for spec in tool.get("tables") or []:
            rows.extend(rows_from_spec(spec, results_dir))
        seen: set[tuple] = set()
        unique: list[dict] = []
        for rec in rows:
            key = (rec["case"], rec["raw"], rec["rtok"], rec["competitor"])
            if key in seen:
                continue
            seen.add(key)
            unique.append(rec)
        if unique:
            return KIND_MEASURED, unique
    reason_rows: list[dict] = []
    surf_map = surfaces["surfaces"]
    for key in tool.get("surfaces") or ["shell_12"]:
        s = surf_map[key]
        reason_rows.append(
            {
                "case": SURFACE_SHORT.get(key) or s.get("label") or key,
                "raw": s.get("raw"),
                "rtok": s.get("rtok"),
                "competitor": None,
                "competitor_missing": True,
            }
        )
    kind = KIND_NOT_MEASURED if tool.get("status") != "measured" else KIND_MEASURED
    return kind, reason_rows


# ---------------------------------------------------------------------------
# Bar panel + chart frame
# ---------------------------------------------------------------------------


def _group_h(n_bars: int, n_label_lines: int) -> float:
    h = n_bars * (BAR_H + BAR_GAP) - BAR_GAP
    if n_label_lines > 1:
        h = max(h, n_label_lines * LINE_H)
    return h + GROUP_GAP


def draw_panel(out, x, y, w, title, note, unit, groups, series, kind) -> float:
    """Draw one faint rounded card of grouped bars. Returns the card height.

    groups: list of {label, values: {series_key: int|None}, missing: set of keys}
    series: list of {key, name, color, style} where style is solid|outline|dashed
    """
    labels = [g["label"] for g in groups]
    # Wrap labels against 40% of the inner width (bars.py label_max=0.4).
    iw = w - 2 * PAD
    limit = iw * 0.4 - 14
    wrapped = {id(g): wrap_label(g["label"], limit, LABEL_FS) for g in groups}
    body = 0.0
    for g in groups:
        nbar = sum(
            1
            for s in series
            if g["values"].get(s["key"]) is not None or s["key"] in g.get("missing", ())
        )
        # Always reserve a row for every series so measured and not-measured
        # charts share the same group geometry.
        nbar = len(series)
        body += _group_h(nbar, len(wrapped[id(g)]))
    height = HEAD_H + body - GROUP_GAP + AXIS_H
    card(out, x, y, w, height)
    card_head(out, x, y, title, note)

    ix = x + PAD
    label_bits = [line for g in groups for line in wrapped[id(g)]]
    for s in series:
        # Series names drawn at the bar (not used as group labels here).
        pass
    gutter = max([mono_w(s, LABEL_FS) for s in label_bits] or [0]) + 14
    values = [
        v
        for g in groups
        for v in g["values"].values()
        if isinstance(v, (int, float)) and v > 0
    ]
    # Value-label column width (direct labels just after the bar).
    val_strings = []
    for g in groups:
        for s in series:
            v = g["values"].get(s["key"])
            if v is not None:
                val_strings.append(fmt_value(v))
            elif s["key"] in g.get("missing", ()):
                val_strings.append(NOT_MEASURED_LABEL)
    val_w = max([mono_w(s, LABEL_FS) for s in val_strings] or [0]) + 10
    chips = any(s["key"] == "rtok" for s in series) and any(
        isinstance(g["values"].get("raw"), (int, float)) and g["values"]["raw"] for g in groups
    )
    chip_w = 52 if chips else 0
    px0 = ix + gutter
    pw = max(iw - gutter - val_w - chip_w, MIN_PLOT_W)
    vmax = max(values) if values else 1
    ticks = nice_ticks(vmax, target=4)
    tmax = ticks[-1] if ticks else 1

    def sx(v: float) -> float:
        return px0 + pw * v / tmax

    body_y = y + HEAD_H
    body_h = body - GROUP_GAP
    for t in ticks:
        gx = sx(t)
        if t == 0:
            out.append(
                f'<line x1="{num(gx)}" y1="{num(body_y - 4)}" x2="{num(gx)}" '
                f'y2="{num(body_y + body_h + 4)}" stroke="{COLOR_RULE}" '
                f'stroke-opacity="{AXIS_ZERO_OPACITY}"/>'
            )
        else:
            out.append(
                f'<line x1="{num(gx)}" y1="{num(body_y - 4)}" x2="{num(gx)}" '
                f'y2="{num(body_y + body_h + 4)}" stroke="{COLOR_RULE}" '
                f'stroke-opacity="{AXIS_GRID_OPACITY}" stroke-dasharray="{AXIS_DASHARRAY}"/>'
            )
        out.append(txt(round(gx, 1), body_y + body_h + 20, fmt_tick(t, tmax), CHIP_NOTE_FS, anchor="middle"))
    if unit:
        out.append(
            txt(round(px0 + pw / 2, 1), body_y + body_h + 40, unit, UNIT_FS, sans=True, anchor="middle")
        )

    cy = body_y
    for g in groups:
        lines = wrapped[id(g)]
        gh = _group_h(len(series), len(lines)) - GROUP_GAP
        if g["label"]:
            first = cy + gh / 2 + 4 - (len(lines) - 1) * LINE_H / 2
            for li, line in enumerate(lines):
                out.append(txt(px0 - 10, first + li * LINE_H, line, LABEL_FS, anchor="end"))
        by = cy
        raw = g["values"].get("raw")
        for s in series:
            col = s["color"]
            style = s["style"]
            ty = by + BAR_H / 2 + 4
            rx = min(RX, BAR_H / 2)
            val = g["values"].get(s["key"])
            missing = s["key"] in g.get("missing", ()) or (s["key"] == "competitor" and val is None and kind == KIND_NOT_MEASURED)
            if missing and val is None:
                out.append(
                    f'<rect x="{num(px0 + 0.75)}" y="{num(by + 0.75)}" '
                    f'width="{num(NOT_MEASURED_BAR_W - 1.5)}" height="{num(BAR_H - 1.5)}" '
                    f'rx="{rx}" fill="none" stroke="{COLOR_RULE}" '
                    f'stroke-width="{STROKE_WIDTH_OUTLINE}" '
                    f'stroke-dasharray="{NOT_MEASURED_DASHARRAY}"/>'
                )
                out.append(txt(round(px0 + NOT_MEASURED_BAR_W + VALUE_GAP, 1), ty, NOT_MEASURED_LABEL, LABEL_FS))
            elif val is None:
                pass
            else:
                bw = max(pw * (val / tmax), MIN_BAR_W)
                if style == "outline":
                    out.append(
                        f'<rect x="{num(px0 + 0.75)}" y="{num(by + 0.75)}" '
                        f'width="{max(bw - 1.5, 0.5):.1f}" height="{num(BAR_H - 1.5)}" '
                        f'rx="{rx}" fill="{col}" fill-opacity="{FILL_OPACITY_OUTLINE}" '
                        f'stroke="{col}" stroke-width="{STROKE_WIDTH_OUTLINE}"/>'
                    )
                else:
                    out.append(
                        f'<rect x="{num(px0)}" y="{num(by)}" width="{num(round(bw, 1))}" '
                        f'height="{BAR_H}" rx="{rx}" fill="{col}"/>'
                    )
                fill = COLOR_OURS if s["key"] == "rtok" else COLOR_TEXT
                bold = s["key"] == "rtok" and style == "solid"
                out.append(txt(round(px0 + bw + VALUE_GAP, 1), ty, fmt_value(val), LABEL_FS, fill=fill, bold=bold))
                # Accent ratio badge vs the raw baseline (rtok only, as in bars.py).
                if chips and s["key"] == "rtok" and isinstance(raw, (int, float)) and raw and val is not None:
                    r = fmt_ratio(val / raw)
                    cw = mono_w(r, BADGE_FS) + 12
                    cxr = ix + iw
                    out.append(
                        f'<rect x="{num(cxr - cw)}" y="{num(by + BAR_H / 2 - 8)}" width="{num(cw)}" '
                        f'height="{BADGE_H}" rx="{BADGE_RX}" fill="{COLOR_OURS}" '
                        f'fill-opacity="{BADGE_FILL_OPACITY}"/>'
                    )
                    out.append(
                        txt(round(cxr - cw / 2, 1), by + BAR_H / 2 + 3.8, r, BADGE_FS,
                            fill=COLOR_OURS, anchor="middle", bold=True)
                    )
            by += BAR_H + BAR_GAP
        cy += gh + GROUP_GAP
    return height


def draw_chart_svg(
    title: str,
    subtitle: str,
    footnote: str,
    legend: list[tuple[str, str, str]],
    panels: list[tuple[str, str, str, list, list, str]],
    kicker: str = KICKER,
    width: int = CHART_WIDTH,
) -> str:
    """Assemble kicker, title, subtitle, legend chips, one column of cards, footnote.

    legend items are (name, color, style).
    panels items are (title, note, unit, groups, series, kind).
    """
    inner = width - 2 * MARGIN
    out: list[str] = []
    y = MARGIN
    if kicker:
        out.append(txt(MARGIN, y + 8, kicker, KICKER_FS, fill=COLOR_OURS, sans=True, caps=True, bold=True))
    out.append(txt(MARGIN, y + 38, title, TITLE_FS, sans=True, bold=True))
    sub = wrap_sans(subtitle, inner, SUBTITLE_FS)
    for i, line in enumerate(sub):
        out.append(txt(MARGIN, y + 62 + SUBTITLE_LINE * i, line, SUBTITLE_FS, sans=True))
    y += 82 + SUBTITLE_LINE * (len(sub) - 1)
    if legend:
        lx = MARGIN
        for name, color, style in legend:
            lx += legend_chip(out, lx, y, name, color, style) + LEGEND_GAP
        y += LEGEND_CHIP_H
    y += 26
    for title_p, note, unit, groups, series, kind in panels:
        h = draw_panel(out, MARGIN, y, inner, title_p, note, unit, groups, series, kind)
        y += h + CARD_GAP
    if footnote:
        y += 2
        for line in wrap_sans(footnote, inner, FOOTNOTE_FS):
            out.append(txt(MARGIN, y + 10, line, FOOTNOTE_FS, sans=True))
            y += FOOTNOTE_LINE
        H = int(math.ceil(y + MARGIN - 6))
    else:
        H = int(math.ceil(y - CARD_GAP + MARGIN))
    head = (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{H}" '
        f'viewBox="0 0 {width} {H}" role="img" aria-label="{esc(title)}" '
        f'font-family="{FONT_MONO}">\n'
        f"<title>{esc(title)}</title>\n"
    )
    return head + "\n".join(out) + "\n</svg>\n"


def pair_series(comp_name: str, kind: str) -> list[dict]:
    """raw (base solid), rtok (ours solid), competitor (base outline or dashed)."""
    comp_style = "dashed" if kind == KIND_NOT_MEASURED else "outline"
    return [
        {"key": "raw", "name": "raw", "color": COLOR_BASE, "style": "solid"},
        {"key": "rtok", "name": "rtok", "color": COLOR_OURS, "style": "solid"},
        {"key": "competitor", "name": comp_name, "color": COLOR_BASE, "style": comp_style},
    ]


def rows_to_groups(rows: list[dict], kind: str) -> list[dict]:
    groups = []
    for rec in rows:
        missing = set()
        if rec.get("competitor_missing") or (
            kind == KIND_NOT_MEASURED and rec.get("competitor") is None
        ):
            missing.add("competitor")
        groups.append(
            {
                "label": rec["case"],
                "values": {
                    "raw": rec.get("raw"),
                    "rtok": rec.get("rtok"),
                    "competitor": rec.get("competitor"),
                },
                "missing": missing,
            }
        )
    return groups


def render_pair(tool: dict, kind: str, rows: list[dict]) -> str:
    name = tool.get("name") or tool["id"]
    comp_name = name
    if kind == KIND_MEASURED:
        for spec in tool.get("tables") or []:
            if spec.get("competitor_label") or spec.get("competitor"):
                comp_name = spec.get("competitor_label") or spec.get("competitor")
                break
    else:
        comp_name = NOT_MEASURED_LABEL
    series = pair_series(comp_name, kind)
    if kind == KIND_MEASURED:
        subtitle = (
            "tokens (tiktoken o200k_base). Bars show raw, rtok, and the competitor. "
            "The accent badge is rtok as a ratio of the raw baseline."
        )
        note = "LOWER TOKENS IS BETTER"
    else:
        subtitle = (
            "rtok RAW before/after on the closest measured surface. "
            "The competitor slot is not measured."
        )
        note = "COMPETITOR NOT MEASURED ON THIS CORPUS"
    legend = [
        ("raw", COLOR_BASE, "solid"),
        ("rtok", COLOR_OURS, "solid"),
        (comp_name, COLOR_BASE, "dashed" if kind == KIND_NOT_MEASURED else "outline"),
    ]
    groups = rows_to_groups(rows, kind)
    return draw_chart_svg(
        title=f"rtok vs {name}",
        subtitle=subtitle,
        footnote=FOOTNOTE,
        legend=legend,
        panels=[("Tokens", note, "tokens (o200k_base)", groups, series, kind)],
    )


# ---------------------------------------------------------------------------
# Summary charts (same results JSONL, same style tokens)
# ---------------------------------------------------------------------------


def _tool_tokens(row: dict, *names: str):
    for n in names:
        item = first_tool(row, [n])
        tok = _tokens(item)
        if tok is not None:
            return tok
    for cand in row.get("results") or []:
        t = cand.get("tool") or ""
        if any(t == n or t.startswith(n) for n in names):
            return _tokens(cand)
    return None


def summary_shell(results_dir: Path) -> str:
    rows = load_jsonl(results_dir / "shell.jsonl")
    git, other = [], []
    for row in rows:
        rec = {
            "label": row["case"],
            "values": {
                "raw": raw_of(row),
                "rtok": _tool_tokens(row, "rtok"),
                "sqz": _tool_tokens(row, "sqz"),
                "rtk": _tool_tokens(row, "rtk"),
            },
            "missing": set(),
        }
        (git if row["case"].startswith("git ") else other).append(rec)
    series = [
        {"key": "raw", "name": "raw", "color": COLOR_BASE, "style": "solid"},
        {"key": "rtok", "name": "rtok", "color": COLOR_OURS, "style": "solid"},
        {"key": "sqz", "name": "sqz", "color": COLOR_BASE, "style": "outline"},
        {"key": "rtk", "name": "rtk", "color": COLOR_KEY, "style": "solid"},
    ]
    legend = [
        ("raw", COLOR_BASE, "solid"),
        ("rtok", COLOR_OURS, "solid"),
        ("sqz", COLOR_BASE, "outline"),
        ("rtk", COLOR_KEY, "solid"),
    ]
    return draw_chart_svg(
        title="Shell output tokens: raw vs rtok vs rtk vs sqz",
        subtitle="Same c14 shell cases and seeded worktree. rtok run --no-ref, sqz compress --cmd, rtk <stem>.",
        footnote=FOOTNOTE,
        legend=legend,
        panels=[
            ("Git", "LOWER IS BETTER", "tokens (o200k_base)", git, series, KIND_MEASURED),
            ("Other commands", "LOWER IS BETTER", "tokens (o200k_base)", other, series, KIND_MEASURED),
        ],
    )


def summary_json(results_dir: Path) -> str:
    rows = load_jsonl(results_dir / "json_toon.jsonl")
    groups = [
        {
            "label": row["case"],
            "values": {
                "raw": raw_of(row),
                "rtok": _tool_tokens(row, "rtok"),
                "toon": _tool_tokens(row, "toon"),
            },
            "missing": set(),
        }
        for row in rows
    ]
    series = [
        {"key": "raw", "name": "raw", "color": COLOR_BASE, "style": "solid"},
        {"key": "rtok", "name": "rtok", "color": COLOR_OURS, "style": "solid"},
        {"key": "toon", "name": "TOON", "color": COLOR_BASE, "style": "outline"},
    ]
    return draw_chart_svg(
        title="JSON fixtures: rtok vs official TOON",
        subtitle="Five fixtures including web/package.json. Leaf-kept fidelity is on the pair page.",
        footnote=FOOTNOTE,
        legend=[("raw", COLOR_BASE, "solid"), ("rtok", COLOR_OURS, "solid"), ("TOON", COLOR_BASE, "outline")],
        panels=[("JSON", "LOWER TOKENS IS BETTER", "tokens (o200k_base)", groups, series, KIND_MEASURED)],
    )


def summary_outline(results_dir: Path) -> str:
    rows = load_jsonl(results_dir / "outline.jsonl")
    groups = [
        {
            "label": row["case"],
            "values": {
                "raw": raw_of(row),
                "rtok": _tool_tokens(row, "rtok"),
                "ctags": _tool_tokens(row, "universal-ctags", "ctags"),
            },
            "missing": set(),
        }
        for row in rows
    ]
    series = [
        {"key": "raw", "name": "raw", "color": COLOR_BASE, "style": "solid"},
        {"key": "rtok", "name": "rtok", "color": COLOR_OURS, "style": "solid"},
        {"key": "ctags", "name": "ctags", "color": COLOR_BASE, "style": "outline"},
    ]
    return draw_chart_svg(
        title="Source outline: raw vs rtok vs ctags",
        subtitle="src/plugins/json_tree/mod.rs. rtok is a cmd/read filter; ctags is a symbol table.",
        footnote=FOOTNOTE,
        legend=[("raw", COLOR_BASE, "solid"), ("rtok", COLOR_OURS, "solid"), ("ctags", COLOR_BASE, "outline")],
        panels=[("Outline", "DIFFERENT ARTIFACTS", "tokens (o200k_base)", groups, series, KIND_MEASURED)],
    )


def summary_repo(results_dir: Path) -> str:
    rows = load_jsonl(results_dir / "repo_pack.jsonl")
    overview = 158
    groups = []
    for row in rows:
        case = row["case"]
        tok = None
        if row.get("results"):
            tok = row["results"][0].get("tokens")
        groups.append(
            {
                "label": case,
                "values": {
                    "raw": raw_of(row),
                    "rtok": overview,
                    "tool": tok,
                },
                "missing": set(),
            }
        )
    series = [
        {"key": "raw", "name": "raw src/**/*.rs", "color": COLOR_BASE, "style": "solid"},
        {"key": "rtok", "name": "rtok overview", "color": COLOR_OURS, "style": "solid"},
        {"key": "tool", "name": "map / pack", "color": COLOR_BASE, "style": "outline"},
    ]
    return draw_chart_svg(
        title="Repository maps and packers",
        subtitle="Raw is tiktoken o200k_base over src/**/*.rs. rtok is graph export --level overview (158 tokens).",
        footnote=FOOTNOTE,
        legend=[
            ("raw src/**/*.rs", COLOR_BASE, "solid"),
            ("rtok overview", COLOR_OURS, "solid"),
            ("map / pack", COLOR_BASE, "outline"),
        ],
        panels=[("Repo maps", "ORIENTATION VS SOURCE PACK", "tokens (o200k_base)", groups, series, KIND_MEASURED)],
    )


def summary_graph(results_dir: Path) -> str:
    rows = load_jsonl(results_dir / "graph.jsonl")
    groups = []
    for row in rows:
        case = row["case"]
        if case == "export:symbols":
            continue  # 8M-token dump, not an orientation/query chart
        rtok = None
        for cand in row.get("results") or []:
            t = cand.get("tool") or ""
            if "review" in case and "graph review" in t:
                rtok = _tokens(cand)
                break
            if t.startswith("rtok") and "filter" not in t:
                rtok = _tokens(cand)
        if rtok is None:
            rtok = _tool_tokens(row, "rtok")
        groups.append(
            {
                "label": case,
                "values": {"raw": raw_of(row), "rtok": rtok},
                "missing": set(),
            }
        )
    series = [
        {"key": "raw", "name": "git grep / diff", "color": COLOR_BASE, "style": "solid"},
        {"key": "rtok", "name": "rtok graph", "color": COLOR_OURS, "style": "solid"},
    ]
    return draw_chart_svg(
        title="rtok graph queries vs git grep and diff",
        subtitle="Raw is git grep -n -w <sym> -- src, or git diff HEAD~5 HEAD. export:symbols is omitted.",
        footnote=FOOTNOTE,
        legend=[("git grep / diff", COLOR_BASE, "solid"), ("rtok graph", COLOR_OURS, "solid")],
        panels=[("Graph queries", "LOWER TOKENS IS BETTER", "tokens (o200k_base)", groups, series, KIND_MEASURED)],
    )


SUMMARY_BUILDERS = {
    "shell-tokens": summary_shell,
    "json-toon": summary_json,
    "outline": summary_outline,
    "repo-map": summary_repo,
    "graph-queries": summary_graph,
}


# ---------------------------------------------------------------------------
# Drive
# ---------------------------------------------------------------------------


def write_svg(path: Path, svg: str) -> None:
    path.write_text(svg, encoding="utf-8", newline="\n")


def build_all(root: Path) -> list[tuple[str, str, Path]]:
    """Write every pair chart and the five summary charts. SVG only."""
    data_dir = HERE / "data"
    surfaces = load_json(data_dir / "surfaces.json")
    tools = load_tools(data_dir)
    out_dir = root / "docs" / "compare" / "charts"
    out_dir.mkdir(parents=True, exist_ok=True)
    results_dir = root / "docs" / "compare" / "results"
    written: list[tuple[str, str, Path]] = []
    for tool in tools:
        kind, rows = series_for_tool(tool, surfaces, results_dir)
        svg = render_pair(tool, kind, rows)
        path = out_dir / f"{chart_stem(tool['id'])}.svg"
        write_svg(path, svg)
        written.append((tool["id"], kind, path))
        print(f"wrote {path.relative_to(root)} ({kind}, {len(rows)} groups)")
    for stem, builder in SUMMARY_BUILDERS.items():
        svg = builder(results_dir)
        path = out_dir / f"{stem}.svg"
        write_svg(path, svg)
        written.append((stem, "summary", path))
        print(f"wrote {path.relative_to(root)} (summary)")
    # Drop leftover PNGs so a rerun cannot leave mixed output behind.
    for png in sorted(out_dir.glob("*.png")):
        png.unlink()
        print(f"removed leftover {png.relative_to(root)}")
    return written


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=HERE.parents[1], help="Repo root")
    args = parser.parse_args(argv)
    root = args.root.resolve()
    written = build_all(root)
    n_pair = sum(1 for _i, k, _p in written if k in {KIND_MEASURED, KIND_NOT_MEASURED})
    n_sum = sum(1 for _i, k, _p in written if k == "summary")
    n_meas = sum(1 for _i, k, _p in written if k == KIND_MEASURED)
    n_miss = sum(1 for _i, k, _p in written if k == KIND_NOT_MEASURED)
    print(
        f"charts: {n_pair} pair SVG ({n_meas} measured, {n_miss} not measured), "
        f"{n_sum} summary SVG; no PNG written"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
