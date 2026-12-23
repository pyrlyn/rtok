package rtok.sys

expect fun cwd(): String

expect fun setCwd(p: String)

expect fun isFile(p: String): Boolean

expect fun createNewBytes(
    path: String,
    b: ByteArray,
)

expect fun readDir(path: String): List<String>

expect fun createTempDir(prefix: String): String

expect fun appendString(
    path: String,
    text: String,
)

/** Appends [text] to [path], creating it with owner-only access (0600 on POSIX, protected owner-only DACL on Windows). */
expect fun appendPrivateString(
    path: String,
    text: String,
)

expect fun eprint(text: String)
