// Peels POSIX command prefixes (`env`, `command`, `time`, `timeout`, `nohup`) so the inner command
// reaches its real formatter and TOML rule instead of falling back to an unruled default.
package rtok.plugins.cmd

import rtok.cmdStem

internal object ShellWrappers {
    val STEMS = setOf("env", "command", "time", "timeout", "nohup")

    private val ENV_VALUE_FLAGS = setOf("-u", "--unset", "-C", "--chdir", "-S", "--split-string")
    private val TIMEOUT_VALUE_FLAGS = setOf("-k", "--kill-after", "-s", "--signal")

    fun peel(argv: List<String>): List<String>? =
        when (cmdStem(argv.firstOrNull() ?: return null)) {
            "env" -> peelEnv(argv)
            "command", "time" -> peelFlagP(argv)
            "timeout" -> peelTimeout(argv)
            "nohup" -> argv.subList(1, argv.size).takeIf { it.isNotEmpty() && !it[0].startsWith('-') }
            else -> null
        }

    /** `env [-i] [-u VAR] [-C DIR] [K=V ...] [--] <cmd ...>` → `<cmd ...>`. */
    private fun peelEnv(argv: List<String>): List<String>? {
        var i = 1
        var target = -1
        while (i < argv.size && target < 0) {
            val tok = argv[i]
            when {
                tok == "--" -> target = i + 1
                tok in ENV_VALUE_FLAGS -> i += 2
                tok.startsWith('-') || isAssign(tok) -> i++
                else -> target = i
            }
        }
        return if (target >= 0) rest(argv, target) else null
    }

    /** `command [-p] [--] <cmd ...>` or `time [-p] [--] <cmd ...>`; `command -v`/`-V` stays unpeeled. */
    private fun peelFlagP(argv: List<String>): List<String>? {
        var i = 1
        var target = -1
        var invalid = false
        while (i < argv.size && target < 0 && !invalid) {
            val tok = argv[i]
            when {
                tok == "--" -> target = i + 1
                tok == "-p" -> i++
                tok.startsWith('-') -> invalid = true
                else -> target = i
            }
        }
        return if (!invalid && target >= 0) rest(argv, target) else null
    }

    /** `timeout [flags] <duration> <cmd ...>` → `<cmd ...>`. */
    private fun peelTimeout(argv: List<String>): List<String>? {
        var i = 1
        var done = false
        while (i < argv.size && !done) {
            val tok = argv[i]
            when {
                tok == "--" -> {
                    i++
                    done = true
                }

                tok in TIMEOUT_VALUE_FLAGS -> {
                    i += 2
                }

                tok.startsWith('-') -> {
                    i++
                }

                else -> {
                    done = true
                }
            }
        }
        val dur = argv.getOrNull(i)
        return if (dur != null && looksLikeDuration(dur)) rest(argv, i + 1) else null
    }

    private fun rest(
        argv: List<String>,
        from: Int,
    ): List<String>? = if (from < argv.size) argv.subList(from, argv.size).takeIf { it.isNotEmpty() } else null

    private fun isAssign(tok: String): Boolean {
        val eq = tok.indexOf('=').takeIf { it > 0 } ?: return false
        val key = tok.substring(0, eq)
        return key[0].let { it in 'a'..'z' || it in 'A'..'Z' || it == '_' } &&
            key.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' }
    }

    private fun looksLikeDuration(tok: String): Boolean {
        if (tok.isEmpty()) return false
        val core = if (tok.last() in "smhd") tok.dropLast(1) else tok
        return core.isNotEmpty() && core.all { it in '0'..'9' || it == '.' } && core.any { it in '0'..'9' }
    }
}
