@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.posix.*
import rtok.sys.spawn.rtok_clone_or_copy

actual fun cloneOrCopyFile(
    from: String,
    to: String,
): Int = rtok_clone_or_copy(from, to)

actual fun setFileMode(
    path: String,
    mode: Int,
) {
    if (chmod(path, mode.convert()) != 0) {
        throw IoException(IoException.Kind.Other, "$path: chmod failed")
    }
}

actual fun stdinReadable(timeoutMs: Int): Boolean =
    memScoped {
        val p = alloc<pollfd>()
        p.fd = 0
        p.events = POLLIN.toShort()
        poll(p.ptr, 1u, timeoutMs) > 0
    }
