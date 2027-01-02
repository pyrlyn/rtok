@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.posix.*

private const val PRIVATE_DIR_MODE = 0x1c0u // 0o700
private const val PRIVATE_FILE_MODE = 0x180 // 0o600
private const val GROUP_OTHER_MASK = 0x3f // 0o077

actual fun env(name: String): String? = getenv(name)?.toKString()

actual fun setEnv(
    name: String,
    value: String,
) {
    check(setenv(name, value, 1) == 0) { "setenv $name failed: errno $errno" }
}

actual fun unsetEnv(name: String) {
    check(unsetenv(name) == 0) { "unsetenv $name failed: errno $errno" }
}

/** `dir` and missing parents, owner-only (0700). An existing directory keeps its mode. */
actual fun createPrivateDir(dir: String) {
    if (dir.isEmpty() || isDir(dir)) return
    parent(dir)?.let { if (!isDir(it)) createPrivateDir(it) }
    if (mkdir(dir, PRIVATE_DIR_MODE.convert()) != 0 && !isDir(dir)) throw IoException(IoException.Kind.Other, "cannot create $dir")
}

/** Owner-only read/write for an existing file; best effort when missing. */
actual fun restrictPrivateFile(path: String) {
    val m = fileMode(path) ?: return
    if (m and GROUP_OTHER_MASK != 0) chmod(path, PRIVATE_FILE_MODE.convert())
}

/**
 * Writes [body] to a new file at [path] with mode 0600 from creation. An existing entry is unlinked first: truncating
 * it would keep its wider mode, and following a symlink planted there would write the secret somewhere else.
 */
actual fun writePrivateFile(
    path: String,
    body: ByteArray,
) {
    unlink(path)
    val fd = open(path, O_WRONLY or O_CREAT or O_EXCL, PRIVATE_FILE_MODE)
    if (fd < 0) throw IoException(IoException.Kind.Other, "cannot write $path: errno $errno")
    try {
        var off = 0
        body.usePinned { p ->
            while (off < body.size) {
                val n = write(fd, p.addressOf(off), (body.size - off).convert())
                if (n <= 0) throw IoException(IoException.Kind.Other, "short write $path")
                off += n.toInt()
            }
        }
    } finally {
        close(fd)
    }
}

actual fun replaceFileAtomic(
    tmp: String,
    dest: String,
) {
    if (rename(tmp, dest) != 0) throw IoException(IoException.Kind.Other, "rename $tmp")
}

actual fun movePath(
    from: String,
    to: String,
) {
    if (rename(from, to) != 0) throw IoException(ioKind(errno), "move $from → $to: errno $errno")
}

actual fun isOwnerOnly(path: String): Boolean = fileMode(path)?.let { (it and GROUP_OTHER_MASK) == 0 } == true

actual fun createHardLink(
    target: String,
    link: String,
) {
    if (link(target, link) != 0) throw IoException(ioKind(errno), "link $target → $link: errno $errno")
}
