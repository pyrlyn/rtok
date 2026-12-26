package rtok.sys

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CommandPathTest {
    @Test fun windowsKeepsDriveLettersAndFindsAnExtension() {
        val path = """C:\Tools;"D:\Program Files\Lang";E:/sdk/"""
        val bins = setOf("""D:\Program Files\Lang\clangd.EXE""", "E:/sdk/clangd.EXE")
        assertEquals("""D:\Program Files\Lang\clangd.EXE""", commandLocationOnPath("clangd", path, true, ".EXE", accepts = bins::contains))
        assertNull(commandLocationOnPath("clangd", path, true, ".BAT", accepts = bins::contains))
        assertNull(commandLocationOnPath("""D:\Program Files\Lang\clangd.EXE""", path, true) { true })
    }

    @Test fun posixIgnoresEmptyAndExcludedDirectoriesAndDoesNotAppendExtensions() {
        assertEquals("/ok/tool", commandLocationOnPath("tool", ":/ignored:/ok/", false, ".EXE", { it != "/ignored" }) { true })
        assertNull(commandLocationOnPath("tool", "/ok", false, ".EXE") { it == "/ok/tool.EXE" })
        assertNull(commandLocationOnPath("./tool", "/ok", false) { true })
    }
}
