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
