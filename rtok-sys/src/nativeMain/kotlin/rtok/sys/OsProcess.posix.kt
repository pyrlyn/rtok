@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.posix.*

private const val DIR_MODE = 0x1ed // 0o755

actual fun releaseLock(fd: Int) {
    close(fd)
}

actual fun terminateProcess(
    pid: Int,
    force: Boolean,
) {
    if (pid > 0) kill(pid, if (force) SIGKILL else SIGTERM)
}

actual fun bootSeconds(): Long? {
    if (exists("/proc/stat")) {
        return runCatching { readToString("/proc/stat") }.getOrNull()?.lines()?.firstNotNullOfOrNull {
            it
                .removePrefix("btime ")
                .takeIf { rest -> rest != it }
                ?.trim()
                ?.toLongOrNull()
        }
    }
    val out = runCatching { ProgressRunner("", "sysctl", listOf("-n", "kern.boottime")).quiet().runCapped(4096L).first }.getOrNull()
    return out
        ?.stdout
        ?.decodeToString()
        ?.substringAfter("sec = ", "")
        ?.takeWhile { it.isDigit() }
        ?.toLongOrNull()
}

actual fun isTty(fd: Int): Boolean = isatty(fd) == 1

actual fun flushStdout() {
    fflush(stdout)
}

actual fun writeStdout(bytes: ByteArray) {
    if (bytes.isNotEmpty()) {
        bytes.usePinned { fwrite(it.addressOf(0), 1u, bytes.size.convert(), stdout) }
        fflush(stdout)
    }
}

actual fun readStdinChunk(buf: ByteArray): Int {
    var n: Int
    do {
        n = buf.usePinned { read(0, it.addressOf(0), buf.size.convert()).toInt() }
    } while (n < 0 && errno == EINTR)
    return n
}

actual fun ignoreSigpipe() {
    signal(SIGPIPE, SIG_IGN)
}

actual fun mkdirExclusive(path: String): Boolean {
    if (mkdir(path, DIR_MODE.convert()) == 0) return true
    val err = errno
    return if (err == EEXIST) false else throw IoException(ioKind(err), "cannot create $path: errno $err")
}

actual fun randomBytes(count: Int): ByteArray {
    val raw = readPrefix("/dev/urandom", count.toLong())
    if (raw == null || raw.size != count) throw IoException(IoException.Kind.Other, "/dev/urandom: short read")
    return raw
}
