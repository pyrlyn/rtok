@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.*
import rtok.sys.winfs.*

internal val WIN_SHARE_ALL: UInt = (FILE_SHARE_READ or FILE_SHARE_WRITE or FILE_SHARE_DELETE).toUInt()
internal const val WIN_ERROR_FILE_NOT_FOUND = 2u
internal const val WIN_ERROR_PATH_NOT_FOUND = 3u
internal const val WIN_ERROR_ACCESS_DENIED = 5u
private const val WIN_ERROR_INVALID_PARAMETER = 87u
private const val WIN_ERROR_INVALID_NAME = 123u
private const val WIN_CHUNK_BYTES = 65536

internal fun winIoKind(code: UInt): IoException.Kind =
    when (code) {
        WIN_ERROR_FILE_NOT_FOUND, WIN_ERROR_PATH_NOT_FOUND -> IoException.Kind.NotFound
        WIN_ERROR_ACCESS_DENIED -> IoException.Kind.PermissionDenied
        WIN_ERROR_INVALID_PARAMETER, WIN_ERROR_INVALID_NAME -> IoException.Kind.InvalidInput
        else -> IoException.Kind.Other
    }

internal fun winIoError(
    op: String,
    code: UInt = rtok_win_last_error(),
): IoException = IoException(winIoKind(code), "$op: Win32 error $code")

internal fun isMissingWinError(code: UInt): Boolean = code == WIN_ERROR_FILE_NOT_FOUND || code == WIN_ERROR_PATH_NOT_FOUND

actual fun fileLen(p: String): Long? = if (p.isEmpty() || '\u0000' in p) null else runCatching { windowsPathInfo(p, followReparse = true)?.size }.getOrNull()

actual fun fileStat(p: String): Pair<Long, Long>? =
    if (p.isEmpty() || '\u0000' in p) {
        null
    } else {
        runCatching { windowsPathInfo(p, followReparse = true)?.let { it.modifiedEpochNanos to it.size } }.getOrNull()
    }

actual fun readBytes(path: String): ByteArray {
    val info = runCatching { windowsPathInfo(path, followReparse = true) }.getOrNull()
    if (info == null || info.directory) {
        throw if (info == null) IoException(IoException.Kind.NotFound, "not found: $path") else IoException(IoException.Kind.Other, "$path is a directory")
    }
    val h = rtok_win_CreateFileW(path, GENERIC_READ, WIN_SHARE_ALL, null, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
    if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("open $path")
    try {
        return readAllHandleBytes(h, path)
    } finally {
        CloseHandle(h)
    }
}

private fun readAllHandleBytes(
    h: HANDLE,
    path: String,
): ByteArray {
    val chunks = ArrayList<ByteArray>()
    val buf = ByteArray(WIN_CHUNK_BYTES)
    memScoped {
        val got = alloc<DWORDVar>()
        while (true) {
            val ok = buf.usePinned { rtok_win_ReadFile(h, it.addressOf(0), buf.size.toUInt(), got.ptr) }
            if (ok == 0) throw winIoError("read $path")
            val n = got.value.toInt()
            if (n <= 0) break
            chunks += buf.copyOf(n)
        }
    }
    val out = ByteArray(chunks.sumOf { it.size })
    var pos = 0
    for (c in chunks) {
        c.copyInto(out, pos)
        pos += c.size
    }
    return out
}

actual fun readToString(path: String): String = readBytes(path).decodeToString()

internal fun writeHandleAll(
    h: HANDLE,
    path: String,
    bytes: ByteArray,
) {
    memScoped {
        val put = alloc<DWORDVar>()
        var off = 0
        bytes.usePinned { p ->
            while (off < bytes.size) {
                val ok = rtok_win_WriteFile(h, p.addressOf(off), (bytes.size - off).toUInt(), put.ptr)
                if (ok == 0) throw winIoError("write $path")
                val n = put.value.toInt()
                if (n <= 0) throw IoException(IoException.Kind.Other, "short write $path")
                off += n
            }
        }
    }
}

actual fun writeBytes(
    path: String,
    b: ByteArray,
) {
    val h = rtok_win_CreateFileW(path, GENERIC_WRITE.toUInt(), WIN_SHARE_ALL, null, CREATE_ALWAYS.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
    if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("write $path")
    try {
        writeHandleAll(h, path, b)
    } finally {
        CloseHandle(h)
    }
}

actual fun writeString(
    path: String,
    text: String,
) = writeBytes(path, text.encodeToByteArray())
