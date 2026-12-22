package rtok.sys.win32

private const val MAX_COMMAND_LINE_LENGTH_WITH_NUL = 32_767
private const val BATCH_UNSAFE = "\"%\r\n"

/**
 * Formats argv for CreateProcessW with a separately supplied, resolved application path.
 * Only for programs using Microsoft C argv conventions; not cmd.exe or PowerShell source. A batch file is run by cmd.exe,
 * which has no reliable escape for a quote or `%`: such an argument could start another command, so it is refused.
 */
internal fun windowsProcessCommandLine(
    executable: String,
    arguments: List<String>,
): String {
    require(executable.isNotEmpty() && '"' !in executable && '\u0000' !in executable)
    if (executable.endsWith(".cmd", ignoreCase = true) || executable.endsWith(".bat", ignoreCase = true)) {
        require(arguments.none { arg -> arg.any { it in BATCH_UNSAFE } }) { "Unsafe argument for a batch file: quotes, % and line breaks are refused" }
    }
    return buildString {
        // argv[0] is parsed as a program name, not with the later arguments' backslash rules.
        append('"').append(executable).append('"')
        for (argument in arguments) {
            require('\u0000' !in argument)
            append(' ')
            append('"')
            var slashes = 0
            for (char in argument) {
                if (char == '\\') {
                    slashes++
                } else {
                    repeat(if (char == '"') slashes * 2 + 1 else slashes) { append('\\') }
                    append(char)
                    slashes = 0
                }
            }
            repeat(slashes * 2) { append('\\') }
            append('"')
        }
    }.also { require(it.length < MAX_COMMAND_LINE_LENGTH_WITH_NUL) { "Windows process command line is too long" } }
}
