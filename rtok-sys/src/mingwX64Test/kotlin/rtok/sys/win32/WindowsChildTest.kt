package rtok.sys.win32

import rtok.sys.*
import kotlin.test.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val ECHO_BYTES = 1024 * 1024
private const val JAN_2026 = 1_768_478_400L // 2026-01-15 12:00 UTC
private const val JUL_2026 = 1_784_116_800L // 2026-07-15 12:00 UTC

private const val IDLE_MS = 1_000L // Longer than several polls: an idle watch once re-armed its pending read.
private const val STEP_MS = 500L

class WindowsChildTest {
    private fun PipedChild.readAll(): ByteArray {
        val out = Bytes()
        val until = TimeSource.Monotonic.markNow() + 30.seconds
        while (true) {
            val chunk = read(until) ?: fail("child output timed out after ${out.toByteArray().size} bytes")
            if (chunk.isEmpty()) return out.toByteArray()
            out.write(chunk, chunk.size)
        }
    }

    @Test fun bareNameIsFoundOnPathAndAMissingOneThrows() {
        val child = PipedChild.spawn("cmd", listOf("/d", "/c", "echo", "hello"))
        try {
            assertContains(child.readAll().decodeToString(), "hello")
            assertEquals(0, child.waitExit())
        } finally {
            child.kill()
        }
        assertFailsWith<IoException> { PipedChild.spawn("rtok-no-such-command", emptyList()) }
    }

    /** The command `rtok run` builds: a group with quotes and a redirection. */
    @Test fun cmdRunsAGroupWithQuotesAndARedirection() {
        val child = PipedChild.spawn("cmd", listOf("/D", "/C", "(echo \"a b\" && cd /d \"C:\\Windows\" && cd) 2>&1"))
        try {
            val out = child.readAll().decodeToString()
            assertEquals("\"a b\" \r\nC:\\Windows\r\n", out)
            assertEquals(0, child.waitExit())
        } finally {
            child.kill()
        }
    }

    @Test fun aChildThatWritesWhileWeWriteDoesNotDeadlock() {
        val child = PipedChild.spawn("findstr", listOf("x"))
        try {
            val line = "x".repeat(99) + "\n"
            val body = line.repeat(ECHO_BYTES / line.length).encodeToByteArray()
            assertTrue(child.send(body))
            child.finishInput()
            val got = child.readAll().count { it == 'x'.code.toByte() }
            assertEquals(body.count { it == 'x'.code.toByte() }, got)
        } finally {
            child.kill()
        }
    }

    @Test fun batchFileInADirectoryWithASpaceGetsItsArguments() {
        val dir = join(createTempDir("rtok-child-"), "with space")
        createDirAll(dir)
        try {
            val script = join(dir, "show.cmd")
            // cmd.exe expands %~1 before it looks for operators, so a bare `echo [%~1]` would run what follows the `&`.
            // Delayed expansion happens after parsing and prints the values as they arrived.
            writeString(
                script,
                "@echo off\r\nsetlocal EnableDelayedExpansion\r\n" +
                    "set \"first=%~1\"\r\nset \"second=%~2\"\r\necho [!first!][!second!]\r\n",
            )
            val child = PipedChild.spawn(script, listOf("a & b", "c"))
            try {
                assertContains(child.readAll().decodeToString(), "[a & b][c]")
            } finally {
                child.kill()
            }
        } finally {
            removeDirAll(parent(dir)!!)
        }
    }

    @Test fun watchReportsAChangeAfterAnIdlePeriodAndCloses() {
        val dir = createTempDir("rtok-watch-")
        val watch = watchRecursive(dir)
        try {
            assertNull(watch.next(IDLE_MS))
            for (name in listOf("first.txt", "second.txt")) {
                writeString(join(dir, name), "x")
                val until = TimeSource.Monotonic.markNow() + 10.seconds
                var seen = false
                while (!seen && !until.hasPassedNow()) seen = watch.next(STEP_MS)?.paths?.any { it.endsWith(name) } == true
                assertTrue(seen, "no event for $name")
                assertNull(generateSequence { watch.next(STEP_MS) }.lastOrNull()?.takeIf { it.rescan })
            }
        } finally {
            watch.close()
            removeDirAll(dir)
        }
    }

    @Test fun midnightRoundTripsInBothHalvesOfTheYear() {
        for (epoch in listOf(JAN_2026, JUL_2026)) {
            for (zone in listOf(Zone.system(), Zone.named("UTC")!!)) {
                val day = zone.date(epoch)
                val start = zone.startOf(day)
                assertEquals("00:00:00", zone.hms(start))
                assertEquals(day, zone.date(start))
            }
        }
        assertEquals("2026-07-15 12:00", Zone.named("UTC")!!.minute(JUL_2026))
    }
}
