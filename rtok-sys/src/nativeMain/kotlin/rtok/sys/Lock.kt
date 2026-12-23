@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.posix.*

/**
 * Opens (creating) `path` and takes a non-blocking exclusive flock; the fd while held, null when another process holds it.
 * Close-on-exec: a spawned child that inherited the fd would keep the lock held after the holder closed it.
 */
actual fun tryLockExclusive(path: String): Int? {
    val fd = open(path, O_CREAT or O_WRONLY or O_CLOEXEC, 0x1a4) // 0644
    if (fd < 0) throw IoException(IoException.Kind.Other, "cannot open $path")
    if (fileLock(fd, LOCK_EX or LOCK_NB) != 0) {
        close(fd)
        return null
    }
    return fd
}

actual fun tryLockPrivateExclusive(path: String): Int? {
    val fd = open(path, O_CREAT or O_WRONLY or O_NOFOLLOW or O_NONBLOCK or O_CLOEXEC, 0x180) // 0600
    if (fd < 0) throw IoException(ioKind(errno), "open lock $path: errno $errno")
    val regular =
        memScoped {
            val st = alloc<stat>()
            fstat(fd, st.ptr) == 0 && (st.st_mode.toInt() and S_IFMT) == S_IFREG
        }
    if (!regular) {
        close(fd)
        throw IoException(IoException.Kind.InvalidInput, "lock file $path is not a regular file")
    }
    if (fileLock(fd, LOCK_EX or LOCK_NB) != 0) {
        close(fd)
        return null
    }
    return fd
}

/**
 * Whether another open file description holds an exclusive flock on the existing [path] (`File::try_lock` probe as
 * junk_kinds.rs `lock_held`): opened read-write, falling back to read-only; a lock taken here is released at once.
 * @throws IoException when the file cannot be opened or locked for another reason.
 */
actual fun lockHeld(path: String): Boolean {
    var fd = open(path, O_RDWR or O_CLOEXEC)
    if (fd < 0) fd = open(path, O_RDONLY or O_CLOEXEC)
    if (fd < 0) throw IoException(ioKind(errno), "open $path: errno $errno")
    try {
        if (fileLock(fd, LOCK_EX or LOCK_NB) == 0) return false
        if (errno == EWOULDBLOCK) return true
        throw IoException(ioKind(errno), "flock $path: errno $errno")
    } finally {
        close(fd)
    }
}

/** `rtok_sys::process_alive`: a signal-0 probe of a positive [pid]. */
actual fun processAlive(pid: Int): Boolean = pid > 0 && kill(pid, 0) == 0

/** Opens (creating, with its parent) `path` and blocks until it holds an exclusive flock; close the fd to release. */
actual fun lockExclusive(path: String): Int {
    path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }?.let(::createDirAll)
    val fd = open(path, O_CREAT or O_WRONLY or O_CLOEXEC, 0x1a4) // 0644
    if (fd < 0) throw IoException(ioKind(errno), "cannot open $path: errno $errno")
    while (fileLock(fd, LOCK_EX) != 0) {
        if (errno == EINTR) continue
        val e = errno
        close(fd)
        throw IoException(ioKind(e), "flock $path: errno $e")
    }
    return fd
}
