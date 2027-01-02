@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.windowsPathInfo
import rtok.sys.winfs.*

private const val MAX_DIR_CHARS = 32768
private const val INITIAL_DIR_CAPACITY = 512
private const val TEMP_DIR_ATTEMPTS = 100
private val tempDirSeq = kotlin.concurrent.AtomicLong(0)

actual fun movePath(
    from: String,
    to: String,
) {
    if (rtok_win_MoveFileExW(from, to, 0u) == 0) throw winIoError("move $from -> $to")
}

actual fun cwd(): String =
    memScoped {
        var capacity = INITIAL_DIR_CAPACITY
        while (capacity <= MAX_DIR_CHARS) {
            val buf = allocArray<UShortVar>(capacity)
            val n = rtok_win_GetCurrentDirectoryW(capacity.toUInt(), buf).toInt()
            if (n == 0) throw winIoError("GetCurrentDirectoryW")
            if (n < capacity) return@memScoped buf.toKStringFromUtf16()
            capacity = maxOf(capacity * 2, n + 1)
        }
        throw IoException(IoException.Kind.Other, "cwd exceeded Windows path limit")
    }

actual fun setCwd(p: String) {
    if (rtok_win_SetCurrentDirectoryW(p) == 0) throw winIoError("SetCurrentDirectoryW $p")
}

actual fun isFile(p: String): Boolean {
    val valid = p.isNotEmpty() && '\u0000' !in p
    val info = if (valid) runCatching { windowsPathInfo(p, followReparse = true) }.getOrNull() else null
    return info != null && !info.directory
}

actual fun createNewBytes(
    path: String,
    b: ByteArray,
) {
    val h = rtok_win_CreateFileW(path, GENERIC_WRITE.toUInt(), WIN_SHARE_ALL, null, CREATE_NEW.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
    if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("createNew $path")
    try {
        writeHandleAll(h, path, b)
    } catch (e: IoException) {
        CloseHandle(h)
        runCatching { removeFile(path) }
        throw e
    }
    CloseHandle(h)
}

actual fun readDir(path: String): List<String> = listWinDir(path)

actual fun createTempDir(prefix: String): String {
    val base = tempDir()
    repeat(TEMP_DIR_ATTEMPTS) {
        val candidate = join(base, "$prefix${pid()}-${tempDirSeq.getAndIncrement()}")
        if (!exists(candidate)) {
            try {
                createPrivateDir(candidate)
                return candidate
            } catch (_: IoException) {
                // retry with next suffix if another process raced
            }
        }
    }
    throw IoException(IoException.Kind.Other, "failed to create temp dir with prefix $prefix")
}

actual fun appendString(
    path: String,
    text: String,
) {
    val access = (FILE_GENERIC_WRITE and FILE_WRITE_DATA.inv()).toUInt()
    val h = rtok_win_CreateFileW(path, access, WIN_SHARE_ALL, null, OPEN_ALWAYS.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
    if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("append $path")
    try {
        writeHandleAll(h, path, text.encodeToByteArray())
    } finally {
        CloseHandle(h)
    }
}

actual fun appendPrivateString(
    path: String,
    text: String,
) {
    val access = (FILE_GENERIC_WRITE and FILE_WRITE_DATA.inv()).toUInt()
    val flags = FILE_ATTRIBUTE_NORMAL.toUInt() or FILE_FLAG_OPEN_REPARSE_POINT.toUInt()
    val h =
        withOwnerOnlySecurityAttributes(inheritForDir = false) { sa ->
            val opened = rtok_win_CreateFileW(path, access, WIN_SHARE_ALL, sa, OPEN_ALWAYS.toUInt(), flags)
            if (opened == INVALID_HANDLE_VALUE || opened == null) throw winIoError("append private $path")
            opened
        }
    try {
        writeHandleAll(h, path, text.encodeToByteArray())
    } finally {
        CloseHandle(h)
    }
}

actual fun eprint(text: String) {
    val h = GetStdHandle(STD_ERROR_HANDLE)
    if (h != null && h != INVALID_HANDLE_VALUE) {
        runCatching { writeHandleAll(h, "stderr", text.encodeToByteArray()) }
    }
}
