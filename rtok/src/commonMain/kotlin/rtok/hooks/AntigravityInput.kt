// Antigravity CLI and Desktop camelCase protojson hook input adapter (`hooks.json`).
package rtok.hooks

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import rtok.canonicalToolName

private val ANTIGRAVITY_ARG_ALIASES: Map<String, List<Pair<String, List<String>>>> =
    mapOf(
        "Bash" to listOf("command" to listOf("CommandLine")),
        "Read" to listOf("file_path" to listOf("Path", "AbsolutePath")),
        "Edit" to listOf("file_path" to listOf("Path", "TargetFile")),
        "Write" to listOf("file_path" to listOf("Path", "TargetFile")),
        "Grep" to listOf("pattern" to listOf("Query"), "path" to listOf("SearchPath")),
        "Glob" to listOf("pattern" to listOf("Pattern"), "path" to listOf("SearchDirectory")),
    )

/** Adapt Antigravity CLI and Desktop camelCase protojson payloads (`hooks.json`) to Claude's shape. */
fun HookInput.adaptAntigravity(event: String) {
    takeTranscriptPathAlias()
    if (sessionId.isEmpty()) liftString("conversationId")?.let { sessionId = it } else extra.remove("conversationId")
    val rawEvent = liftString("hookEventName")?.takeIf { it.isNotEmpty() } ?: hookEventName.ifEmpty { event }
    if (cwd == null) cwd = firstWorkspacePath(extra["workspacePaths"])
    val invNum = (extra["invocationNum"] as? JsonPrimitive)?.longOrNull
    if (toolName == null) applyAntigravityToolCall(extra.remove("toolCall") as? JsonObject)
    hookEventName = antigravityEvent(rawEvent, invNum)
    if (hookEventName == "UserPromptSubmit" && prompt == null) {
        prompt = extra["lastUserInput"].asString()?.takeIf { it.isNotEmpty() }
    }
    if (hookEventName == "PostToolUse" && toolResponse == null) {
        // Antigravity omits tool output from PostToolUse stdin; empty string lets mutators clear caches without archiving fake bodies.
        toolResponse = JsonPrimitive("")
    }
}

private fun HookInput.liftString(key: String): String? = extra.remove(key).asString()

private fun HookInput.applyAntigravityToolCall(call: JsonObject?) {
    call ?: return
    call["name"].asString()?.let { name ->
        val canon = canonicalToolName(name)
        toolName = canon
        toolInput = antigravityArgs(canon, call["args"] ?: JsonObject(emptyMap()))
    }
    if (toolUseId == null) toolUseId = call["id"].asString()
}

private fun JsonElement?.asString(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** Gate `PreInvocation` turn-level context injection on `invocationNum == 0` so tool rounds never repeat it. */
private fun antigravityEvent(
    n: String,
    invocationNum: Long?,
) = when (n) {
    "PreToolUse", "PostToolUse", "SessionStart", "Stop" -> n
    "PreInvocation" -> if (invocationNum == null || invocationNum == 0L) "UserPromptSubmit" else "Noop"
    else -> "Noop"
}

private fun firstWorkspacePath(el: JsonElement?): String? = (el as? JsonArray)?.firstNotNullOfOrNull { it.asString()?.trim()?.takeIf { p -> p.isNotEmpty() } }

/** Map Antigravity PascalCase tool arguments (`CommandLine`, `Path`, `AbsolutePath`, `StartLine`/`EndLine`, …) to Claude keys. */
private fun antigravityArgs(
    tool: String,
    args: JsonElement,
): JsonElement {
    val o = args as? JsonObject ?: return args
    val m = LinkedHashMap(o)
    for ((target, sources) in ANTIGRAVITY_ARG_ALIASES[tool].orEmpty()) {
        if (target !in m) sources.firstNotNullOfOrNull { o[it] }?.let { m[target] = it }
    }
    if (tool == "Read") addReadLineRange(o, m)
    return JsonObject(m)
}

private fun addReadLineRange(
    o: JsonObject,
    m: MutableMap<String, JsonElement>,
) {
    val start = (o["StartLine"] as? JsonPrimitive)?.longOrNull ?: return
    val end = (o["EndLine"] as? JsonPrimitive)?.longOrNull
    if ("offset" !in m) m["offset"] = JsonPrimitive(start)
    if ("limit" !in m && end != null && end >= start) m["limit"] = JsonPrimitive(end - start + 1)
}
