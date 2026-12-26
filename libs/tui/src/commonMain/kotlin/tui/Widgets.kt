// rtok's own look drawn on a Tessera [Canvas]: a bordered block, lines, tabs, a table and a sparkline.
package tui

import tessera.core.BorderStyle
import tessera.core.Canvas
import tessera.core.Line
import tessera.core.Rect
import tessera.core.Span
import tessera.core.Style
import tessera.core.graphemeWidth
import tessera.core.graphemes
import tessera.core.padDisplayEnd
import tessera.core.padDisplayStart
import tessera.core.truncateToWidth

private const val TITLE_MIN = 4

/** A rounded border with [title] in the top edge; returns the inner rect. */
fun Canvas.block(
    r: Rect,
    title: String = "",
    style: Style = Style.Default,
    titleStyle: Style = style.copy(bold = true),
): Rect {
    if (r.width < 2 || r.height < 2) return Rect(r.x, r.y, 0, 0)
    border(r, BorderStyle.Rounded, style)
    if (title.isNotEmpty() && r.width > TITLE_MIN) text(r.x + 2, r.y, " $title ".truncateToWidth(r.width - TITLE_MIN), titleStyle)
    return r.inset(1)
}

/** Draws [lines] into [r] from line [scroll]; each is cut at the right edge. */
fun Canvas.paragraph(
    r: Rect,
    lines: List<Line>,
    scroll: Int = 0,
) {
    lines.drop(scroll).take(r.height).forEachIndexed { i, l -> line(r.x, r.y + i, l, maxWidth = r.width) }
}

/** One row of tabs; [selected] is reversed. Returns nothing: tabs past the edge are cut. */
fun Canvas.tabs(
    r: Rect,
    titles: List<String>,
    selected: Int,
    style: Style = Style.Default,
    selectedStyle: Style = Style(reverse = true, bold = true),
) {
    var x = r.x
    titles.forEachIndexed { i, t ->
        if (x >= r.right) return
        x += text(x, r.y, " $t ", if (i == selected) selectedStyle else style, r.right - x)
        x += text(x, r.y, "│", style.copy(dim = true), r.right - x)
    }
}

/** A table column: header, width in cells (0: share the rest) and alignment. */
data class Col(
    val header: String,
    val width: Int = 0,
    val right: Boolean = false,
)

/** The widths of [cols] over [total] cells with one space between columns. */
fun colWidths(
    total: Int,
    cols: List<Col>,
): List<Int> =
    lengths(
        (total - (cols.size - 1)).coerceAtLeast(0),
        cols.map { if (it.width > 0) Size.Fixed(it.width) else Size.Fill() },
    )

/** [text] cut or padded to exactly [w] cells. */
private fun fit(
    text: String,
    w: Int,
    right: Boolean,
): String = text.truncateToWidth(w).let { if (right) it.padDisplayStart(w) else it.padDisplayEnd(w) }

/**
 * A header row and [rows] (cell texts) from row [scroll]; row [selected] is highlighted. [cellStyle] colours one cell
 * of an unselected row (row index, column index), null for the row's own style.
 */
fun Canvas.table(
    r: Rect,
    cols: List<Col>,
    rows: List<List<String>>,
    selected: Int = -1,
    scroll: Int = 0,
    header: Style = Style(bold = true, underline = true),
    highlight: Style = Style(reverse = true),
    cellStyle: (Int, Int) -> Style? = { _, _ -> null },
) {
    if (r.height <= 0) return
    val ws = colWidths(r.width, cols)

    fun row(
        y: Int,
        cells: List<String>,
        st: (Int) -> Style,
    ) {
        var x = r.x
        cols.forEachIndexed { i, c ->
            text(x, y, fit(cells.getOrElse(i) { "" }, ws[i], c.right), st(i), ws[i])
            x += ws[i] + 1
        }
    }
    row(r.y, cols.map { it.header }) { header }
    rows.drop(scroll).take(r.height - 1).forEachIndexed { i, cells ->
        val idx = i + scroll
        if (idx == selected) fill(Rect(r.x, r.y + 1 + i, r.width, 1), style = highlight)
        row(r.y + 1 + i, cells) { c -> if (idx == selected) highlight else cellStyle(idx, c) ?: Style.Default }
    }
}

private const val BARS = "▁▂▃▄▅▆▇█"

/** The last [cols] values as block bars scaled to their maximum. */
fun sparkline(
    values: List<Double>,
    cols: Int,
): String {
    val v = values.takeLast(cols)
    val max = v.maxOrNull()?.takeIf { it > 0 } ?: return " ".repeat(v.size)
    return v.joinToString("") { x -> BARS[((x / max) * (BARS.length - 1)).toInt().coerceIn(0, BARS.length - 1)].toString() }
}

/** The first row of [r] to show so that row [selected] stays visible, starting from [scroll]. */
fun follow(
    selected: Int,
    scroll: Int,
    visible: Int,
): Int =
    when {
        visible <= 0 -> 0
        selected < scroll -> selected.coerceAtLeast(0)
        selected >= scroll + visible -> selected - visible + 1
        else -> scroll
    }

/** [line] cut into rows of at most [cols] cells, spans keeping their style; an empty line stays one row. */
fun wrap(
    line: Line,
    cols: Int,
): List<Line> {
    if (cols <= 0) return listOf(line)
    val out = mutableListOf<Line>()
    var row = mutableListOf<Span>()
    var used = 0
    for (s in line.spans) {
        val cur = StringBuilder()
        for (g in s.text.graphemes()) {
            val w = graphemeWidth(g)
            if (used + w > cols && used > 0) {
                if (cur.isNotEmpty()) row += Span(cur.toString(), s.style)
                out += Line(row)
                row = mutableListOf()
                cur.clear()
                used = 0
            }
            cur.append(g)
            used += w
        }
        if (cur.isNotEmpty()) row += Span(cur.toString(), s.style)
    }
    out += Line(row)
    return out
}
