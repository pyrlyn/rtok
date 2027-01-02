// Port of the src/hooks/mod.rs tests: host output shapers, session/slow helpers, budget cap, and
// dispatch with agent message push (T288).
package rtok.hooks

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import rtok.config.Config
import rtok.config.envVar
import rtok.mcp.AgentTools
import rtok.plugin.Runtime
import rtok.plugin.sdk.Class
import rtok.store.addPendingWorktree
import rtok.store.inbox
import rtok.store.kvSet
import rtok.store.logsAfter
import rtok.store.mainAgent
import rtok.store.measurementCount
import rtok.store.openWorktreeClaims
import rtok.store.pendingWorktrees
import rtok.store.recentHookInputs
import rtok.store.registerAgent
import rtok.store.sendMessage
import rtok.store.undelivered
import rtok.sys.tempDir
import kotlin.test.*

/** Two hundred lines is the size WrapTest already shows is past the `[mcp]` rule. */
private const val MCP_RESULT_LINES = 200

class DispatchTest {
    init {
        rtok.support.installDb()
    }

    private fun json(b: ByteArray): JsonElement = Json.parseToJsonElement(b.decodeToString())

    private fun j(s: String): JsonElement = Json.parseToJsonElement(s)

    private val fixtures = "${envVar("RTOK_FIXTURES")}/hooks"

    private fun fixture(name: String) = rtok.sys.readToString("$fixtures/$name")

    @Test fun aDeferredSessionEndKeepsTheHost() {
        val c = Config()
        assertEquals(listOf("hook", "SessionEnd", "--host", "cursor"), deferredArgs(c.copy(hook = c.hook.copy(host = "cursor"))))
    }

    @Test fun copilotOutputShapesPrePostBlockAndEmpty() {
        assertEquals(j("{}"), json(copilotOutput(HookOutput())))
        assertEquals(
            j("""{"permissionDecision":"allow","permissionDecisionReason":"rtok","modifiedArgs":{"command":"rtok cmd -- git status"}}"""),
            json(copilotOutput(preOut("allow", "rtok", j("""{"command":"rtok cmd -- git status"}""")))),
        )
        assertEquals(j("""{"additionalContext":"ctx"}"""), json(copilotOutput(postOut("ctx"))))
        assertEquals(j("""{"permissionDecision":"deny","permissionDecisionReason":"guard"}"""), json(copilotOutput(HookOutput(decision = "block", reason = "guard"))))
    }

    @Test fun shapersEmitSortedKeysLikeSerdeJson() {
        assertEquals(
            """{"additionalContext":"c","modifiedArgs":{"a":1,"b":2},"permissionDecision":"allow"}""",
            copilotOutput(HookOutput(hookSpecificOutput = HookSpecificOutput("PreToolUse", "allow", null, j("""{"b":2,"a":1}"""), "c"))).decodeToString(),
        )
    }

    @Test fun geminiOutputShapesDenyRewriteContextAndEmpty() {
        assertEquals(j("{}"), json(geminiOutput(HookOutput(), "PreToolUse")))
        assertEquals(j("""{"decision":"deny","reason":"dup"}"""), json(geminiOutput(preOut("deny", "dup", null), "PreToolUse")))
        assertEquals(
            j("""{"hookSpecificOutput":{"tool_input":{"command":"rtok cmd -- git status"}}}"""),
            json(geminiOutput(preOut(null, null, j("""{"command":"rtok cmd -- git status"}""")), "PreToolUse")),
        )
        assertEquals(j("""{"hookSpecificOutput":{"additionalContext":"ctx"}}"""), json(geminiOutput(postOut("ctx"), "PostToolUse")))
    }

    @Test fun codewhaleOutputFoldsContextIntoAFullTextReplacementAndEmptyStaysEmpty() {
        assertEquals(j("{}"), json(codewhaleOutput(HookOutput(), "hi")))
        assertEquals(j("""{"text":"hi\n\n[hook context] ctx"}"""), json(codewhaleOutput(postOut("ctx"), "hi")))
        assertEquals(j("""{"text":"ctx"}"""), json(codewhaleOutput(postOut("ctx"), null)))
    }

