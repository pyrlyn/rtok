// One full-screen Tessera node for screens that draw themselves and own every key.
package tui

import tessera.core.Canvas
import tessera.terminal.KeyEvent
import tessera.terminal.PasteEvent
import tessera.ui.Dimension
import tessera.ui.Node
import tessera.ui.Ui
import tessera.ui.UiContext

private class ScreenNode(
    private val onKeyPress: UiContext.(KeyEvent) -> Unit,
    private val onPasted: UiContext.(String) -> Unit,
    private val onDraw: (Canvas) -> Unit,
) : Node() {
    override val focusable get() = true
    override val defaultWidth get() = Dimension.Fill()
    override val defaultHeight get() = Dimension.Fill()

    override fun onKey(
        event: KeyEvent,
        ctx: UiContext,
    ): Boolean {
        // Left to the app loop, which suspends to the shell.
        if (event.matches("ctrl+z")) return false
        event.bound()?.let { ctx.onKeyPress(it) }
        return true
    }

    override fun onPaste(
        event: PasteEvent,
        ctx: UiContext,
    ): Boolean {
        ctx.onPasted(event.text)
        return true
    }

    override fun render(
        canvas: Canvas,
        ctx: UiContext,
    ) = onDraw(canvas)
}

/**
 * Fills the screen with [onDraw] and hands every key to [onKey], in the form [bound] gives it. Ctrl+Z still suspends.
 * Pasted text goes to [onPaste] and never arrives as keys, so it cannot run a command.
 */
fun Ui.screen(
    onKey: UiContext.(KeyEvent) -> Unit,
    onPaste: UiContext.(String) -> Unit = {},
    onDraw: (Canvas) -> Unit,
) {
    add(ScreenNode(onKey, onPaste, onDraw))
}
