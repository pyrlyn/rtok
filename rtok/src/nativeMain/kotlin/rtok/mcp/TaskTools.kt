// Port of src/mcp/tasks.rs (T441.6): `task_create`, `task_list`, `task_get`, `task_status`, `task_next` and the
// claim/edge tools, the agent-facing side of `rtok task …`. Same `TaskProject` calls as the CLI, answered with the
// JSON its `--json` prints.
package rtok.mcp

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import rtok.config.Config
import rtok.json.StrictJson
import rtok.plugin.Runtime
import rtok.plugin.sdk.ToolDef
import rtok.store.TaskId
import rtok.tasks.NewTask
import rtok.tasks.Status
import rtok.tasks.TASK_JSON
import rtok.tasks.Task
import rtok.tasks.TaskException
import rtok.tasks.TaskProject
import rtok.tasks.block
import rtok.tasks.claim
import rtok.tasks.conflict
import rtok.tasks.release
import rtok.tasks.requireAgent
import rtok.tasks.setParallel
import rtok.tasks.setPriority
import rtok.tasks.taskFilter

object TaskTools {
    private const val MAX_LEVEL = 255L

    private fun def(
        name: String,
        description: String,
        schema: String,
    ) = ToolDef(name, description, WorktreeTools.withRepo(StrictJson.parse(schema).jsonObject))

    val DEFS =
        listOf(
            def(
                "task_create",
                "Create task (next id or under parent).",
                """{"type":"object","properties":{"title":{"type":"string"},"description":{"type":"string"},"parent":{"type":"string"}},"required":["title"]}""",
            ),
            def(
                "task_list",
                "List active tasks (status filters open|in-progress|done|closed; all=true includes finished).",
                """{"type":"object","properties":{"status":{"type":"array","items":{"type":"string"}},"all":{"type":"boolean"},"parent":{"type":"string"}}}""",
            ),
            def(
                "task_get",
                "Get one task with description and subtask ids.",
                """{"type":"object","properties":{"id":{"type":"string"}},"required":["id"]}""",
            ),
            def(
                "task_status",
                "Get or set task status (open|in-progress|done|closed); force bypasses active subtasks; report saves closing note.",
                """{"type":"object","properties":{"id":{"type":"string"},"status":{"type":"string"},"force":{"type":"boolean"},"report":{"type":"string"}},"required":["id"]}""",
            ),
            def(
                "task_next",
                "First claimable unblocked task (leaf first), or null.",
                """{"type":"object","properties":{}}""",
            ),
            def(
                "task_ready",
                "Claimable tasks by priority (0 highest); stale if assignee quiet >30m.",
                """{"type":"object","properties":{}}""",
            ),
            def(
                "task_claim",
                "Claim task (first ready if omitted); GitHub/GitLab writes are last-write-wins, not atomic.",
                """{"type":"object","properties":{"id":{"type":"string"},"agent":{"type":"string","description":"defaults to RTOK_AGENT_ID"}}}""",
            ),
            def(
                "task_release",
                "Release task to open (holder only unless force).",
                """{"type":"object","properties":{"id":{"type":"string"},"agent":{"type":"string"},"force":{"type":"boolean"}},"required":["id"]}""",
            ),
            def(
                "task_dep",
                "Mark id blocked by blocker (cycles refused).",
                """{"type":"object","properties":{"id":{"type":"string"},"blocker":{"type":"string"}},"required":["id","blocker"]}""",
            ),
            def(
                "task_priority",
                "Set priority 0 (highest)..4 (default 2).",
                """{"type":"object","properties":{"id":{"type":"string"},"level":{"type":"integer"}},"required":["id","level"]}""",
            ),
            def(
                "task_conflict",
                "Mark symmetric file-conflict between id and other (remove=true clears).",
                """{"type":"object","properties":{"id":{"type":"string"},"other":{"type":"string"},"remove":{"type":"boolean"}},"required":["id","other"]}""",
            ),
            def(
                "task_parallel",
                "Mark task parallel-safe (on=false clears; default true).",
                """{"type":"object","properties":{"id":{"type":"string"},"on":{"type":"boolean"}},"required":["id"]}""",
            ),
        )