    @Test fun malformedStdinIsEmptyObject() {
        assertEquals("{}", run("PreToolUse", { "not-json".encodeToByteArray() }, testConfig()).decodeToString())
    }

    @Test fun strictPathThrowsOnMalformedStdin() {
        val cfg = testConfig().let { it.copy(hook = it.hook.copy(failOpen = false)) }
        assertTrue("bad stdin" in assertFailsWith<HookError> { run("PreToolUse", { "not-json".encodeToByteArray() }, cfg) }.message!!)
    }

    @Test fun oversizedStdinFailsOpen() {
        val cfg = testConfig().let { it.copy(core = it.core.copy(hookMaxInputBytes = 4u)) }
        assertEquals("{}", run("PreToolUse", { "{\"a\":1}".encodeToByteArray() }, cfg).decodeToString())
    }

    @Test fun clineOutputShapesOverrideContextBlockAndEmpty() {
        assertEquals(j("{}"), json(clineOutput(HookOutput())))
        assertEquals(
            j("""{"overrideInput":{"commands":["rtok run -- 'git status'"]}}"""),
            json(clineOutput(HookOutput(hookSpecificOutput = HookSpecificOutput("PreToolUse", updatedInput = j("""{"command":"rtok run -- 'git status'"}"""))))),
        )
        assertEquals(j("""{"context":"ctx"}"""), json(clineOutput(postOut("ctx"))))
        assertEquals(j("""{"cancel":true,"errorMessage":"guard"}"""), json(clineOutput(HookOutput(decision = "block", reason = "guard"))))
    }

    @Test fun codebuddyOutputRenamesUpdatedInputAndPassesTheRest() {
        assertEquals(j("{}"), json(codebuddyOutput(HookOutput())))
        val v = json(codebuddyOutput(preOut(null, null, j("""{"command":"rtok run -- ls"}"""))))
        assertEquals(j("""{"hookSpecificOutput":{"hookEventName":"PreToolUse","modifiedInput":{"command":"rtok run -- ls"}}}"""), v)
        val deny = preOut("deny", "guard", null)
        assertEquals(deny.toJson(), json(codebuddyOutput(deny)))
        assertEquals(postOut("ctx").toJson(), json(codebuddyOutput(postOut("ctx"))))
    }

    @Test fun codexOutputAllowsARewriteAndDropsCursorKeys() {
        assertEquals(j("{}"), json(codexOutput(HookOutput())))
        assertEquals(
            j("""{"hookSpecificOutput":{"hookEventName":"PreToolUse","permissionDecision":"allow","permissionDecisionReason":"rtok","updatedInput":{"command":"rtok run -- ls"}}}"""),
            json(codexOutput(preOut(null, "rtok", j("""{"command":"rtok run -- ls"}""")))),
        )
        for (out in listOf(preOut("deny", "guard", null), postOut("ctx"))) assertEquals(out.toJson(), json(codexOutput(out)))
        val mcp = postOut("ctx").let { it.copy(hookSpecificOutput = it.hookSpecificOutput!!.copy(updatedMcpToolOutput = j("""{"content":[]}"""))) }
        assertEquals(postOut("ctx").toJson(), json(codexOutput(mcp)))
    }

    @Test fun cursorOutputEmitsSnakeCaseMcpReplacement() {
        val out = postOut("ctx").let { it.copy(hookSpecificOutput = it.hookSpecificOutput!!.copy(updatedMcpToolOutput = j("""{"content":[]}"""))) }
        assertEquals("""{"additional_context":"ctx","updated_mcp_tool_output":{"content":[]}}""", cursorOutput(out).decodeToString())
        assertEquals(preOut("deny", "x", null).encode(), cursorOutput(preOut("deny", "x", null)).decodeToString())
    }

