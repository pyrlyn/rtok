// Antigravity CLI (`agy`) and Desktop share `~/.gemini/config/`: `plugins/rtok` (linked by default), `hooks.json`
// (named `"rtok"` group when the plugin is absent, stripped when present — D21), `mcp_config.json` (`mcpServers.rtok`
// independent of the plugin — D33), and `skills/`. A staged `agy` copy counts as installed and is kept on remove.
package rtok.agents

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import rtok.agent.sdk.NO_CHANGES
import rtok.config.Config
import rtok.sys.createDirAll
import rtok.sys.exists
import rtok.sys.join
import rtok.sys.readToString
import rtok.sys.removeDirAll
import rtok.sys.tempDir
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AntigravityTest {
    private class Scratch(
        val cfg: Config,
        val dir: String,
        val agy: Antigravity,
    )

    private fun scratch(
        name: String,
        dry: Boolean = false,
        yes: Boolean = false,
        withPluginSrc: Boolean = true,
        mcp: Boolean = true,
    ): Scratch {
        val dir = join(tempDir(), "rtok-agy-$name-${kotlin.random.Random.nextLong().toULong()}").also(::createDirAll)
        val src = join(dir, "repo")
        if (withPluginSrc) {
            createDirAll(join(src, "plugins/antigravity"))
            writeString(join(src, "plugins/antigravity/plugin.json"), "{\"name\":\"rtok\"}\n")
        }
        val configDir = join(dir, "config").also(::createDirAll)
        val s = Config().setup
        val setup =
            s.copy(
                dryRun = dry,
                yes = yes,
                backup = false,
                mcp = mcp,
                antigravity = s.antigravity.copy(pluginsPath = join(configDir, "plugins"), cliPluginsPath = join(dir, "cli-plugins")),
            )
        return Scratch(Config().copy(setup = setup), dir, Antigravity { rel -> PluginSrc.joinRel(src, rel) })
    }

    private fun json(path: String) = Json.parseToJsonElement(readToString(path)).jsonObject

    @Test fun installLinksPluginStripsDirectHooksAndWritesMcp() {
        val s = scratch("full")
        writeString(Antigravity.hooksPath(s.cfg), """{"foreign":{"Stop":[{"type":"command","command":"echo hi"}]}}""")
        writeString(Antigravity.mcpPath(s.cfg), """{"mcpServers":{"other":{"command":"npx","args":["x"]}}}""")
        Antigravity.runHooks(s.cfg, false)
        assertTrue("rtok" in json(Antigravity.hooksPath(s.cfg)))

        val lines = s.agy.apply(s.cfg, Kind.Cli, Mode.Install)
        assertTrue(lines.any { it.startsWith("+ plugin") }, "$lines")
        assertTrue(lines.any { it == "- hooks.rtok" }, "D21: plugin takes over hooks: $lines")
        assertTrue(lines.any { it.startsWith("mcpServers.rtok:") }, "D33: MCP stays in mcp_config.json: $lines")
        assertNull(json(Antigravity.hooksPath(s.cfg))["rtok"])
        assertTrue("foreign" in json(Antigravity.hooksPath(s.cfg)))

        val rtokMcp = json(Antigravity.mcpPath(s.cfg))["mcpServers"]!!.jsonObject["rtok"]!!.jsonObject
        assertNull(rtokMcp["type"], "Antigravity mcp_config.json uses command+args with no type")
        assertEquals(listOf("mcp", "--host", "antigravity"), rtokMcp["args"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(listOf("hooks", "mcp", "plugin"), s.agy.installed(s.cfg, Kind.Cli))
        assertEquals(listOf("hooks", "mcp", "plugin"), s.agy.installed(s.cfg, Kind.Desktop))
        assertTrue(s.agy.apply(s.cfg, Kind.Desktop, Mode.Install).all { it == NO_CHANGES })

        val rm = s.agy.apply(s.cfg, Kind.Desktop, Mode.Remove)
        assertTrue(rm.any { it.startsWith("- plugin") }, "$rm")
        assertEquals(emptyList(), s.agy.installed(s.cfg, Kind.Desktop))
        assertNull(json(Antigravity.mcpPath(s.cfg))["mcpServers"]!!.jsonObject["rtok"])
        assertTrue("other" in json(Antigravity.mcpPath(s.cfg))["mcpServers"]!!.jsonObject)
        assertTrue(Agents.agent("antigravity") is Antigravity)
        removeDirAll(s.dir)
    }

    @Test fun directHooksUseAntigravityNamedGroupFormatAndKeepForeignGroups() {
        val s = scratch("hooks")
        writeString(Antigravity.hooksPath(s.cfg), """{"lint":{"Stop":[{"type":"command","command":"echo lint"}]}}""")
        assertTrue(Antigravity.runHooks(s.cfg, false).startsWith("+ hooks.rtok"))
        assertEquals(NO_CHANGES, Antigravity.runHooks(s.cfg, false))
        val doc = json(Antigravity.hooksPath(s.cfg))
        assertTrue("lint" in doc)
        val group = doc["rtok"]!!.jsonObject
        assertTrue("PreToolUse" in group && "PostToolUse" in group && "SessionStart" in group && "PreInvocation" in group && "Stop" in group, "$group")
        val pre = group["PreToolUse"]!!.jsonArray[0].jsonObject
        assertTrue("run_command" in pre["matcher"]!!.jsonPrimitive.content)
        val preCmd =
            pre["hooks"]!!
                .jsonArray[0]
                .jsonObject["command"]!!
                .jsonPrimitive.content
        assertTrue("--host antigravity" in preCmd, preCmd)
        val start = group["SessionStart"]!!.jsonArray[0].jsonObject
        assertNull(start["matcher"])
        assertTrue("injectSteps" in start["command"]!!.jsonPrimitive.content || "--host antigravity" in start["command"]!!.jsonPrimitive.content)
        assertEquals(listOf("hooks"), s.agy.installed(s.cfg, Kind.Cli))

        assertEquals("- hooks.rtok", Antigravity.runHooks(s.cfg, true))
        assertNull(json(Antigravity.hooksPath(s.cfg))["rtok"])
        assertTrue("lint" in json(Antigravity.hooksPath(s.cfg)))
        assertEquals(NO_CHANGES, Antigravity.runHooks(s.cfg, true))
        removeDirAll(s.dir)
    }

    @Test fun anAgyStagedPluginCountsAsInstalledAndIsKeptOnRemove() {
        val s = scratch("staged")
        val dest = Antigravity.PLUGIN.path(s.cfg)
        createDirAll(dest)
        writeString(join(dest, "plugin.json"), """{"name":"rtok"}""")
        writeString(join(dest, "extra.txt"), "agy-managed")
        assertEquals(listOf("hooks", "plugin"), s.agy.installed(s.cfg, Kind.Cli))
        val rm = s.agy.apply(s.cfg, Kind.Cli, Mode.Remove)
        assertTrue(rm.first().startsWith("keep ~/.gemini/config/plugins/rtok"), "$rm")
        assertTrue(exists(join(dest, "plugin.json")))
        removeDirAll(s.dir)
    }

    @Test fun aForeignPluginDirLeavesDirectHooksAndMcpWorking() {
        val s = scratch("foreign")
        val dest = Antigravity.PLUGIN.path(s.cfg)
        createDirAll(dest)
        writeString(join(dest, "mine.txt"), "mine")
        s.agy.apply(s.cfg, Kind.Desktop, Mode.Install)
        assertTrue(exists(join(dest, "mine.txt")))
        assertEquals(listOf("hooks", "mcp"), s.agy.installed(s.cfg, Kind.Desktop))
        removeDirAll(s.dir)
    }

    @Test fun legacyCliStorePluginIsStillDetectedAndKeptOnRemove() {
        val s = scratch("legacy-cli")
        createDirAll(Antigravity.cliPluginDest(s.cfg))
        writeString(join(Antigravity.cliPluginDest(s.cfg), "plugin.json"), """{"name":"rtok"}""")
        assertTrue("plugin" in s.agy.installed(s.cfg, Kind.Cli))
        assertTrue(
            s.agy
                .apply(s.cfg, Kind.Cli, Mode.Remove)
                .first()
                .startsWith("keep antigravity-cli/plugins/rtok"),
        )
        assertTrue(exists(Antigravity.cliPluginDest(s.cfg)))
        removeDirAll(s.dir)
    }
}
