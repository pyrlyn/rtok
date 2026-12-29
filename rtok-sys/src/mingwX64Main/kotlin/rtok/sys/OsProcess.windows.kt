@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.winfs.*

private const val PROCESS_TERMINATE_RIGHT = 0x0001u
private const val BCRYPT_USE_SYSTEM_PREFERRED_RNG = 0x00000002u
private const val ERROR_ALREADY_EXISTS_CODE = 183u
private const val MS_PER_SEC = 1000uL
private const val EXIT_SIGKILL = 137u
private const val EXIT_SIGTERM = 15u

actual fun releaseLock(fd: Int) = releaseWinLock(fd)

actual fun terminateProcess(
    pid: Int,
    force: Boolean,
) {
    if (pid <= 0) return
    val h = rtok_win_OpenProcess(PROCESS_TERMINATE_RIGHT, pid.toUInt())
    if (h == INVALID_HANDLE_VALUE || h == null) return
    try {
        rtok_win_TerminateProcess(h, if (force) EXIT_SIGKILL else EXIT_SIGTERM)
    } finally {
        CloseHandle(h)
    }
}

actual fun bootSeconds(): Long? = unixNow() - (GetTickCount64() / MS_PER_SEC).toLong()

actual fun isTty(fd: Int): Boolean {
    val h = winStdHandle(fd)
    return h != null &&
        memScoped {
            val mode = alloc<DWORDVar>()
            GetConsoleMode(h, mode.ptr) != 0
        }
}

/** C stdio only, as on POSIX: FlushFileBuffers on a pipe never returns for a host that reads after we exit. */
actual fun flushStdout() {
    platform.posix.fflush(null)
}

actual fun writeStdout(bytes: ByteArray) {
    if (bytes.isEmpty()) return
    val h = GetStdHandle(STD_OUTPUT_HANDLE)
    if (h != null && h != INVALID_HANDLE_VALUE) {
        runCatching { writeHandleAll(h, "stdout", bytes) }
    }
}

actual fun readStdinChunk(buf: ByteArray): Int {
    val h = if (buf.isEmpty()) null else winStdHandle(0)
    return when {
        buf.isEmpty() -> {
            0
        }

        h == null -> {
            -1
        }

        else -> {
            memScoped {
                val got = alloc<DWORDVar>()
                val ok = buf.usePinned { ReadFile(h, it.addressOf(0), buf.size.toUInt(), got.ptr, null) }
                if (ok == 0) 0 else got.value.toInt()
            }
        }
    }
}

actual fun ignoreSigpipe() = Unit

actual fun mkdirExclusive(path: String): Boolean {
    if (rtok_win_CreateDirectoryW(path, null) != 0) return true
    val code = rtok_win_last_error()
    return if (code == ERROR_ALREADY_EXISTS_CODE) false else throw winIoError("mkdirExclusive $path", code)
}

actual fun randomBytes(count: Int): ByteArray {
    val out = ByteArray(count)
    if (count == 0) return out
    val status = out.usePinned { BCryptGenRandom(null, it.addressOf(0).reinterpret(), count.toUInt(), BCRYPT_USE_SYSTEM_PREFERRED_RNG) }
    if (status != 0) throw IoException(IoException.Kind.Other, "BCryptGenRandom failed: $status")
    return out
}
