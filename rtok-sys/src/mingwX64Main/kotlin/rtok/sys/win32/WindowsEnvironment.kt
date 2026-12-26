@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys.win32

import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import platform.windows.CompareStringOrdinal
import platform.windows.FreeEnvironmentStringsW
import platform.windows.GetEnvironmentStringsW

/** A sorted Unicode environment block, including Windows's =C: drive entries. */
internal fun windowsEnvironment(overrides: Map<String, String>): String? {
    if (overrides.isEmpty()) return null
    for ((key, value) in overrides) {
        require(key.isNotEmpty() && '=' !in key && '\u0000' !in key) { "Invalid Windows environment name" }
        require('\u0000' !in value) { "Windows environment values cannot contain NUL" }
    }
    val base = readWindowsEnvironment().toMutableList()
    for ((key, value) in overrides) {
        base.removeAll { compareEnvNames(it.first, key) == 0 }
        base.add(key to value)
    }
    base.sortWith { a, b -> compareEnvNames(a.first, b.first) }
    // wideBuffer adds the final NUL, so the block ends with an empty record.
    return base.joinToString(separator = "\u0000", postfix = "\u0000") { (name, value) -> "$name=$value" }
}

private fun compareEnvNames(
    a: String,
    b: String,
): Int =
    memScoped {
        val result = CompareStringOrdinal(wideBuffer(a), a.length, wideBuffer(b), b.length, 1)
        if (result == 0) win32Failure("CompareStringOrdinal")
        result - 2
    }

private fun readWindowsEnvironment(): List<Pair<String, String>> {
    val raw = GetEnvironmentStringsW() ?: win32Failure("GetEnvironmentStringsW")
    return try {
        buildList {
            var offset = 0
            while (raw[offset] != 0.toUShort()) {
                val text =
                    buildString {
                        while (raw[offset] != 0.toUShort()) append(raw[offset++].toInt().toChar())
                    }
                offset++
                val separator = text.indexOf('=', startIndex = 1)
                if (separator > 0) add(text.substring(0, separator) to text.substring(separator + 1))
            }
        }
    } finally {
        FreeEnvironmentStringsW(raw)
    }
}
