@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.winfs.*

private const val PREFIX_CHUNK = 65536

internal fun winStdHandle(fd: Int): HANDLE? {
    val stdId =
        when (fd) {
            0 -> STD_INPUT_HANDLE
            1 -> STD_OUTPUT_HANDLE
            2 -> STD_ERROR_HANDLE
            else -> return null
        }
    return GetStdHandle(stdId)?.takeIf { it != INVALID_HANDLE_VALUE }
}

actual fun readPrefix(
    path: String,
    limit: Long,
): ByteArray? {
    val h = rtok_win_CreateFileW(path, GENERIC_READ, WIN_SHARE_ALL, null, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
    if (h == INVALID_HANDLE_VALUE || h == null) return null
    return try {
        val want = limit.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val buf = ByteArray(minOf(want, PREFIX_CHUNK))
        val chunks = ArrayList<ByteArray>()
        var left = want
        var failed = false
        memScoped {
            val got = alloc<DWORDVar>()
            while (left > 0 && !failed) {
                val n = minOf(buf.size, left)
                val ok = buf.usePinned { rtok_win_ReadFile(h, it.addressOf(0), n.toUInt(), got.ptr) }
                if (ok == 0) {
                    failed = true
                } else {
                    val read = got.value.toInt()
                    if (read <= 0) {
                        left = 0
                    } else {
                        chunks += buf.copyOf(read)
                        left -= read
                    }
                }
            }
        }
        if (failed) null else joinChunks(chunks)
    } finally {
        CloseHandle(h)
    }
}

private fun joinChunks(chunks: List<ByteArray>): ByteArray {
    val out = ByteArray(chunks.sumOf { it.size })
    var pos = 0
    for (c in chunks) {
        c.copyInto(out, pos)
        pos += c.size
    }
    return out
}

actual fun cloneOrCopyFile(
    from: String,
    to: String,
): Int = if (CopyFileW(from, to, 1) != 0) 0 else -1

actual fun fileMode(p: String): Int? = null

actual fun setFileMode(
    path: String,
    mode: Int,
) = Unit

actual fun readFd(fd: Int): ByteArray {
    val h = winStdHandle(fd) ?: return ByteArray(0)
    val out = Bytes()
    val buf = ByteArray(PREFIX_CHUNK)
    memScoped {
        val got = alloc<DWORDVar>()
        while (true) {
            val ok = buf.usePinned { rtok_win_ReadFile(h, it.addressOf(0), buf.size.toUInt(), got.ptr) }
            if (ok == 0 || got.value == 0u) break
            out.write(buf, got.value.toInt())
        }
    }
    return out.toByteArray()
}

actual fun tryWriteFd(
    fd: Int,
    bytes: ByteArray,
): Boolean {
    val h = winStdHandle(fd) ?: return false
    var okAll = true
    if (bytes.isNotEmpty()) {
        // Order after C stdio, as on POSIX. FlushFileBuffers would wait until a pipe reader has read everything.
        platform.posix.fflush(null)
        var off = 0
        memScoped {
            val put = alloc<DWORDVar>()
            bytes.usePinned { p ->
                while (okAll && off < bytes.size) {
                    val ok = rtok_win_WriteFile(h, p.addressOf(off), (bytes.size - off).toUInt(), put.ptr)
                    if (ok == 0 || put.value == 0u) okAll = false else off += put.value.toInt()
                }
            }
        }
    }
    return okAll
}

actual fun writeFd(
    fd: Int,
    bytes: ByteArray,
) {
    tryWriteFd(fd, bytes)
}

actual fun readFdBounded(
    fd: Int,
    limit: Long,
): ByteArray {
    val h = winStdHandle(fd) ?: return ByteArray(0)
    val out = Bytes()
    val buf = ByteArray(PREFIX_CHUNK)
    var left = limit
    memScoped {
        val got = alloc<DWORDVar>()
        while (left > 0) {
            val want = minOf(buf.size.toLong(), left).toUInt()
            val ok = buf.usePinned { rtok_win_ReadFile(h, it.addressOf(0), want, got.ptr) }
            val n = if (ok == 0) 0 else got.value.toInt()
            if (n == 0) break
            out.write(buf, n)
            left -= n
        }
    }
    return out.toByteArray()
}

actual fun stdinReadable(timeoutMs: Int): Boolean {
    val h = winStdHandle(0) ?: return true
    return when (GetFileType(h).toInt()) {
        FILE_TYPE_DISK -> true
        FILE_TYPE_CHAR -> consoleReadable(h, timeoutMs)
        else -> pipeReadable(h, timeoutMs)
    }
}
