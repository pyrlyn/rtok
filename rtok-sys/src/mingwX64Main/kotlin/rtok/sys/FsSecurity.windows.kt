@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.winfs.*

private const val WIN_SYMBOLIC_LINK_FLAG_DIRECTORY = 0x1u
private const val WIN_SYMBOLIC_LINK_FLAG_ALLOW_UNPRIVILEGED_CREATE = 0x2u
private const val WIN_ERROR_ALREADY_EXISTS = 183u
private const val WIN_ERROR_DIRECTORY = 267u

private fun ensureNotReparse(path: String) {
    val attr = rtok_win_GetFileAttributesW(path)
    if (attr == INVALID_FILE_ATTRIBUTES) throw winIoError("stat $path")
    if (attr and FILE_ATTRIBUTE_REPARSE_POINT.toUInt() != 0u) {
        throw IoException(IoException.Kind.InvalidInput, "refusing reparse point: $path")
    }
}

private fun verifyExistingPrivateDir(
    dir: String,
    attr: UInt,
) {
    if (attr and FILE_ATTRIBUTE_REPARSE_POINT.toUInt() != 0u) {
        throw IoException(IoException.Kind.InvalidInput, "refusing reparse point directory: $dir")
    }
    if (attr and FILE_ATTRIBUTE_DIRECTORY.toUInt() == 0u) {
        throw IoException(IoException.Kind.Other, "not a directory: $dir")
    }
}

/** Runs [body] with a protected owner-only [SECURITY_ATTRIBUTES] descriptor for files or directories/pipes. */
fun <T> withOwnerOnlySecurityAttributes(
    inheritForDir: Boolean = false,
    body: (LPSECURITY_ATTRIBUTES) -> T,
): T {
    val sd = rtok_win_owner_only_sd(if (inheritForDir) 1 else 0) ?: throw winIoError("build owner-only ACL")
    try {
        return memScoped {
            val sa = alloc<SECURITY_ATTRIBUTES>()
            sa.nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
            sa.lpSecurityDescriptor = sd
            sa.bInheritHandle = 0
            body(sa.ptr)
        }
    } finally {
        LocalFree(sd)
    }
}

actual fun createPrivateDir(dir: String) {
    if (dir.isEmpty()) return
    val existing = rtok_win_GetFileAttributesW(dir)
    if (existing != INVALID_FILE_ATTRIBUTES) {
        verifyExistingPrivateDir(dir, existing)
        return
    }
    parent(dir)?.let { createPrivateDir(it) }
    var created = false
    withOwnerOnlySecurityAttributes(inheritForDir = true) { sa ->
        if (rtok_win_CreateDirectoryW(dir, sa) != 0) {
            created = true
        } else {
            val code = rtok_win_last_error()
            if (code != WIN_ERROR_ALREADY_EXISTS) throw winIoError("create private dir $dir", code)
        }
    }
    if (!created) verifyExistingPrivateDir(dir, rtok_win_GetFileAttributesW(dir))
}

actual fun restrictPrivateFile(path: String) {
    val attr = rtok_win_GetFileAttributesW(path)
    if (attr == INVALID_FILE_ATTRIBUTES) {
        val code = rtok_win_last_error()
        if (!isMissingWinError(code)) throw winIoError("stat $path", code)
        return
    }
    verifyNotReparseFile(path, attr)
    val err = rtok_win_set_owner_only(path, 0)
    if (err != 0u) throw winIoError("restrict private file $path", err)
}

private fun verifyNotReparseFile(
    path: String,
    attr: UInt,
) {
    if (attr and FILE_ATTRIBUTE_REPARSE_POINT.toUInt() != 0u) {
        throw IoException(IoException.Kind.InvalidInput, "refusing reparse point file: $path")
    }
}

actual fun writePrivateFile(
    path: String,
    body: ByteArray,
) {
    var handle: HANDLE? = null
    withOwnerOnlySecurityAttributes(inheritForDir = false) { sa ->
        val flags = FILE_ATTRIBUTE_NORMAL.toUInt() or FILE_FLAG_OPEN_REPARSE_POINT.toUInt()
        val h = rtok_win_CreateFileW(path, GENERIC_WRITE.toUInt(), WIN_SHARE_ALL, sa, CREATE_ALWAYS.toUInt(), flags)
        if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("create private file $path")
        handle = h
    }
    val h = handle ?: error("private file handle missing")
    try {
        ensureNotReparse(path)
        writeHandleAll(h, path, body)
        val err = rtok_win_set_owner_only(path, 0)
        if (err != 0u) throw winIoError("secure private file $path", err)
    } finally {
        CloseHandle(h)
    }
}

actual fun replaceFileAtomic(
    tmp: String,
    dest: String,
) {
    if (rtok_win_MoveFileExW(tmp, dest, MOVEFILE_REPLACE_EXISTING.toUInt()) != 0) return
    val moveErr = rtok_win_last_error()
    if (moveErr == WIN_ERROR_ACCESS_DENIED) {
        if (rtok_win_rename_posix(tmp, dest) != 0) return
        val retryErr = rtok_win_last_error()
        throw winIoError("rename $tmp -> $dest", if (retryErr == WIN_ERROR_DIRECTORY) retryErr else moveErr)
    }
    throw winIoError("rename $tmp -> $dest", moveErr)
}

actual fun isOwnerOnly(path: String): Boolean {
    val attr = rtok_win_GetFileAttributesW(path)
    return attr != INVALID_FILE_ATTRIBUTES &&
        attr and FILE_ATTRIBUTE_REPARSE_POINT.toUInt() == 0u &&
        rtok_win_is_owner_only(path) == 1
}

actual fun createHardLink(
    target: String,
    link: String,
) {
    if (rtok_win_CreateHardLinkW(link, target) == 0) throw winIoError("hardlink $target -> $link")
}

actual fun symlink(
    target: String,
    link: String,
) {
    val dirFlag = if (isDir(target)) WIN_SYMBOLIC_LINK_FLAG_DIRECTORY else 0u
    val flags = dirFlag or WIN_SYMBOLIC_LINK_FLAG_ALLOW_UNPRIVILEGED_CREATE
    if (rtok_win_CreateSymbolicLinkW(link, target, flags).toInt() == 0) throw winIoError("symlink $target -> $link")
}
