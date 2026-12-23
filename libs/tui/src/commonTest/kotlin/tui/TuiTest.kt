package tui

import tessera.core.Buffer
import tessera.core.Canvas
import tessera.core.Line
import tessera.core.Rect
import tessera.core.Span
import tessera.core.Style
import tessera.terminal.KeyCode
import tessera.terminal.KeyEvent
import tessera.ui.testing.UiTester
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TuiTest {
    private fun screenOf(b: Buffer) = (0 until b.height).map(b::row)

    @Test fun layout() {
        assertEquals(listOf(1, 7, 2), lengths(10, listOf(Size.Fixed(1), Size.Fill(), Size.Percent(20))))
        assertEquals(listOf(3, 4), lengths(7, listOf(Size.Fill(), Size.Fill())))
        assertEquals(listOf(5, 0), lengths(5, listOf(Size.Fixed(8), Size.Fill())))
        val (top, body) = Rect(0, 0, 10, 10).rows(Size.Fixed(1), Size.Fill())
        assertEquals(Rect(0, 1, 10, 9), body)
        assertEquals(Rect(0, 0, 10, 1), top)
        assertEquals(listOf(Rect(0, 0, 4, 2), Rect(4, 0, 6, 2)), Rect(0, 0, 10, 2).cols(Size.Fixed(4), Size.Fill()))
    }

    @Test fun widgetsRender() {
        val b = Buffer(12, 4)
        val canvas = Canvas(b, Rect(0, 0, 12, 4))
        val inner = canvas.block(Rect(0, 0, 12, 4), "hi")
        assertEquals(Rect(1, 1, 10, 2), inner)
        canvas.table(inner, listOf(Col("a", 3), Col("b", right = true)), listOf(listOf("x", "12")))
        assertEquals(listOf("╭─ hi ─────╮", "│a        b│", "│x       12│", "╰──────────╯"), screenOf(b))
        assertEquals("▁▄█", sparkline(listOf(0.0, 1.0, 2.0), 3))
        assertEquals(3, follow(5, 0, 3))
        assertEquals(1, follow(1, 4, 3))
        assertEquals(2, follow(3, 2, 3))
    }

    @Test fun aCellTooWideForItsColumnIsCutWithAnEllipsis() {
        val b = Buffer(9, 2)
        Canvas(b, Rect(0, 0, 9, 2)).table(Rect(0, 0, 9, 2), listOf(Col("a", 4), Col("b", 4)), listOf(listOf("日本語", "hello")))
        assertEquals("日…  hel…", screenOf(b)[1])
    }

    @Test fun wrapCutsSpansAtTheWidthAndKeepsTheirStyle() {
        val bold = Style(bold = true)
        val rows = wrap(Line(listOf(Span("abc", bold), Span("defg"))), 4)
        assertEquals(listOf(Line(listOf(Span("abc", bold), Span("d"))), Line("efg")), rows)
        assertEquals(1, wrap(Line.Empty, 4).size)
        assertEquals(listOf("日", "本"), wrap(Line("日本"), 3).map { it.plainText })
    }

    @Test fun aKeyIsSpelledTheWayTheBindingsAre() {
        assertEquals(Key.char("Q"), KeyEvent(KeyCode.Char, "Q", shift = true).bound())
        assertEquals(Key.ctrl("c"), KeyEvent(KeyCode.Char, "C", ctrl = true, shift = true).bound())
        assertEquals(Key.BackTab, KeyEvent(KeyCode.Tab, shift = true).bound())
        assertEquals(Key.Up, KeyEvent(KeyCode.Up, shift = true).bound())
        assertEquals(Key.char("я"), KeyEvent.char("я").bound())
        assertNull(KeyEvent.char("q", alt = true).bound())
        assertNull(KeyEvent(KeyCode.Up, ctrl = true).bound())
    }

    @Test fun theScreenTakesEveryKeyAndKeepsAPasteApart() {
        val keys = mutableListOf<KeyEvent>()
        val pasted = mutableListOf<String>()
        val ui = UiTester(20, 3) { screen({ keys += it }, { pasted += it }) { it.text(0, 0, "keys ${keys.size}") } }
        ui.press("tab", "shift+tab", "ctrl+c", "esc", "q")
        ui.paste("rm\n")
        assertEquals(listOf(Key.Tab, Key.BackTab, Key.ctrl("c"), Key.Esc, Key.char("q")), keys)
        assertEquals(listOf("rm\n"), pasted)
        assertTrue(ui.text.startsWith("keys 5"))
        assertFalse(ui.quitRequested)
    }

    @Test fun suspendIsLeftToTheTerminalLoop() {
        val keys = mutableListOf<KeyEvent>()
        val ui = UiTester(20, 3) { screen({ keys += it }) {} }
        assertFalse(ui.send(KeyEvent.char("z", ctrl = true)))
        assertEquals(emptyList(), keys)
    }
}
