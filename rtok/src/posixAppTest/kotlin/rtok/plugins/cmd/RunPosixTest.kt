package rtok.plugins.cmd

import rtok.sys.removeDirAll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val RUN_COUNT = 3

class RunPosixTest {
    @Test fun printfTwoLinesExit0NoTrailer() {
        val (c, dir) = cmdConfig("printf")
        assertEquals(0, run(c, listOf("printf", "a\nb\n"), null))
        assertTrue(archived(c).isEmpty())
        val rows = cmdRows(c)
        assertEquals(1, rows.size)
        assertTrue(rows[0].afterBytes <= rows[0].beforeBytes)
        removeDirAll(dir)
    }

    @Test fun threeRunsRecordThreeRows() {
        val (c, dir) = cmdConfig("stats3")
        repeat(RUN_COUNT) { assertEquals(0, run(c, listOf("printf", "a\nb\n"), null)) }
        val rows = cmdRows(c)
        assertEquals(RUN_COUNT, rows.size)
        assertTrue(rows.all { it.beforeBytes >= it.afterBytes })
        removeDirAll(dir)
    }

    @Test fun oneArgCompoundCommandRunsAsOneScript() {
        val (c, dir) = cmdConfig("compound")
        assertEquals(0, run(c, listOf("printf a; printf b"), null))
        assertEquals(2L, cmdRows(c)[0].beforeBytes)
        removeDirAll(dir)
    }
}
