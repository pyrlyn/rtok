package rtok.sys.win32

private const val MAX_COMMAND_LINE_LENGTH_WITH_NUL = 32_767

/**
 * Formats argv for CreateProcessW with a separately supplied, resolved application path.
 * Only for programs using Microsoft C argv conventions; not cmd.exe or PowerShell source.
 */
internal fun windowsProcessCommandLine(
    executable: String,
    arguments: List<String>,
): String {
    require(executable.isNotEmpty() && '"' !in executable && '\u0000' !in executable)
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
