// The event loop's content on Tessera's virtual screen: what a key, a paste and the clock do to the running TUI.
package rtok.tui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import tessera.snapshot.assertSnapshot
import tessera.ui.testing.UiTester
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DashboardTest {
    private class Run(
        page: String,
    ) {
        val app = TuiApp(page)
        var reads = 0
        private val dashboard = Dashboard(app, TICK_MS, { "00:00:00" }) { reads++ }
        val ui = UiTester(COLS, ROWS) { with(dashboard) { show() } }
    }

    @Test fun theModelIsReadAtTheStartOnEveryTickAndOnR() {
        val run = Run("")
        assertEquals(1, run.reads)
        run.ui.advance(TICK_MS - FRAME)
        assertEquals(1, run.reads, "a frame before the tick reads nothing")
        run.ui.advance(FRAME)
        assertEquals(2, run.reads)
        run.reads = 0
        run.ui.press("r")
        assertEquals(1, run.reads)
    }

    @Test fun keysReachTheAppAndTheScreenFollows() {
        val run = Run("")
        run.app.snapshot = Json.parseToJsonElement("""{"doctor":null}""") as JsonObject
        run.ui.press("tab")
        assertEquals("plugins", run.app.page)
        run.ui.press("shift+tab", "?")
        assertEquals("overview", run.app.page)
        assertTrue(run.app.help)
        val shown = run.ui.render()
        assertEquals(screenText(run.app, COLS, ROWS), (0 until ROWS).joinToString("\n", transform = shown::row))
        run.ui.assertSnapshot("tui/dashboard-help")
        assertFalse(run.ui.quitRequested)
    }

    @Test fun quitKeysEndTheRun() {
        for (k in listOf("q", "esc", "ctrl+c")) {
            val run = Run("")
            run.ui.press(k)
            assertTrue(run.ui.quitRequested, k)
        }
    }

    @Test fun aPasteFillsTheOpenFieldAndRunsNoCommand() {
        val run = Run("config")
        run.ui.paste("q/r?")
        assertFalse(run.ui.quitRequested)
        assertFalse(run.app.help || run.app.configFilter.typing)
        run.ui.press("/")
        run.ui.paste("tick\nsecs\t")
        assertEquals("ticksecs", run.app.configFilter.text)
        assertTrue(run.app.configFilter.typing, "a pasted newline does not close the field")
    }

    private companion object {
        const val COLS = 100
        const val ROWS = 30
        const val TICK_MS = 2_000L
        const val FRAME = 100L
    }
}