    fun handles(name: String) = name.startsWith("task_")

    private fun arg(
        args: JsonObject,
        key: String,
    ) = Protocol.str(args, key)?.takeIf { it.isNotEmpty() }

    private fun flag(
        args: JsonObject,
        key: String,
        default: Boolean = false,
    ) = Protocol.bool(args, key) ?: default

    private fun id(args: JsonObject) = TaskId.parse(arg(args, "id") ?: fail("`id` is required, e.g. A12"))

    private fun need(
        args: JsonObject,
        key: String,
    ) = arg(args, key) ?: fail("`$key` is required")

    private fun fail(message: String): Nothing = throw TaskException(message)

    private fun Task.json() = TASK_JSON.encodeToJsonElement(this)

    private fun statuses(v: JsonElement?): List<String> =
        when {
            v is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            v is JsonPrimitive && v.isString -> v.content.split(',').map { it.trim() }
            else -> emptyList()
        }

    /** The answer of the task tool [name]. The config is read for the project now: `roots/list` can move the cwd after start. */
    fun call(
        cx: Runtime,
        session: AgentSession,
        name: String,
        args: JsonObject,
    ): String {
        val dir = session.projectDir(args)
        val cfg = Config.loadWith(null, null, dir)
        val store = cx.store
        return TaskProject.open(cfg.tasks, dir).use { project ->
            val out: JsonElement =
                when (name) {
                    "task_create" -> {
                        val title = need(args, "title")
                        project.create(store, NewTask(title, arg(args, "description").orEmpty(), arg(args, "parent")?.let(TaskId::parse))).json()
                    }

                    "task_list" -> {
                        JsonArray(project.adapter.list(taskFilter(statuses(args["status"]), flag(args, "all"), arg(args, "parent"))).map { it.json() })
                    }

                    "task_get" -> {
                        project.show(id(args)).toJson()
                    }

                    "task_status" -> {
                        project.status(store, id(args), arg(args, "status")?.let(Status::parse), flag(args, "force"), arg(args, "report")).json()
                    }

                    "task_next" -> {
                        project.next(store)?.json() ?: JsonNull
                    }

                    "task_ready" -> {
                        JsonArray(project.ready(store).map { it.toJson() })
                    }

                    "task_claim" -> {
                        val agent = requireAgent(store, arg(args, "agent"))
                        project.claim(store, arg(args, "id")?.let(TaskId::parse), agent).toJson()
                    }

                    "task_release" -> {
                        val agent = requireAgent(store, arg(args, "agent"))
                        project.release(store, id(args), agent, flag(args, "force")).json()
                    }

                    else -> {
                        edit(project, name, args)
                    }
                }
            out.toString()
        }
    }

    /** The plan edits that need no store: blockers, conflicts, the parallel mark and priority. */
    private fun edit(
        project: TaskProject,
        name: String,
        args: JsonObject,
    ): JsonElement =
        when (name) {
            "task_dep" -> {
                project.block(id(args), TaskId.parse(need(args, "blocker"))).json()
            }

            "task_conflict" -> {
                project.conflict(id(args), TaskId.parse(need(args, "other")), flag(args, "remove")).json()
            }

            "task_parallel" -> {
                project.setParallel(id(args), flag(args, "on", default = true)).json()
            }

            "task_priority" -> {
                val level = Protocol.long(args, "level")?.takeIf { it >= 0 } ?: fail("level is required, 0 to 4")
                if (level > MAX_LEVEL) fail("level is outside 0–4")
                project.setPriority(id(args), level.toInt()).json()
            }

            else -> {
                fail("unknown tool $name")
            }
        }
}
