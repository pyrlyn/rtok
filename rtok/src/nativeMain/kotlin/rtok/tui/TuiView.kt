// Port of src/tui/view.rs, first slice: tabs, the current page and the key line, drawn on a Tessera canvas.
// Tables for plugins, calls, sessions and logs; the CLI text pages verbatim; pages whose backend is not
// ported say so.
package rtok.tui

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import tessera.core.Canvas
import tessera.core.Color
import tessera.core.Line
import tessera.core.Rect
import tessera.core.Span
import tessera.core.Style
import tui.Col
import tui.Size
import tui.block
import tui.follow
import tui.paragraph
import tui.rows
import tui.sparkline
import tui.table
import tui.tabs

private const val DIGIT_TABS = 9
private const val SPARK_LABEL = 14
internal val ACCENT = Style(fg = Color.Cyan)
internal val MUTED = Style(dim = true)
private val FAIL = Style(fg = Color.Red)

private val COMMANDS =
    mapOf(
        "doctor" to "rtok doctor",
        "stats" to "rtok stats",
        "skills" to "rtok skills list",
        "services" to "rtok demon status",
        "worktrees" to "rtok worktree list",
        "tasks" to "rtok tasks",
    )

/** app.rs `KEYS` of the pages that edit, after the global ones in the key line. */
private fun objects(e: kotlinx.serialization.json.JsonElement?) = (e as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

/** Draws the whole screen for [app] into [b]; [clock] formats unix seconds for the time columns. */
fun draw(
    canvas: Canvas,
    app: TuiApp,
    clock: (Double) -> String,
) {
    val (top, body, foot) = canvas.bounds.rows(Size.Fixed(1), Size.Fill(), Size.Fixed(1))
    canvas.tabs(top, TABS.mapIndexed { i, t -> if (i < DIGIT_TABS) "${i + 1} ${t.first}" else t.first }, app.tab)
    val inner = canvas.block(body, app.page, ACCENT)
    page(canvas, inner, app, clock)
    if (app.help) helpOverlay(canvas, body, app)
    val err = app.snapshot.s("error")
    // The page's own rows lead so they survive a narrow cut; the globals follow (view.rs hints, T60.8).
    val keys = (pageKeys(app.page) + keysFor("")).joinToString(" · ") { (k, d) -> "$k $d" }
    val status = app.pluginStatus.takeIf { app.page == "plugins" && it.isNotEmpty() }
    when {
        err != null -> canvas.text(foot.x, foot.y, "store: $err", FAIL, foot.width)

        status != null -> canvas.text(foot.x, foot.y, status, ACCENT, foot.width)

        // view.rs: the loading mark leads the key line while a model read is on the worker.
        app.loading -> canvas.text(foot.x, foot.y, "◌ loading  $keys", Style(fg = Color.Yellow), foot.width)

        else -> canvas.text(foot.x, foot.y, keys, MUTED, foot.width)
    }
}

private fun page(
    canvas: Canvas,
    r: Rect,
    app: TuiApp,
    clock: (Double) -> String,
) {
    val junk = if (app.page == "hosts") app.actions?.let { app.junk.panel(it) } else null
    val fix = if (app.page == "doctor") app.doctorFix.lines() else null
    when {
        // view.rs: the open checklist replaces the report; the cursor's row (two lines an item) stays in view.
        fix != null -> canvas.paragraph(r, fix, follow(1 + 2 * app.doctorFix.cursor, 0, r.height).coerceAtMost((fix.size - r.height).coerceAtLeast(0)))

        app.page == "doctor" && app.actions != null -> doctor(canvas, r, app)

        junk != null -> junkPanel(canvas, r, app, junk)

        app.page == "graph" -> graphPage(canvas, r, app, clock)

        else -> field(canvas, r, app, clock)
    }
}

@Suppress("CyclomaticComplexMethod")
private fun field(
    canvas: Canvas,
    r: Rect,
    app: TuiApp,
    clock: (Double) -> String,
) {
    val v = app.snapshot[app.field]
    when {
        // view.rs `stats`: a null field is a failed tick, not an empty page.
        app.page == "stats" && v is JsonNull -> canvas.paragraph(r, listOf(Line("stats did not answer this tick — `rtok stats` has the details", MUTED)))

        v == null || v is JsonNull -> notReady(canvas, r, app.page)

        app.page == "skills" && v is JsonObject -> skills(canvas, r, app, v)

        app.page == "overview" && v is JsonObject -> overview(canvas, r, v)

        app.page == "plugins" -> grid(canvas, r, app, PLUGIN_COLS, objects(v).map(::pluginRow))

        app.page == "calls" -> calls(canvas, r, app, objects(v).map { callRow(it, clock) })

        app.page == "sessions" -> sessions(canvas, r, app, clock)

        app.page == "logs" -> text(canvas, r, app, (v as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.content ?: it.toString() })

        v is JsonPrimitive -> text(canvas, r, app, pageLines(app, v.content))

        v is JsonObject && v["text"] is JsonPrimitive -> text(canvas, r, app, v.s("text").orEmpty().lines())

        else -> text(canvas, r, app, v.toString().lines())
    }
}

private fun notReady(
    canvas: Canvas,
    r: Rect,
    page: String,
) {
    val cmd = COMMANDS[page] ?: "rtok $page"
    canvas.paragraph(
        r,
        listOf(
            Line("not ready", Style(fg = Color.Yellow, bold = true)),
            Line("This page is not ported to the Kotlin build yet: the model sends no $page data.", MUTED),
            Line("`$cmd` has it on the command line.", MUTED),
        ),
    )
}

private fun overview(
    canvas: Canvas,
    r: Rect,
    o: JsonObject,
) {
    val turns = (o["turns"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.toDoubleOrNull() }
    val lines =
        listOf(
            Line(listOf(Span("input ", MUTED), Span(compact(o.n("input"))), Span("   output ", MUTED), Span(compact(o.n("output"))))),
            Line(listOf(Span("cache read ", MUTED), Span(compact(o.n("cache_read"))), Span("   cache create ", MUTED), Span(compact(o.n("cache_create"))))),
            Line(listOf(Span("calls ", MUTED), Span(compact(o.n("calls"))), Span("   ctt ", MUTED), Span(compact(o.n("ctt"))))),
            Line(listOf(Span("ctx per turn ", MUTED), Span(sparkline(turns, (r.width - SPARK_LABEL).coerceAtLeast(0)), ACCENT))),
            Line.Empty,
        ) +
            (o["alerts"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }.map { Line("! $it", Style(fg = Color.Yellow)) }
    canvas.paragraph(r, lines)
}

internal fun grid(
    canvas: Canvas,
    r: Rect,
    app: TuiApp,
    cols: List<Col>,
    rows: List<List<String>>,
) {
    if (rows.isEmpty()) {
        canvas.paragraph(r, listOf(Line("No ${app.page} yet.", MUTED)))
        return
    }
    val visible = r.height - 1
    canvas.table(r, cols, rows, app.cursor, follow(app.cursor, 0, visible))
}

internal fun text(
    canvas: Canvas,
    r: Rect,
    app: TuiApp,
    lines: List<String>,
) {
    val scroll = follow(app.cursor, 0, r.height).coerceAtMost((lines.size - r.height).coerceAtLeast(0))
    canvas.paragraph(r, lines.map { Line(it) }, scroll)
}

private fun junkPanel(
    canvas: Canvas,
    r: Rect,
    app: TuiApp,
    panel: Pair<Pair<String, String>, String>,
) {
    val (head, tone) = panel.first
    val color =
        when (tone) {
            "ok" -> Style(fg = Color.Green, bold = true)
            "warn" -> Style(fg = Color.Yellow, bold = true)
            else -> Style(dim = true, bold = true)
        }
    val lines = listOf(Line(head, color)) + panel.second.lines().map { Line(it) }
    canvas.paragraph(r, lines, follow(app.cursor, 0, r.height).coerceAtMost((lines.size - r.height).coerceAtLeast(0)))
}

/**
 * view.rs `doctor` (T15.6): the same text `rtok doctor` prints, from the report the snapshot's cache holds (no second
 * probe); section heads (unindented lines) are bold. The snapshot carries the report as JSON for the web page, so the
 * terminal reads the cached `Report` itself.
 */
private fun doctor(
    canvas: Canvas,
    r: Rect,
    app: TuiApp,
) {
    val (report, pending) = rtok.model.DoctorPage.read(app.actions!!.cfg)
    val lines =
        when {
            report != null -> report.toText().lines().map { Line(it, if (it.startsWith(" ")) Style.Default else Style(bold = true)) }
            pending -> listOf(Line("running doctor…", MUTED))
            else -> listOf(Line("doctor did not answer this tick — `rtok doctor` has the details", MUTED))
        }
    canvas.paragraph(r, lines, follow(app.cursor, 0, r.height).coerceAtMost((lines.size - r.height).coerceAtLeast(0)))
}
