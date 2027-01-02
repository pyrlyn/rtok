package rtok.tui

import tessera.core.Buffer
import tessera.core.Canvas
import tessera.core.Rect
import tessera.snapshot.Snapshot
import tessera.snapshot.SnapshotStore
import tessera.snapshot.assertSnapshot

/** Draws [app] into a fresh [cols] by [rows] [Buffer] with every clock at midnight. */
internal fun screenBuffer(
    app: TuiApp,
    cols: Int,
    rows: Int,
): Buffer {
    val buffer = Buffer(cols, rows)
    draw(Canvas(buffer, Rect(0, 0, cols, rows)), app) { "00:00:00" }
    return buffer
}

/** The app's screen at [cols] by [rows] as text, one line a row, with every clock at midnight. */
internal fun screenText(
    app: TuiApp,
    cols: Int,
    rows: Int,
): String {
    val buffer = screenBuffer(app, cols, rows)
    return (0 until rows).joinToString("\n", transform = buffer::row)
}

/** Compares [app]'s rendered screen (characters, colours, styles) against `tui/<name>.snap`. */
internal fun assertScreenSnapshot(
    name: String,
    app: TuiApp,
    cols: Int,
    rows: Int,
    store: SnapshotStore = SnapshotStore(),
) {
    assertSnapshot("tui/$name", Snapshot(screenBuffer(app, cols, rows)), store)
}