    @Test fun antigravityOutputShapesStrictProtojson() {
        assertEquals(j("{}"), json(antigravityOutput(HookOutput(), "PreToolUse")))
        assertEquals(
            j("""{"decision":"deny","reason":"duplicate"}"""),
            json(antigravityOutput(preOut("deny", "duplicate", null), "PreToolUse")),
        )
        assertEquals(
            j("""{"decision":"allow","overwrite":{"CommandLine":"rtok run -- 'git status'"}}"""),
            json(antigravityOutput(preOut(null, "wrapped by rtok", j("""{"command":"rtok run -- 'git status'"}""")), "PreToolUse")),
        )
        assertEquals(
            j("""{"injectSteps":[{"systemMessage":{"systemMessage":"rtok agent id: abc"}}]}"""),
            json(antigravityOutput(HookOutput(hookSpecificOutput = HookSpecificOutput("SessionStart", additionalContext = "rtok agent id: abc")), "SessionStart")),
        )
        assertEquals(
            j("""{"injectSteps":[{"systemMessage":{"systemMessage":"recalled note"}}]}"""),
            json(antigravityOutput(HookOutput(hookSpecificOutput = HookSpecificOutput("UserPromptSubmit", additionalContext = "recalled note")), "UserPromptSubmit")),
        )
        assertEquals(j("{}"), json(antigravityOutput(postOut("ignored on post"), "PostToolUse")))
        assertEquals(j("{}"), json(antigravityOutput(postOut("ignored on stop"), "Stop")))
    }

    @Test fun resolveSessionPrefersStdinThenEnv() {
        val env = { _: String -> "env-sess" }
        assertEquals("stdin-sess", resolveSession("stdin-sess", "ANY_KEY", env))
        assertEquals("env-sess", resolveSession("", "ANY_KEY", env))
        assertEquals("padded", resolveSession("", "ANY_KEY") { "  padded  " })
        assertEquals("unknown", resolveSession("", "", env))
        assertEquals("unknown", resolveSession("", "ANY_KEY") { null })
        assertEquals("unknown", resolveSession("", "ANY_KEY") { "   " })
    }

    @Test fun slowNoteFiresOnlyOverBudget() {
        assertNotNull(slowNote(12.0, 10u, "PreToolUse"))
        assertNull(slowNote(9.9, 10u, "PreToolUse"))
        assertNull(slowNote(500.0, 0u, "PreToolUse"))
    }

    @Test fun slowTallyWarnsOncePerIntervalWithCountAndWorst() {
        var (t, due) = slowTally(null, 1000, 12.0, 300u)
        assertEquals(1L to 12.0, due)
        assertEquals("1000 0 0", t)
        slowTally(t, 1100, 40.0, 300u).let {
            t = it.first
            assertNull(it.second)
        }
        slowTally(t, 1200, 25.0, 300u).let {
            t = it.first
            assertNull(it.second)
        }
        slowTally(t, 1300, 11.0, 300u).let {
            assertEquals(3L to 40.0, it.second)
            assertEquals("1300 0 0", it.first)
        }
    }

    @Test fun slowTallyZeroIntervalAndGarbage() {
        val (t, due) = slowTally("1000 0 0", 1000, 12.0, 0u)
        assertEquals(1L to 12.0, due)
        assertEquals(1L to 13.0, slowTally(t, 1000, 13.0, 0u).second)
        assertEquals(1L to 13.0, slowTally("junk", 5, 13.0, 300u).second)
    }

    private fun mem(
        session: String,
        f: (Config) -> Config = { it },
    ) = rtok.support
        .installDb()
        .let { Runtime.inMemory(session) }
        .also { it.config = f(it.config) }

    @Test fun capBudgetMarksDropWhenFirstLineExceeds() =
        mem("cap-first") { it.copy(plugins = it.plugins.copy(inject = it.plugins.inject.copy(budgetTokens = 40u))) }.use { cx ->
            val want = "word ".repeat(400).trimEnd()
            val out = capBudget(cx, want)
            assertTrue(out.isNotEmpty())
            assertTrue("dropped:post_tool:" in out, out)
            assertTrue(cx.estimate(out, Class.Prose) <= 40u, out)
        }

    @Test fun capBudgetGivesBackLinesSoTheMarkerFits() =
        mem("cap-giveback") { it.copy(plugins = it.plugins.copy(inject = it.plugins.inject.copy(budgetTokens = 40u))) }.use { cx ->
            val text = (0 until 200).joinToString("\n") { "l$it" }
            val out = capBudget(cx, text)
            assertTrue(cx.estimate(out, Class.Prose) <= 40u, out)
            val marker = out.substringAfterLast('\n')
            assertTrue(marker.startsWith("dropped:post_tool:"), out)
            assertEquals(rtok.MIN_PREFIX, marker.substringAfterLast("rtok expand ").length, marker)
            assertTrue(text.startsWith(out.substringBeforeLast('\n') + "\n"))
        }

