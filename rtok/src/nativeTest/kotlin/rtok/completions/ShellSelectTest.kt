// The picker's keys (src/completions/picker.rs `ask_terminal`): pre-checked rows, space, arrows, enter, esc.
package rtok.completions

import tessera.terminal.HeadlessTerminal
import tessera.terminal.KeyEvent
import tui.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShellSelectTest {
    private val rows =
        listOf(
            Status(Shell.Bash, "/b", installed = false),
            Status(Shell.Zsh, "/z", installed = true),
            Status(Shell.Fish, "/f", installed = false),
        )

    private fun run(vararg keys: KeyEvent): ShellSelect.Outcome? {
        val s = ShellSelect(rows)
        return keys.firstNotNullOfOrNull(s::key)
    }

    @Test fun enterKeepsTheInstalledRowsChecked() = assertEquals(ShellSelect.Outcome.Apply(listOf(Shell.Zsh)), run(Key.Enter))

    @Test fun spaceChecksTheCursorRowAndDownMovesIt() = assertEquals(ShellSelect.Outcome.Apply(listOf(Shell.Bash)), run(Key.char(" "), Key.Down, Key.char(" "), Key.Enter))

    @Test fun upWrapsToTheLastRow() = assertEquals(ShellSelect.Outcome.Apply(listOf(Shell.Zsh, Shell.Fish)), run(Key.Up, Key.char(" "), Key.Enter))

    @Test fun escAndCtrlCCancel() {
        assertEquals(ShellSelect.Outcome.Cancel, run(Key.char(" "), Key.Esc))
        assertEquals(ShellSelect.Outcome.Cancel, run(Key.ctrl("c")))
        assertNull(run(Key.char("x"), Key.Down))
    }

    @Test fun theLinesShowThePromptTheCursorAndTheMarks() {
        val l = ShellSelect(rows).lines()
        assertTrue(l[0].contains("esc cancels"), l[0])
        assertEquals("> [ ] bash       not installed", l[1])
        assertEquals("  [x] zsh        installed", l[2])
    }

    /** The prompt itself on a terminal that only records: the answer, a cancel, and a terminal that goes away. */
    @Test fun thePromptDrawsTheRowsAndReturnsTheAnswer() {
        val apply = HeadlessTerminal().apply { send(Key.char(" "), Key.Enter) }
        assertEquals(listOf(Shell.Bash, Shell.Zsh), ShellSelect.ask(rows, apply))
        assertTrue("zsh" in apply.output, apply.output)
        assertNull(ShellSelect.ask(rows, HeadlessTerminal().apply { send(Key.Esc) }))
        assertNull(ShellSelect.ask(rows, HeadlessTerminal().apply { send(Key.char(" ")) }))
    }
}
