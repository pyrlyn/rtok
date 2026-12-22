package rtok.sys

/** Calls [each] per line of [path] (`\n` split, trailing `\r` dropped, invalid UTF-8 reported as null). */
fun forEachFileLine(
    path: String,
    each: (String?) -> Unit,
): Boolean {
    val bytes = runCatching { readBytes(path) }.getOrNull() ?: return false
    var start = 0
    for (i in bytes.indices) {
        if (bytes[i] == '\n'.code.toByte()) {
            val end = if (i > start && bytes[i - 1] == '\r'.code.toByte()) i - 1 else i
            each(runCatching { bytes.decodeToString(start, end, throwOnInvalidSequence = true) }.getOrNull())
            start = i + 1
        }
    }
    if (start < bytes.size) {
        each(runCatching { bytes.decodeToString(start, bytes.size, throwOnInvalidSequence = true) }.getOrNull())
    }
    return true
}
