@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.windowsPathInfo
import rtok.sys.winfs.*

private const val WIN_ERROR_NO_MORE_FILES = 18u

actual fun removeFile(p: String) {
    if (rtok_win_DeleteFileW(p) != 0) return
    val code = rtok_win_last_error()
    val info = runCatching { windowsPathInfo(p, followReparse = false) }.getOrNull()
    val isDirLink = info != null && info.reparsePoint && info.directory
    if (isDirLink && rtok_win_RemoveDirectoryW(p) != 0) return
    throw winIoError("delete $p", code)
}

actual fun createDirAll(dir: String) {
    if (dir.isEmpty() || isDir(dir) || rtok_win_CreateDirectoryW(dir, null) != 0) return
    var code = rtok_win_last_error()
    if (code == WIN_ERROR_PATH_NOT_FOUND) {
        parent(dir)?.let(::createDirAll)
        code = if (rtok_win_CreateDirectoryW(dir, null) != 0) 0u else rtok_win_last_error()
    }
    if (code != 0u && !isDir(dir)) throw winIoError("create dir $dir", code)
}

actual fun listDir(path: String): List<String> =
    try {
        listWinDir(path)
    } catch (e: IoException) {
        throw IoException(IoException.Kind.NotFound, e.message ?: "cannot read dir $path", e)
    }

private fun requireDir(dir: String) {
    if (!isDir(dir)) {
        throw IoException(if (exists(dir)) IoException.Kind.Other else IoException.Kind.NotFound, "cannot read dir $dir")
    }
}

internal fun listWinDir(dir: String): List<String> {
    requireDir(dir)
    return memScoped {
        val found = alloc<WIN32_FIND_DATAW>()
        val find = rtok_win_FindFirstFileW("$dir\\*", found.ptr)
        if (find == INVALID_HANDLE_VALUE || find == null) {
            val code = rtok_win_last_error()
            if (isMissingWinError(code)) return@memScoped emptyList()
            throw winIoError("FindFirstFileW $dir", code)
        }
        try {
            buildList {
                do {
                    val name = found.cFileName.toKStringFromUtf16()
                    if (name != "." && name != "..") add(name)
                } while (rtok_win_FindNextFileW(find, found.ptr) != 0)
                val code = rtok_win_last_error()
                if (code != WIN_ERROR_NO_MORE_FILES) throw winIoError("FindNextFileW $dir", code)
            }
        } finally {
            FindClose(find)
        }
    }
}
