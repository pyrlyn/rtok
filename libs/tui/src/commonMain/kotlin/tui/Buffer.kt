// A screen of styled cells, and the ANSI that turns one frame into the next.
package tui

/** One screen cell: its text (empty for the right half of a wide character) and style. */
data class Cell(
    val text: String = " ",
    val style: Style = Style.Default,
)

/** A rectangle in cells. */
data class Rect(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
) {
    val right get() = x + w
    val bottom get() = y + h

    /** This rect shrunk by [n] on every side. */
    fun inner(n: Int = 1) = Rect(x + n, y + n, (w - 2 * n).coerceAtLeast(0), (h - 2 * n).coerceAtLeast(0))
}

/** A [w]×[h] grid of cells; writes outside it are clipped. */
class Buffer(
    val w: Int,
    val h: Int,
) {
    private val cells = Array(w * h) { Cell() }

    val area get() = Rect(0, 0, w, h)

    operator fun get(
        x: Int,
        y: Int,
    ): Cell = cells[y * w + x]

    /** Writes [s] from ([x], [y]), at most [max] columns; returns the column after the last one written. */
    fun put(
        x: Int,
        y: Int,
        s: String,
        style: Style = Style.Default,
        max: Int = w - x,
    ): Int {
        if (y !in 0 until h) return x
        var cx = x
        val limit = minOf(w, x + max)
        var last = -1
        for (cp in codePoints(s)) {
            val cw = cpWidth(cp)
            if (cw == 0) {
                // A mark rides on the character before it; dropped, a decomposed "é" would show as "e".
                if (last >= 0 && isMark(cp)) cells[last] = cells[last].let { it.copy(text = it.text + cpString(cp)) }
            } else {
                if (cx + cw > limit) break
                last = if (cx >= 0) y * w + cx else -1
                if (last >= 0) {
                    set(last, Cell(cpString(cp), style))
                    if (cw == 2) set(last + 1, Cell("", style))
                }
                cx += cw
            }
        }
        return cx
    }

    /** Paints [r] with [style] (blank cells). */
    fun fill(
        r: Rect,
        style: Style = Style.Default,
    ) {
        for (yy in maxOf(0, r.y) until minOf(h, r.bottom)) {
            for (xx in maxOf(0, r.x) until minOf(w, r.right)) set(yy * w + xx, Cell(" ", style))
        }
    }

    /**
     * Writes cell [i]. A wide character spans two cells, and [diff] repaints only the left one: overwriting either
     * half alone would leave the other half on screen, so it is blanked too.
     */
    private fun set(
        i: Int,
        cell: Cell,
    ) {
        val x = i % w
        val old = cells[i]
        if (old.text.isEmpty() && x > 0) {
            cells[i - 1] = Cell(" ", cells[i - 1].style)
        } else if (old.text.isNotEmpty() && x + 1 < w && cells[i + 1].text.isEmpty()) {
            cells[i + 1] = Cell(" ", cells[i + 1].style)
        }
        cells[i] = cell
    }

    /** The rows as plain text (tests and snapshots). */
    fun lines(): List<String> = (0 until h).map { y -> (0 until w).joinToString("") { x -> this[x, y].text } }

    /** The ANSI that changes [prev] (null: an unknown screen) into this buffer; positions are 1-based. */
    fun diff(prev: Buffer?): String {
        val full = prev == null || prev.w != w || prev.h != h
        val sb = StringBuilder()
        if (full) sb.append("\u001b[0m\u001b[2J")
        var cur: Style? = null
        var at = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = this[x, y]
                if (c.text.isEmpty() || (!full && prev!![x, y] == c)) continue
                val idx = y * w + x
                if (idx != at) sb.append("\u001b[${y + 1};${x + 1}H")
                if (c.style != cur) {
                    sb.append(c.style.sgr())
                    cur = c.style
                }
                sb.append(c.text)
                at = idx + maxOf(1, width(c.text))
            }
        }
        if (cur != null) sb.append("\u001b[0m")
        return sb.toString()
    }
}