    @Test fun capBudgetKeepsFittingLinesAndNamesTheRest() =
        mem("cap-rest") { it.copy(plugins = it.plugins.copy(inject = it.plugins.inject.copy(budgetTokens = 30u))) }.use { cx ->
            val out = capBudget(cx, "ok\n" + "word ".repeat(400).trimEnd())
            assertTrue(out.startsWith("ok\n"), out)
            assertTrue(cx.estimate(out, Class.Prose) <= 30u, out)
        }

    // ── T288 push ──
    private fun pushFixture(
        name: String,
        session: String,
    ): Triple<ByteArray, HookInput, Pair<Runtime, String>> {
        val v = JsonObject(j(fixture(name)).jsonObject + ("session_id" to JsonPrimitive(session)))
        val stdin = v.toString().encodeToByteArray()
        val input = HookInput.parse(stdin.decodeToString())
        rtok.support.installDb()
        val cx = Runtime.inMemory(session)
        val id = cx.store.registerAgent(cx.hostId!!, cx.session, null, null, null)
        return Triple(stdin, input, cx to id)
    }

    private fun ctx(b: ByteArray): String = (HookOutput.parse(b.decodeToString()).hookSpecificOutput?.additionalContext) ?: ""

    @Test fun oneMessageIsPushedFramedOnPromptAndToolResult() {
        for (f in listOf("user_prompt_submit.json", "post_tool.json")) {
            val (stdin, input, p) = pushFixture(f, "t288-one")
            val (cx, id) = p
            cx.use {
                cx.store.sendMessage(null, id, "hello")
                val frame = rtok.agentMessageFrame(cx.store.undelivered(id)[0])
                val c = ctx(dispatch(stdin, input, cx))
                assertTrue(c.startsWith(frame.trimEnd()), c)
                assertTrue(cx.store.undelivered(id).isEmpty())
            }
        }
    }

    @Test fun anOverBudgetBatchPushesWhatFitsAndCountsTheRestThenDrains() {
        val (stdin, input, p) = pushFixture("user_prompt_submit.json", "t288-batch")
        val (cx, id) = p
        cx.use {
            for (b in listOf("one", "two", "six")) cx.store.sendMessage(null, id, b)
            val f = cx.store.undelivered(id).map { rtok.agentMessageFrame(it) }
            val more = { n: Int -> Push.moreLine(n) }
            cx.config = cx.config.let { c -> c.copy(agents = c.agents.copy(pushBytes = (f[0].encodeToByteArray().size + more(3).encodeToByteArray().size + 1).toUInt())) }
            assertEquals(f[0] + more(2), ctx(dispatch(stdin, input, cx)))
            assertEquals(f[1] + more(1), ctx(dispatch(stdin, input, cx)))
            assertEquals(f[2].trimEnd(), ctx(dispatch(stdin, input, cx)))
            assertEquals("", ctx(dispatch(stdin, input, cx)))
        }
    }

    @Test fun aMessageOverPushBytesIsAnnouncedOnceByTheMoreLine() {
        val (stdin, input, p) = pushFixture("user_prompt_submit.json", "t288-big")
        val (cx, id) = p
        cx.use {
            cx.store.sendMessage(null, id, "hello")
            cx.config = cx.config.let { c -> c.copy(agents = c.agents.copy(pushBytes = 64u)) }
            assertEquals(Push.moreLine(1), ctx(dispatch(stdin, input, cx)))
            assertEquals("{}", dispatch(stdin, input, cx).decodeToString())
            assertEquals(1, cx.store.inbox(id, true, false).size)
        }
    }

    @Test fun anEmptyInboxPrintsNothingAndRecordsNoMeasurement() {
        for (f in listOf("user_prompt_submit.json", "post_tool.json")) {
            val (stdin, input, p) = pushFixture(f, "t288-empty")
            val (cx, _) = p
            cx.use {
                assertEquals("{}", dispatch(stdin, input, cx).decodeToString())
                assertEquals(0, cx.store.measurementCount("inject"))
            }
        }
    }

