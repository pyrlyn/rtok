#!/usr/bin/env python3
"""Draw one token-comparison chart per tool as docs/compare/charts/rtok-vs-<id>.{svg,png}.

stdlib only: no new third-party packages. `benchcharts` is not importable in a
stock environment, and the earlier ad-hoc pair charts used pyrlyn-charts, which
this pipeline does not require. SVG and PNG are written with the standard
library so the same inputs always produce identical bytes (no timestamps, no
tIME chunks, zlib level 9).

Chart kinds
  measured     grouped horizontal bars: raw vs rtok vs competitor, with % kept
  not_measured RAW before/after for rtok on that tool's surfaces; the
               competitor slot is labelled "not measured" and has no token bar
"""
from __future__ import annotations

import argparse
import json
import struct
import sys
import zlib
from pathlib import Path

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))

from const import (  # noqa: E402
    DATE_DEFAULT,
    RTOK_VERSION_DEFAULT,
    SEED_DEFAULT,
)
from generate_pages import (  # noqa: E402
    first_tool,
    load_json,
    load_jsonl,
    load_tools,
    raw_of,
)

# ---------------------------------------------------------------------------
# Named layout and colour constants
# ---------------------------------------------------------------------------

CANVAS_WIDTH = 1100
PAD_L = 16
PAD_R = 16
PAD_TOP = 20
PAD_BOTTOM = 36
TITLE_Y = 36
SUB_Y = 56
LEGEND_Y = 78
LABEL_COL = 300
BAR_AREA = 560
VALUE_COL = 200
VALUE_GAP = 8
BAR_H = 14
BAR_GAP = 6
GROUP_GAP = 12
TICK_H = 18
FOOT_GAP = 16
# PLOT_TOP is computed after wrapping the subtitle.
PLOT_TOP_MIN = 100

COLOR_BG = (255, 255, 255)
COLOR_TEXT = (0x24, 0x29, 0x2F)
COLOR_MUTED = (0x57, 0x60, 0x6A)
COLOR_GRID = (0xD0, 0xD7, 0xDE)
COLOR_AXIS = (0x8B, 0x94, 0x9E)
COLOR_RAW = (0x8B, 0x94, 0x9E)
COLOR_RTOK = (0x3B, 0x7D, 0xF0)
COLOR_COMP = (0xD9, 0x77, 0x06)
COLOR_HATCH = (0x8B, 0x94, 0x9E)

HEX_BG = "#FFFFFF"
HEX_TEXT = "#24292F"
HEX_MUTED = "#57606A"
HEX_GRID = "#D0D7DE"
HEX_AXIS = "#8B949E"
HEX_RAW = "#8B949E"
HEX_RTOK = "#3B7DF0"
HEX_COMP = "#D97706"

CHART_STEM_PREFIX = "rtok-vs-"
KIND_MEASURED = "measured"
KIND_NOT_MEASURED = "not_measured"
NOT_MEASURED_LABEL = "not measured"
ZLIB_LEVEL = 9
PNG_RGB = 2  # colour type: 8-bit RGB, no alpha
FONT_SCALE_BODY = 2
FONT_SCALE_TITLE = 3
GLYPH_W = 5
GLYPH_H = 7
GLYPH_PAD = 1
LABEL_MAX_CHARS = 28

