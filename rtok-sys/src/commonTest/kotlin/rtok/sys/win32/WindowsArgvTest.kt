package rtok.sys.win32

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class WindowsArgvTest {
    @Test
    fun keepsProgramAndArgumentBoundaries() {
        assertEquals(
            "\"C:\\Program Files\\rtok.exe\" \"\" \"two words\" \"with\ttab\" \"😀\"",
            windowsProcessCommandLine("C:\\Program Files\\rtok.exe", listOf("", "two words", "with\ttab", "😀")),
        )
        assertEquals("\"rtok.exe\"", windowsProcessCommandLine("rtok.exe", emptyList()))
    }

    @Test
    fun quotesAndBackslashesFollowCArgvRules() {
        assertEquals(
            "\"rtok.exe\" \"a\\b\" \"a\\\\\\\"b\" \"a\\\\\"",
            windowsProcessCommandLine("rtok.exe", listOf("a\\b", "a\\\"b", "a\\")),
        )
    }

    /** cmd.exe reads its command itself: C-style quoting would make it look for a program named `(echo a) 2>&1`. */
    @Test
    fun cmdGetsItsCommandAsWritten() {
        assertEquals(
            "\"C:\\Windows\\System32\\cmd.exe\" /D /s /c \"(echo \"a b\") 2>&1\"",
            windowsProcessCommandLine("C:\\Windows\\System32\\cmd.exe", listOf("/D", "/C", "(echo \"a b\") 2>&1")),
        )
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("cmd.exe", listOf("/c", "a\u0000b")) }
    }

    @Test
    fun batchFilesRefuseWhatCmdWouldInterpret() {
        for (bad in listOf("a\"&calc", "%PATH%", "a\nb")) {
            assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("C:\\npx.CMD", listOf(bad)) }
            assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("C:\\npx.bat", listOf(bad)) }
            windowsProcessCommandLine("C:\\npx.exe", listOf(bad))
        }
        assertEquals(
            "cmd.exe /d /e:ON /v:OFF /c \"\"C:\\with space\\npx.cmd\" \"a & b\" \"c\"\"",
            windowsProcessCommandLine("C:\\with space\\npx.cmd", listOf("a & b", "c")),
        )
    }

    @Test
    fun rejectsNulInvalidProgramAndOverlongInput() {
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("", emptyList()) }
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("bad\".exe", emptyList()) }
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("bad\u0000.exe", emptyList()) }
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("rtok.exe", listOf("a\u0000b")) }
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("rtok.exe", listOf("a".repeat(32_767))) }
    }

    @Test
    fun reservesTheTerminatingNulAtTheUtf16Boundary() {
        val exe = "rtok.exe"
        val overhead = windowsProcessCommandLine(exe, listOf("")).length
        val capacity = 32_766 - overhead
        val nonBmp = "😀"
        assertEquals(2, nonBmp.length)
        val fits = "a".repeat(capacity - nonBmp.length) + nonBmp
        assertEquals(32_766, windowsProcessCommandLine(exe, listOf(fits)).length)
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine(exe, listOf(fits + "a")) }
    }
}
