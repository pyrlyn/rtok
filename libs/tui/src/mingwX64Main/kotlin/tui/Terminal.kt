@file:OptIn(ExperimentalForeignApi::class)

package tui

import kotlinx.cinterop.*
import platform.windows.*
import kotlin.concurrent.AtomicInt

internal actual fun terminalCellWidth(cp: Int): Int = legacyCpWidth(cp)

private const val READ_MAX = 64

/** How long an unfinished escape sequence waits for its rest before an ESC counts as the Esc key. */
private const val SEQUENCE_MS = 30
private const val FALLBACK_W = 80
private const val FALLBACK_H = 24
private const val ENABLE_VT_PROCESSING = 0x0004u
private const val ENABLE_VT_INPUT = 0x0200u
private const val DISABLE_RAW_INPUT = 0x0007u // PROCESSED | LINE | ECHO

private val stopped = AtomicInt(0)

fun isInteractive(): Boolean = isConsole(STD_INPUT_HANDLE) && isConsole(STD_OUTPUT_HANDLE)

private fun isConsole(stdId: UInt): Boolean {
    val h = GetStdHandle(stdId)
    if (h == null || h == INVALID_HANDLE_VALUE) return false
    return memScoped {
        val mode = alloc<DWORDVar>()
        GetConsoleMode(h, mode.ptr) != 0
    }
}

/** Windows Virtual Terminal console backend: enables VT input/output, alt screen, restores modes on close. */
class Terminal : AutoCloseable {
    private var inHandle: HANDLE? = null
    private var outHandle: HANDLE? = null
    private var savedInMode: UInt = 0u
    private var savedOutMode: UInt = 0u
    private var raw = false
    private var last: Buffer? = null
    private var eof = false
    private val decoder = KeyDecoder()

    val ended: Boolean get() = eof || stopped.value != 0

    fun open() {
        val ih = GetStdHandle(STD_INPUT_HANDLE)
        val oh = GetStdHandle(STD_OUTPUT_HANDLE)
        check(ih != null && ih != INVALID_HANDLE_VALUE && oh != null && oh != INVALID_HANDLE_VALUE) {
            "console handles unavailable"
        }
        memScoped {
            val inMode = alloc<DWORDVar>()
            val outMode = alloc<DWORDVar>()
            check(GetConsoleMode(ih, inMode.ptr) != 0) { "stdin is not a console" }
            check(GetConsoleMode(oh, outMode.ptr) != 0) { "stdout is not a console" }
            inHandle = ih
            outHandle = oh
            savedInMode = inMode.value
            savedOutMode = outMode.value
            SetConsoleMode(ih, (savedInMode and DISABLE_RAW_INPUT.inv()) or ENABLE_VT_INPUT)
            SetConsoleMode(oh, savedOutMode or ENABLE_VT_PROCESSING)
        }
        stopped.value = 0
        SetConsoleCtrlHandler(
            staticCFunction<DWORD, WINBOOL> { ev ->
                val c = ev.toInt()
                if (c == CTRL_C_EVENT || c == CTRL_BREAK_EVENT || c == CTRL_CLOSE_EVENT) {
                    stopped.value = 1
                    TRUE
                } else {
                    0
                }
            },
            TRUE,
        )
        raw = true
        writeRaw("\u001b[?1049h\u001b[?25l\u001b[2J")
    }

    /** The window size in cells (80x24 when the terminal does not say). */
    fun size(): Pair<Int, Int> {
        val oh = outHandle ?: return FALLBACK_W to FALLBACK_H
        return memScoped {
            val info = alloc<CONSOLE_SCREEN_BUFFER_INFO>()
            if (GetConsoleScreenBufferInfo(oh, info.ptr) == 0) {
                FALLBACK_W to FALLBACK_H
            } else {
                val w = (info.srWindow.Right - info.srWindow.Left + 1).coerceAtLeast(1)
                val h = (info.srWindow.Bottom - info.srWindow.Top + 1).coerceAtLeast(1)
                w to h
            }
        }
    }

    /** Draws [b], sending only the cells that changed since the last frame. */
    fun draw(b: Buffer) {
        last = if (writeRaw(b.diff(last))) b else null
    }

    /** Forgets the last frame, so the next [draw] repaints everything. */
    fun invalidate() {
        last = null
    }

    /** Keys typed within [timeoutMs] (empty when none). */
    fun poll(timeoutMs: Int): List<Key> {
        val keys = ArrayList<Key>()
        var bytes = input(timeoutMs)
        while (bytes != null) {
            keys += decoder.feed(bytes)
            bytes = if (decoder.pending) input(SEQUENCE_MS) else null
        }
        return keys + decoder.flush()
    }

    private fun input(timeoutMs: Int): ByteArray? {
        val ih = inHandle
        if (ih == null || WaitForSingleObject(ih, timeoutMs.coerceAtLeast(0).toUInt()) != WAIT_OBJECT_0) return null
        return memScoped {
            val numEvents = alloc<DWORDVar>()
            val buf = ByteArray(READ_MAX)
            val got = alloc<DWORDVar>()
            when {
                GetNumberOfConsoleInputEvents(ih, numEvents.ptr) == 0 || numEvents.value == 0u || !hasText(ih) -> {
                    null
                }

                buf.usePinned { ReadFile(ih, it.addressOf(0), buf.size.toUInt(), got.ptr, null) } == 0 || got.value == 0u -> {
                    eof = true
                    null
                }

                else -> {
                    buf.copyOf(got.value.toInt())
                }
            }
        }
    }

    /**
     * Whether a queued event will give [ReadFile] a byte. Focus, mouse, resize, key-up and bare modifier events signal the
     * handle too, and reading then would block until the next key; they are dropped instead.
     */
    private fun hasText(ih: HANDLE): Boolean =
        memScoped {
            val events = allocArray<INPUT_RECORD>(READ_MAX)
            val got = alloc<DWORDVar>()
            if (PeekConsoleInputW(ih, events, READ_MAX.toUInt(), got.ptr) == 0) return false
            val text =
                (0 until got.value.toInt()).any {
                    val e = events[it]
                    e.EventType.toInt() == KEY_EVENT && e.Event.KeyEvent.bKeyDown != 0 && e.Event.KeyEvent.uChar.UnicodeChar
                        .toInt() != 0
                }
            if (!text) ReadConsoleInputW(ih, events, got.value, got.ptr)
            text
        }

    private fun writeRaw(text: String): Boolean {
        val oh = outHandle ?: return false
        val bytes = text.encodeToByteArray()
        var off = 0
        var okAll = true
        memScoped {
            val put = alloc<DWORDVar>()
            bytes.usePinned { p ->
                while (okAll && off < bytes.size) {
                    val ok = WriteFile(oh, p.addressOf(off), (bytes.size - off).toUInt(), put.ptr, null)
                    if (ok == 0 || put.value == 0u) okAll = false else off += put.value.toInt()
                }
            }
        }
        return okAll
    }

    override fun close() {
        if (!raw) return
        writeRaw("\u001b[0m\u001b[?25h\u001b[?1049l")
        inHandle?.let { SetConsoleMode(it, savedInMode) }
        outHandle?.let { SetConsoleMode(it, savedOutMode) }
        raw = false
    }
}
