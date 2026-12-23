// The keys rtok binds, as Tessera key events: a binding is one equality test.
package tui

import tessera.terminal.KeyCode
import tessera.terminal.KeyEvent

object Key {
    val Enter = KeyEvent(KeyCode.Enter)
    val Esc = KeyEvent(KeyCode.Escape)
    val Tab = KeyEvent(KeyCode.Tab)
    val BackTab = KeyEvent(KeyCode.Tab, shift = true)
    val Backspace = KeyEvent(KeyCode.Backspace)
    val Up = KeyEvent(KeyCode.Up)
    val Down = KeyEvent(KeyCode.Down)
    val Left = KeyEvent(KeyCode.Left)
    val Right = KeyEvent(KeyCode.Right)
    val Home = KeyEvent(KeyCode.Home)
    val End = KeyEvent(KeyCode.End)
    val PageUp = KeyEvent(KeyCode.PageUp)
    val PageDown = KeyEvent(KeyCode.PageDown)

    fun char(c: String): KeyEvent = KeyEvent.char(c)

    /** Ctrl with a letter, lower case. */
    fun ctrl(c: String): KeyEvent = KeyEvent.char(c, ctrl = true)
}

/**
 * The event as the bindings in [Key] spell it, or null when rtok binds nothing like it: Alt is never bound, a Ctrl
 * letter is lower case, Ctrl with a special key is not bound, and Shift is dropped except for Shift+Tab.
 */
fun KeyEvent.bound(): KeyEvent? =
    when {
        alt -> null
        code != KeyCode.Char -> KeyEvent(code, shift = shift && code == KeyCode.Tab).takeIf { !ctrl }
        char.isEmpty() -> null
        ctrl -> Key.ctrl(char.lowercase())
        else -> Key.char(char)
    }
