// Port of the filter tests of src/tui/app.rs and view.rs: `l` on Sessions (T60.10), `/` on Config (T228, T637) and
// the Calls expand pane (`e`, `/`, T60.4).
package rtok.tui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import rtok.config.Config
import rtok.support.tmpDir
import tui.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val COLS = 100
private const val ROWS = 16

class TuiFiltersTest {
    private fun snap(s: String) = Json.parseToJsonElement(s) as JsonObject

    private fun screen(a: TuiApp) = screenText(a, COLS, ROWS)

    private fun type(
        a: TuiApp,
        s: String,
    ) = s.forEach { a.key(Key.char(it.toString())) }

    @Test fun lNarrowsSessionsToLiveOnes() {
        val a = TuiApp("sessions")
        a.snapshot = snap("""{"sessions":[{"id":"aaa-live","ended_at":null},{"id":"bbb-ended","ended_at":5},{"id":"ccc-live"}]}""")
        a.key(Key.End)
        assertEquals(2, a.cursor)
        a.key(Key.char("l"))
        assertTrue(a.liveOnly)
        assertEquals(2, a.rows())
        assertEquals(1, a.cursor, "the cursor is clamped to the narrowed list")
        val s = screen(a)
        assertTrue("aaa-live" in s && "ccc-live" in s && "bbb-ended" !in s, s)
        a.key(Key.char("l"))
        assertTrue("bbb-ended" in screen(a))
    }

    // view.rs `skills_tab_lists_three_rows_and_n_hides_invoked`.
    @Suppress("MagicNumber")
    @Test
    fun skillsTabListsRowsAndNHidesInvoked() {
        val a = TuiApp("skills")
        a.snapshot = snap("""{"skills":{"header":"","rows":[]}}""")
        assertTrue("no skills listed" in screen(a), "listing-empty, not stats-empty")
        a.snapshot =
            snap(
                """{"skills":{"header":"3 listed","rows":[
                {"name":"hot","source":"user","desc_chars":40,"body_bytes":100,"invocations":3,"resident":1,"last_invoked":"today","never":false},
                {"name":"cold","source":"project","desc_chars":10,"body_bytes":20,"invocations":0,"resident":0,"last_invoked":"-","never":true},
                {"name":"plug","source":"plugin:x","desc_chars":8,"body_bytes":50,"invocations":1,"resident":1,"last_invoked":"today","never":false}]}}""",
            )
        val shown = screen(a)
        assertTrue(listOf("3 listed", "hot", "cold", "plug", "never", "resident").all { it in shown }, shown)
        assertEquals(3, a.rows())
        a.key(Key.char("n"))
        val filtered = screen(a)
        assertTrue("cold" in filtered && "hot" !in filtered, filtered)
        assertEquals(1, a.rows())
        a.key(Key.char("n"))
        assertFalse(a.neverOnly)
    }

    @Test fun statsTabShowsTheTextAndANullIsAFailedTick() {
        val a = TuiApp("stats")
        a.snapshot = snap("""{"stats":"sessions 2  compact 0"}""")
        assertTrue("sessions 2" in screen(a))
        a.snapshot = snap("""{"stats":null}""")
        assertTrue("stats did not answer this tick" in screen(a), screen(a))
    }

    @Test fun configSlashFiltersAndOwnsGlobalKeys() {
        val a = TuiApp("config")
        a.snapshot = snap("""{"config":"[proxy]\nport = 1\n[tui]\ntab = \"calls\""}""")
        a.key(Key.char("/"))
        type(a, "proxy?r")
        assertEquals("proxy?r", a.configFilter.text)
        assertTrue(a.configFilter.typing)
        a.key(Key.Backspace)
        assertEquals("proxy?", a.configFilter.text)
        assertEquals(Effect.NONE, a.key(Key.char("q")), "q is text while filtering")
        a.key(Key.Backspace)
        a.key(Key.Backspace)
        a.key(Key.Enter)
        assertFalse(a.configFilter.typing)
        val s = screen(a)
        assertTrue("/prox" in s && "1:[proxy]" in s && "tab =" !in s, s)
        assertEquals(Effect.QUIT, a.key(Key.char("q")), "closed, q quits again")
    }

    @Test fun backspaceRemovesAWholeEmojiOrAccentedLetter() {
        val f = LineFilter()
        listOf("/", "a", "\uD83D\uDE00", "e\u0301").forEach { f.key(Key.char(it)) }
        f.key(Key.Backspace)
        assertEquals("a\uD83D\uDE00", f.text, "the letter goes with its accent")
        f.key(Key.Backspace)
        assertEquals("a", f.text, "half a surrogate pair is not text")
        repeat(2) { f.key(Key.Backspace) }
        assertEquals("", f.text)
        assertTrue(f.typing)
    }

    @Test fun eOpensTheArchivePaneAndSlashFiltersIt() {
        val dir = tmpDir("tui-expand")
        val cfg = Config.loadFrom(dir).also { it.home = dir }
        val seen = mutableListOf<String>()
        val actions =
            TuiActions(cfg, expander = { _, id ->
                seen += id
                "NEEDLELINE\nother-line"
            })
        val a = TuiApp("calls", actions)
        a.snapshot = snap("""{"calls":[{"id":7,"name":"Bash","ok":true}],"ref_ids":{"7":"abc123"}}""")
        a.key(Key.char("e"))
        assertEquals(listOf("abc123"), seen)
        val open = screen(a)
        assertTrue("expand abc123" in open && "NEEDLELINE" in open && "other-line" in open, open)
        a.key(Key.char("/"))
        type(a, "NEEDLE")
        val filtered = screen(a)
        assertTrue("NEEDLELINE" in filtered && "other-line" !in filtered && "/NEEDLE" in filtered, filtered)
        a.key(Key.Esc)
        assertTrue(a.expand != null, "Esc stops typing first")
        a.key(Key.Esc)
        assertNull(a.expand)
        assertEquals(Effect.QUIT, a.key(Key.Esc))
    }

    @Test fun eWithoutAnArchiveStaysClosed() {
        val a = TuiApp("calls")
        a.snapshot = snap("""{"calls":[{"id":1}],"ref_ids":{}}""")
        assertEquals(Effect.NONE, a.key(Key.char("e")))
        assertNull(a.expand)
    }

    @Test fun expandScrollStopsAtTheLastLineAndFollowsTheFilter() {
        val pane = ExpandPane("abc", "one\ntwo\nthree\nNEEDLE")
        val last = pane.text().lines().size - 1
        repeat(last * 2) { pane.key(Key.Down) }
        assertEquals(last, pane.scroll, "Down stops at the last line")
        pane.key(Key.Up)
        assertEquals(last - 1, pane.scroll, "one Up moves back at once")
        "/NEEDLE".forEach { pane.key(Key.char(it.toString())) }
        assertEquals(0, pane.scroll, "a filter leaving one line pulls the offset back to it")
    }
}
