@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.winfs.*

private const val WIN_ERROR_LOCK_VIOLATION = 33u
private const val WIN_STILL_ACTIVE = 259u
private const val WIN_PROCESS_QUERY_LIMITED_INFORMATION = 0x1000u
private val WIN_LOCK_EXCLUSIVE_NB: UInt = (LOCKFILE_EXCLUSIVE_LOCK or LOCKFILE_FAIL_IMMEDIATELY).toUInt()
private const val LOCK_POLL_MS = 10L

// Keep live lock HANDLEs mapped by synthetic positive Int id so callers keep the existing Int contract.
private val lockMutex = Mutex()
private var nextLockId = 1
private val openLocks = mutableMapOf<Int, HANDLE>()

internal fun releaseWinLock(id: Int) {
    val handle = lockMutex.hold { openLocks.remove(id) } ?: return
    rtok_win_UnlockFileEx(handle)
    CloseHandle(handle)
}

actual fun tryLockExclusive(path: String): Int? {
    val access = GENERIC_READ or GENERIC_WRITE.toUInt()
    val h = rtok_win_CreateFileW(path, access, WIN_SHARE_ALL, null, OPEN_ALWAYS.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
    if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("cannot open lock $path")
    if (rtok_win_LockFileEx(h, WIN_LOCK_EXCLUSIVE_NB) == 0) {
        val code = rtok_win_last_error()
        CloseHandle(h)
        if (code == WIN_ERROR_LOCK_VIOLATION) return null
        throw winIoError("lock $path", code)
    }
    return lockMutex.hold {
        val id = nextLockId++
        openLocks[id] = h
        id
    }
}

actual fun tryLockPrivateExclusive(path: String): Int? {
    val access = GENERIC_READ or GENERIC_WRITE.toUInt()
    val flags = FILE_ATTRIBUTE_NORMAL.toUInt() or FILE_FLAG_OPEN_REPARSE_POINT.toUInt()
    val h =
        withOwnerOnlySecurityAttributes(inheritForDir = false) { sa ->
            val opened = rtok_win_CreateFileW(path, access, WIN_SHARE_ALL, sa, OPEN_ALWAYS.toUInt(), flags)
            if (opened == INVALID_HANDLE_VALUE || opened == null) throw winIoError("open lock $path")
            opened
        }
    verifyPrivateRegularLock(h, path)
    return acquireHandleLock(h, path)
}

private fun verifyPrivateRegularLock(
    h: HANDLE,
    path: String,
) {
    val attr = rtok_win_GetFileAttributesW(path)
    if (attr == INVALID_FILE_ATTRIBUTES || attr and (FILE_ATTRIBUTE_REPARSE_POINT or FILE_ATTRIBUTE_DIRECTORY).toUInt() != 0u) {
        CloseHandle(h)
        throw IoException(IoException.Kind.InvalidInput, "lock file $path is not a regular file")
    }
    val err = rtok_win_set_owner_only(path, 0)
    if (err != 0u) {
        CloseHandle(h)
        throw winIoError("secure lock $path", err)
    }
}

private fun acquireHandleLock(
    h: HANDLE,
    path: String,
): Int? {
    if (rtok_win_LockFileEx(h, WIN_LOCK_EXCLUSIVE_NB) == 0) {
        val code = rtok_win_last_error()
        CloseHandle(h)
        if (code == WIN_ERROR_LOCK_VIOLATION) return null
        throw winIoError("lock $path", code)
    }
    return lockMutex.hold {
        val id = nextLockId++
        openLocks[id] = h
        id
    }
}

actual fun lockHeld(path: String): Boolean {
    val access = GENERIC_READ or GENERIC_WRITE.toUInt()
    var h = rtok_win_CreateFileW(path, access, WIN_SHARE_ALL, null, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
    if (h == INVALID_HANDLE_VALUE || h == null) {
        h = rtok_win_CreateFileW(path, GENERIC_READ, WIN_SHARE_ALL, null, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
    }
    if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("open $path")
    try {
        if (rtok_win_LockFileEx(h, WIN_LOCK_EXCLUSIVE_NB) != 0) {
            rtok_win_UnlockFileEx(h)
            return false
        }
        val code = rtok_win_last_error()
        if (code == WIN_ERROR_LOCK_VIOLATION) return true
        throw winIoError("lock probe $path", code)
    } finally {
        CloseHandle(h)
    }
}

actual fun lockExclusive(path: String): Int {
    parent(path)?.let(::createDirAll)
    while (true) {
        tryLockExclusive(path)?.let { return it }
        sleepMillis(LOCK_POLL_MS)
    }
}

actual fun processAlive(pid: Int): Boolean {
    val h = if (pid > 0) rtok_win_OpenProcess(WIN_PROCESS_QUERY_LIMITED_INFORMATION, pid.toUInt()) else null
    if (h == null || h == INVALID_HANDLE_VALUE) return false
    return try {
        memScoped {
            val code = alloc<DWORDVar>()
            rtok_win_GetExitCodeProcess(h, code.ptr) != 0 && code.value == WIN_STILL_ACTIVE
        }
    } finally {
        CloseHandle(h)
    }
}
