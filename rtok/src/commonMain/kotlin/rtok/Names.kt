// Port of src/names.rs — command and tool names shared by surfaces and plugins.
package rtok

/** Basename of a command path; splits on `/` and `\`, drops a trailing `.exe` (case-insensitive). */
fun cmdStem(path: String): String {
    val base = path.substring(maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1)
    return if (base.length >= 4 && base.takeLast(4).equals(".exe", ignoreCase = true)) base.dropLast(4) else base
}

/** What older hooks led the wrapper with; past transcripts still carry it. */
internal const val LEGACY_RUN_GUARD = "command -v rtok >/dev/null 2>&1 || rtok() ( for a; do :; done; eval \"\$a\" ); "

/** PreToolUse sees the user's command; PostToolUse often sees `<path>/rtok run -- '…'`. */
fun stripWrap(s0: String): String {
    val s = stripRunWrap(s0)
    if (s.length >= 2 && s.startsWith('\'') && s.endsWith('\'')) {
        val inner = s.substring(1, s.length - 1)
        return if (inner.contains("'\"'\"'")) inner.replace("'\"'\"'", "'") else inner.replace("''", "'")
    }
    return s
}

private fun stripRunWrap(s0: String): String {
    val s = s0.removePrefix(LEGACY_RUN_GUARD)
    val args = runArgs(s) ?: return s
    if (args.startsWith("-- ")) return args.removePrefix("-- ")
    if (!args.startsWith("--agent ")) return s
    val after = args.removePrefix("--agent ")
    val sp = after.indexOf(' ')
    if (sp < 0) return s
    val id = after.substring(0, sp)
    val rest = after.substring(sp + 1)
    return if (wrapAgentId(id) && rest.startsWith("-- ")) rest.removePrefix("-- ") else s
}

/** What follows `run ` when [s] calls rtok: bare, by the path the hook writes, or by that path quoted. */
private fun runArgs(s: String): String? {
    val quoted = s.startsWith('\'')
    val end = if (quoted) s.indexOf('\'', 1) else s.indexOf(' ')
    if (end < 0) return null
    val exe = s.substring(if (quoted) 1 else 0, end)
    val rest = s.substring(if (quoted) end + 1 else end)
    return if (cmdStem(exe) == "rtok" && rest.startsWith(" run ")) rest.removePrefix(" run ") else null
}

private fun wrapAgentId(id: String) = id.length in 1..64 && id.all { it.code < 128 && (it.isLetterOrDigit() || it == '_' || it == '-') }

/** Shortest archive-id prefix `rtok expand` resolves. */
const val MIN_PREFIX = 8

fun shortId(id: String) = id.take(MIN_PREFIX)

/** Host tool names (`bash`, `read_file`, `edit`, `run_command`, …) to the Claude names `plugins::guard` matches. */
fun canonicalToolName(name: String): String {
    val l = name.lowercase()
    return when {
        l == "exec" || l == "run_command" || l == "run_commands" || listOf("bash", "shell", "terminal", "powershell").any { l.contains(it) } -> "Bash"
        l.startsWith("read") || l.startsWith("view") -> "Read"
        l in setOf("edit", "replace", "edit_file", "replace_file_content", "multi_replace_file_content", "str_replace_editor") -> "Edit"
        l in setOf("write", "write_file", "write_to_file", "create_file") -> "Write"
        l == "grep_search" -> "Grep"
        l == "find_by_name" -> "Glob"
        else -> name
    }
}
