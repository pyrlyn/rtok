package rtok.tui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import rtok.support.tmpDir
import rtok.sys.exists
import rtok.sys.removeDirAll
import tessera.snapshot.Snapshot
import tessera.snapshot.SnapshotStore
import tessera.snapshot.assertSnapshot
import tessera.ui.testing.UiTester
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val COLS = 100
private const val ROWS = 24
private const val TICK_MS = 2_000L

class TuiSnapshotTest {
    private fun snap(json: String): JsonObject = Json.parseToJsonElement(json) as JsonObject

    @Test fun overviewScreenMatchesSnapshot() {
        val app =
            TuiApp("overview").also {
                it.snapshot =
                    snap(
                        """{
                            "usage": {
                                "input": 42000,
                                "output": 12300,
                                "cache_read": 31000,
                                "cache_create": 4500,
                                "calls": 18,
                                "ctt": 1200,
                                "turns": [100, 250, 400, 320, 500, 610, 480, 720],
                                "alerts": ["High output growth on turn 8"]
                            }
                        }""",
                    )
            }
        assertScreenSnapshot("overview", app, COLS, ROWS)
    }

    @Test fun pluginsScreenMatchesSnapshot() {
        val app =
            TuiApp("plugins").also {
                it.snapshot =
                    snap(
                        """{
                            "plugins": [
                                {
                                    "id": "git",
                                    "title": "Git",
                                    "enabled": true,
                                    "saves_tokens": true,
                                    "surfaces": ["hook"],
                                    "stats": {"rows": 3, "est_before": 2000, "est_after": 500},
                                    "summary": "Compact git output"
                                },
                                {
                                    "id": "read",
                                    "title": "Read",
                                    "enabled": false,
                                    "saves_tokens": true,
                                    "surfaces": ["mcp"],
                                    "stats": {"rows": 1, "est_before": 1000, "est_after": 400},
                                    "summary": "Outline-first reads"
                                }
                            ]
                        }""",
                    )
            }
        assertScreenSnapshot("plugins", app, COLS, ROWS)
    }

    @Test fun callsScreenMatchesSnapshot() {
        val app =
            TuiApp("calls").also {
                it.snapshot =
                    snap(
                        """{
                            "calls": [
                                {"id": 7, "name": "Bash", "ok": true, "ts": 1700000000, "est_before": 1200, "est_after": 300},
                                {"id": 8, "name": "Read", "ok": false, "ts": 1700000060, "est_before": 800, "est_after": 800}
                            ],
                            "ref_ids": {"7": "abc123"}
                        }""",
                    )
            }
        assertScreenSnapshot("calls", app, COLS, ROWS)
    }

    @Test fun tasksScreenMatchesSnapshot() {
        val app =
            TuiApp("tasks").also {
                it.snapshot = snap("""{"tasks":{"state":"ready","text":"R1  open  Ship the board\nR2  done  Link Tessera\n","board":null}}""")
            }
        assertScreenSnapshot("tasks", app, COLS, ROWS)
    }

    @Test fun configFilterTypingScreenMatchesSnapshot() {
        val app =
            TuiApp("config").also {
                it.snapshot = snap("""{"config":"[proxy]\nport = 8787\nmode = \"compress\"\n[tui]\ntab = \"calls\""}""")
            }
        val dashboard = Dashboard(app, TICK_MS, { "00:00:00" }) {}
        val ui = UiTester(COLS, ROWS) { with(dashboard) { show() } }
        ui.press("/")
        ui.type("proxy")
        ui.assertSnapshot("tui/config-filter")
    }

    @Test fun aChangedScreenFailsWithRowDiffAndDiffSvg() {
        val root = tmpDir("tessera-snap-diff")
        try {
            val expectedDir = "$root/expected"
            val failureDir = "$root/actual"
            val writer = SnapshotStore(directory = expectedDir, failureDirectory = failureDir, update = true)
            val checker = SnapshotStore(directory = expectedDir, failureDirectory = failureDir, update = false)

            val first = TuiApp("tasks").also { it.snapshot = snap("""{"tasks":{"state":"ready","text":"R1  open  Alpha\n","board":null}}""") }
            val second = TuiApp("tasks").also { it.snapshot = snap("""{"tasks":{"state":"ready","text":"R1  done  Beta\n","board":null}}""") }

            writer.assertMatches("tui/changed", Snapshot(screenBuffer(first, COLS, ROWS)))
            val err = assertFailsWith<AssertionError> { checker.assertMatches("tui/changed", Snapshot(screenBuffer(second, COLS, ROWS))) }
            val msg = err.message.orEmpty()
            assertTrue("Expected:" in msg && "Actual:" in msg && "Picture:" in msg, msg)
            assertTrue("Alpha" in msg && "Beta" in msg, msg)
            assertTrue(exists("$failureDir/tui/changed.actual.snap"))
            assertTrue(exists("$failureDir/tui/changed.diff.svg"))
        } finally {
            removeDirAll(root)
        }
    }
}
