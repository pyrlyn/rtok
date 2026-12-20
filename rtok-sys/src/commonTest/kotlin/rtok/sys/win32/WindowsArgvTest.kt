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

    @Test
    fun rejectsNulInvalidProgramAndOverlongInput() {
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("", emptyList()) }
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("bad\".exe", emptyList()) }
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("bad\u0000.exe", emptyList()) }
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("rtok.exe", listOf("a\u0000b")) }
        assertFailsWith<IllegalArgumentException> { windowsProcessCommandLine("rtok.exe", listOf("a".repeat(32_767))) }
    }
}
