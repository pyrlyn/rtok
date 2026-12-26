@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys.win32

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.winfs.*

private const val UNIX_EPOCH_FILETIME_TICKS = 116_444_736_000_000_000L
private const val NANOS_PER_FILETIME_TICK = 100L
private const val HIGH_WORD_SHIFT = 32
private const val EXTENDED_PREFIX_LEN = 4
private const val EXTENDED_UNC_PREFIX_LEN = 8
private const val MAX_DOS_PATH_LEN = 240
private const val INITIAL_PATH_CAPACITY = 512
private const val MAX_EXTENDED_PATH_CHARS = 32768

/** Win32 lexical absolutization only; never claims the path exists or resolves links. */
internal fun windowsAbsolutePath(path: String): String {
    checkFilesystemPath(path)
    return readWidePath("GetFullPathNameW") { size, buffer -> rtok_win_GetFullPathNameW(path, size, buffer) }.also(::checkFilesystemPath)
}

/** Filesystem metadata from one handle, optionally observing the final reparse point itself.
 * Ancestor reparse points are still traversed; this is not a secure traversal primitive.
 */
internal data class WindowsPathInfo(
    val directory: Boolean,
    val reparsePoint: Boolean,
    val size: Long,
    val modifiedEpochNanos: Long,
)

internal fun windowsPathInfo(
    path: String,
    followReparse: Boolean = false,
): WindowsPathInfo? =
    withPathHandle(path, followReparse) { handle ->
        memScoped {
            val info = alloc<BY_HANDLE_FILE_INFORMATION>()
            if (rtok_win_GetFileInformationByHandle(handle, info.ptr) == 0) winfsFailure("GetFileInformationByHandle")
            val attr = info.dwFileAttributes
            val ticks = (info.ftLastWriteTime.dwHighDateTime.toULong() shl HIGH_WORD_SHIFT) or info.ftLastWriteTime.dwLowDateTime.toULong()
            require(ticks <= Long.MAX_VALUE.toULong()) { "Invalid FILETIME" }
            val unixTicks = ticks.toLong() - UNIX_EPOCH_FILETIME_TICKS
            require(unixTicks in Long.MIN_VALUE / NANOS_PER_FILETIME_TICK..Long.MAX_VALUE / NANOS_PER_FILETIME_TICK) { "File timestamp exceeds nanosecond range" }
            WindowsPathInfo(
                directory = attr and FILE_ATTRIBUTE_DIRECTORY.toUInt() != 0u,
                reparsePoint = attr and FILE_ATTRIBUTE_REPARSE_POINT.toUInt() != 0u,
                size = ((info.nFileSizeHigh.toULong() shl HIGH_WORD_SHIFT) or info.nFileSizeLow.toULong()).toLong(),
                modifiedEpochNanos = unixTicks * NANOS_PER_FILETIME_TICK,
            )
        }
    }

/** Resolved path via a handle. Drops `\\?\` prefix for normal drive/UNC paths under 240 chars. */
internal fun windowsCanonicalPath(path: String): String? =
    withPathHandle(path, followReparse = true) { handle ->
        val raw =
            readWidePath("GetFinalPathNameByHandleW") { size, buffer -> rtok_win_GetFinalPathNameByHandleW(handle, buffer, size) }
                .also(::checkFilesystemPath)
        simplifyExtendedPath(raw)
    }

internal fun simplifyExtendedPath(path: String): String =
    when {
        path.startsWith("\\\\?\\UNC\\", ignoreCase = true) -> {
            val unc = "\\\\" + path.substring(EXTENDED_UNC_PREFIX_LEN)
            if (unc.length < MAX_DOS_PATH_LEN) unc else path
        }

        path.startsWith("\\\\?\\") && isDriveRooted(path.substring(EXTENDED_PREFIX_LEN)) -> {
            val dos = path.substring(EXTENDED_PREFIX_LEN)
            if (dos.length < MAX_DOS_PATH_LEN) dos else path
        }

        else -> {
            path
        }
    }

internal fun winfsFailure(operation: String): Nothing = error("$operation failed with Win32 error ${rtok_win_last_error()}")

private inline fun <T> withPathHandle(
    path: String,
    followReparse: Boolean,
    body: (HANDLE) -> T,
): T? {
    checkFilesystemPath(path)
    val flags = FILE_FLAG_BACKUP_SEMANTICS.toUInt() or if (followReparse) 0u else FILE_FLAG_OPEN_REPARSE_POINT.toUInt()
    val share = FILE_SHARE_READ.toUInt() or FILE_SHARE_WRITE.toUInt() or FILE_SHARE_DELETE.toUInt()
    val h = rtok_win_CreateFileW(path, FILE_READ_ATTRIBUTES.toUInt(), share, null, OPEN_EXISTING.toUInt(), flags)
    if (h == INVALID_HANDLE_VALUE || h == null) {
        val code = rtok_win_last_error()
        if (code == ERROR_FILE_NOT_FOUND.toUInt() || code == ERROR_PATH_NOT_FOUND.toUInt() || code == ERROR_INVALID_NAME.toUInt()) return null
        error("CreateFileW failed with Win32 error $code")
    }
    try {
        check(rtok_win_GetFileType(h) == FILE_TYPE_DISK.toUInt()) { "Not a disk filesystem handle" }
        return body(h)
    } finally {
        CloseHandle(h)
    }
}

private inline fun readWidePath(
    operation: String,
    call: (UInt, CPointer<UShortVar>) -> UInt,
): String =
    memScoped {
        var capacity = INITIAL_PATH_CAPACITY
        while (capacity <= MAX_EXTENDED_PATH_CHARS) {
            val buffer = allocArray<UShortVar>(capacity)
            val count = call(capacity.toUInt(), buffer)
            if (count == 0u) winfsFailure(operation)
            if (count < capacity.toUInt()) return@memScoped buildString { repeat(count.toInt()) { append(buffer[it].toInt().toChar()) } }
            if (count > MAX_EXTENDED_PATH_CHARS.toUInt()) break
            capacity = maxOf(capacity * 2, count.toInt())
        }
        error("$operation exceeded Windows filesystem path length")
    }
