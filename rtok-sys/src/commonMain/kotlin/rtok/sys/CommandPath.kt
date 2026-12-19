package rtok.sys

/** Find a bare command without adding an implicit current-directory search or mutating the process environment. */
fun commandLocationOnPath(
    command: String,
    path: String?,
    windows: Boolean,
    pathExt: String? = null,
    allowDirectory: (String) -> Boolean = { true },
    accepts: (String) -> Boolean,
): String? {
    if (command.isEmpty() || command == "." || command == ".." || '/' in command || (windows && ('\\' in command || ':' in command))) return null
    val suffixes =
        if (windows) {
            (pathExt ?: ".COM;.EXE;.BAT;.CMD")
                .split(';')
                .filter { it.startsWith('.') && it.drop(1).all(Char::isLetterOrDigit) && it.length > 1 }
        } else {
            emptyList()
        }
    val tries = if (suffixes.any { command.endsWith(it, ignoreCase = true) }) listOf("") else listOf("") + suffixes
    val separator = if (windows) '\\' else '/'
    for (rawDirectory in path.orEmpty().split(if (windows) ';' else ':')) {
        val directory = if (windows) rawDirectory.removeSurrounding("\"") else rawDirectory
        if (directory.isEmpty() || !allowDirectory(directory)) continue
        val prefix = if (directory.endsWith(separator) || (windows && directory.endsWith('/'))) directory else directory + separator
        for (suffix in tries) {
            val candidate = prefix + command + suffix
            if (accepts(candidate)) return candidate
        }
    }
    return null
}
