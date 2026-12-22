package rtok.sys

private const val DRIVE_PREFIX_LEN = 3

/** Pure cross-platform path helpers shared across macOS, Linux, and Windows. */
fun components(path: String): List<String> {
    val norm = path.replace('\\', '/')
    val out = ArrayList<String>()
    if (norm.startsWith("/")) {
        out += "/"
    } else if (norm.length >= 2 && norm[0].uppercaseChar() in 'A'..'Z' && norm[1] == ':') {
        val hasSlash = norm.length >= DRIVE_PREFIX_LEN && norm[2] == '/'
        out += if (hasSlash) "${norm[0].uppercaseChar()}:/" else "${norm[0].uppercaseChar()}:"
        norm.drop(if (hasSlash) DRIVE_PREFIX_LEN else 2).split('/').forEach { if (it.isNotEmpty() && it != ".") out += it }
        return out
    }
    norm.split('/').forEach { if (it.isNotEmpty() && it != ".") out += it }
    return out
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

fun listDirOrEmpty(path: String): List<String> = runCatching { listDir(path) }.getOrDefault(emptyList())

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
