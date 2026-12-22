@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.posix.*

internal actual val windowsPathSyntax: Boolean = false

/** Rust `Path::join`: an absolute [rel] replaces [base]. */
actual fun join(
    base: String,
    rel: String,
): String =
    when {
        rel.startsWith("/") -> rel
        base.isEmpty() -> rel
        base.endsWith("/") -> base + rel
        else -> "$base/$rel"
    }

/** realpath(3); null when the path does not exist. */
actual fun canonicalize(path: String): String? =
    memScoped {
        val buf = allocArray<ByteVar>(PATH_MAX + 1)
        realpath(path, buf)?.toKString()
    }

actual fun parent(path: String): String? {
    val c = components(path)
    return if (c.size <= 1) null else joinComponents(c.dropLast(1))
}

/** Whole file as UTF-8. */
actual fun readToString(path: String): String = readBytes(path).decodeToString()

/** Whole file. */
actual fun readBytes(path: String): ByteArray {
    val f = fopen(path, "rb") ?: throw IoException(if (errno == ENOENT) IoException.Kind.NotFound else IoException.Kind.Other, "$path: errno $errno")
    try {
        val st =
            memScoped {
                val s = alloc<stat>()
                fstat(fileno(f), s.ptr)
                s.st_mode.toInt() and S_IFMT
            }
        if (st == S_IFDIR) throw IoException(IoException.Kind.Other, "$path is a directory")
        return readAllFrom(f)
    } finally {
        fclose(f)
    }
}

/** Everything from [f]'s position to its end. */
internal fun readAllFrom(f: CPointer<FILE>): ByteArray {
    val chunks = ArrayList<ByteArray>()
    memScoped {
        val buf = allocArray<ByteVar>(65536)
        while (true) {
            val n = fread(buf, 1u, 65536u, f).toInt()
            if (n <= 0) break
            chunks += buf.readBytes(n)
        }
    }
    if (ferror(f) != 0) throw IoException(IoException.Kind.Other, "read failed: errno $errno")
    val total = chunks.sumOf { it.size }
    val out = ByteArray(total)
    var p = 0
    for (c in chunks) {
        c.copyInto(out, p)
        p += c.size
    }
    return out
}

actual fun writeString(
    path: String,
    text: String,
) = writeBytes(path, text.encodeToByteArray())

/** Create or truncate [path] with [b]. */
actual fun writeBytes(
    path: String,
    b: ByteArray,
) {
    val f = fopen(path, "wb") ?: throw IoException(IoException.Kind.Other, "$path: errno $errno")
    val wrote = b.isEmpty() || b.usePinned { fwrite(it.addressOf(0), 1u, b.size.convert(), f) }.toInt() == b.size
    val err = errno
    val closed = fclose(f) == 0
    val failure =
        when {
            !wrote -> "short write, errno $err"
            !closed -> "close failed, errno $errno"
            else -> null
        }
    if (failure != null) throw IoException(IoException.Kind.Other, "$path: $failure")
}

/** `OpenOptions::new().write(true).create_new(true)` then `write_all`: fails when [path] exists. */
actual fun createNewBytes(
    path: String,
    b: ByteArray,
) {
    val f = fopen(path, "wbx") ?: throw IoException(IoException.Kind.Other, "$path: errno $errno")
    val wrote = b.isEmpty() || b.usePinned { fwrite(it.addressOf(0), 1u, b.size.convert(), f) }.toInt() == b.size
    val err = errno
    val closed = fclose(f) == 0
    val failure =
        when {
            !wrote -> "short write, errno $err"
            !closed -> "close failed, errno $errno"
            else -> null
        }
    if (failure != null) {
        unlink(path)
        throw IoException(IoException.Kind.Other, "$path: $failure")
    }
}
