// Bridge the existing RTOK screens and key bindings to Tessera's terminal and frame renderer.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package tui

import platform.posix.STDIN_FILENO
import platform.posix.STDOUT_FILENO
import platform.posix.isatty
import tessera.core.codePointWidth
import tessera.terminal.FrameRenderer
import tessera.terminal.KeyCode
import tessera.terminal.KeyEvent
import tessera.terminal.ResizeEvent
import tessera.terminal.TerminalOptions
import tessera.terminal.systemTerminal
import tessera.core.Buffer as TesseraBuffer
import tessera.core.Color as TesseraColor
import tessera.core.Style as TesseraStyle
import tessera.terminal.Terminal as TesseraTerminal

internal actual fun terminalCellWidth(cp: Int): Int = codePointWidth(cp)

private const val MAX_EVENTS_PER_POLL = 64

fun isInteractive(): Boolean = isatty(STDIN_FILENO) == 1 && isatty(STDOUT_FILENO) == 1

class Terminal internal constructor(
    private val terminal: TesseraTerminal,
) : AutoCloseable {
    constructor() : this(systemTerminal())

    private val renderer =
        FrameRenderer(
            terminal.capabilities.colorDepth,
            terminal.capabilities.synchronizedOutput,
        )

    val ended: Boolean get() = terminal.terminationRequested

    fun open() = terminal.start(TerminalOptions())

    fun size(): Pair<Int, Int> = terminal.size().let { it.width to it.height }

    fun draw(b: Buffer) {
        terminal.write(renderer.render(b.toTessera()))
        terminal.flush()
    }

    fun invalidate() = renderer.invalidate()

    fun poll(timeoutMs: Int): List<Key> =
        buildList {
            repeat(MAX_EVENTS_PER_POLL) { n ->
                when (val event = terminal.poll(if (n == 0) timeoutMs else 0)) {
                    null -> {
                        return@buildList
                    }

                    is ResizeEvent -> {
                        invalidate()
                    }

                    is KeyEvent -> {
                        val key = event.toRtok()
                        if (key == Key.Ctrl('z')) {
                            terminal.suspendProcess()
                            invalidate()
                        } else {
                            key?.let(::add)
                        }
                    }

                    // A paste must not invoke commands such as Doctor's confirmation shortcut.
                    else -> {
                        Unit
                    }
                }
            }
        }

    override fun close() = terminal.stop()
}

internal fun Buffer.toTessera(): TesseraBuffer {
    val frame = TesseraBuffer(w, h)
    val styles = mutableMapOf<Style, TesseraStyle>()
    for (y in 0 until h) {
        for (x in 0 until w) {
            val cell = this[x, y]
            if (cell.text.isEmpty()) continue
            val style = styles.getOrPut(cell.style) { cell.style.toTessera() }
            frame.setCell(x, y, cell.text, style)
        }
    }
    return frame
}

private fun Style.toTessera(): TesseraStyle =
    TesseraStyle(
        fg = fg?.toTessera(),
        bg = bg?.toTessera(),
        bold = bold.takeIf { it },
        dim = dim.takeIf { it },
        underline = underline.takeIf { it },
        reverse = reverse.takeIf { it },
    )

private fun Color.toTessera(): TesseraColor =
    when (this) {
        is Color.Ansi -> TesseraColor.Ansi(n)
        is Color.Indexed -> TesseraColor.Indexed(n)
    }

private val specialKeys =
    mapOf(
        KeyCode.Enter to Key.Enter,
        KeyCode.Escape to Key.Esc,
        KeyCode.Backspace to Key.Backspace,
        KeyCode.Up to Key.Up,
        KeyCode.Down to Key.Down,
        KeyCode.Left to Key.Left,
        KeyCode.Right to Key.Right,
        KeyCode.Home to Key.Home,
        KeyCode.End to Key.End,
        KeyCode.PageUp to Key.PageUp,
        KeyCode.PageDown to Key.PageDown,
        KeyCode.Delete to Key.Delete,
    )

internal fun KeyEvent.toRtok(): Key? =
    when {
        alt -> null
        ctrl -> char.takeIf { code == KeyCode.Char }?.singleOrNull()?.let { Key.Ctrl(it.lowercaseChar()) }
        code == KeyCode.Char -> char.takeIf { it.isNotEmpty() }?.let { Key.Char(it) }
        code == KeyCode.Tab -> if (shift) Key.BackTab else Key.Tab
        else -> specialKeys[code]
    }
