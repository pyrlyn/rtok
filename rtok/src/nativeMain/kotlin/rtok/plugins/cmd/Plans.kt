// Formatters for families `rtok discover` ranks as uncovered and that already have a golden fixture.
package rtok.plugins.cmd

import rtok.sys.rustLines

internal object Plans {
    private const val REFRESH_MARK = ": Refreshing state..."
    private const val PLAN_PREFIX = "Plan:"
    private const val COMPILE_PREFIX = "CompileSwift "
    private const val SWIFT_FRONTEND = "/swift-frontend "
    private const val CD_INDENT = "    cd "
    private const val OK_PREFIX = "ok "
    private const val WARN_PREFIX = "warning "
    private const val PEER_MARK = "has unmet peer dependency "

    /** Consecutive warning lines collapsed once a run is at least this long. */
    private const val WARN_RUN = 3

    fun terraform(output: String): String? {
        val lines = output.rustLines()
        val refreshing = lines.count { REFRESH_MARK in it }
        val plan = lines.lastOrNull { it.startsWith(PLAN_PREFIX) }
        // Stand down on errors or non-plan runs so diagnostics and `No changes.` are never dropped.
        if (plan == null || lines.any(::isTerraformError)) return null
        val legends = LinkedHashSet<String>()
        val resources = ArrayList<String>()
        val attrs = LinkedHashSet<String>()
        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("# ") -> resources += trimmed
                isChange(trimmed) && '=' !in trimmed -> legends += trimmed
                isChange(trimmed) && "->" in trimmed -> attrs += trimmed
            }
        }
        return buildString {
            if (refreshing > 0) appendLine("Refreshing state: $refreshing")
            legends.forEach { appendLine(it) }
            resources.forEach { appendLine(it) }
            attrs.forEach { appendLine(it) }
            if (plan != null) append(plan)
        }
    }

    fun xcodebuild(output: String): String? {
        val lines = output.rustLines()
        val compiles = lines.count { it.startsWith(COMPILE_PREFIX) }
        val failed = lines.any { "BUILD FAILED" in it || "BUILD SUCCEEDED" in it }
        if (compiles == 0 && !failed) return null
        val kept =
            lines.filterNot { line ->
                line.startsWith(COMPILE_PREFIX) || line.startsWith(CD_INDENT) || line.trimStart().contains(SWIFT_FRONTEND)
            }
        val head = if (compiles > 0) "CompileSwift files: $compiles" else null
        return (listOfNotNull(head) + kept).joinToString("\n")
    }

    /** Consecutive `ok <n>` lines become one range. The panic between them stays. */
    fun rustTrace(output: String): String? {
        val lines = output.rustLines()
        if (lines.none(::okLine)) return null
        val out = ArrayList<String>()
        var i = 0
        while (i < lines.size) {
            if (!okLine(lines[i])) {
                out += lines[i]
                i++
                continue
            }
            val first = lines[i].removePrefix(OK_PREFIX).toInt()
            var last = first
            var n = 0
            while (i < lines.size && okLine(lines[i])) {
                last = lines[i].removePrefix(OK_PREFIX).toInt()
                n++
                i++
            }
            out += "$OK_PREFIX$first..$last ($n)"
        }
        return out.joinToString("\n")
    }

    fun yarn(output: String): String? {
        val lines = output.rustLines()
        if (lines.none { it.startsWith(WARN_PREFIX) }) return null
        val out = ArrayList<String>()
        var i = 0
        var collapsed = false
        while (i < lines.size) {
            if (!lines[i].startsWith(WARN_PREFIX)) {
                out += lines[i]
                i++
                continue
            }
            val start = i
            val peer = peerOf(lines[i])
            while (i < lines.size && lines[i].startsWith(WARN_PREFIX) && peerOf(lines[i]) == peer) i++
            val run = i - start
            if (run >= WARN_RUN && peer != null) {
                collapsed = true
                out += "warning x$run $PEER_MARK$peer"
            } else {
                for (j in start until i) out += lines[j]
            }
        }
        return if (collapsed) out.joinToString("\n") else null
    }

    private fun isChange(trimmed: String) = trimmed.startsWith("~ ") || trimmed.startsWith("+ ") || trimmed.startsWith("- ")

    private fun isTerraformError(line: String): Boolean {
        val trimmed = line.trimStart().removePrefix("│").trimStart()
        return trimmed.startsWith("Error:")
    }

    private fun okLine(line: String) = line.startsWith(OK_PREFIX) && line.removePrefix(OK_PREFIX).toIntOrNull() != null

    private fun peerOf(line: String): String? {
        val at = line.indexOf(PEER_MARK)
        return if (at < 0) null else line.substring(at + PEER_MARK.length)
    }
}
