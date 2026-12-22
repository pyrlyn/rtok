// Port of src/plugins/memory/export.rs and import.rs tests.
package rtok.plugins.memory

import kotlinx.serialization.json.*
import rtok.plugin.Runtime
import rtok.plugins.memory.Import.Report
import rtok.store.*
import rtok.support.diskConfig
import rtok.sys.*
import kotlin.test.*

private fun export(
    c: rtok.config.Config,
    project: String?,
): Pair<UInt, String> {
    val sb = StringBuilder()
    return Export.run(c, project) { sb.append(it) } to sb.toString()
}

class ExportTest {
    @Test fun exportRoundTripsThroughImportWithoutCheckpoints() {
        val (a, dirA) = diskConfig("export-a")
        Runtime.open(a, "seed").use { cx ->
            for ((k, t, b) in listOf(Triple("decision", "auth", "jwt"), Triple("bug", "cache", "stale key"), Triple("note", "walrus", "journal"))) cx.store.insertNote("p", k, t, b)
            cx.store.insertNote("rtok", "checkpoint:s1", "compact", "checkpoint\n")
        }
        val (n, text) = export(a, null)
        assertEquals(3u, n)
        assertEquals(3, text.lines().count { it.isNotEmpty() })
        val v = Json.parseToJsonElement(text.lines().first()).jsonObject
        assertNotNull(v["id"])
        assertNotNull(v["ts"])
        assertEquals("decision", v["kind"]!!.jsonPrimitive.content)
        assertFalse("checkpoint" in text)
        assertEquals(0u, export(a, "q").first)
        val (b, dirB) = diskConfig("export-b")
        val f = "$dirB/n.jsonl"
        writeString(f, text)
        assertEquals(3u to 0u, Import.run(b, f, false).let { it.inserted to it.skipped })
        assertEquals(0u to 3u, Import.run(b, f, false).let { it.inserted to it.skipped })
        removeDirAll(dirA)
        removeDirAll(dirB)
    }

    @Test fun exportRoundTripsTombstoneAndPin() {
        val (a, dirA) = diskConfig("export-tombstone")
        val (retired, pinned) =
            Runtime.open(a, "seed").use { cx ->
                cx.store.insertNote("p", "note", "live", "still here")
                val r = cx.store.insertNote("p", "note", "gone", "body kept")
                cx.store.retireNote(r, null)
                val p = cx.store.insertNote("p", "note", "pinned", "first in recall")
                cx.store.setNotePinned(p, true)
                r to p
            }
        val (n, text) = export(a, null)
        assertEquals(3u, n)
        val (b, dirB) = diskConfig("export-tombstone-b")
        val f = "$dirB/n.jsonl"
        writeString(f, text)
        assertEquals(3u to 0u, Import.run(b, f, false).let { it.inserted to it.skipped })
        Runtime.open(b, "verify").use { cx ->
            val rr = cx.store.noteRow(retired)!!
            assertNotNull(rr.retired)
            assertEquals("body kept", rr.body)
            assertTrue(cx.store.noteRow(pinned)!!.isPinned())
            val recall = cx.store.listNoteTitles("p", 5u)
            assertEquals(pinned, recall.first().first)
            assertTrue(recall.none { it.first == retired })
        }
        removeDirAll(dirA)
        removeDirAll(dirB)
    }

    @Test fun checkpointRowIsAbsentFromExportFile() {
        val (c, dir) = diskConfig("export-checkpoint")
        Runtime.open(c, "seed").use { cx ->
            cx.store.insertNote("p", "note", "keep", "yes")
            cx.store.insertNote("p", "checkpoint:s1", "compact", "no")
            cx.store.insertNote("p", "session:s1", "handoff", "no")
        }
        val (n, text) = export(c, null)
        assertEquals(1u, n)
        assertFalse("checkpoint" in text)
        assertFalse("session:" in text)
        removeDirAll(dir)
    }
}

private fun fifty() = (0 until 50).joinToString("\n") { """{"kind":"note","title":"t$it","body":"body-$it"}""" } + "\n"

class ImportTest {
    @Test fun anUnreadableFileIsAnErrorNamingThePath() {
        val (c, dir) = diskConfig("unreadable")
        for (p in listOf("$dir/missing.jsonl", dir)) assertTrue(assertFails { Import.run(c, p, false) }.message!!.startsWith(p))
        writeString("$dir/empty.jsonl", "")
        assertEquals(Report(), Import.run(c, "$dir/empty.jsonl", false))
        removeDirAll(dir)
    }

    @Test fun fiftyThenReimportThenMalformedExitsOk() {
        val (c, dir) = diskConfig("fifty")
        val p = "$dir/n.jsonl"
        writeString(p, fifty())
        assertEquals(Report(50u, 0u, 0u), Import.run(c, p, false))
        assertEquals(Report(0u, 50u, 0u), Import.run(c, p, false))
        writeString(p, fifty() + "not json\n")
        assertEquals(Report(0u, 50u, 1u), Import.run(c, p, false))
        removeDirAll(dir)
    }

    @Test fun aLineWhoseKeyExistsLocallyWithADifferentBodyIsSkipped() {
        val (c, dir) = diskConfig("key-collision")
        Runtime.open(c, "seed").use { it.store.insertNote("p", "note", "t", "local body") }
        val p = "$dir/n.jsonl"
        writeString(p, """{"kind":"note","title":"t","body":"import body","project":"p"}""" + "\n")
        val dry = Import.run(c, p, true)
        assertEquals(Report(0u, 1u, 0u), dry)
        assertEquals(dry, Import.run(c, p, false))
        Runtime.open(c, "verify").use { assertEquals(listOf(ListedNote("p", "note", "t", "local body")), it.store.listNotes("p", true)) }
        removeDirAll(dir)
    }

