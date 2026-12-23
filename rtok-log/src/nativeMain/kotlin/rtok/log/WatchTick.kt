package rtok.log

import rtok.sys.parentOf
import rtok.sys.pid
import rtok.sys.sleepMillis

data class WatchTick(
    val fresh: List<String>,
    val screen: List<String>,
)

const val WATCH_POLL_MS = 200L

fun repaint(
    prev: Int,
    rows: List<String>,
): String =
    buildString {
        if (prev > 0) append("\u001b[${prev}F")
        append("\u001b[J")
        rows.forEach { append(it).append('\n') }
    }

fun watchLoop(
    tty: Boolean,
    intervalMs: Long = WATCH_POLL_MS,
    parent: () -> Int = { parentOf(pid()) ?: 0 },
    sleep: (Long) -> Unit = { sleepMillis(it) },
    write: (String) -> Boolean,
    step: () -> WatchTick?,
) {
    var prev = 0
    val first = parent()
    var tick = step()
    while (tick != null && parent().let { it == first && it != 1 }) {
        if (tick.fresh.isNotEmpty() || tick.screen.size != prev) {
            val text = if (tty) repaint(prev, tick.screen) else tick.fresh.joinToString("") { "$it\n" }
            if (!write(text)) break
            prev = tick.screen.size
        }
        sleep(intervalMs)
        tick = step()
    }
}
