package rtok.tui

import tessera.core.Buffer
import tessera.core.Canvas
import tessera.core.Rect

/** The app's screen at [cols] by [rows] as text, one line a row, with every clock at midnight. */
internal fun screenText(
    app: TuiApp,
    cols: Int,
    rows: Int,
): String {
    val buffer = Buffer(cols, rows)
    draw(Canvas(buffer, Rect(0, 0, cols, rows)), app) { "00:00:00" }
    return (0 until rows).joinToString("\n", transform = buffer::row)
}
