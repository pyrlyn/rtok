// Compact formatter for Gradle (`gradle` / `./gradlew`) build and test output: folds task status
// chatter, Kotest TeamCity protocol lines, `.konan` linker cache warnings, and Gradle help
// boilerplate while preserving every failed task, diagnostic, test summary, and build outcome.
package rtok.plugins.cmd

import rtok.sys.rustLines

internal object Gradle {
    private val SINGLE_NOISE_PREFIXES =
        listOf(
            "Starting a Gradle Daemon",
            "Calculating task graph ",
            "Reusing configuration cache.",
            "Configuration cache entry ",
            "[Incubating] Problems report ",
            "Successfully generated ",
        )

    private val SIGNAL_PREFIXES =
        listOf(
            "BUILD SUCCESSFUL",
            "BUILD FAILED",
            "FAILURE:",
            "e: ",
            "Specs:",
            "Tests:",
            "Time:",
            ">> All tests",
        )

    private class State {
        var executed = 0
        var upToDate = 0
        var skipped = 0
        var cached = 0
        var failed = 0
        var konanWarnings = 0
        var inFailedTask = false
        var inWhatWentWrong = false
        var inSkipBlock = false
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
            isKonanCacheWarn(line) -> st.konanWarnings++
            line.startsWith("##teamcity[") -> Unit
            isSkipBlockStart(trimmed) -> enterSkipBlock(st)
            st.inSkipBlock -> maybeLeaveSkipBlock(st, trimmed, line)
            line.startsWith("> Task ") -> handleTask(st, line)
            trimmed == "* What went wrong:" || trimmed == "What went wrong:" -> beginWhatWentWrong(st, line)
            st.inWhatWentWrong -> handleWhatWentWrong(st, trimmed, line)
            SINGLE_NOISE_PREFIXES.any { trimmed.startsWith(it) } -> Unit
            shouldKeep(st, trimmed, line) -> st.out += line
        }
    }

    private fun enterSkipBlock(st: State) {
        st.inSkipBlock = true
        st.inFailedTask = false
        st.inWhatWentWrong = false
    }

    private fun maybeLeaveSkipBlock(
        st: State,
        trimmed: String,
        line: String,
    ) {
        val ends = trimmed.startsWith("BUILD ") || trimmed.startsWith("FAILURE:") || trimmed.startsWith("======")
        if (ends) {
            st.inSkipBlock = false
            if (!trimmed.startsWith("======")) st.out += line
        }
    }

    private fun handleTask(
        st: State,
        line: String,
    ) {
        st.inFailedTask = false
        st.inWhatWentWrong = false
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

    private fun beginWhatWentWrong(
        st: State,
        line: String,
    ) {
        st.inFailedTask = false
        st.inWhatWentWrong = true
        st.out += line
    }

    private fun handleWhatWentWrong(
        st: State,
        trimmed: String,
        line: String,
    ) {
        if (trimmed.isEmpty() || trimmed.startsWith("======")) {
            st.inWhatWentWrong = false
        } else {
            st.out += line
        }
    }

    private fun shouldKeep(
        st: State,
        trimmed: String,
        line: String,
    ): Boolean =
        trimmed.isNotEmpty() &&
            (st.inFailedTask || SIGNAL_PREFIXES.any { trimmed.startsWith(it) } || "FAILED" in line || isSourceDiag(trimmed))

    private fun isKonanCacheWarn(line: String) = line.startsWith("warning: could not open '") && "/.konan/" in line

    private fun isSkipBlockStart(trimmed: String) = trimmed == "* Try:" || trimmed.startsWith("Deprecated Gradle features were used")

    /** Preserves ktlint / compiler `path/File.kt:12:34 message` lines emitted outside a `FAILED` task header. */
    private fun isSourceDiag(trimmed: String): Boolean {
        val ext = trimmed.indexOf(KT_EXT).takeIf { it > 0 } ?: return false
        return trimmed.getOrNull(ext + KT_EXT.length)?.isDigit() == true
    }

    private const val KT_EXT = ".kt:"
}
