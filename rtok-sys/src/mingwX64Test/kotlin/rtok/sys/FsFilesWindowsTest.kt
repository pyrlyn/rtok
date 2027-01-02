package rtok.sys

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FsFilesWindowsTest {
    /** Callers such as `ProjectRoot.find` catch [IoException] when `.git` is a directory, as on POSIX. */
    @Test
    fun readingADirectoryThrowsAnIoException() {
        val e = assertFailsWith<IoException> { readToString("C:\\Windows") }
        assertEquals(IoException.Kind.Other, e.kind)
    }

    @Test
    fun parentPreservesSeparators() {
        assertEquals("/home/me/rtok", parent("/home/me/rtok/src"))
        assertEquals("C:/a", parent("C:/a/b"))
        assertEquals("C:\\a", parent("C:\\a\\b"))
        assertEquals("C:\\tmp/dir", parent("C:\\tmp/dir/file"))
        assertEquals("/", parent("/src"))
        assertEquals("\\", parent("\\src"))
        assertEquals("a", parent("a/b"))
        assertEquals("a", parent("a\\b"))
        assertNull(parent("/"))
        assertNull(parent("C:\\"))
        assertNull(parent("C:/"))
        assertNull(parent("file.txt"))
        assertNull(parent(""))
    }
}
