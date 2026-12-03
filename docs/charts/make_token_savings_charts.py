#!/usr/bin/env python3
"""Generate the token-savings charts of docs/token-savings.md with pyrlyn-charts (Python stdlib only).

The charts use the Pyrlyn chart library (https://github.com/pyrlyn/benchcharts, `pyrlyn_charts`):
its theme tokens (accent #3B7DF0, gray #8B949E, mono numbers, sans titles, hairline cards), its
`Chart` page and `card` helpers. The row panel below is local because the library has no
"not measured" rows, floating (waterfall) bars or dates under labels.

Every number comes from the descriptions of pull requests #310-#324 of pyrlyn/rtok (all merged on
2026-12-03), from the tests they added, or from the replay bench run named in ITEMS (see
docs/token-savings.md). Nothing is invented: an item without a measurement is drawn as
"not measured", never as a zero bar.

Usage (from the repository root):

    PYTHONPATH=<benchcharts checkout>/src python3 docs/charts/make_token_savings_charts.py
    # or: pip install "pyrlyn-charts @ git+https://github.com/pyrlyn/benchcharts" (not on PyPI)

    python3 docs/charts/make_token_savings_charts.py --table   # print the Markdown summary table

Writes docs/charts/token-savings-{ranking,items,estimate}-{light,dark}.svg (add --png for transparent
PNGs next to them; they need Chrome, rsvg-convert, resvg or cairosvg and are not committed). Output is
deterministic. `<picture>` is used to embed the light and dark variants, because a
`prefers-color-scheme` rule inside an `<img>` SVG follows the OS, not the GitHub theme.
"""
import os
import sys
from datetime import datetime, timezone

try:
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover
    ZoneInfo = None

from pyrlyn_charts import BASE, COLORS, MARGIN, OURS, PAD, RULE, RX, TEXT, Chart, fit_ticks, mono_w, sans_w, txt
from pyrlyn_charts.svg import card, card_head, esc
from pyrlyn_charts.png import save_png

HERE = os.path.dirname(os.path.abspath(__file__))

# Text gray tuned per theme (the library's single mid-tone #727B87 is 4.3:1 on white, 4.4:1 on #0d1117).
THEME_TEXT = {"light": "#5F6872", "dark": "#9AA4AF"}

# --------------------------------------------------------------------------------------------------
# Data. `pct` is the saving as a share of the item's own baseline (None when it cannot be derived).
# `style`: "solid" = measured figure, "outline" = floor / approx. / derived. `group`: "pct" (a % exists),
# "abs" (measured in absolute units only, baseline unknown), "none" (not measured).
# Dates: the PR's squash-merge date in Europe/Kyiv (YYYY-MM-DD); the opening date is used only for a PR that
# has not merged. No PR description states an own measurement date (#321 only names the day its source
# docs were checked). Item 1's replay figure was measured by running ProxyBenchTest on 2026-12-03.
# --------------------------------------------------------------------------------------------------
PR_TIMES = {  # number: (createdAt UTC, mergedAt UTC or None), from `gh pr view N --json createdAt,mergedAt`
    310: ("2026-12-03T10:06:06Z", "2026-12-03T13:40:23Z"),
    311: ("2026-12-03T10:30:00Z", "2026-12-03T13:45:18Z"),
    312: ("2026-12-03T10:51:12Z", "2026-12-03T13:50:58Z"),
    313: ("2026-12-03T11:04:16Z", "2026-12-03T13:55:48Z"),
    314: ("2026-12-03T11:27:21Z", "2026-12-03T14:00:33Z"),
    315: ("2026-12-03T11:33:16Z", "2026-12-03T14:05:18Z"),
    316: ("2026-12-03T11:40:55Z", "2026-12-03T14:10:14Z"),
    317: ("2026-12-03T11:47:52Z", "2026-12-03T14:14:53Z"),
    318: ("2026-12-03T11:56:19Z", "2026-12-03T14:19:45Z"),
    319: ("2026-12-03T12:06:15Z", "2026-12-03T14:24:31Z"),
    320: ("2026-12-03T12:12:04Z", "2026-12-03T14:29:12Z"),
    321: ("2026-12-03T12:17:40Z", "2026-12-03T14:34:14Z"),
    322: ("2026-12-03T12:23:24Z", "2026-12-03T14:38:52Z"),
    323: ("2026-12-03T12:30:34Z", "2026-12-03T14:43:33Z"),
    324: ("2026-12-03T12:37:24Z", "2026-12-03T14:48:10Z"),
}


