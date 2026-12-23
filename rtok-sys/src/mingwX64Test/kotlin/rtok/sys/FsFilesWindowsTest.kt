package rtok.sys

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FsFilesWindowsTest {
    /** Callers such as `ProjectRoot.find` catch [IoException] when `.git` is a directory, as on POSIX. */
    @Test
    fun readingADirectoryThrowsAnIoException() {
        val e = assertFailsWith<IoException> { readToString("C:\\Windows") }
        assertEquals(IoException.Kind.Other, e.kind)
    }
}
