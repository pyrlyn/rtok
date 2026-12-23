package rtok.web

import rtok.sys.IoException
import rtok.sys.createDirAll
import rtok.sys.join
import rtok.sys.pid
import rtok.sys.randomBytes
import rtok.sys.readToString
import rtok.sys.removeFile
import rtok.sys.replaceFileAtomic
import rtok.sys.writePrivateFile

object WebToken {
    const val TOKEN_FILE = "web-token"

    private const val TOKEN_BYTES = 32
    private const val BYTE_MASK = 0xff
    private const val HEX = 16

    fun path(home: String): String = join(home, TOKEN_FILE)

    /** 256 bits from the OS CSPRNG, as 64 lower-case hex chars. */
    fun generate(): String = randomBytes(TOKEN_BYTES).joinToString("") { (it.toInt() and BYTE_MASK).toString(HEX).padStart(2, '0') }

    fun issue(home: String): String {
        createDirAll(home)
        val token = generate()
        val target = path(home)
        val tmp = join(home, "$TOKEN_FILE.${pid()}.tmp")
        runCatching { removeFile(tmp) }
        try {
            writePrivateFile(tmp, token.encodeToByteArray())
            replaceFileAtomic(tmp, target)
        } catch (e: IoException) {
            runCatching { removeFile(tmp) }
            throw IoException(e.kind, "write $target: ${e.message}", e)
        }
        return token
    }

    fun read(home: String): String {
        val p = path(home)
        return try {
            readToString(p).trim()
        } catch (e: IoException) {
            throw IoException(e.kind, "read $p (is `rtok web` running?): ${e.message}", e)
        }
    }

    fun matches(
        expected: String,
        presented: String,
    ): Boolean {
        val a = expected.encodeToByteArray()
        val b = presented.encodeToByteArray()
        var diff = a.size xor b.size
        for (i in a.indices) diff = diff or (a[i].toInt() xor (if (i < b.size) b[i].toInt() else 0))
        return diff == 0
    }

    fun presented(
        authorization: String?,
        query: String?,
    ): String? {
        if (authorization == null) {
            return query?.split('&')?.firstNotNullOfOrNull { kv -> kv.removePrefix("token=").takeIf { it.length != kv.length } }
        }
        val scheme = authorization.substringBefore(' ', missingDelimiterValue = "")
        return if (scheme.equals("bearer", ignoreCase = true)) authorization.substringAfter(' ').trim() else null
    }
}
