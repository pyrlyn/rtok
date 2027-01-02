package rtok.sys.win32

import rtok.sys.isAbsPath
import rtok.sys.isRootComponent
import kotlin.test.*

class WindowsPathSyntaxTest {
    @Test
    fun absAndRootHelpers() {
        assertTrue(isAbsPath("/a/b"))
        assertFalse(isAbsPath("rel/path"))
        assertTrue(isRootComponent("/"))
        assertTrue(isRootComponent("C:/"))
        assertFalse(isRootComponent("src"))
    }

    @Test
    fun rootBoundaries() {
        assertNull(windowsParent("C:\\"))
        assertEquals("C:\\", windowsParent("C:/folder/"))
        assertEquals("C:\\folder", windowsParent("C:\\folder\\child"))
        assertNull(windowsParent("\\\\server\\share"))
        assertNull(windowsParent("\\\\server\\share\\"))
        assertEquals("\\\\server\\share\\", windowsParent("\\\\server\\share\\folder"))
        assertEquals("\\\\?\\UNC\\server\\share\\", windowsParent("\\\\?\\UNC\\server\\share\\folder"))
        assertFailsWith<IllegalArgumentException> { windowsParent("C:folder") }
        assertFailsWith<IllegalArgumentException> { windowsParent("\\\\server") }
        assertFailsWith<IllegalArgumentException> { windowsParent("\\\\.\\PhysicalDrive0") }
    }
}
