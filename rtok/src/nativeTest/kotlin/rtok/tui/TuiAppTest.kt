package rtok.tui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import tui.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TuiAppTest {
    private val compactCases = listOf(999.0 to "999", 1234.0 to "1.2k", 3_456_789.0 to "3.5M")

    private fun snap(s: String) = Json.parseToJsonElement(s) as JsonObject

    private fun screen(a: TuiApp) = screenText(a, cols = 80, rows = 8)

    @Test fun startTabFromConfigOrFirst() {
        assertEquals("plugins", TuiApp("plugins").page)
        assertEquals("overview", TuiApp("no-such-page").page)
        assertEquals("overview", TuiApp("").page)
    }

    @Test fun keysWrapJumpAndQuit() {
        val a = TuiApp("")
        a.key(Key.Left)
        assertEquals("tasks", a.page)
        a.key(Key.Right)
        assertEquals("overview", a.page)
        a.key(Key.char("3"))
        assertEquals("calls", a.page)
        a.key(Key.char("0"))
        assertEquals("calls", a.page)
        assertEquals(Effect.REFRESH, a.key(Key.char("r")))
        assertEquals(Effect.QUIT, a.key(Key.char("q")))
        assertEquals(Effect.QUIT, a.key(Key.ctrl("c")))
        a.key(Key.char("?"))
        assertTrue(a.help)
        a.key(Key.char("?"))
        assertEquals(false, a.help)
        a.key(Key.char("?"))
        assertEquals(Effect.QUIT, a.key(Key.char("q")))
    }

    @Test fun cursorStaysInRange() {
        val a = TuiApp("plugins")
        a.snapshot = snap("""{"plugins":[{"id":"a"},{"id":"b"}]}""")
        a.key(Key.Down)
        a.key(Key.Down)
        a.key(Key.Down)
        assertEquals(1, a.cursor)
        a.key(Key.Home)
        assertEquals(0, a.cursor)
    }

    @Test fun drawsTablesAndNotReady() {
        val a = TuiApp("plugins")
        a.snapshot =
            snap(
                """{"plugins":[{"id":"git","title":"Git","enabled":true,"saves_tokens":true,"surfaces":["hook"],
                   "stats":{"rows":3,"est_before":2000,"est_after":500},"summary":"Compact git"}],"doctor":null}""",
            )
        val text = screen(a)
        assertTrue("Git" in text && "1.5k" in text && "●" in text, text)
        a.select(TABS.indexOfFirst { it.first == "doctor" })
        assertTrue("not ready" in screen(a))
    }

    /** view.rs `tasks_tab_renders_the_task_list` (T441.13.7): the Tasks tab shows the snapshot's `tasks.text`. */
    @Test fun tasksTabRendersTheTaskList() {
        val a = TuiApp("tasks")
        a.snapshot = snap("""{"tasks":{"state":"ready","text":"R1  open  Ship the board\n","board":null}}""")
        assertTrue("R1  open  Ship the board" in screen(a))
    }

    @Test fun ttyGuardAndCompact() {
        assertNull(checkTty(true, true))
        assertNotNull(checkTty(false, true))
        assertNotNull(checkTty(true, false))
        compactCases.forEach { (n, want) -> assertEquals(want, compact(n)) }
        assertEquals("-", compact(null))
    }
}
