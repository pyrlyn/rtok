// Port of src/tui/mod.rs: the `rtok tui` event loop. Alternate screen and raw mode until q / Esc / Ctrl+C;
// the terminal is restored on every exit path. Every `[tui] tick_secs` (and on `r`) the model is re-read
// through the same Snapshot `rtok web` serves, on a background worker so keys never wait on the model.
@file:OptIn(ExperimentalForeignApi::class)

package rtok.tui

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.posix.STDIN_FILENO
import platform.posix.STDOUT_FILENO
import platform.posix.isatty
import platform.posix.localtime_r
import platform.posix.time_tVar
import platform.posix.tm
import rtok.config.Config
import rtok.model.Snapshot
import tessera.ui.AppConfig
import tessera.ui.Ui
import tessera.ui.runApp
import tui.screen

/** How often the screen is rebuilt when no key comes. */
private const val FRAME_MS = 100L
private const val MS = 1000L

/** mod.rs `check_tty`: the guard decides on the two tty flags alone. */
fun checkTty(
    stdin: Boolean,
    stdout: Boolean,
): String? = if (stdin && stdout) null else "rtok tui needs a terminal on stdin and stdout; run it interactively, not piped"

/** Local `HH:MM:SS` of unix seconds. */
fun localHms(ts: Double): String =
    memScoped {
        val t = alloc<time_tVar>().apply { value = ts.toLong().convert() }
        val out = alloc<tm>()
        localtime_r(t.ptr, out.ptr)
        val p = { n: Int -> n.toString().padStart(2, '0') }
        "${p(out.tm_hour)}:${p(out.tm_min)}:${p(out.tm_sec)}"
    }

/** `rtok tui`: runs until a quit key. Throws [IllegalStateException] when not on a terminal. */
fun run(cfg: Config) {
    checkTty(isatty(STDIN_FILENO) == 1, isatty(STDOUT_FILENO) == 1)?.let { error(it) }
    // `max(1)`: a zero cadence would busy-read; `config validate` rejects it in the file.
    val tick =
        cfg.tui.tickSecs
            .toLong()
            .coerceAtLeast(1) * MS
    val actions = TuiActions(cfg)
    val app = TuiApp(cfg.tui.tab, actions)
    app.background(Snapshot::build)
    val dashboard = Dashboard(app, tick) { app.request(actions.cfg, Snapshot::build) }
    // Ctrl+C is the app's own quit key, so no key ends the run before the screens see it.
    runApp(config = AppConfig(quitKeys = emptyList())) { with(dashboard) { show() } }
}

/** The whole TUI as Tessera content: [refresh] asks for a new model every [tickMs] and on `r`. */
internal class Dashboard(
    private val app: TuiApp,
    private val tickMs: Long,
    private val clock: (Double) -> String = ::localHms,
    private val refresh: () -> Unit,
) {
    private var next = 0L

    fun Ui.show() {
        // Rebuilds the screen, so a worker's answer lands without a key.
        every(FRAME_MS) {}
        if (time >= next) {
            refresh()
            next = time + tickMs
        }
        app.poll()
        app.tick()
        screen(
            onKey = { k ->
                when (app.key(k)) {
                    Effect.QUIT -> quit()
                    Effect.REFRESH -> next = 0
                    Effect.NONE -> Unit
                }
            },
            onPaste = { app.paste(it) },
        ) { draw(it, app, clock) }
    }
}