FOOTNOTE = (
    f"tiktoken o200k_base | corpus 12ebeb97 | seed {SEED_DEFAULT} | "
    f"rtok {RTOK_VERSION_DEFAULT} | {DATE_DEFAULT} | lower tokens is better"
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

# 5x7 glyphs, five column bytes, bit 0 = top row. ASCII subset used on charts.
# fmt: off
FONT_5X7: dict[str, tuple[int, int, int, int, int]] = {
    " ": (0, 0, 0, 0, 0),
    "!": (0, 0, 0x5F, 0, 0),
    "#": (0x14, 0x3E, 0x14, 0x3E, 0x14),
    "%": (0x23, 0x13, 0x08, 0x64, 0x62),
    "(": (0, 0x1C, 0x22, 0x41, 0),
    ")": (0, 0x41, 0x22, 0x1C, 0),
    "*": (0x2A, 0x1C, 0x3E, 0x1C, 0x2A),
    "+": (0x08, 0x08, 0x3E, 0x08, 0x08),
    ",": (0, 0x50, 0x30, 0, 0),
    "-": (0x08, 0x08, 0x08, 0x08, 0x08),
    ".": (0, 0x60, 0x60, 0, 0),
    "/": (0x20, 0x10, 0x08, 0x04, 0x02),
    "0": (0x3E, 0x51, 0x49, 0x45, 0x3E),
    "1": (0, 0x42, 0x7F, 0x40, 0),
    "2": (0x42, 0x61, 0x51, 0x49, 0x46),
    "3": (0x21, 0x41, 0x45, 0x4B, 0x31),
    "4": (0x18, 0x14, 0x12, 0x7F, 0x10),
    "5": (0x27, 0x45, 0x45, 0x45, 0x39),
    "6": (0x3C, 0x4A, 0x49, 0x49, 0x30),
    "7": (0x01, 0x71, 0x09, 0x05, 0x03),
    "8": (0x36, 0x49, 0x49, 0x49, 0x36),
    "9": (0x06, 0x49, 0x49, 0x29, 0x1E),
    ":": (0, 0x36, 0x36, 0, 0),
    "<": (0x08, 0x14, 0x22, 0x41, 0),
    "=": (0x14, 0x14, 0x14, 0x14, 0x14),
    ">": (0, 0x41, 0x22, 0x14, 0x08),
    "?": (0x02, 0x01, 0x51, 0x09, 0x06),
    "A": (0x7E, 0x11, 0x11, 0x11, 0x7E),
    "B": (0x7F, 0x49, 0x49, 0x49, 0x36),
    "C": (0x3E, 0x41, 0x41, 0x41, 0x22),
    "D": (0x7F, 0x41, 0x41, 0x22, 0x1C),
    "E": (0x7F, 0x49, 0x49, 0x49, 0x41),
    "F": (0x7F, 0x09, 0x09, 0x09, 0x01),
    "G": (0x3E, 0x41, 0x49, 0x49, 0x7A),
    "H": (0x7F, 0x08, 0x08, 0x08, 0x7F),
    "I": (0, 0x41, 0x7F, 0x41, 0),
    "J": (0x20, 0x40, 0x41, 0x3F, 0x01),
    "K": (0x7F, 0x08, 0x14, 0x22, 0x41),
    "L": (0x7F, 0x40, 0x40, 0x40, 0x40),
    "M": (0x7F, 0x02, 0x0C, 0x02, 0x7F),
    "N": (0x7F, 0x04, 0x08, 0x10, 0x7F),
    "O": (0x3E, 0x41, 0x41, 0x41, 0x3E),
    "P": (0x7F, 0x09, 0x09, 0x09, 0x06),
    "Q": (0x3E, 0x41, 0x51, 0x21, 0x5E),
    "R": (0x7F, 0x09, 0x19, 0x29, 0x46),
    "S": (0x26, 0x49, 0x49, 0x49, 0x32),
    "T": (0x01, 0x01, 0x7F, 0x01, 0x01),
    "U": (0x3F, 0x40, 0x40, 0x40, 0x3F),
    "V": (0x1F, 0x20, 0x40, 0x20, 0x1F),
    "W": (0x3F, 0x40, 0x38, 0x40, 0x3F),
    "X": (0x63, 0x14, 0x08, 0x14, 0x63),
    "Y": (0x07, 0x08, 0x70, 0x08, 0x07),
    "Z": (0x61, 0x51, 0x49, 0x45, 0x43),
    "[": (0, 0x7F, 0x41, 0x41, 0),
    "]": (0, 0x41, 0x41, 0x7F, 0),
    "_": (0x40, 0x40, 0x40, 0x40, 0x40),
    "a": (0x20, 0x54, 0x54, 0x54, 0x78),
    "b": (0x7F, 0x48, 0x44, 0x44, 0x38),
    "c": (0x38, 0x44, 0x44, 0x44, 0x20),
    "d": (0x38, 0x44, 0x44, 0x48, 0x7F),
    "e": (0x38, 0x54, 0x54, 0x54, 0x18),
    "f": (0x08, 0x7E, 0x09, 0x01, 0x02),
    "g": (0x08, 0x54, 0x54, 0x54, 0x3C),
    "h": (0x7F, 0x08, 0x04, 0x04, 0x78),
    "i": (0, 0x44, 0x7D, 0x40, 0),
    "j": (0x20, 0x40, 0x44, 0x3D, 0),
    "k": (0x7F, 0x10, 0x28, 0x44, 0),
    "l": (0, 0x41, 0x7F, 0x40, 0),
    "m": (0x7C, 0x04, 0x18, 0x04, 0x78),
    "n": (0x7C, 0x08, 0x04, 0x04, 0x78),
    "o": (0x38, 0x44, 0x44, 0x44, 0x38),
    "p": (0x7C, 0x14, 0x14, 0x14, 0x08),
    "q": (0x08, 0x14, 0x14, 0x18, 0x7C),
    "r": (0x7C, 0x08, 0x04, 0x04, 0x08),
    "s": (0x48, 0x54, 0x54, 0x54, 0x20),
    "t": (0x04, 0x3F, 0x44, 0x40, 0x20),
    "u": (0x3C, 0x40, 0x40, 0x20, 0x7C),
    "v": (0x1C, 0x20, 0x40, 0x20, 0x1C),
    "w": (0x3C, 0x40, 0x30, 0x40, 0x3C),
    "x": (0x44, 0x28, 0x10, 0x28, 0x44),
    "y": (0x0C, 0x50, 0x50, 0x50, 0x3C),
    "z": (0x44, 0x64, 0x54, 0x4C, 0x44),
    "~": (0x08, 0x04, 0x08, 0x10, 0x08),
    "'": (0, 0x07, 0x00, 0, 0),
    "|": (0, 0, 0x7F, 0, 0),
}
# fmt: on


def chart_stem(tool_id: str) -> str:
    return f"{CHART_STEM_PREFIX}{tool_id}"


def xml_escape(text: str) -> str:
    return (
        text.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace('"', "&quot;")
    )


def shorten(label: str, limit: int = LABEL_MAX_CHARS) -> str:
    label = " ".join(label.split())
    if len(label) <= limit:
        return label
    return label[: limit - 3] + "..."


def text_width(s: str, scale: int) -> int:
    return len(s) * (GLYPH_W + GLYPH_PAD) * scale


def fit_label(label: str, max_px: int, scale: int = FONT_SCALE_BODY) -> str:
    label = " ".join(label.split())
    if text_width(label, scale) <= max_px:
        return label
    ellipsis = "..."
    keep = label
    while keep and text_width(keep + ellipsis, scale) > max_px:
        keep = keep[:-1]
    return (keep + ellipsis) if keep else ellipsis


def wrap_text(s: str, max_px: int, scale: int = FONT_SCALE_BODY) -> list[str]:
    words = s.split()
    lines: list[str] = []
    cur = ""
    for word in words:
        trial = word if not cur else f"{cur} {word}"
        if text_width(trial, scale) <= max_px:
            cur = trial
            continue
        if cur:
            lines.append(cur)
        cur = word
    if cur:
        lines.append(cur)
    return lines or [s]


def fmt_int(n: int) -> str:
    return f"{n:,}"


def fmt_kept(value: int | None, raw: int | None) -> str:
    if value is None or raw in (None, 0):
        return ""
    pct = 100.0 * value / raw
    if 0 < pct < 0.1:
        return " (<0.1%)"
    return f" ({pct:.1f}%)"


def pretty_tick(n: int) -> str:
    if n == 0:
        return "0"
    if n >= 1_000_000:
        q = n / 1_000_000
        return f"{q:.1f}M" if q != int(q) else f"{int(q)}M"
    if n >= 1_000:
        q = n / 1_000
        return f"{q:.1f}k" if q != int(q) else f"{int(q)}k"
    return fmt_int(n)


def nice_max(values: list[int]) -> int:
    peak = max(values) if values else 1
    if peak <= 0:
        return 1
    import math

    exp = int(math.floor(math.log10(peak)))
    base = 10**exp
    frac = peak / base
    if frac <= 1:
        nice = 1
    elif frac <= 2:
        nice = 2
    elif frac <= 5:
        nice = 5
    else:
        nice = 10
    return int(nice * base)


# ---------------------------------------------------------------------------
# PNG (stdlib zlib) and 5x7 bitmap text
# ---------------------------------------------------------------------------


def _png_chunk(tag: bytes, data: bytes) -> bytes:
    crc = zlib.crc32(tag + data) & 0xFFFFFFFF
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", crc)


def write_png(path: Path, width: int, height: int, rgb: bytearray) -> None:
    raw = bytearray()
    stride = width * 3
    for y in range(height):
        raw.append(0)
        raw.extend(rgb[y * stride : (y + 1) * stride])
    compressed = zlib.compress(bytes(raw), ZLIB_LEVEL)
    ihdr = struct.pack(">IIBBBBB", width, height, 8, PNG_RGB, 0, 0, 0)
    path.write_bytes(
        b"\x89PNG\r\n\x1a\n"
        + _png_chunk(b"IHDR", ihdr)
        + _png_chunk(b"IDAT", compressed)
        + _png_chunk(b"IEND", b"")
    )


class Canvas:
    """RGB pixel buffer plus an SVG element list, filled in lockstep."""

    def __init__(self, width: int, height: int) -> None:
        self.width = width
        self.height = height
        self.rgb = bytearray(width * height * 3)
        self.svg: list[str] = []
        self.fill_rect(0, 0, width, height, COLOR_BG, HEX_BG, svg=False)
        self.svg.append(
            f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
            f'viewBox="0 0 {width} {height}" role="img">'
        )

    def _idx(self, x: int, y: int) -> int:
        return (y * self.width + x) * 3

    def fill_rect(
        self,
        x: int,
        y: int,
        w: int,
        h: int,
        rgb: tuple[int, int, int],
        hex_color: str,
        *,
        svg: bool = True,
        rx: int = 0,
    ) -> None:
        x0 = max(0, x)
        y0 = max(0, y)
        x1 = min(self.width, x + w)
        y1 = min(self.height, y + h)
        r, g, b = rgb
        for yy in range(y0, y1):
            off = (yy * self.width + x0) * 3
            for xx in range(x0, x1):
                self.rgb[off] = r
                self.rgb[off + 1] = g
                self.rgb[off + 2] = b
                off += 3
        if svg and w > 0 and h > 0:
            rx_attr = f' rx="{rx}"' if rx else ""
            self.svg.append(
                f'<rect x="{x}" y="{y}" width="{w}" height="{h}"{rx_attr} fill="{hex_color}"/>'
            )

    def stroke_rect(
        self,
        x: int,
        y: int,
        w: int,
        h: int,
        hex_color: str,
        rgb: tuple[int, int, int],
        dash: bool = False,
    ) -> None:
        # 1px border on the PNG; dashed SVG uses stroke-dasharray.
        for i in range(w):
            if not dash or (i // 3) % 2 == 0:
                self._dot(x + i, y, rgb)
                self._dot(x + i, y + h - 1, rgb)
        for j in range(h):
            if not dash or (j // 3) % 2 == 0:
                self._dot(x, y + j, rgb)
                self._dot(x + w - 1, y + j, rgb)
        dash_attr = ' stroke-dasharray="3 3"' if dash else ""
        self.svg.append(
            f'<rect x="{x + 0.5:.1f}" y="{y + 0.5:.1f}" width="{max(w - 1, 0)}" '
            f'height="{max(h - 1, 0)}" fill="none" stroke="{hex_color}" '
            f'stroke-width="1"{dash_attr}/>'
        )

    def _dot(self, x: int, y: int, rgb: tuple[int, int, int]) -> None:
        if 0 <= x < self.width and 0 <= y < self.height:
            i = self._idx(x, y)
            self.rgb[i], self.rgb[i + 1], self.rgb[i + 2] = rgb

    def hline(self, x0: int, x1: int, y: int, rgb: tuple[int, int, int], hex_color: str, dash: bool = False) -> None:
        for x in range(x0, x1):
            if not dash or (x // 4) % 2 == 0:
                self._dot(x, y, rgb)
        dash_attr = ' stroke-dasharray="4 4"' if dash else ""
        self.svg.append(
            f'<line x1="{x0}" y1="{y}" x2="{x1}" y2="{y}" stroke="{hex_color}"'
            f'{dash_attr} stroke-width="1"/>'
        )

    def vline(self, x: int, y0: int, y1: int, rgb: tuple[int, int, int], hex_color: str, dash: bool = False) -> None:
        for y in range(y0, y1):
            if not dash or (y // 4) % 2 == 0:
                self._dot(x, y, rgb)
        dash_attr = ' stroke-dasharray="4 4"' if dash else ""
        self.svg.append(
            f'<line x1="{x}" y1="{y0}" x2="{x}" y2="{y1}" stroke="{hex_color}"'
            f'{dash_attr} stroke-width="1"/>'
        )

    def text(
        self,
        x: int,
        y: int,
        s: str,
        rgb: tuple[int, int, int],
        hex_color: str,
        scale: int = FONT_SCALE_BODY,
        *,
        anchor: str = "start",
        weight: str = "normal",
    ) -> None:
        # y is the text baseline for SVG; bitmap is drawn with top at y - glyph_h*scale + 1
        glyph_w = (GLYPH_W + GLYPH_PAD) * scale
        width = text_width(s, scale)
        px = x
        if anchor == "end":
            px = x - width
        elif anchor == "middle":
            px = x - width // 2
        top = y - GLYPH_H * scale + 1
        for ch in s:
            glyph = FONT_5X7.get(ch) or FONT_5X7.get(ch.upper()) or FONT_5X7.get("?")
            for col, bits in enumerate(glyph):
                for row in range(GLYPH_H):
                    if bits & (1 << row):
                        for dy in range(scale):
                            for dx in range(scale):
                                self._dot(px + col * scale + dx, top + row * scale + dy, rgb)
            px += glyph_w
        font_size = 10 if scale <= 2 else 16
        anchor_attr = "" if anchor == "start" else f' text-anchor="{anchor}"'
        weight_attr = ' font-weight="700"' if weight == "bold" else ""
        self.svg.append(
            f'<text x="{x}" y="{y}" font-size="{font_size}" '
            f'font-family="sans-serif"{anchor_attr}{weight_attr} fill="{hex_color}">'
            f"{xml_escape(s)}</text>"
        )


# ---------------------------------------------------------------------------
# Data
# ---------------------------------------------------------------------------


def _tokens(item: dict | None) -> int | None:
    if not item:
        return None
    if item.get("error"):
        return None
    tok = item.get("tokens")
    return int(tok) if tok is not None else None


def _match_competitor(row: dict, names: list[str]) -> dict | None:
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


def _match_rtok(row: dict, names: list[str]) -> dict | None:
    item = first_tool(row, names)
    if item is not None:
        return item
    for cand in row.get("results") or []:
        if (cand.get("tool") or "").startswith("rtok"):
            return cand
    return None


def rows_from_spec(spec: dict, results_dir: Path) -> list[dict]:
    """Pull numeric raw/rtok/competitor triples from a table spec."""
    out: list[dict] = []
    default_rtok: int | None = None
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
            # rtok-only annotation row (e.g. overview); already used as default_rtok
            if "overview" in (extra.get("case") or ""):
                continue
        raw = extra.get("raw")
        rtok = extra.get("rtok")
        comp = extra.get("tool")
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
    name = tool.get("name") or tool["id"]
    if tool.get("status") == "measured":
        rows: list[dict] = []
        for spec in tool.get("tables") or []:
            rows.extend(rows_from_spec(spec, results_dir))
        # Drop exact duplicate (case, raw, rtok, competitor) rows from overlapping tables.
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
        # Fall through to surfaces if a measured tool had no numeric rows.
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
# Layout + draw
# ---------------------------------------------------------------------------


def group_height() -> int:
    return 3 * BAR_H + 2 * BAR_GAP + GROUP_GAP


def layout_height(n_groups: int, n_sub_lines: int, n_foot_lines: int) -> int:
    plot_top = PLOT_TOP_MIN + max(0, n_sub_lines - 1) * 16
    plot_h = max(n_groups, 1) * group_height() + TICK_H
    return plot_top + plot_h + FOOT_GAP + n_foot_lines * 16 + PAD_BOTTOM


def draw_chart(
    title: str,
    subtitle: str,
    competitor_name: str,
    kind: str,
    rows: list[dict],
) -> Canvas:
    inner_w = CANVAS_WIDTH - PAD_L - PAD_R
    sub_lines = wrap_text(subtitle, inner_w, FONT_SCALE_BODY)
    foot_lines = wrap_text(FOOTNOTE, inner_w, FONT_SCALE_BODY)
    height = layout_height(max(len(rows), 1), len(sub_lines), len(foot_lines))
    plot_top = PLOT_TOP_MIN + max(0, len(sub_lines) - 1) * 16
    # Shift legend and plot down if the subtitle wrapped.
    legend_y = LEGEND_Y + max(0, len(sub_lines) - 1) * 16
    plot_top = legend_y + 22
    height = plot_top + max(len(rows), 1) * group_height() + TICK_H + FOOT_GAP + len(foot_lines) * 16 + PAD_BOTTOM

    c = Canvas(CANVAS_WIDTH, height)
    c.svg[0] = (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{CANVAS_WIDTH}" height="{height}" '
        f'viewBox="0 0 {CANVAS_WIDTH} {height}" role="img" aria-label="{xml_escape(title)}">'
    )
    c.svg.append(f"<title>{xml_escape(title)}</title>")

    c.text(PAD_L, TITLE_Y, fit_label(title, inner_w, FONT_SCALE_TITLE), COLOR_TEXT, HEX_TEXT, FONT_SCALE_TITLE, weight="bold")
    y = SUB_Y
    for line in sub_lines:
        c.text(PAD_L, y, line, COLOR_MUTED, HEX_MUTED, FONT_SCALE_BODY)
        y += 16

    lx = PAD_L
    legend = [
        ("raw", COLOR_RAW, HEX_RAW, False),
        ("rtok", COLOR_RTOK, HEX_RTOK, False),
        (
            competitor_name if kind == KIND_MEASURED else NOT_MEASURED_LABEL,
            COLOR_COMP,
            HEX_COMP,
            kind != KIND_MEASURED,
        ),
    ]
    for label, rgb, hx, hollow in legend:
        if hollow:
            c.stroke_rect(lx, legend_y - 10, 12, 10, hx, rgb, dash=True)
        else:
            c.fill_rect(lx, legend_y - 10, 12, 10, rgb, hx, rx=2)
        c.text(lx + 16, legend_y, label, COLOR_MUTED, HEX_MUTED, FONT_SCALE_BODY)
        lx += 16 + text_width(label, FONT_SCALE_BODY) + 18

    values = [
        v
        for rec in rows
        for v in (rec.get("raw"), rec.get("rtok"), rec.get("competitor"))
        if isinstance(v, int) and v > 0
    ]
    xmax = nice_max(values)
    axis_x = PAD_L + LABEL_COL
    axis_y0 = plot_top
    gh = group_height()
    axis_y1 = axis_y0 + len(rows) * gh
    c.vline(axis_x, axis_y0, axis_y1, COLOR_AXIS, HEX_AXIS)
    for frac, dashed in ((0.0, False), (0.25, True), (0.5, True), (0.75, True), (1.0, False)):
        x = axis_x + int(round(BAR_AREA * frac))
        c.vline(
            x,
            axis_y0,
            axis_y1,
            COLOR_GRID if dashed else COLOR_AXIS,
            HEX_GRID if dashed else HEX_AXIS,
            dash=dashed,
        )
        tick = int(round(xmax * frac))
        c.text(x, axis_y1 + 14, pretty_tick(tick), COLOR_MUTED, HEX_MUTED, FONT_SCALE_BODY, anchor="middle")

    def bar_w(value: int) -> int:
        if value <= 0:
            return 0
        return max(int(round(BAR_AREA * (value / xmax))), 2)

    value_x = axis_x + BAR_AREA + VALUE_GAP
    series = (
        ("raw", COLOR_RAW, HEX_RAW),
        ("rtok", COLOR_RTOK, HEX_RTOK),
        ("competitor", COLOR_COMP, HEX_COMP),
    )
    label_max = LABEL_COL - 12
    for i, rec in enumerate(rows):
        gy = axis_y0 + i * gh
        # Case label, vertically centered on the group.
        label_y = gy + (3 * BAR_H + 2 * BAR_GAP) // 2 + 4
        c.text(
            axis_x - 8,
            label_y,
            fit_label(rec["case"], label_max, FONT_SCALE_BODY),
            COLOR_TEXT,
            HEX_TEXT,
            FONT_SCALE_BODY,
            anchor="end",
        )
        for si, (key, rgb, hx) in enumerate(series):
            by = gy + si * (BAR_H + BAR_GAP)
            val = rec.get(key)
            missing = key == "competitor" and rec.get("competitor_missing")
            if missing:
                c.stroke_rect(axis_x, by, 48, BAR_H, HEX_AXIS, COLOR_HATCH, dash=True)
                c.text(value_x, by + BAR_H - 2, NOT_MEASURED_LABEL, COLOR_MUTED, HEX_MUTED, FONT_SCALE_BODY)
                continue
            if val is None:
                continue
            w = bar_w(int(val))
            c.fill_rect(axis_x, by, w, BAR_H, rgb, hx, rx=2)
            kept = fmt_kept(int(val), rec.get("raw") if key != "raw" else None)
            caption = f"{fmt_int(int(val))}{kept}"
            c.text(value_x, by + BAR_H - 2, caption, COLOR_TEXT, HEX_TEXT, FONT_SCALE_BODY)

    foot_y = axis_y1 + TICK_H + FOOT_GAP
    for line in foot_lines:
        c.text(PAD_L, foot_y, line, COLOR_MUTED, HEX_MUTED, FONT_SCALE_BODY)
        foot_y += 16

    c.svg.append("</svg>")
    return c


def svg_bytes(canvas: Canvas) -> bytes:
    return ("\n".join(canvas.svg) + "\n").encode("utf-8")


def write_chart(canvas: Canvas, stem_path: Path) -> None:
    svg_path = stem_path.with_suffix(".svg")
    png_path = stem_path.with_suffix(".png")
    svg_path.write_bytes(svg_bytes(canvas))
    write_png(png_path, canvas.width, canvas.height, canvas.rgb)


def build_all(root: Path) -> list[tuple[str, str, Path, Path]]:
    """Return (id, kind, svg, png) for every tool. Overwrites existing pair charts."""
    here = HERE
    data_dir = here / "data"
    surfaces = load_json(data_dir / "surfaces.json")
    tools = load_tools(data_dir)
    out_dir = root / "docs" / "compare" / "charts"
    out_dir.mkdir(parents=True, exist_ok=True)
    results_dir = root / "docs" / "compare" / "results"
    written: list[tuple[str, str, Path, Path]] = []
    for tool in tools:
        kind, rows = series_for_tool(tool, surfaces, results_dir)
        name = tool.get("name") or tool["id"]
        comp_name = name if kind == KIND_MEASURED else NOT_MEASURED_LABEL
        # Prefer a short competitor legend: the tool id's display name.
        if kind == KIND_MEASURED:
            # First table may name the competitor explicitly.
            for spec in tool.get("tables") or []:
                if spec.get("competitor_label") or spec.get("competitor"):
                    comp_name = spec.get("competitor_label") or spec.get("competitor")
                    break
        title = f"rtok vs {name}"
        if kind == KIND_MEASURED:
            subtitle = "tokens (tiktoken o200k_base) | bars show raw, rtok, and the competitor | % is tokens kept vs raw"
        else:
            subtitle = "rtok RAW before/after on the closest measured surface | competitor is not measured"
        canvas = draw_chart(title, subtitle, comp_name, kind, rows)
        stem = out_dir / chart_stem(tool["id"])
        write_chart(canvas, stem)
        written.append((tool["id"], kind, stem.with_suffix(".svg"), stem.with_suffix(".png")))
        print(f"wrote {stem.with_suffix('.svg').relative_to(root)} ({kind}, {len(rows)} groups)")
    return written


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=HERE.parents[1], help="Repo root")
    args = parser.parse_args(argv)
    root = args.root.resolve()
    written = build_all(root)
    n_meas = sum(1 for _i, k, _s, _p in written if k == KIND_MEASURED)
    n_miss = sum(1 for _i, k, _s, _p in written if k == KIND_NOT_MEASURED)
    print(f"charts: {len(written)} tools ({n_meas} measured, {n_miss} not measured)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