    @Test fun noPushWhenAgentsAreDisabled() {
        for (f in listOf("user_prompt_submit.json", "post_tool.json")) {
            val (stdin, input, p) = pushFixture(f, "t288-off")
            val (cx, id) = p
            cx.use {
                cx.store.sendMessage(null, id, "hello")
                cx.config = cx.config.let { c -> c.copy(agents = c.agents.copy(enabled = false)) }
                assertEquals("{}", dispatch(stdin, input, cx).decodeToString())
                assertEquals(1, cx.store.undelivered(id).size)
            }
        }
    }

    @Test fun slowHookRunRecordsOneWarnRow() =
        mem("b1e2c3d4-0000-4000-8000-0000000000b1") { it.copy(hook = it.hook.copy(maxMs = 10u)) }.use { cx ->
            noteSlow(cx, "PreToolUse", 50.0)
            val rows = cx.store.logsAfter(0, 10)
            assertEquals(1, rows.size)
            assertEquals("warn", rows[0].level)
            assertTrue("slow" in rows[0].message)
            noteSlow(cx, "PreToolUse", 5.0)
            assertEquals(1, cx.store.logsAfter(0, 10).size)
        }

    @Test fun noteSlowLogsOneRowPerEventPerInterval() =
        mem("b1e2c3d4-0000-4000-8000-0000000000b2") { it.copy(hook = it.hook.copy(maxMs = 10u, slowWarnS = 3600u)) }.use { cx ->
            repeat(10) { noteSlow(cx, "PostToolUse", 50.0) }
            noteSlow(cx, "PreToolUse", 50.0)
            assertEquals(2, cx.store.logsAfter(0, 50).size)
            cx.store.kvSet(slowKey("PostToolUse"), "1 9 50.0")
            noteSlow(cx, "PostToolUse", 70.0)
            val rows = cx.store.logsAfter(0, 50)
            assertEquals(3, rows.size)
            assertTrue("10 calls" in rows[2].message && "worst 70.0 ms" in rows[2].message, rows[2].message)
            cx.config = cx.config.let { it.copy(hook = it.hook.copy(slowWarnS = 0u)) }
            noteSlow(cx, "PostToolUse", 50.0)
            noteSlow(cx, "PostToolUse", 50.0)
            assertEquals(5, cx.store.logsAfter(0, 50).size)
        }

    private fun preTool(
        tool: String,
        session: String,
        input: String = """{"path":"a.kt"}""",
        more: String = "",
    ): Pair<String, ByteArray> {
        rtok.support.installDb()
        val stdin = """{"hook_event_name":"PreToolUse","session_id":"$session","tool_name":"$tool","tool_input":$input$more}""".encodeToByteArray()
        val cx = Runtime.inMemory(session)
        return cx.use {
            cx.store.registerAgent(cx.hostId!!, session, null, null, null)
            val out = dispatch(stdin, HookInput.parse(stdin.decodeToString()), cx)
            cx.store.mainAgent(cx.hostId!!, session).orEmpty() to out
        }
    }

    private fun updated(b: ByteArray) =
        HookOutput
            .parse(b.decodeToString())
            .hookSpecificOutput
            ?.updatedInput
            ?.jsonObject

    @Test fun aCallToAnRtokToolNamesItsSessionsMainAgent() {
        val (main, out) = preTool("mcp__rtok__read", "caller-main")
        val args = updated(out)!!
        assertEquals(main, args[AgentTools.CALLER]?.jsonPrimitive?.content)
        assertEquals("a.kt", args["path"]?.jsonPrimitive?.content)
    }

    @Test fun aModelCannotNameAnotherSessionByWritingTheCallerItself() {
        val (main, out) = preTool("mcp__rtok__read", "caller-forged", """{"${AgentTools.CALLER}":"someone-else"}""")
        assertEquals(main, updated(out)!![AgentTools.CALLER]?.jsonPrimitive?.content)
    }

