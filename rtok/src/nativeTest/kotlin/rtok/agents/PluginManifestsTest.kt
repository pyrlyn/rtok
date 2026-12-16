// Parity tests for shipped host plugins (`plugins/`), root marketplace manifests, and shipped skills (`skills/`).
package rtok.agents

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import rtok.VERSION
import rtok.sys.cwd
import rtok.sys.exists
import rtok.sys.isFile
import rtok.sys.join
import rtok.sys.parent
import rtok.sys.readToString
import rtok.sys.walk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PluginManifestsTest {
    private fun repoRoot(): String {
        var dir: String? = cwd()
        while (dir != null) {
            if (exists(join(dir, "plugins")) && exists(join(dir, "skills"))) return dir
            val next = parent(dir)
            if (next == dir) break
            dir = next
        }
        error("could not locate repo root with plugins/ and skills/ from ${cwd()}")
    }

    private fun jsonObj(path: String): JsonObject = Json.parseToJsonElement(readToString(path)).jsonObject

    @Test fun everyShippedPluginHasValidManifestsAndMatchesVersion() {
        val root = repoRoot()
        val plugins =
            listOf(
                "antigravity",
                "claude",
                "cline",
                "codebuddy",
                "codex",
                "commandcode",
                "copilot",
                "cursor",
                "devin",
                "gemini",
                "grok",
                "kimi",
                "opencode",
                "pi",
                "qwen",
                "zcode",
            )
        val versionedManifests =
            listOf(
                "plugins/antigravity/plugin.json",
                "plugins/claude/.claude-plugin/plugin.json",
                "plugins/codebuddy/.codebuddy-plugin/plugin.json",
                "plugins/codex/.codex-plugin/plugin.json",
                "plugins/copilot/plugin.json",
                "plugins/cursor/.cursor-plugin/plugin.json",
                "plugins/cursor/plugin.json",
                "plugins/devin/.devin-plugin/plugin.json",
                "plugins/gemini/gemini-extension.json",
                "plugins/grok/.grok-plugin/plugin.json",
                "plugins/kimi/kimi.plugin.json",
                "plugins/pi/package.json",
                "plugins/qwen/qwen-extension.json",
                "plugins/zcode/.zcode-plugin/plugin.json",
            )
        for (name in plugins) {
            val stamp = join(root, "plugins/$name/.rtok-plugin-version")
            assertTrue(isFile(stamp), "missing $stamp")
            val obj = jsonObj(stamp)
            assertEquals(name, obj["plugin"]?.jsonPrimitive?.content, stamp)
            assertEquals(VERSION, obj["version"]?.jsonPrimitive?.content, stamp)
        }
        for (rel in versionedManifests) {
            val path = join(root, rel)
            assertTrue(isFile(path), "missing $rel")
            val obj = jsonObj(path)
            assertEquals(VERSION, obj["version"]?.jsonPrimitive?.content, rel)
        }
    }

    @Test fun antigravityPluginMatchesHooksTableAndD33() {
        val root = repoRoot()
        val dir = join(root, "plugins/antigravity")
        val manifest = jsonObj(join(dir, "plugin.json"))
        assertEquals("rtok", manifest["name"]?.jsonPrimitive?.content)
        assertEquals("assets/logo.svg", manifest["logo"]?.jsonPrimitive?.content)
        assertTrue(isFile(join(dir, "assets/logo.svg")))
        assertTrue(isFile(join(dir, "rules/AGENTS.md")))
        assertFalse(exists(join(dir, "AGENTS.md")), "AGENTS.md must live under rules/")
        assertFalse(exists(join(dir, "mcp_config.json")), "D33: MCP lives in ~/.gemini/config/mcp_config.json")

        val hooksDoc = jsonObj(join(dir, "hooks.json"))
        val group = hooksDoc["rtok"]?.jsonObject
        assertNotNull(group, "plugins/antigravity/hooks.json must define named 'rtok' group")
        val wantEvents = HookEvents.forHost("antigravity").map { it.hostEvent }.toSet()
        assertEquals(wantEvents, group.keys)
        for (row in HookEvents.forHost("antigravity").filter { it.matcher.isNotEmpty() }) {
            val arr = group[row.hostEvent] as JsonArray
            val matchers = arr.map { it.jsonObject["matcher"]?.jsonPrimitive?.content }
            assertTrue(row.matcher in matchers, "${row.hostEvent} matcher mismatch: $matchers")
        }

        val script = readToString(join(dir, "scripts/hook.sh"))
        assertTrue("--host antigravity" in script)
        assertTrue("injectSteps" in script)
    }

    @Test fun hostPluginsCarryHostFlagsMatchersAndFailOpenGuards() {
        val root = repoRoot()
        val claudeHooks = jsonObj(join(root, "plugins/claude/hooks/hooks.json"))["hooks"]!!.jsonObject
        val preMatchers = claudeHooks["PreToolUse"]!!.jsonArray.map { it.jsonObject["matcher"]?.jsonPrimitive?.content }
        assertTrue("mcp__rtok__.*" in preMatchers, "Claude plugin must include mcp__rtok__.* matcher: $preMatchers")

        val hostChecks =
            listOf(
                "plugins/kimi/kimi.plugin.json" to "--host kimi",
                "plugins/qwen/hooks/hooks.json" to "--host qwen",
                "plugins/gemini/hooks/hooks.json" to "--host gemini",
                "plugins/gemini/gemini-extension.json" to "\"gemini\"",
                "plugins/devin/.mcp.json" to "\"devin\"",
                "plugins/commandcode/scripts/mcp.sh" to "--host commandcode",
                "plugins/zcode/scripts/hook.sh" to "--host zcode",
            )
        for ((rel, needle) in hostChecks) {
            val text = readToString(join(root, rel))
            assertTrue(needle in text, "$rel must contain $needle")
        }

        val opencode = readToString(join(root, "plugins/opencode/rtok.ts"))
        assertTrue("!v.missing" in opencode, "OpenCode plugin must skip bash rewrite when rtok is missing")
    }

    @Test fun marketplaceManifestsAndShippedSkillsExist() {
        val root = repoRoot()
        val claudeMkt = jsonObj(join(root, ".claude-plugin/marketplace.json"))
        val claudeSrc =
            claudeMkt["plugins"]!!
                .jsonArray[0]
                .jsonObject["source"]!!
                .jsonPrimitive.content
        assertEquals("./plugins/claude", claudeSrc)

        val codexMkt = jsonObj(join(root, ".agents/plugins/marketplace.json"))
        val codexPath =
            codexMkt["plugins"]!!
                .jsonArray[0]
                .jsonObject["source"]!!
                .jsonObject["path"]!!
                .jsonPrimitive.content
        assertEquals("./plugins/codex", codexPath)

        for (skill in Skills.SKILLS) {
            val path = join(root, "skills/$skill/SKILL.md")
            assertTrue(isFile(path), "missing shipped skill $path")
        }
    }

    @Test fun noShippedPluginOrHookResolverBindsKetchBin() {
        val root = repoRoot()
        val pluginsDir = join(root, "plugins")
        for (entry in walk(pluginsDir)) {
            val path = entry.path
            if (!isFile(path) || path.endsWith(".md")) continue
            val text = readToString(path)
            assertFalse(".ketch/bin" in text, "$path must not bind .ketch/bin")
            assertFalse(".ketch\\\\bin" in text, "$path must not bind .ketch\\\\bin")
        }
        assertFalse(".ketch" in HookLine.hookResolver("hook PreToolUse"))
        assertFalse(".ketch" in Copilot.hookResolverPs("hook PreToolUse --host copilot", null))
    }
}