    @Test fun aSkippedTopicDoesNotReserveItsBodyForALaterFreeTopic() {
        val a = """{"kind":"note","title":"A","body":"new","project":"p"}"""
        val b = """{"kind":"note","title":"B","body":"new","project":"p"}"""
        for ((name, lines) in listOf("ab" to listOf(a, b), "ba" to listOf(b, a))) {
            for (dry in listOf(true, false)) {
                val (c, dir) = diskConfig("skip-reserve-$name-$dry")
                Runtime.open(c, "seed").use { it.store.insertNote("p", "note", "A", "old") }
                val p = "$dir/n.jsonl"
                writeString(p, lines.joinToString("\n") + "\n")
                assertEquals(Report(1u, 1u, 0u), Import.run(c, p, dry), "$name dry=$dry")
                if (!dry) {
                    Runtime.open(c, "verify").use {
                        assertEquals(
                            listOf("A" to "old", "B" to "new"),
                            it.store
                                .listNotes("p", true)
                                .sortedBy { r -> r.title }
                                .map { r -> r.title to r.body },
                        )
                    }
                    assertEquals(0u, Import.run(c, p, false).inserted)
                }
                removeDirAll(dir)
            }
        }
    }

    @Test fun aNoteWhoseIdIsTakenByAnotherNoteIsImportedUnderAFreshId() {
        val (c, dir) = diskConfig("id-collision")
        Runtime.open(c, "seed").use { cx ->
            assertEquals(1, cx.store.insertNote("q", "note", "local", "mine"))
            assertEquals(2, cx.store.insertNote("q", "checkpoint:s1", "compact", "state"))
        }
        val p = "$dir/n.jsonl"
        val lines = (1..3).map { """{"id":$it,"ts":100$it,"kind":"note","title":"t$it","body":"b$it","project":"p","pinned":${it % 2}}""" }
        writeString(p, lines.joinToString("\n") + "\n")
        val all = lines.size.toUInt()
        assertEquals(Report(inserted = all), Import.run(c, p, true))
        assertEquals(Report(inserted = all), Import.run(c, p, false))
        assertEquals(Report(skipped = all), Import.run(c, p, false))
        Runtime.open(c, "verify").use { cx ->
            val rows = cx.store.listExportNotes("p").map { "${it.title} ${it.body} ts=${it.ts} pinned=${it.pinned}" }
            assertEquals(listOf("t1 b1 ts=1001 pinned=1", "t2 b2 ts=1002 pinned=0", "t3 b3 ts=1003 pinned=1"), rows)
            assertEquals("mine", cx.store.getNoteBody(1))
            assertEquals("state", cx.store.getNoteBody(2))
        }
        removeDirAll(dir)
    }

    @Test fun supersededByFollowsTheReplacingNoteToItsIdHere() {
        val (c, dir) = diskConfig("superseded-remap")
        Runtime.open(c, "seed").use { cx ->
            cx.store.insertNote("q", "note", "local", "mine")
            cx.store.insertNote("p", "note", "known", "already here")
        }
        val p = "$dir/n.jsonl"
        writeString(
            p,
            """
            {"id":1,"kind":"note","title":"old","body":"v1","project":"p","retired":5,"superseded_by":2}
            {"id":2,"kind":"note","title":"new","body":"v2","project":"p"}
            {"id":7,"kind":"note","title":"dup","body":"v3","project":"p","retired":5,"superseded_by":8}
            {"id":8,"kind":"note","title":"known","body":"other text","project":"p"}
            {"id":9,"kind":"note","title":"lost","body":"v4","project":"p","retired":5,"superseded_by":1000}
            """.trimIndent() + "\n",
        )
        assertEquals("inserted 4  skipped 1  malformed 0", Import.run(c, p, false).toString())
        Runtime.open(c, "verify").use { cx ->
            val rows = cx.store.listExportNotes("p").associateBy { it.title }
            assertEquals(rows.getValue("new").id, rows.getValue("old").supersededBy)
            assertEquals(rows.getValue("known").id, rows.getValue("dup").supersededBy)
            assertNull(rows.getValue("lost").supersededBy)
            assertNotNull(rows.getValue("lost").retired)
        }
        removeDirAll(dir)
    }

    @Test fun oldFourFieldLineStillImports() {
        val (c, dir) = diskConfig("legacy-import")
        val p = "$dir/n.jsonl"
        writeString(p, """{"kind":"note","title":"legacy","body":"from old export","project":"p"}""" + "\n")
        assertEquals(Report(1u, 0u, 0u), Import.run(c, p, false))
        Runtime.open(c, "verify").use {
            val rows = it.store.listNotes("p", false)
            assertEquals(1, rows.size)
            assertEquals("from old export", rows[0].body)
        }
        removeDirAll(dir)
    }

    @Test fun privateTagsAreStrippedBeforeInsert() {
        val (c, dir) = diskConfig("strip-import")
        val p = "$dir/n.jsonl"
        writeString(p, "{\"kind\":\"note\",\"title\":\"topic\",\"body\":\"key <private>sk-test</private> ok\"}\n{\"kind\":\"note\",\"title\":\"   \",\"body\":\"kept\"}\n")
        assertEquals(Report(1u, 1u, 0u), Import.run(c, p, false))
        Runtime.open(c, "verify").use {
            val rows = it.store.listNotes(null, false)
            assertEquals(1, rows.size)
            assertEquals("topic", rows[0].title)
            assertEquals("key [REDACTED] ok", rows[0].body)
        }
        removeDirAll(dir)
    }
}
