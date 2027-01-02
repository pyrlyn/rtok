@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.plugins.guard

import kotlinx.cinterop.convert
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import rtok.plugin.sdk.Ctx
import rtok.plugin.sdk.PostToolUse
import rtok.plugin.sdk.PreToolDecision
import rtok.plugin.sdk.PreToolUse
import rtok.store.getReadCache
import rtok.support.withRuntime
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OCTAL = 8
private const val MODE_RW_R_R = "644"

class GuardPosixTest {
    private fun obj(vararg kv: Pair<String, String>) =
        buildJsonObject {
            for ((k, v) in kv) put(k, v)
        }

    private fun post(
        cx: Ctx,
        tool: String,
        input: JsonElement,
        resp: JsonElement = obj("content" to "body"),
    ) = assertNull(GuardPlugin.postTool(PostToolUse(tool, input, resp), cx))

    private fun pre(
        cx: Ctx,
        tool: String,
        input: JsonElement,
    ) = GuardPlugin.preTool(PreToolUse(tool, input), cx)

    @Test fun denyDoesNotReadTheArchiveBody() =
        withRuntime("g-meta") { r ->
            val path = obj("file_path" to "/proj/src/hot.rs")
            post(Ctx(r), "Read", path, obj("content" to "fn main() {}"))
            val id = r.store.getReadCache(r.session, cacheKey("Read", path, null, null)!!)!!.first!!
            val file = "${r.config.core.archiveDir}/$id"
            platform.posix.chmod(file, 0u)
            try {
                assertTrue(pre(Ctx(r), "Read", path) is PreToolDecision.Deny, "only metadata was consulted")
            } finally {
                platform.posix.chmod(file, MODE_RW_R_R.toUInt(OCTAL).convert())
            }
        }
}
