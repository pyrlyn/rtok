package rtok.sys

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    @Test
    fun removeFileRemovesDirectorySymlinkWithoutDeletingTarget() {
        val root = createTempDir("rtok-win-rmdir-link-")
        try {
            val target = join(root, "target")
            val link = join(root, "link")
            val keep = join(target, "keep.txt")
            createDirAll(target)
            writeString(keep, "ok")
            symlink(target, link)
            removeFile(link)
            assertFalse(exists(link))
            assertTrue(exists(keep))
        } finally {
            removeDirAll(root)
        }
    }

    @Test
    fun readDirThrowsForMissingPathAndRegularFile() {
        val root = createTempDir("rtok-win-readdir-")
        try {
            val missing = join(root, "missing")
            val file = join(root, "file.txt")
            writeString(file, "x")
            assertEquals(IoException.Kind.NotFound, assertFailsWith<IoException> { readDir(missing) }.kind)
            assertEquals(IoException.Kind.Other, assertFailsWith<IoException> { readDir(file) }.kind)
        } finally {
            removeDirAll(root)
        }
    }
}
