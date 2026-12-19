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
    if (!isBareCommand(command, windows)) return null
    val suffixes = suffixTries(command, windows, pathExt)
    return lookupPrefixes(path, windows, allowDirectory)
        .flatMap { prefix -> suffixes.asSequence().map { suffix -> prefix + command + suffix } }
        .firstOrNull(accepts)
}

private fun isBareCommand(
    command: String,
    windows: Boolean,
): Boolean =
    when {
        command.isEmpty() || command == "." || command == ".." -> false
        '/' in command -> false
        windows -> '\\' !in command && ':' !in command
        else -> true
    }

private fun suffixTries(
    command: String,
    windows: Boolean,
    pathExt: String?,
): List<String> {
    if (!windows) return listOf("")
    val suffixes =
        (pathExt ?: ".COM;.EXE;.BAT;.CMD")
            .split(';')
            .filter { it.startsWith('.') && it.length > 1 && it.drop(1).all(Char::isLetterOrDigit) }
    return if (suffixes.any { command.endsWith(it, ignoreCase = true) }) listOf("") else listOf("") + suffixes
}

private fun lookupPrefixes(
    path: String?,
    windows: Boolean,
    allowDirectory: (String) -> Boolean,
): Sequence<String> =
    path
        .orEmpty()
        .splitToSequence(if (windows) ';' else ':')
        .map { if (windows) it.removeSurrounding("\"") else it }
        .filter { it.isNotEmpty() && allowDirectory(it) }
        .map { withDirectorySeparator(it, windows) }

private fun withDirectorySeparator(
    directory: String,
    windows: Boolean,
): String {
    val separator = if (windows) '\\' else '/'
    return if (directory.endsWith(separator) || (windows && directory.endsWith('/'))) directory else directory + separator
}
