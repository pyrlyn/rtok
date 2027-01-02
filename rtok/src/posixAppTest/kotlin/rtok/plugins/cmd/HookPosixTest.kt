@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.plugins.cmd

import kotlinx.cinterop.convert
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import rtok.plugin.Runtime
import rtok.plugin.sdk.Ctx
import rtok.plugin.sdk.PreToolDecision
import rtok.plugin.sdk.PreToolUse
import rtok.support.installDb
import rtok.sys.ProgressRunner
import rtok.sys.createDirAll
import rtok.sys.exists
import rtok.sys.exitCode
import rtok.sys.pid
import rtok.sys.removeDirAll
import rtok.sys.tempDir
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class HookPosixTest {
    private fun decideWithExe(
        command: String,
        exe: () -> String?,
    ): String {
        installDb()
        val d =
            Runtime.inMemory("wrap").use { cx ->
                CmdHook.preTool(
                    PreToolUse(
                        "Bash",
                        buildJsonObject {
                            put("command", command)
                            put("description", "t")
                        },
                    ),
                    Ctx(cx, null),
                    exe,
                    false,
                )
            }
        val r = assertIs<PreToolDecision.Rewrite>(d)
        assertEquals("wrapped by rtok", r.reason)
        return r.input.jsonObject["command"]!!
            .jsonPrimitive.content
    }

    /** Runs [line] in [shell] with nothing but PATH in the environment. */
    private fun runLine(
        shell: String,
        line: String,
        path: String,
    ): Pair<String, Int> {
        val (c, _) = ProgressRunner("t", "/usr/bin/env", listOf("-i", "PATH=$path", shell, "-c", line)).runCapped(Long.MAX_VALUE)
        return c.stdout.decodeToString() to exitCode(c)
    }

    /** A stand-in `rtok` that prints its arguments, in a directory no test PATH holds. */
    private fun withFakeRtok(
        name: String,
        body: (String) -> Unit,
    ) {
        val dir = "${tempDir()}/$name-${pid()}"
        createDirAll(dir)
        writeString("$dir/rtok", "#!/bin/sh\nfor a; do echo \"[\$a]\"; done\n")
        platform.posix.chmod("$dir/rtok", 0b111101101.toUShort().convert())
        try {
            body("$dir/rtok")
        } finally {
            removeDirAll(dir)
        }
    }

    @Test fun rewriteReachesRtokWhenItIsNotOnPath() =
        withFakeRtok("rtok-t922") { exe ->
            for (shell in listOf("/bin/sh", "/bin/bash", "/bin/zsh").filter(::exists)) {
                assertEquals("[run]\n[--]\n[echo hi]\n" to 0, runLine(shell, decideWithExe("echo hi") { exe }, "/usr/bin:/bin"), shell)
            }
        }

    @Test fun aBinaryPathWithSpacesStaysOneWord() =
        withFakeRtok("rtok t922") { exe ->
            assertEquals("[run]\n[--]\n[echo hi]\n" to 0, runLine("/bin/sh", decideWithExe("echo hi") { exe }, "/usr/bin:/bin"))
        }
}
