package rtok.sys

private const val DRIVE_PREFIX_LEN = 3

/** Whether `\` separates components and `X:` names a drive. On POSIX both are ordinary file name characters. */
internal expect val windowsPathSyntax: Boolean

/** Path components; a leading "/" (or a Windows drive) is kept as its own component like Rust `Component::RootDir`. */
fun components(path: String): List<String> {
    val norm = if (windowsPathSyntax) path.replace('\\', '/') else path
    val drive = if (windowsPathSyntax) drivePrefix(norm) else ""
    val out = ArrayList<String>()
    if (drive.isNotEmpty()) {
        out += drive.uppercase()
    } else if (norm.startsWith("/")) {
        out += "/"
    }
    norm.drop(drive.length).split('/').forEach { if (it.isNotEmpty() && it != ".") out += it }
    return out
}

/** `C:/` or `C:` at the start of [norm]; empty without a drive. */
private fun drivePrefix(norm: String): String =
    when {
        norm.length < 2 || norm[0].uppercaseChar() !in 'A'..'Z' || norm[1] != ':' -> ""
        norm.length >= DRIVE_PREFIX_LEN && norm[2] == '/' -> norm.take(DRIVE_PREFIX_LEN)
        else -> norm.take(2)
    }

fun joinComponents(c: List<String>): String =
    when {
        c.isEmpty() -> ""
        c[0] == "/" -> "/" + c.drop(1).joinToString("/")
        c[0].endsWith(":/") -> c[0] + c.drop(1).joinToString("/")
        else -> c.joinToString("/")
    }

fun normalize(
    base: String,
    rel: String,
): String {
    val out = ArrayList<String>()
    for (c in components(join(base, rel))) {
        if (c == "..") {
            val canPop = out.isNotEmpty() && isPoppable(out.last())
            if (canPop) {
                out.removeAt(out.size - 1)
            } else if (out.isEmpty() || out.last() == "..") {
                out += c
            }
        } else {
            out += c
        }
    }
    return joinComponents(out).ifEmpty { "." }
}

private fun isPoppable(part: String): Boolean = part != "/" && !part.endsWith(":/") && part != ".."

fun canon(path: String): String = canonicalize(path) ?: normalize(cwd(), path)

fun pathStartsWith(
    path: String,
    prefix: String,
): Boolean {
    val a = components(path)
    val b = components(prefix)
    return a.size >= b.size && a.subList(0, b.size) == b
}

fun ancestors(path: String): List<String> {
    val c = components(path)
    return (c.size downTo 1).map { joinComponents(c.subList(0, it)) }
}

fun stripPrefix(
    path: String,
    prefix: String,
): String? {
    val a = components(path)
    val b = components(prefix)
    if (a.size < b.size || a.subList(0, b.size) != b) return null
    return a.drop(b.size).joinToString("/")
}

fun extension(path: String): String? {
    val name = fileName(path) ?: return null
    val dot = name.lastIndexOf('.')
    return if (dot <= 0) null else name.substring(dot + 1)
}

fun <T> withTempFile(
    prefix: String,
    name: String,
    bytes: ByteArray,
    block: (String) -> T,
): T {
    val dir = createTempDir(prefix)
    try {
        val path = join(dir, name)
        writeBytes(path, bytes)
        return block(path)
    } finally {
        runCatching { removeDirAll(dir) }
    }
}
