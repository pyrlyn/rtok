package rtok.sys

/** File and directory I/O primitives shared by all native targets. */
expect fun fileLen(p: String): Long?

expect fun fileStat(p: String): Pair<Long, Long>?

expect fun readBytes(path: String): ByteArray

expect fun readToString(path: String): String

expect fun writeBytes(
    path: String,
    b: ByteArray,
)

expect fun writeString(
    path: String,
    text: String,
)

expect fun removeFile(p: String)

expect fun createDirAll(dir: String)

expect fun removeDirAll(path: String)

expect fun listDir(path: String): List<String>

fun listDirOrEmpty(path: String): List<String> = runCatching { listDir(path) }.getOrDefault(emptyList())
