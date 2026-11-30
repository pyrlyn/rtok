// Decoding raw terminal input bytes into keys (xterm / VT sequences).
package tui

private const val BS = 0x08
private const val SPACE = 0x20
private const val BYTE = 0xff
private val PARAM = 0x30..0x3f
private const val LEAD4 = 0xf0
private const val LEAD3 = 0xe0
private const val LEAD2 = 0xc0
private const val UTF8_4 = 4
private const val UTF8_3 = 3
private const val UTF8_2 = 2

/** One key press. */
sealed interface Key {
    data class Char(
        val c: String,
    ) : Key

    /** Ctrl with a letter, lower case (`Ctrl+C` is `Ctrl('c')`). */
    data class Ctrl(
        val c: kotlin.Char,
    ) : Key

    data object Enter : Key

    data object Esc : Key

    data object Tab : Key

    data object BackTab : Key

    data object Backspace : Key

    data object Up : Key

    data object Down : Key

    data object Left : Key

    data object Right : Key

    data object Home : Key

    data object End : Key

    data object PageUp : Key

    data object PageDown : Key

    data object Delete : Key

    /** A sequence this decoder does not know. */
    data class Unknown(
        val seq: String,
    ) : Key
}

private const val ESC = 0x1b
private const val DEL = 0x7f
private const val CTRL_MAX = 26

private val CSI =
    mapOf(
        "A" to Key.Up,
        "B" to Key.Down,
        "C" to Key.Right,
        "D" to Key.Left,
        "H" to Key.Home,
        "F" to Key.End,
        "Z" to Key.BackTab,
        "1~" to Key.Home,
        "7~" to Key.Home,
        "4~" to Key.End,
        "8~" to Key.End,
        "3~" to Key.Delete,
        "5~" to Key.PageUp,
        "6~" to Key.PageDown,
    )

private fun control(b: Int): Key =
    when (b) {
        '\r'.code, '\n'.code -> Key.Enter
        '\t'.code -> Key.Tab
        DEL, BS -> Key.Backspace
        in 1..CTRL_MAX -> Key.Ctrl('a' + (b - 1))
        else -> Key.Unknown(b.toString())
    }

/** Keys in [bytes], in order: escape sequences, control bytes and UTF-8 text. A lone ESC is [Key.Esc]. */
fun decodeKeys(bytes: ByteArray): List<Key> = decode(bytes, whole = true).first

/**
 * Decodes input that arrives in pieces. One `read` can end inside an escape sequence or a UTF-8 character: a held
 * arrow key fills a 64-byte read with 21 sequences and the ESC of the next one. Decoded on its own that ESC is
 * [Key.Esc], which quits the application. The unfinished tail waits here for the next read instead.
 */
class KeyDecoder {
    private var tail = ByteArray(0)

    /** Whether an unfinished sequence waits for its rest. */
    val pending: Boolean get() = tail.isNotEmpty()

    /** The complete keys of what was waiting plus [bytes]. */
    fun feed(bytes: ByteArray): List<Key> {
        val all = tail + bytes
        val (keys, used) = decode(all, whole = false)
        tail = all.copyOfRange(used, all.size)
        return keys
    }

    /** Nothing more is coming: what waits is decoded as it stands, so an ESC alone is the Esc key. */
    fun flush(): List<Key> = decodeKeys(tail).also { tail = ByteArray(0) }
}

/** The keys of [bytes] and how many bytes they took; unless [whole], a sequence cut off by the end is left undecoded. */
private fun decode(
    bytes: ByteArray,
    whole: Boolean,
): Pair<List<Key>, Int> {
    val out = mutableListOf<Key>()
    var i = 0
    while (i < bytes.size) {
        val (key, next) = one(bytes, i, whole) ?: break
        out += key
        i = next
    }
    return out to i
}

/** The key starting at [i] and the index after it; null when it is cut off by the end and not [whole]. */
private fun one(
    bytes: ByteArray,
    i: Int,
    whole: Boolean,
): Pair<Key, Int>? {
    val b = bytes[i].toInt() and BYTE
    val introducer = i + 1 < bytes.size && (bytes[i + 1].toInt() == '['.code || bytes[i + 1].toInt() == 'O'.code)
    return when {
        b == ESC && introducer -> {
            sequence(bytes, i, whole)
        }

        b == ESC -> {
            if (i + 1 >= bytes.size && !whole) null else Key.Esc to i + 1
        }

        b < SPACE || b == DEL -> {
            control(b) to i + 1
        }

        else -> {
            val end = minOf(i + utf8Len(b), bytes.size)
            if (i + utf8Len(b) > bytes.size && !whole) null else Key.Char(bytes.copyOfRange(i, end).decodeToString()) to end
        }
    }
}

/** The CSI or SS3 sequence at [i]: parameter bytes, then one final byte. */
private fun sequence(
    bytes: ByteArray,
    i: Int,
    whole: Boolean,
): Pair<Key, Int>? {
    var j = i + 2
    while (j < bytes.size && (bytes[j].toInt() and BYTE) in PARAM) j++
    if (j >= bytes.size && !whole) return null
    val end = minOf(j, bytes.size - 1)
    val body = bytes.copyOfRange(i + 2, end + 1).decodeToString()
    return (CSI[body] ?: Key.Unknown("\u001b" + bytes.copyOfRange(i + 1, end + 1).decodeToString())) to end + 1
}

private fun utf8Len(b: Int): Int =
    when {
        b >= LEAD4 -> UTF8_4
        b >= LEAD3 -> UTF8_3
        b >= LEAD2 -> UTF8_2
        else -> 1
    }
