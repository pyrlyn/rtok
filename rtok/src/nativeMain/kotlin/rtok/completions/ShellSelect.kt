// Port of src/completions/picker.rs `ask_terminal` (T408; inquire's MultiSelect in Rust): the shells, pre-checked
// where the script is installed. Space toggles, enter applies, esc or Ctrl-C cancels.
package rtok.completions

import tessera.terminal.KeyEvent
import tessera.terminal.Terminal
import tessera.ui.AppConfig
import tessera.ui.runApp
import tui.Key
import tui.screen

/** The picker's state: which row the cursor is on and which rows are checked. Pure, so tests drive it with keys. */
class ShellSelect(
    private val rows: List<Status>,
) {
    private var cursor = 0
    private val checked = rows.indices.filter { rows[it].installed }.toMutableSet()

    sealed interface Outcome {
        data class Apply(
            val shells: List<Shell>,
        ) : Outcome

        data object Cancel : Outcome
    }

    /** Applies [k]; an [Outcome] once the selection is confirmed or cancelled. */
    fun key(k: KeyEvent): Outcome? =
        when (k) {
            Key.Enter -> Outcome.Apply(rows.indices.filter { it in checked }.map { rows[it].shell })
            Key.Esc, Key.ctrl("c") -> Outcome.Cancel
            else -> null.also { move(k) }
        }

    private fun move(k: KeyEvent) {
        val n = rows.size.coerceAtLeast(1)
        when (k) {
            Key.Up, Key.ctrl("p"), Key.char("k") -> cursor = (cursor - 1 + n) % n
            Key.Down, Key.ctrl("n"), Key.char("j"), Key.Tab -> cursor = (cursor + 1) % n
            Key.char(" ") -> if (cursor in rows.indices && !checked.remove(cursor)) checked += cursor
            else -> Unit
        }
    }

    fun lines(): List<String> =
        listOf("? $PROMPT") +
            rows.mapIndexed { i, s ->
                val mark = if (s.installed) "installed" else "not installed"
                "${if (i == cursor) ">" else " "} [${if (i in checked) "x" else " "}] ${s.shell.cliName.padEnd(NAME_W)} $mark"
            }

    companion object {
        const val PROMPT = "Shells with rtok completions (space toggles, enter applies, esc cancels)"
        private const val NAME_W = 10

        /** The terminal prompt over stdin/stdout (null = cancelled, also when the terminal goes away). */
        fun ask(
            rows: List<Status>,
            terminal: Terminal? = null,
        ): List<Shell>? {
            val select = ShellSelect(rows)
            var outcome: Outcome? = null
            // Ctrl+C is one of the picker's own cancel keys.
            runApp(config = AppConfig(quitKeys = emptyList(), terminal = terminal)) {
                screen(
                    onKey = { k ->
                        // A key typed after the answer changes nothing.
                        if (outcome == null) outcome = select.key(k)
                        if (outcome != null) quit()
                    },
                ) { canvas -> select.lines().forEachIndexed { y, line -> canvas.text(0, y, line) } }
            }
            return (outcome as? Outcome.Apply)?.shells
        }
    }
}
