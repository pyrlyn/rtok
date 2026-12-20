package tui

import tessera.terminal.HeadlessTerminal
import tessera.terminal.KeyCode
import tessera.terminal.KeyEvent
import tessera.terminal.PasteEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val EXAMPLE_WIDTH = 6
private const val AFTER_WIDE_AND_COMBINING = 3
private const val RESIZED_WIDTH = 58
private const val RESIZED_HEIGHT = 15

class TesseraTerminalTest {
    @Test
    fun rendersWideCellsAndPreservesSelection() {
        val old = Buffer(EXAMPLE_WIDTH, 1)
        old.put(0, 0, "界e\u0301", Style(fg = Color.Cyan, reverse = true))
        old.put(AFTER_WIDE_AND_COMBINING, 0, "ok")
        val frame = old.toTessera()
        assertEquals("界", frame.symbol(0, 0))
        assertEquals("", frame.symbol(1, 0))
        assertEquals("e\u0301", frame.symbol(2, 0))
        assertTrue(frame.style(0, 0).isReverse)
        assertEquals("o", frame.symbol(AFTER_WIDE_AND_COMBINING, 0))
    }

    @Test
    fun layoutAndRendererAgreeOnBackendSpecificWidths() {
        // U+2329 is wide in Tessera but was narrow in RTOK. U+1F4FD is the reverse.
        val wide = Buffer(EXAMPLE_WIDTH, 1).apply { put(0, 0, "\u2329x") }.toTessera()
        assertEquals("\u2329", wide.symbol(0, 0))
        assertEquals("", wide.symbol(1, 0))
        assertEquals("x", wide.symbol(2, 0))

        val narrow = Buffer(EXAMPLE_WIDTH, 1).apply { put(0, 0, "\uD83D\uDCFDy") }.toTessera()
        assertEquals("\uD83D\uDCFD", narrow.symbol(0, 0))
        assertEquals("y", narrow.symbol(1, 0))
    }

    @Test
    fun preservesKeysAndDoesNotTurnPasteIntoCommands() {
        val fixture = HeadlessTerminal()
        Terminal(fixture).use { terminal ->
            terminal.open()
            assertTrue(fixture.started)
            fixture.send(PasteEvent("y"), KeyEvent.of(KeyCode.Tab, shift = true), KeyEvent.char("c", ctrl = true))
            fixture.resize(RESIZED_WIDTH, RESIZED_HEIGHT)
            fixture.send(KeyEvent.char("é"))
            assertEquals(listOf(Key.BackTab, Key.Ctrl('c'), Key.Char("é")), terminal.poll(0))
            assertEquals(RESIZED_WIDTH to RESIZED_HEIGHT, terminal.size())
            val frame = Buffer(RESIZED_WIDTH, RESIZED_HEIGHT)
            frame.put(0, 0, "rtok")
            terminal.draw(frame)
            assertTrue("rtok" in fixture.output)
        }
        assertFalse(fixture.started)
        assertEquals(Key.Esc, KeyEvent.of(KeyCode.Escape).toRtok())
    }
}
