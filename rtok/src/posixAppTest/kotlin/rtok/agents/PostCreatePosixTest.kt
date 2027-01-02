@file:Suppress("MagicNumber")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.agents

import kotlinx.cinterop.convert
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import rtok.config.Config
import rtok.config.Setup
import rtok.mcp.config.Jsonc
import rtok.sys.createDirAll
import rtok.sys.join
import rtok.sys.parent
import rtok.sys.readToString
import rtok.sys.tempDir
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class PostCreatePosixTest {
    private fun json(s: String): JsonElement = Jsonc.parse(s)

    private fun JsonElement.at(vararg keys: String): JsonElement = keys.fold(this) { e, k -> (e as JsonObject).getValue(k) }

    /** Fail open: a refused `adopt` (no single live agent) must not fail the host's worktree setup. */
    @Test fun theWrittenCommandExitsZeroWhenAdoptFails() {
        val home = join(tempDir(), "rtok-pc-fail-open-${kotlin.random.Random.nextLong().toULong()}")
        val root = join(home, "proj").also { createDirAll(join(it, ".git")) }
        AgentsCommand.installProject(Config(setup = Setup(dryRun = false)), "devin", false, root)
        val cmd =
            json(readToString(join(root, ".devin/hooks.json")))
                .at("hooks", "post_setup_worktree")
                .jsonArray[0]
                .at("command")
                .jsonPrimitive.content
        val fake = join(home, "fakebin").also(::createDirAll)
        val marker = join(home, "adopt-ran")
        val rtok = join(fake, "rtok")
        writeString(rtok, "#!/bin/sh\necho \"\$@\" > '$marker'\nexit 3\n")
        platform.posix.chmod(rtok, 0x1ED.toUShort().convert())
        assertFalse('\'' in cmd, cmd)
        val status = platform.posix.system("PATH='$fake:/usr/bin:/bin' HOME='$home' sh -c '$cmd'")
        assertEquals(0, status, cmd)
        assertEquals("worktree adopt", readToString(marker).trim())
    }
}
