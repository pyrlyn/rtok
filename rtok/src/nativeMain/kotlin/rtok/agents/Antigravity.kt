// Antigravity CLI (`agy`) and Antigravity Desktop / IDE share `~/.gemini/config/`:
// - `plugins/rtok` (`plugins/antigravity`): native Antigravity plugin carrying `hooks.json` + `rules/AGENTS.md` (D21).
// - `hooks.json`: named `"rtok"` hook group written when the plugin is absent, stripped while the plugin serves (D21).
// - `mcp_config.json`: `mcpServers.rtok` (`rtok mcp --host antigravity`), independent of the plugin (D33) so CLI and
//   Desktop share one clean `rtok` server with the resolved absolute binary and never double-mount as `rtok` + `rtok_rtok`.
// - `skills/`: shipped rtok skills synced via [Skills].
package rtok.agents

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import rtok.agent.sdk.HostJson
import rtok.agent.sdk.KETCH_INSTALL
import rtok.agent.sdk.NO_CHANGES
import rtok.config.Config
import rtok.mcp.config.Client
import rtok.mcp.config.EntryShape
import rtok.mcp.config.McpSpec
import rtok.plugin.sdk.Surface
import rtok.sys.exists
import rtok.sys.readToString

class Antigravity(
    private val plugins: PluginSource = ShippedPlugins,
) : Agent {
    override val id = HOST
    override val pluginSurfaces = listOf(Surface.Hook)

    override fun files(
        cfg: Config,
        kind: Kind,
    ) = listOf(hooksPath(cfg), mcpPath(cfg))

    override fun markers(
        cfg: Config,
        kind: Kind,
    ) = files(cfg, kind) + PLUGIN.path(cfg) + cfg.setup.antigravity.pluginsPath

    override fun installed(
        cfg: Config,
        kind: Kind,
    ): List<String> {
        val plugin = pluginInstalled(cfg)
        val hooks = plugin || hasRtokHooks(hooksPath(cfg))
        return listOfNotNull(
            "hooks".takeIf { hooks },
            "mcp".takeIf { McpEntries.hasEntry(mcpPath(cfg), SERVERS, DIR_NAME) },
            "plugin".takeIf { plugin },
        )
    }

    override fun apply(
        cfg: Config,
        kind: Kind,
        mode: Mode,
    ): List<String> {
        val remove = mode == Mode.Remove
        // Plugin first: once linked or installed via `agy plugin install`, it serves the hooks (D21).
        val plugin = offerPlugin(cfg, remove)
        val hooks = runHooks(cfg, remove || pluginInstalled(cfg))
        val mcp = McpRun.sync(cfg, mcpSpec(cfg), mode)
        val skills = Skills.sync(HOST, cfg, remove, plugins)
        return listOfNotNull(plugin, hooks, mcp, skills)
    }

    /** True when the rtok plugin sits in `~/.gemini/config/plugins/rtok` (linked or `agy`-staged) or legacy CLI store. */
    fun pluginInstalled(cfg: Config): Boolean = PLUGIN.ours(cfg, plugins) || PluginOffers.manifestNames(PLUGIN.path(cfg), "plugin.json", DIR_NAME) || cliPluginDetected(cfg)

    private fun offerPlugin(
        cfg: Config,
        remove: Boolean,
    ): String {
        val stagedInShared = !PLUGIN.ours(cfg, plugins) && PluginOffers.manifestNames(PLUGIN.path(cfg), "plugin.json", DIR_NAME)
        val stagedInCli = !PLUGIN.ours(cfg, plugins) && cliPluginDetected(cfg)
        return when {
            remove && stagedInShared -> "keep ~/.gemini/config/plugins/rtok (owned by agy; remove with `agy plugin uninstall rtok`)"
            remove && stagedInCli -> "keep antigravity-cli/plugins/rtok (owned by agy; remove with `agy plugin uninstall rtok`)"
            !remove && (stagedInShared || stagedInCli) -> NO_CHANGES
            else -> PLUGIN.offer(cfg, remove, plugins)
        }
    }

    companion object {
        const val HOST = "antigravity"
        private const val PLUGIN_REL = "plugins/antigravity"
        private const val DIR_NAME = "rtok"
        private const val GROUP_KEY = "rtok"

        private const val SESSION_NOTE =
            "{\"injectSteps\":[{\"systemMessage\":{\"systemMessage\":\"rtok is not installed; run $KETCH_INSTALL to enable it.\"}}]}"

        val PLUGIN =
            HostPlugin(
                PLUGIN_REL,
                "Antigravity",
                "~/.gemini/config/plugins",
                { join(it.setup.antigravity.pluginsPath, DIR_NAME) },
                defaultInstall = true,
            )

        /** Shared Antigravity customization root (`~/.gemini/config`), parent of `plugins_path`. */
        fun configDir(cfg: Config) = parentOf(cfg.setup.antigravity.pluginsPath)

        fun hooksPath(cfg: Config) = join(configDir(cfg), "hooks.json")

        fun mcpPath(cfg: Config) = join(configDir(cfg), "mcp_config.json")

        fun mcpSpec(cfg: Config): McpSpec = McpSurfaces.jsonSpec(HOST, Client.Cli, mcpPath(cfg), SERVERS, rtokMcpCommand(), EntryShape.Command)

        fun cliPluginDest(cfg: Config) = join(cfg.setup.antigravity.cliPluginsPath, DIR_NAME)

        fun cliPluginDetected(cfg: Config) = PluginOffers.manifestNames(cliPluginDest(cfg), "plugin.json", DIR_NAME)

        fun hookCommand(
            bin: String,
            event: String,
        ): String {
            val args = "hook $event --host $HOST"
            val note = SESSION_NOTE.takeIf { event == "SessionStart" }
            return if (bin != "rtok") "$bin $args" else HookLine.hookResolver(args, note)
        }

        /** The `"rtok"` named hook group in Antigravity's `hooks.json` schema. */
        fun hooksGroup(
            bin: String,
            timeout: Long,
        ): JsonObject {
            val out = LinkedHashMap<String, JsonElement>()
            for (row in HookEvents.installerRows(HOST)) {
                val handler =
                    JsonObject(
                        mapOf(
                            "type" to JsonPrimitive("command"),
                            "command" to JsonPrimitive(hookCommand(bin, row.rtokEvent)),
                            "timeout" to JsonPrimitive(timeout),
                        ),
                    )
                val entry: JsonElement =
                    if (row.matcher.isNotEmpty()) {
                        JsonObject(mapOf("matcher" to JsonPrimitive(row.matcher), "hooks" to JsonArray(listOf(handler))))
                    } else {
                        handler
                    }
                val prev = (out[row.hostEvent] as? JsonArray).orEmpty()
                out[row.hostEvent] = JsonArray(prev + entry)
            }
            return JsonObject(out)
        }

        /** Merge or strip the `"rtok"` named hook group in `~/.gemini/config/hooks.json`, keeping every foreign group. */
        fun runHooks(
            cfg: Config,
            remove: Boolean,
        ): String {
            val path = hooksPath(cfg)
            val apply = applyOf(cfg)
            val want = hooksGroup(HookLine.rtokHookBin(), cfg.setup.hookTimeoutS.toLong())
            return HostJson.edit(apply, path) { root ->
                if (remove) {
                    val have = root[GROUP_KEY] as? JsonObject
                    if (have == null || !groupIsOurs(have)) {
                        root to NO_CHANGES
                    } else {
                        JsonObject(root - GROUP_KEY) to "- hooks.$GROUP_KEY"
                    }
                } else {
                    if (root[GROUP_KEY] == want) {
                        root to NO_CHANGES
                    } else {
                        val verb = if (GROUP_KEY in root) "~" else "+"
                        JsonObject(root + (GROUP_KEY to want)) to "$verb hooks.$GROUP_KEY (${HookEvents.installerRows(HOST).size} events)"
                    }
                }
            }
        }

        private fun groupIsOurs(group: JsonObject): Boolean = "--host $HOST" in group.toString() && "rtok" in group.toString()

        private fun hasRtokHooks(path: String): Boolean = exists(path) && "--host $HOST" in runCatching { readToString(path) }.getOrDefault("")
    }
}
