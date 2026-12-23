package rtok.sys.win32

private const val MAX_COMMAND_LINE_LENGTH_WITH_NUL = 32_767
private const val BATCH_UNSAFE = "\"%\r\n"

/** Whether [executable] is a script that only cmd.exe can run. */
internal fun isBatchFile(executable: String): Boolean = executable.endsWith(".cmd", ignoreCase = true) || executable.endsWith(".bat", ignoreCase = true)

/** The index of `/c` in [arguments] when [executable] is cmd.exe, else -1. */
private fun cmdSwitch(
    executable: String,
    arguments: List<String>,
): Int = if (executable.substringAfterLast('\\').equals("cmd.exe", ignoreCase = true)) arguments.indexOfFirst { it.equals("/c", ignoreCase = true) } else -1

/**
 * Formats argv for CreateProcessW with a separately supplied, resolved application path.
 * Only for programs using Microsoft C argv conventions; not PowerShell source. A batch file is run by cmd.exe,
 * which has no reliable escape for a quote or `%`: such an argument could start another command, so it is refused.
 *
 * For a [batch file][isBatchFile] the result is the command line of cmd.exe, which has to be the application. After `/c` cmd
 * drops the first and the last quote, so the whole command gets one more pair: without it a quoted script path is cut at its
 * first space. `/d` skips AutoRun commands and `/v:OFF` keeps `!` literal.
 *
 * For cmd.exe itself, what follows `/c` is a command that the caller already quoted for cmd, so it is passed as written:
 * cmd does not know the C quoting rules. `/s` makes cmd drop just the one pair of quotes added around it.
 */
internal fun windowsProcessCommandLine(
    executable: String,
    arguments: List<String>,
): String {
    require(executable.isNotEmpty() && '"' !in executable && '\u0000' !in executable)
    val batch = isBatchFile(executable)
    if (batch) {
        require(arguments.none { arg -> arg.any { it in BATCH_UNSAFE } }) { "Unsafe argument for a batch file: quotes, % and line breaks are refused" }
    }
    val command = cmdSwitch(executable, arguments)
    return buildString {
        if (batch) append("cmd.exe /d /e:ON /v:OFF /c \"")
        // argv[0] is parsed as a program name, not with the later arguments' backslash rules.
        append('"').append(executable).append('"')
        if (command < 0) {
            arguments.forEach { appendQuoted(it) }
        } else {
            require(arguments.none { '\u0000' in it })
            arguments.take(command).forEach { append(' ').append(it) }
            append(arguments.drop(command + 1).joinToString(" ", " /s /c \"", "\""))
        }
        if (batch) append('"')
    }.also { require(it.length < MAX_COMMAND_LINE_LENGTH_WITH_NUL) { "Windows process command line is too long" } }
}

/** Appends [argument] quoted by the Microsoft C argv rules. */
private fun StringBuilder.appendQuoted(argument: String) {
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
