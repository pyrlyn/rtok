// mcp.rs `apply_roots_response`: the first `file://` directory root becomes the cwd, and every
// directory root is an allowed root of the read path guard.
package rtok.mcp

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

object Roots {
    private const val HEX_SHIFT = 4
    private const val HEX_BASE = 10
    private const val ESCAPE_LEN = 3

    fun apply(result: JsonObject) {
        val paths =
            (result["roots"] as? JsonArray).orEmpty().mapNotNull { r ->
                (r as? JsonObject)?.let { Protocol.str(it, "uri") }?.let(::filePath)
            }
        paths.firstOrNull()?.takeIf { rtok.sys.isDir(it) }?.let { runCatching { rtok.sys.setCwd(it) } }
        rtok.plugins.read.Roots
            .setClientRoots(paths.filter { rtok.sys.isDir(it) })
    }

    /** The path of a `file://` URI (local host only), percent-decoded; null for anything else. */
    internal fun filePath(uri: String): String? {
        val rest =
            when {
                uri.startsWith("file:///") -> uri.removePrefix("file://")
                uri.startsWith("file://localhost/") -> uri.removePrefix("file://localhost")
                else -> return null
            }
        val bytes = ArrayList<Byte>()
        var i = 0
        while (i < rest.length) {
            if (rest[i] == '%') {
                if (i + 2 > rest.lastIndex) return null
                val hi = hexDigit(rest[i + 1]) ?: return null
                val lo = hexDigit(rest[i + 2]) ?: return null
                bytes += ((hi shl HEX_SHIFT) or lo).toByte()
                i += ESCAPE_LEN
            } else {
                val start = i
                while (i < rest.length && rest[i] != '%') i++
                rest.substring(start, i).encodeToByteArray().forEach { bytes += it }
            }
        }
        val decoded = runCatching { bytes.toByteArray().decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return null
        return decoded.takeUnless { '\u0000' in it }
    }

    private fun hexDigit(c: Char): Int? =
        when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + HEX_BASE
            in 'A'..'F' -> c - 'A' + HEX_BASE
            else -> null
        }
}