    @Test fun aSubagentsCallNamesItsMainAgent() {
        val (main, out) = preTool("mcp__rtok__whoami", "caller-sub", "{}", ""","agent_id":"sub-1","agent_type":"Explore"""")
        assertEquals(main, updated(out)!![AgentTools.CALLER]?.jsonPrimitive?.content)
    }

    @Test fun anotherServersToolKeepsItsArguments() {
        assertNull(updated(preTool("mcp__other__read", "caller-other").second))
    }

    @Test fun sessionStartCompletesAPendingWorktree() {
        val dir = rtok.sys.canonicalize(rtok.support.tmpDir("hook-claim"))!!
        try {
            mem("hook-claim").use { cx ->
                val path = rtok.sys.canon(dir)
                cx.cwd = path
                cx.store.addPendingWorktree(path, "t-hook")
                val payload = """{"hook_event_name":"SessionStart","session_id":"hook-claim","cwd":${JsonPrimitive(path)},"source":"startup"}"""
                dispatch(payload.encodeToByteArray(), HookInput.parse(payload), cx)
                assertTrue(cx.store.pendingWorktrees().none { it.first == path }, cx.store.pendingWorktrees().toString())
                assertTrue(cx.store.openWorktreeClaims().any { it.first == path }, cx.store.openWorktreeClaims().toString())
            }
        } finally {
            rtok.sys.removeDirAll(dir)
        }
    }

    @Test fun unlockEndedWorktreeReachesGit() {
        val dir = rtok.support.tmpDir("hook-unlock")
        try {
            val (_, wt) = rtok.support.worktreeLayout(dir)
            val admin =
                rtok.sys
                    .readToString("$wt/.git")
                    .trim()
                    .removePrefix("gitdir:")
                    .trim()
            rtok.sys.writeString("$admin/locked", "Grok / grok-4.7 | t958 | 2026-10-22 | agent aaaa-1\n")
            assertFails { HookLinks.unlockEndedWorktree(wt, "aaaa-1") }
        } finally {
            rtok.sys.removeDirAll(dir)
        }
    }

    @Test fun cursorMcpResultIsShortenedThroughHookLinks() {
        val text = (1..MCP_RESULT_LINES).joinToString("") { "line $it\n" }
        val payload =
            """{"hook_event_name":"PostToolUse","session_id":"hook-mcp","cwd":"/tmp","tool_name":"list","mcp_server_name":"linear","tool_input":{},"tool_response":{"content":[{"type":"text","text":${JsonPrimitive(text)}}]}}"""
        mem("hook-mcp") { it.copy(hook = it.hook.copy(host = "cursor")) }.use { cx ->
            val out = dispatch(payload.encodeToByteArray(), HookInput.parse(payload), cx).decodeToString()
            assertTrue("rtok expand " in out, out)
            assertTrue(out.length < text.length)
        }
        val small =
            """{"hook_event_name":"PostToolUse","session_id":"hook-mcp-small","cwd":"/tmp","tool_name":"list","mcp_server_name":"linear","tool_input":{},"tool_response":{"content":[{"type":"text","text":"hi\n"}]}}"""
        mem("hook-mcp-small") { it.copy(hook = it.hook.copy(host = "cursor")) }.use { cx ->
            val out = dispatch(small.encodeToByteArray(), HookInput.parse(small), cx).decodeToString()
            assertFalse("rtok expand " in out, out)
        }
    }

    @Test fun cursorMcpTextLosesALeadingPleasantry() {
        val polite = "Sure! I'd be happy to help. The issue is closed."
        val payload =
            """{"hook_event_name":"PostToolUse","session_id":"cursor-prose","cwd":"/tmp","tool_name":"list_issues","mcp_server_name":"linear","tool_input":{},"tool_response":{"content":[{"type":"text","text":"$polite"}]}}"""
        mem("cursor-prose") { it.copy(hook = it.hook.copy(host = "cursor")) }.use { cx ->
            val out = dispatch(payload.encodeToByteArray(), HookInput.parse(payload), cx).decodeToString()
            assertTrue("The issue is closed." in out, out)
            assertFalse("I'd be happy" in out, out)
        }
        mem("claude-prose") { it }.use { cx ->
            val out = dispatch(payload.encodeToByteArray(), HookInput.parse(payload), cx).decodeToString()
            assertFalse("updated_mcp_tool_output" in out, out)
        }
    }

    @Test fun agentActivityIsToolPlusShortMainArgument() {
        val input = HookInput.parse("""{"hook_event_name":"PreToolUse","tool_name":"Bash","tool_input":{"command":"${"x".repeat(100)}","description":"d"}}""")
        assertEquals("Bash: " + "x".repeat(60), agentActivity(input))
        assertNull(agentActivity(HookInput.parse("""{"hook_event_name":"Stop"}""")))
    }

    @Test fun commandcodeAdaptedInputIsStoredInCallIo() {
        val dir = rtok.support.tmpDir("hook-cmdcode")
        try {
            val cfg = Config().rebasePaths(dir).let { it.copy(hook = it.hook.copy(host = "commandcode")) }
            val stdin = """{"session_id":"cc-1","tool_name":"shell","tool_input":{"command":"echo hi"}}""".encodeToByteArray()
            dispatchOwnedStrict(stdin, "PreToolUse", cfg) { if (it == "COMMANDCODE_PROJECT_DIR") dir else null }
            rtok.store.Store.open(cfg.core.dbPath).use { store ->
                val saved = store.recentHookInputs("cc-1", 5).single()
                val obj = j(saved).jsonObject
                assertEquals("PreToolUse", obj["hook_event_name"]?.jsonPrimitive?.content)
                assertEquals("Bash", obj["tool_name"]?.jsonPrimitive?.content)
                assertEquals(dir, obj["cwd"]?.jsonPrimitive?.content)
            }
        } finally {
            rtok.sys.removeDirAll(dir)
        }
    }

    @Test fun antigravityDispatchRewritesCommandLineAndInjectsSessionStart() {
        val dir = rtok.support.tmpDir("agy-dispatch")
        try {
            val base = Config().finish(dir)
            val cfg = base.copy(hook = base.hook.copy(host = "antigravity"))
            val startIn = """{"conversationId":"agy-sess-1","cwd":${JsonPrimitive(dir)},"hookEventName":"SessionStart"}""".encodeToByteArray()
            val startOut = json(dispatchOwnedStrict(startIn, "SessionStart", cfg)).jsonObject
            val steps = startOut["injectSteps"] as? kotlinx.serialization.json.JsonArray
            assertNotNull(steps, "$startOut")
            val msg =
                steps[0]
                    .jsonObject["systemMessage"]!!
                    .jsonObject["systemMessage"]!!
                    .jsonPrimitive.content
            assertTrue("rtok agent id:" in msg, msg)

            val preIn =
                """{"conversationId":"agy-sess-1","cwd":${JsonPrimitive(dir)},"hookEventName":"PreToolUse","stepIdx":1,"toolCall":{"id":"t1","name":"run_command","args":{"CommandLine":"ls -la"}}}""".encodeToByteArray()
            val preOut = json(dispatchOwnedStrict(preIn, "PreToolUse", cfg)).jsonObject
            if (rtok.sys.isWindowsHost()) {
                assertEquals(JsonObject(emptyMap()), preOut, "$preOut")
            } else {
                assertEquals("allow", preOut["decision"]?.jsonPrimitive?.content, "$preOut")
                val cmd =
                    preOut["overwrite"]
                        ?.jsonObject
                        ?.get("CommandLine")
                        ?.jsonPrimitive
                        ?.content
                        .orEmpty()
                assertTrue(" run -- " in cmd && "ls -la" in cmd, "$preOut")
            }

            val followUpIn =
                """{"conversationId":"agy-sess-1","cwd":${JsonPrimitive(dir)},"hookEventName":"PreInvocation","invocationNum":1,"lastUserInput":"hello"}""".encodeToByteArray()
            assertEquals("{}", dispatchOwnedStrict(followUpIn, "PreInvocation", cfg).decodeToString())
        } finally {
            rtok.sys.removeDirAll(dir)
        }
    }
}

/** Default config finished under a temp home, so error logs never land in a literal `./~`. */
private fun testConfig(): Config = Config().finish("${tempDir()}/rtok-dispatch-test")
