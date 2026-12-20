// Compact JSON projection for MCP `agents_list` and `agent_show` responses: skips idle ghost
// `mcp-<pid>` sessions (no registered agent and zero token usage) and omits null, empty, zero,
// and duplicated fields so agents spend a fraction of the tokens without losing live state.
package rtok.mcp

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import rtok.agents.AgentView
import rtok.agents.SessionView

internal object AgentCompact {
    fun listJson(
        views: List<SessionView>,
        all: Boolean,
    ): String = JsonArray(views.filter { all || !isGhostMcp(it) }.map(::sessionJson)).toString()

    fun showJson(view: AgentView): String = agentJson(view, fullId = true, parentHost = null, parentModel = null, parentState = null).toString()

    /** An `rtok mcp` bookkeeping session (`mcp-<pid>`) with no linked agent and zero recorded tokens. */
    internal fun isGhostMcp(v: SessionView): Boolean {
        val s = v.session
        val zeroTokens = s.input + s.output + s.cacheRead + s.cacheCreate == 0L
        return v.agent == null && s.id.startsWith("mcp-") && zeroTokens
    }

    private fun sessionJson(v: SessionView): JsonObject {
        val s = v.session
        val m = LinkedHashMap<String, JsonElement>()
        m["id"] = JsonPrimitive(shortSessionId(s.id))
        putStr(m, "host", s.host)
        putStr(m, "project", s.project)
        putStr(m, "model", s.model)
        m["state"] = JsonPrimitive(v.state.label)
        putPos(m, "input", s.input)
        putPos(m, "cache_create", s.cacheCreate)
        putPos(m, "cache_read", s.cacheRead)
        putPos(m, "output", s.output)
        s.endedAt?.let { m["ended_at"] = JsonPrimitive(it) }
        v.agent?.let { m["agent"] = agentJson(it, fullId = false, parentHost = s.host, parentModel = s.model, parentState = v.state.label) }
        return JsonObject(m)
    }

    private fun agentJson(
        v: AgentView,
        fullId: Boolean,
        parentHost: String?,
        parentModel: String?,
        parentState: String?,
    ): JsonObject {
        val d = v.detail
        val m = LinkedHashMap<String, JsonElement>()
        m["id"] = JsonPrimitive(if (fullId) d.id else d.short)
        if (fullId || d.host != parentHost) m["host"] = JsonPrimitive(d.host)
        if (fullId) putStr(m, "host_session_id", d.hostSessionId)
        if (fullId || v.model != parentModel) putStr(m, "model", v.model)
        if (fullId || v.worktree == null) putStr(m, "cwd", d.cwd)
        putStr(m, "worktree", v.worktree)
        if (v.worktrees.isNotEmpty()) m["worktrees"] = JsonArray(v.worktrees.map(::JsonPrimitive))
        putStr(m, "activity", d.activity)
        putStr(m, "status", d.statusText)
        putPos(m, "unread", v.unread)
        if (fullId || v.state.label != parentState) m["state"] = JsonPrimitive(v.state.label)
        d.endedAt?.let { m["ended_at"] = JsonPrimitive(it) }
        if (v.subAgents.isNotEmpty()) {
            m["sub_agents"] = JsonArray(v.subAgents.map { agentJson(it, fullId, d.host, v.model, v.state.label) })
        }
        return JsonObject(m)
    }

    private fun shortSessionId(id: String): String = if (id.length > SHORT_SESSION_THRESHOLD && !id.startsWith("mcp-")) id.take(SHORT_LEN) else id

    private fun putStr(
        m: MutableMap<String, JsonElement>,
        key: String,
        value: String?,
    ) {
        if (!value.isNullOrEmpty()) m[key] = JsonPrimitive(value)
    }

    private fun putPos(
        m: MutableMap<String, JsonElement>,
        key: String,
        value: Long,
    ) {
        if (value > 0L) m[key] = JsonPrimitive(value)
    }

    private const val SHORT_SESSION_THRESHOLD = 12
    private const val SHORT_LEN = 8
}
