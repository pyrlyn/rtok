// Compact known Gradle boilerplate; preserve unknown output, including task output and diagnostics.
package rtok.plugins.cmd

import rtok.sys.rustLines

internal object Gradle {
    private val BOILERPLATE_PREFIXES =
        listOf(
            "Starting a Gradle Daemon",
            "Calculating task graph as no cached configuration is available",
            "Configuration cache entry stored.",
            "Configuration cache entry reused.",
            "[Incubating] Problems report is available at:",
            "Successfully generated markdown at file://",
            "Successfully generated html at file://",
            "Deprecated Gradle features were used in this build, making it incompatible with Gradle ",
            "You can use '--warning-mode all' to show the individual deprecation warnings",
            "For more on this, please refer to https://docs.gradle.org/",
            "> Run with --stacktrace option to get the stack trace.",
            "> Run with --info or --debug option to get more log output.",
            "> Run with --scan to get full insights",
            "> Get more help at https://help.gradle.org.",
        )

    private val ACTIONABLE_TASKS = Regex("""[0-9]+ actionable tasks?: .*""")

    private class State {
        var executed = 0
        var upToDate = 0
        var skipped = 0
        var cached = 0
        var failed = 0
        var konanWarnings = 0
        var inFailedTask = false
        val out = ArrayList<String>()

        fun totalTasks() = executed + upToDate + skipped + cached + failed

        fun summary(): String {
            val parts = ArrayList<String>()
            parts += "$executed executed"
            if (upToDate > 0) parts += "$upToDate up-to-date"
            if (skipped > 0) parts += "$skipped skipped"
            if (cached > 0) parts += "$cached cached"
            if (failed > 0) parts += "$failed FAILED"
            val warn = if (konanWarnings > 0) " ($konanWarnings konan cache warnings omitted)" else ""
            return "Gradle tasks: ${parts.joinToString(", ")}$warn"
        }
    }

    fun format(output: String): String? {
        val lines = output.rustLines()
        val isGradle = lines.any { it.startsWith("> Task ") || it.startsWith("BUILD SUCCESSFUL") || it.startsWith("BUILD FAILED") }
        if (!isGradle) return null
        val st = State()
        for (line in lines) step(st, line)
        val result = ArrayList<String>()
        if (st.totalTasks() > 0) result += st.summary()
        result += st.out
        val text = result.joinToString("\n")
        return if (text.isNotEmpty() && text.byteLen < output.byteLen) text else null
    }

    private fun step(
        st: State,
        line: String,
    ) {
        val trimmed = line.trim()
        when {
            line.startsWith("> Task ") -> handleTask(st, line)

            trimmed.isEmpty() -> Unit

            // These expected native linker cache warnings are folded only in tasks that haven't failed.
            !st.inFailedTask && isKonanCacheWarn(line) -> st.konanWarnings++

            isTeamCityChatter(line) -> Unit

            trimmed == "* Try:" -> Unit

            trimmed == "Reusing configuration cache." -> Unit

            ACTIONABLE_TASKS.matches(trimmed) -> Unit

            BOILERPLATE_PREFIXES.any { trimmed.startsWith(it) } -> Unit

            else -> st.out += line
        }
    }

    private fun handleTask(
        st: State,
        line: String,
    ) {
        st.inFailedTask = false
        when {
            line.endsWith(" UP-TO-DATE") -> {
                st.upToDate++
            }

            line.endsWith(" SKIPPED") || line.endsWith(" NO-SOURCE") -> {
                st.skipped++
            }

            line.endsWith(" FROM-CACHE") -> {
                st.cached++
            }

            line.endsWith(" FAILED") -> {
                st.failed++
                st.inFailedTask = true
                st.out += line
            }

            else -> {
                st.executed++
            }
        }
    }

    private fun isKonanCacheWarn(line: String) = line.startsWith("warning: could not open '") && "/.konan/" in line

    private fun isTeamCityChatter(line: String): Boolean =
        line.startsWith("##teamcity[testStarted ") ||
            line.startsWith("##teamcity[testSuiteStarted ") ||
            line.startsWith("##teamcity[testSuiteFinished ") ||
            (line.startsWith("##teamcity[testFinished ") && "result_status='Success'" in line)
}
