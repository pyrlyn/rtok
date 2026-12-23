package rtok.sys

/** Growable byte buffer (Kotlin/Native has no `ByteArrayOutputStream`). */
internal class Bytes {
    private var a = ByteArray(4096)
    private var n = 0

    fun write(
        b: ByteArray,
        len: Int,
    ) {
        if (n + len > a.size) a = a.copyOf(maxOf(a.size * 2, n + len))
        b.copyInto(a, n, 0, len)
        n += len
    }

    fun toByteArray() = a.copyOf(n)
}
