// Peels POSIX command prefixes (`env`, `command`, `time`, `timeout`, `nohup`) so the inner command
// reaches its real formatter and TOML rule instead of falling back to an unruled default.
package rtok.plugins.cmd

import rtok.cmdStem

internal object ShellWrappers {
    val STEMS = setOf("env", "command", "time", "timeout", "nohup")

    private val ENV_VALUE_FLAGS = setOf("-u", "--unset", "-C", "--chdir")
    private val ENV_SWITCHES = setOf("-", "-i", "--ignore-environment")
    private val TIMEOUT_VALUE_FLAGS = setOf("-k", "--kill-after", "-s", "--signal")
    private val TIMEOUT_SWITCHES = setOf("--foreground", "--preserve-status", "--verbose", "-v")
    private val DURATION = Regex("""(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)[smhd]?""")

    /** Recognize only setup commands that don't normally print output. */
    fun isSilentStage(stage: List<String>): Boolean =
        when (stage.firstOrNull()) {
            "cd" -> stage.size == 2 && stage[1].isNotEmpty() && !stage[1].startsWith('-')
            "export" -> stage.size > 1 && stage.drop(1).all(::isAssign)
            else -> false
        }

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
        var options = true
        while (i < argv.size) {
            val tok = argv[i]
            when {
                options && tok == "--" -> {
                    options = false
                    i++
                }

                options && tok in ENV_SWITCHES -> {
                    i++
                }

                options && tok in ENV_VALUE_FLAGS -> {
                    i += 2
                }

                // -S changes the argv itself. Unknown options may also consume an argument.
                options && tok.startsWith('-') -> {
                    return null
                }

                isAssign(tok) -> {
                    options = false
                    i++
                }

                else -> {
                    return rest(argv, i)
                }
            }
        }
        return null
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

                tok in TIMEOUT_SWITCHES -> {
                    i++
                }

                tok.startsWith('-') -> {
                    return null
                }

                else -> {
                    done = true
                }
            }
        }
        val dur = argv.getOrNull(i)
        return if (dur != null && DURATION.matches(dur)) rest(argv, i + 1) else null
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
}
