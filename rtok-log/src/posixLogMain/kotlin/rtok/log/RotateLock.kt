@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.log

import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.posix.O_CREAT
import platform.posix.O_NOFOLLOW
import platform.posix.O_NONBLOCK
import platform.posix.O_WRONLY
import platform.posix.S_IFMT
import platform.posix.S_IFREG
import platform.posix.close
import platform.posix.errno
import platform.posix.fstat
import platform.posix.open
import platform.posix.stat

/** Owner-only lock file; refuses symlinks (O_NOFOLLOW) and non-regular files (FIFOs). */
internal fun openRotateLock(path: String): Int {
    val name = "$path.rotate.lock"
    val fd = open(name, O_CREAT or O_WRONLY or O_NOFOLLOW or O_NONBLOCK, 0x180)
    if (fd < 0) throw LogIoException("open lock: errno $errno")
    val regular =
        memScoped {
            val st = alloc<stat>()
            fstat(fd, st.ptr) == 0 && (st.st_mode.toInt() and S_IFMT) == S_IFREG
        }
    if (!regular) {
        close(fd)
        throw LogIoException("rotation lock is not a regular file")
    }
    return fd
}
