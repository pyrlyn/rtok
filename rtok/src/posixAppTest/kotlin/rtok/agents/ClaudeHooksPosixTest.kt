package rtok.agents

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import rtok.sys.ProgressRunner
import rtok.sys.createDirAll
import rtok.sys.join
import rtok.sys.removeDirAll
import rtok.sys.tempDir
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val CAP = 1L shl 20

class ClaudeHooksPosixTest {
    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun commandResolvesRtokAtRunTimeAndFailsOpenSilently() {
        val home = join(tempDir(), "rtok-t174-${kotlin.random.Random.nextLong().toULong()}")
        val empty = join(home, "empty-path").also(::createDirAll)

        fun run(
            event: String,
            pathEnv: String = empty,
        ): String {
            val sh = "HOME='$home' PATH='$pathEnv' exec /bin/sh -c '${ClaudeHooks.command("rtok", event).replace("'", "'\\''")}' </dev/null"
            val out = ProgressRunner("", "/bin/sh", listOf("-c", sh)).quiet().runCapped(CAP).first
            assertEquals(0, out.exitCode, event)
            return out.stdout.decodeToString()
        }
        assertEquals("", run("PreToolUse"))
        assertEquals("", run("PostToolUse"))
        val note = obj(run("SessionStart"))["hookSpecificOutput"]!!.jsonObject
        assertEquals("SessionStart", note["hookEventName"]!!.jsonPrimitive.content)
        assertTrue("ketch install pyrlyn/rtok" in note["additionalContext"]!!.jsonPrimitive.content)
        val binDir = join(home, "bin").also(::createDirAll)
        writeString(join(binDir, "rtok"), "#!/bin/sh\nprintf 'path %s' \"\$2\"\n")
        ProgressRunner("", "/bin/chmod", listOf("755", join(binDir, "rtok"))).quiet().runCapped(CAP)
        assertEquals("path SessionStart", run("SessionStart", binDir))
        removeDirAll(home)
    }
}
