@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*

/** Enumerates the process environment via Unicode `GetEnvironmentStringsW`. */
actual fun environ(): List<Pair<String, String>> {
    val block = GetEnvironmentStringsW() ?: return emptyList()
    try {
        val raw = ArrayList<String>()
        var offset = 0
        while (true) {
            val ch = block[offset].toInt()
            if (ch == 0) break
            val entry = (block + offset)!!.toKStringFromUtf16()
            raw += entry
            offset += entry.length + 1
        }
        return splitEnv(raw)
    } finally {
        FreeEnvironmentStringsW(block)
    }
}
