@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import platform.windows.*
import rtok.sys.win32.isDriveRooted
import rtok.sys.win32.windowsParent
import rtok.sys.winfs.*

/** Removes [path] recursively without following directory junctions or symlinks. */
actual fun removeDirAll(path: String) {
    if (path.isEmpty()) return
    val norm = path.replace('/', '\\')
    if ((isDriveRooted(norm) || norm.startsWith("\\\\")) && windowsParent(norm) == null) {
        throw IoException(IoException.Kind.InvalidInput, "refusing to remove root: $path")
    }
    val trimmed = norm.trimEnd('\\')
    val base = trimmed.substringAfterLast('\\')
    if (trimmed.isEmpty() || base == "." || base == "..") {
        throw IoException(IoException.Kind.InvalidInput, "refusing to remove $path")
    }
    removeEntryWin(trimmed)
}

private fun removeEntryWin(path: String) {
    val attr = rtok_win_GetFileAttributesW(path)
    if (attr == INVALID_FILE_ATTRIBUTES) {
        val code = rtok_win_last_error()
        if (!isMissingWinError(code)) throw winIoError("stat $path", code)
        return
    }
    val isDirAttr = attr and FILE_ATTRIBUTE_DIRECTORY.toUInt() != 0u
    val isReparse = attr and FILE_ATTRIBUTE_REPARSE_POINT.toUInt() != 0u
    when {
        isDirAttr && !isReparse -> removeRealDirWin(path, attr)
        isDirAttr -> removeDirHandleWin(path, "rmdir reparse")
        else -> removeFileWin(path, attr)
    }
}

private fun clearReadOnly(
    path: String,
    attr: UInt,
) {
    if (attr and FILE_ATTRIBUTE_READONLY.toUInt() != 0u) {
        rtok_win_SetFileAttributesW(path, attr and FILE_ATTRIBUTE_READONLY.toUInt().inv())
    }
}

private fun removeRealDirWin(
    path: String,
    attr: UInt,
) {
    for (name in listWinDir(path)) removeEntryWin("$path\\$name")
    clearReadOnly(path, attr)
    removeDirHandleWin(path, "rmdir")
}

private fun removeDirHandleWin(
    path: String,
    op: String,
) {
    if (rtok_win_RemoveDirectoryW(path) == 0) {
        val code = rtok_win_last_error()
        if (!isMissingWinError(code)) throw winIoError("$op $path", code)
    }
}

private fun removeFileWin(
    path: String,
    attr: UInt,
) {
    clearReadOnly(path, attr)
    if (rtok_win_DeleteFileW(path) == 0) {
        val code = rtok_win_last_error()
        if (!isMissingWinError(code)) throw winIoError("delete $path", code)
    }
}