def pr_date(pr):
    """(YYYY-MM-DD in Europe/Kyiv, basis) for a PR."""
    created, merged = PR_TIMES[pr]
    stamp, basis = (merged, "merged") if merged else (created, "opened")
    t = datetime.strptime(stamp, "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc)
    if ZoneInfo is not None:
        t = t.astimezone(ZoneInfo("Europe/Kyiv"))
    return t.strftime("%Y-%m-%d"), basis


ITEMS = [
    dict(n=1, name="Proxy compress mode", short="proxy compress", pr=310, stage="Proxy: old tool results",
         group="pct", pct=92.2, pct_label="-92%", style="solid",
         detail="10,054 -> 784 est. tokens, replay bench",
         tip="-92.2%: 10,054 -> 784 estimated tokens over the 10 tool results of the replay fixture messages.json "
             "(archive + toon + compress, run of ProxyBenchTest on 2026-12-03); on a whole request the 6-turn "
             "fixture saves at least 8,000 of ~34.6k est. tokens (approx. 23-29%)"),
    dict(n=2, name="Semantic cache", short="semantic cache", pr=314, stage="Proxy: repeated prompts",
         group="pct", pct=0.0, pct_label="0%", style="solid",
         detail="0 hits, 0 false hits (6 requests, 30 pairs)",
         tip="0 semantic hits and 0 false hits on 6 requests / 30 ordered pairs; real-traffic hit rate not measured"),
    dict(n=3, name="Tools rewrite + compact schema", short="tools rewrite", pr=311, stage="Proxy: tools[]",
         group="pct", pct=30.0, pct_label=">=30%", style="outline",
         detail="test floor, GitHub catalog fixture (est. tokens)",
         tip="at least 30% fewer estimated tokens in tools[] JSON; the test floor, exact saving not measured"),
    dict(n=4, name="JSON tree folding", short="json_tree", pr=312, stage="Proxy: old JSON results",
         group="abs", abs_label="170 tokens", style="solid",
         detail="two folds, design-tree fixture (est. tokens)",
         tip="170 estimated tokens on two folds; baseline not stated, so no percent"),
    dict(n=5, name="Archive live blobs + skills", short="archive blobs/skills", pr=313, stage="Proxy: user blobs, skills",
         group="abs", abs_label="10,296 / 8,514 tokens", style="solid",
         detail="six JSON dumps / six skill bodies (est. tokens)",
         tip="10,296 est. tokens (six JSON dumps) and 8,514 (six skill bodies); baseline not stated, so no percent"),
    dict(n=6, name="SessionStart repo map", short="repo map", pr=315, stage="Hook: session start",
         group="none", detail="adds tokens; later reads it saves are not measurable",
         tip="not measured: the map is added text, the reads it may avoid cannot be measured with the repo fixtures"),
    dict(n=7, name="Read auto mode", short="read auto", pr=316, stage="Read tool: first read",
         group="pct", pct=89.0, pct_label="-89%", style="solid",
         detail="2,203,479 -> 236,427 tokens, 1,390 files",
         tip="-89%: 2,203,479 -> 236,427 estimated tokens over the first read of 1,390 files (follow-up reads not counted)"),
    dict(n=8, name="Pleasantry strip", short="pleasantry strip", pr=317, stage="Proxy/hook: tool results",
         group="pct", pct=0.0000025, pct_label="~0%", style="outline",
         detail="20 of 805.7 M characters (3,915 transcripts)",
         tip="about 0%: one string in 455,189 tool results began with a pleasantry; 20 characters of 805.7 M (derived)"),
    dict(n=9, name="Hook links", short="hook links", pr=318, stage="Hook: worktree, MCP result",
         group="none", detail="tests only, no token measurement",
         tip="not measured: tests show a 200-line MCP result is cut and a 1-line result is not"),
    dict(n=10, name="HTTP embeddings (memory)", short="http embeddings", pr=319, stage="Memory: recall",
         group="none", detail="no recall-quality measurement",
         tip="not measured: no offline measurement of recall quality for a remote model"),
    dict(n=11, name="LLM summaries in compress", short="compress.llm", pr=320, stage="Proxy: summaries",
         group="none", detail="paid model call, size known only online",
         tip="not measured: a summary is a paid call and its size is unknown until it returns"),
    dict(n=12, name="Anthropic context management", short="context mgmt", pr=321, stage="Proxy: Anthropic wire",
         group="pct", pct=-0.0665, neg=True, pct_label="grows ~0.07%", style="outline",
         detail="+69 B per request; gives up >= 8,000 est. tokens",
         tip="request grows by 69 bytes (~0.07% of the 103,730-byte fixture) and local archive saving of >= 8,000 est. tokens is lost"),
    dict(n=13, name="Guard symbol Grep", short="guard grep_symbol", pr=322, stage="Guard: native Grep",
         group="pct", pct=0.0, pct_label="0%", style="solid",
         detail="0 of 4 Grep calls were symbol-shaped",
         tip="0 tokens: 4 native Grep calls in 3,915 transcripts, none symbol-shaped"),
    dict(n=14, name="cmd formatters", short="cmd formatters", pr=323, stage="Command output (rtok run)",
         group="pct", pct=68.0, pct_label="-68%", style="solid",
         detail="5,143 -> 1,654 bytes, 4 fixtures",
         tip="-68%: 5,143 -> 1,654 bytes on four golden fixtures, against the rule-engine output on main"),
    dict(n=15, name="Stats calibrate", short="stats calibrate", pr=324, stage="Estimator",
         group="none", detail="no real-key run, no fitted rates",
         tip="not measured: no run with a real API key was made"),
]
BY_N = {i["n"]: i for i in ITEMS}


def ranking():
    """Items in display order: % descending (ties by item number), then absolute-only, then not measured."""
    pct = sorted((i for i in ITEMS if i["group"] == "pct"), key=lambda i: (-i["pct"], i["n"]))
    return pct + [i for i in ITEMS if i["group"] == "abs"] + [i for i in ITEMS if i["group"] == "none"]


def rank_labels():
    """item number -> rank text: 1..8 for the % items (ties share a rank, '6='), 'n/a' otherwise."""
    out, pos, prev = {}, 0, None
    pct = [i for i in ranking() if i["group"] == "pct"]
    for k, i in enumerate(pct, 1):
        if prev is not None and abs(i["pct"] - prev) < 1e-12:
            out[i["n"]] = f"{pos}="
            out[pct[k - 2]["n"]] = f"{pos}="
        else:
            pos = k
            out[i["n"]] = str(k)
        prev = i["pct"]
    for i in ITEMS:
        out.setdefault(i["n"], "n/a")
    return out


def date_of(i):
    return pr_date(i["pr"])[0]


# --------------------------------------------------------------------------------------------------
# Row panel
# --------------------------------------------------------------------------------------------------
class Section:
    """A small bold sub-heading between rows."""
    def __init__(self, text):
        self.text = text


class Row:
    """One row. kind: 'bar' (0..value, or floating lo..hi when `frm` is set), 'text' (words in the bar area),
    'none' (dashed 'not measured' pill). `sub` is the small line under the label; `tip` the tooltip."""
    def __init__(self, label, sub, kind="bar", value=None, frm=None, rail=None, style="solid", vlabel="",
                 detail="", tip="", bold=False, text="", role=OURS):
        self.label, self.sub, self.kind, self.value, self.frm, self.rail = label, sub, kind, value, frm, rail
        self.style, self.vlabel, self.detail, self.tip, self.bold, self.text = style, vlabel, detail, tip, bold, text
        self.role = role


class RowPanel:
    """A card of labelled rows on one 0..axis_max percent axis; draws like a pyrlyn_charts Panel."""
    ROW_H = 36
    SEC_H = 26
    LABEL_FS = 12

    def __init__(self, title, note, rows, axis_max=100, axis_unit="", detail_w=0.0, tick_step=20):
        self.title, self.note, self.rows, self.axis_unit = title, note, rows, axis_unit
        self.axis_max, self.detail_w, self.tick_step = axis_max, detail_w, tick_step

    HEAD_H = PAD + 46
    AXIS_H = 52

    def body_h(self):
        return sum(self.SEC_H if isinstance(r, Section) else self.ROW_H for r in self.rows)

    def _has_bars(self):
        return any(isinstance(r, Row) and r.kind == "bar" for r in self.rows)

    def height(self):
        return self.HEAD_H + self.body_h() + (self.AXIS_H if self._has_bars() else 14) - 8

    def draw(self, out, x, y, w, h=None):
        fs = self.LABEL_FS
        card(out, x, y, w, h or self.height())
        card_head(out, x, y, self.title, self.note, False)
        ix, iw = x + PAD, w - 2 * PAD
        rows = [r for r in self.rows if isinstance(r, Row)]
        gutter = max(max(mono_w(r.label, fs), sans_w(r.sub, 10)) for r in rows) + 16
        det_w = self.detail_w * iw
        vlab_w = max([mono_w(r.vlabel, fs) for r in rows if r.vlabel] or [0]) + 12
        px0 = ix + gutter
        pw = max(iw - gutter - det_w - vlab_w, 120)
        sx = lambda v: px0 + pw * v / self.axis_max
        body_y = y + self.HEAD_H
        body_h = self.body_h() - 6
        t = 0
        while self._has_bars() and t <= self.axis_max + 1e-9:
            gx = sx(t)
            out.append(f'<line x1="{gx:.1f}" y1="{body_y - 4}" x2="{gx:.1f}" y2="{body_y + body_h + 4}" '
                       f'stroke="{RULE}" stroke-opacity="{0.5 if t == 0 else 0.28}"'
                       + ('' if t == 0 else ' stroke-dasharray="2 4"') + '/>')
            out.append(txt(round(gx, 1), body_y + body_h + 20, f"{t:g}%", 10.5, anchor="middle"))
            t += self.tick_step
        if self.axis_unit and self._has_bars():
            out.append(txt(round(px0 + pw / 2, 1), body_y + body_h + 40, self.axis_unit, 10.5, sans=True,
                           anchor="middle"))
        cy = body_y
        for r in self.rows:
            if isinstance(r, Section):
                out.append(txt(ix, cy + 16, r.text, 11, bold=True, sans=True))
                cy += self.SEC_H
                continue
            bh = 14
            by = cy + 6
            ty = by + bh / 2 + 4
            col = COLORS[r.role]
            g = [f'<g><title>{esc(r.tip or r.label)}</title>']
            g.append(txt(px0 - 10, cy + 16, r.label, fs, anchor="end", bold=r.bold))
            g.append(txt(px0 - 10, cy + 29, r.sub, 10, sans=True, anchor="end"))
            if r.kind == "bar":
                a = sx(r.frm) if r.frm is not None else px0
                b = sx(r.value)
                bw = max(abs(b - a), 2)
                x0 = min(a, b)
                rx = min(RX, bh / 2)
                if r.style == "outline":
                    g.append(f'<rect x="{x0 + 0.75:.2f}" y="{by + 0.75}" width="{max(bw - 1.5, 0.5):.1f}" height="{bh - 1.5}" '
                             f'rx="{rx}" fill="{col}" fill-opacity="0.16" stroke="{col}" stroke-width="1.5"/>')
                else:
                    g.append(f'<rect x="{x0:.1f}" y="{by}" width="{bw:.1f}" height="{bh}" rx="{rx}" fill="{col}"/>')
                end = max(a, b)
                if r.rail:
                    ry = by + bh + 4
                    x0r, x1r = sx(r.rail[0]), sx(r.rail[1])
                    g.append(f'<path d="M{x0r:.1f} {ry - 2.5}V{ry + 2.5}M{x0r:.1f} {ry}H{x1r:.1f}M{x1r:.1f} {ry - 2.5}V{ry + 2.5}" '
                             f'stroke="{col}" stroke-width="1.25" stroke-linecap="round" fill="none"/>')
                    end = max(end, x1r)
                if r.vlabel:
                    g.append(txt(round(end + 7, 1), ty, r.vlabel, fs, fill=col if r.role == OURS else TEXT,
                                 bold=r.style == "solid"))
            elif r.kind == "text":
                g.append(txt(px0 + 6, ty, r.text, fs, fill=col, bold=True))
            else:  # none: a dashed pill, never a bar
                pw_ = mono_w("not measured", fs) + 18
                g.append(f'<rect x="{px0 + 0.5:.1f}" y="{by - 0.5}" width="{pw_:.1f}" height="{bh + 1}" rx="{(bh + 1) / 2}" '
                         f'fill="none" stroke="{RULE}" stroke-opacity="0.7" stroke-dasharray="3 3"/>')
                g.append(txt(round(px0 + pw_ / 2, 1), ty, "not measured", fs, anchor="middle"))
            if r.detail:
                g.append(txt(ix + iw - det_w + 4, ty, r.detail, 11))
            g.append("</g>")
            out.append("\n".join(g))
            cy += self.ROW_H


def legend_note(chart, items):
    chart.legend = items


# --------------------------------------------------------------------------------------------------
# Charts
# --------------------------------------------------------------------------------------------------
KICKER = "rtok \u00b7 token savings"


def row_for(i, with_detail):
    """A ranking / items row for one item."""
    rk = rank_labels()[i["n"]]
    if with_detail:
        label, sub = f"{i['n']:>2} {i['name']}", None
    else:  # ranking: the rank (percent items only) leads, the item number moves under the label
        label = f"{rk} {i['short']}" if rk != "n/a" else i["short"]
        sub = None
    d, basis = pr_date(i["pr"])
    sub = f"{i['stage']} \u00b7 {d}" if with_detail else f"{d} \u00b7 item {i['n']} \u00b7 #{i['pr']}"
    tip = f"{i['name']} (item {i['n']}, PR #{i['pr']}, {basis} {d}): {i['tip']}"
    det = i["detail"] if with_detail else ""
    if i["group"] == "none":
        return Row(label, sub, "none", detail=det, tip=tip)
    if i["group"] == "abs":
        return Row(label, sub, "text", text=i["abs_label"] + ("  (% not derivable)" if not with_detail else ""),
                   detail=det, tip=tip)
    if i.get("neg"):
        return Row(label, sub, "text", text=i["pct_label"], detail=det, tip=tip)
    rail = (i["lo"], i["hi"]) if "lo" in i else None
    return Row(label, sub, "bar", value=i["pct"], rail=rail, style=i["style"], vlabel=i["pct_label"],
               detail=det, tip=tip)


def ranking_chart():
    order = ranking()
    rows = [Section("Saving as % of the item's own baseline, highest first")]
    rows += [row_for(i, False) for i in order if i["group"] == "pct"]
    rows += [Section("Measured in absolute units only: the baseline is not stated, so no percent")]
    rows += [row_for(i, False) for i in order if i["group"] == "abs"]
    rows += [Section("Not measured")]
    rows += [row_for(i, False) for i in order if i["group"] == "none"]
    ch = Chart("Token-saving methods, ranked by % saved",
               "15 methods of rtok. Each percent is against that method's own baseline, so ranks compare "
               "measured effects, not shares of one session.",
               kicker=KICKER,
               legend=[("measured", OURS), ("floor, approx. or derived", OURS, "outline"), None,
                       ("not measured: no bar", BASE, "outline")],
               footnote=["Dates: PR merge date (Europe/Kyiv). Figures: PR descriptions #310-#324; item 1: replay bench run 2026-12-03.",
                         "Rank 6= is a tie at 0%. Hover a row for its tooltip. Details: docs/token-savings.md."])
    ch.add(RowPanel("Ranking", "Higher is better \u00b7 measured on the fixtures named in the PRs", rows,
                    axis_unit="share of the item's own baseline saved", tick_step=20))
    ch.columns = 1
    return ch


def items_chart():
    groups = [
        ("Proxy: request body", "what is sent upstream", [1, 2, 3, 4, 5, 8, 11, 12]),
        ("Tool output and reads", "what enters the context", [7, 14, 13]),
        ("Hooks, memory and estimator", "session start, recall, token estimate", [6, 9, 10, 15]),
    ]
    ch = Chart("Where each token-saving method saves",
               "All 15 methods by stage. Bars show a percent only where one is measured; absolute figures are in "
               "the right column, and the unit differs per row (tokens or bytes).",
               kicker=KICKER,
               legend=[("measured", OURS), ("floor, approx. or derived", OURS, "outline"), None,
                       ("not measured: no bar", BASE, "outline")],
               footnote=["Estimated tokens use the rtok estimator, not billed counts. Dates: PR merge date (Europe/Kyiv).",
                         "Figures from PR descriptions #310-#324 and the replay bench; floors are the lowest value a test accepts."])
    for title, note, ns in groups:
        rows = [row_for(BY_N[n], True) for n in ns]
        ch.add(RowPanel(title, note, rows, axis_unit="saving as % of the item's own baseline (where measured)",
                        detail_w=0.40, tick_step=25))
    ch.columns = 1
    return ch


def estimate_chart():
    def item_row(n, label, frm, to, vlabel, style, tip_extra=""):
        i = BY_N[n]
        d, basis = pr_date(i["pr"])
        tip = f"{i['name']} (item {n}, PR #{i['pr']}, {basis} {d}). {tip_extra}"
        return Row(label, f"{d} \u00b7 #{i['pr']}", "bar", value=to, frm=frm, style=style, vlabel=vlabel, tip=tip,
                   role=BASE)

    def total(label, sub, v, vlabel, style="solid", tip=""):
        return Row(label, sub, "bar", value=v, style=style, vlabel=vlabel, tip=tip or f"{label}: {sub}", bold=True)

    cards = []
    cards.append(RowPanel("A \u00b7 Command output (bytes, 4 golden fixtures)", "Chained: same bytes, two stages",
        [total("raw output", "15,787 B \u00b7 measured", 100, "100%", tip="Input of the four golden fixtures of #323"),
         Row("cmd rules (main)", "2026-12-03 \u00b7 main b8d9bd65", "bar", value=5143 / 15787 * 100, frm=100, vlabel="-67.4%",
             role=BASE, tip="rule-engine output on main: 5,143 of 15,787 bytes (derived share)"),
         item_row(14, "cmd formatters", 5143 / 15787 * 100, 1654 / 15787 * 100, "-22.1 pts",
                  "solid", "5,143 -> 1,654 bytes (-68% of the previous stage; -22.1 points of the raw input)"),
         total("after both", "1,654 B \u00b7 ~10.5% of raw", 1654 / 15787 * 100, "10.5%",
               tip="1,654 of 15,787 bytes (derived share)")],
        axis_unit="remaining share of the raw output (derived from measured bytes)", tick_step=25))
    cards.append(RowPanel("B \u00b7 Proxy: tool results (est. tokens, replay fixture)", "Measured: ProxyBenchTest, 10 tool results",
        [total("tool results", "10,054 est. tokens \u00b7 measured", 100, "100%", tip="tool_result blocks of rtok/src/commonTest/fixtures/proxy/messages.json, Code-class estimator"),
         item_row(1, "proxy compress", 100, 784 / 10054 * 100, "-92.2%", "solid",
                  "10,054 -> 784 est. tokens; archive + toon + compress on the replay fixture, run 2026-12-03"),
         total("after compress", "784 est. tokens \u00b7 ~7.8%", 784 / 10054 * 100, "7.8%",
               tip="784 of 10,054 estimated tokens (derived share)")],
        axis_unit="remaining share of the tool-result tokens (derived from measured tokens)", tick_step=25))
    cards.append(RowPanel("C \u00b7 Proxy: whole request (est. tokens, 6-turn fixture)", "Floor: the test requires at least this",
        [total("request", "~34.6k est. tokens \u00b7 approx.", 100, "100%", "outline",
               "103,730-byte fixture, estimated at about 34.6k tokens in #321"),
         item_row(1, "proxy compress", 100, 100 - 8000 / 34600 * 100, ">= -23%", "outline",
                  "at least 8,000 fewer est. tokens (test floor) of ~34.6k"),
         total("after compress", "<= ~26.6k est. tokens \u00b7 approx.", 100 - 8000 / 34600 * 100, "<= ~77%", "outline",
               "34.6k - 8,000; an upper bound because 8,000 is the floor")],
        axis_unit="remaining share of the request tokens (approx.)", tick_step=25))
    cards.append(RowPanel("D \u00b7 tools[] JSON (GitHub catalog fixture)", "Floor: the test requires at least 30%",
        [total("tools[]", "est. tokens \u00b7 baseline = 100%", 100, "100%", tip="catalog of mcp_catalog_github.json (10 or more tools)"),
         item_row(3, "tools rewrite", 100, 70, ">= -30%", "outline", "test floor, exact saving not measured"),
         total("after rewrite", "<= 70% of tools[]", 70, "<= 70%", "outline", "upper bound: 30% is the floor")],
        axis_unit="remaining share of tools[] (floor)", tick_step=25))
    cards.append(RowPanel("E \u00b7 Reading files (est. tokens, first read of 1,390 files)", "Follow-up reads are not counted",
        [total("full reads", "2,203,479 tokens \u00b7 measured", 100, "100%", tip="first read of every tracked file with default_mode = full"),
         item_row(7, "read auto", 100, 236427 / 2203479 * 100, "-89%", "solid", "2,203,479 -> 236,427 est. tokens"),
         total("after auto", "236,427 tokens \u00b7 ~10.7%", 236427 / 2203479 * 100, "10.7%", tip="236,427 of 2,203,479 tokens (derived share)")],
        axis_unit="remaining share of the first-read tokens (derived from measured tokens)", tick_step=25))
    ch = Chart("Estimated reduction, stage by stage",
               "An estimate, not an end-to-end measurement: no run measured all stages together. Each card chains only "
               "stages that act on the same data, using figures measured in the PRs.",
               kicker="ESTIMATE \u00b7 rtok \u00b7 token savings",
               legend=[("remaining after a stage", OURS), ("removed by a stage", BASE), None,
                       ("outline: floor, approx. or derived", OURS, "outline")],
               footnote=["The five cards are not summed: they are measured on different data in different units (bytes, tokens), so no single total is claimed.",
                         "Left out: items 2, 4, 5, 6, 8, 9, 10, 11, 12, 13, 15 (no measured saving, no stated baseline, or an alternative to the proxy stages).",
                         "Sources: #323 (A), replay bench (B), #310 and #321 (C), #311 (D), #316 (E). Dates: PR merge date (Europe/Kyiv)."])
    for c in cards:
        ch.add(c)
    ch.columns = 1
    return ch


CHARTS = {"ranking": ranking_chart, "items": items_chart, "estimate": estimate_chart}


def variant(svg, theme):
    """The library draws one mid-tone transparent SVG; tune only the text gray for the theme."""
    return svg.replace(TEXT, THEME_TEXT[theme])


def build(outdir=HERE, png=True):
    written = []
    for name, make in CHARTS.items():
        base = make().svg()
        for theme in ("light", "dark"):
            svg_path = os.path.join(outdir, f"token-savings-{name}-{theme}.svg")
            with open(svg_path, "w", encoding="utf-8", newline="\n") as f:
                f.write(variant(base, theme))
            written.append(svg_path)
            if png:
                png_path = svg_path[:-4] + ".png"
                if save_png(svg_path, png_path):
                    written.append(png_path)
    return written


def table():
    """The Markdown summary table of docs/token-savings.md (rank order)."""
    rk = rank_labels()
    lines = ["| Rank | # | Mechanism | Measured | Saving |", "| --- | --- | --- | --- | --- |"]
    for i in ranking():
        lines.append(f"| {rk[i['n']]} | {i['n']} | {i['name']} (#{i['pr']}) | {date_of(i)} | {i['pct_label'] if i['group'] == 'pct' else (i['abs_label'] if i['group'] == 'abs' else 'not measured')} |")
    return "\n".join(lines)


if __name__ == "__main__":
    if "--table" in sys.argv:
        print(table())
    else:
        for p in build(png="--png" in sys.argv):
            print(p)
