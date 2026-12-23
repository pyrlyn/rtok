@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys.win32

import rtok.sys.*
import rtok.sys.winfs.rtok_win_apply_sddl
import kotlin.test.*

class WindowsFsSecurityTest {
    @Test
    fun privateDirAndFileHaveProtectedOwnerOnlyAcl() {
        val base = join(tempDir(), "rtok-acl-${pid()}-тест")
        removeDirAll(base)
        try {
            val priv = join(base, "private")
            createPrivateDir(priv)
            assertTrue(isOwnerOnly(priv), "created private directory must have protected owner-only DACL")
            val secret = join(priv, "секрет.txt")
            writePrivateFile(secret, "top-secret".encodeToByteArray())
            assertTrue(isOwnerOnly(secret), "created private file must have protected owner-only DACL")
            assertEquals("top-secret", readToString(secret))
            // Loosen ACL by granting Everyone read access, then verify restrictPrivateFile tightens it back.
            assertEquals(0u, rtok_win_apply_sddl(secret, "D:P(A;;FA;;;OW)(A;;FR;;;WD)"))
            assertFalse(isOwnerOnly(secret), "world-readable file must not report owner-only")
            restrictPrivateFile(secret)
            assertTrue(isOwnerOnly(secret), "restrictPrivateFile must restore protected owner-only DACL")
            // Atomic replacement preserves content and cleans up temp.
            val tmp = join(priv, "tmp-replace")
            writePrivateFile(tmp, "updated".encodeToByteArray())
            replaceFileAtomic(tmp, secret)
            assertFalse(exists(tmp))
            assertEquals("updated", readToString(secret))
            assertTrue(isOwnerOnly(secret))
            // Hard link works and replacement leaves link intact.
            val link = join(priv, "hardlink.txt")
            createHardLink(secret, link)
            assertEquals("updated", readToString(link))
            // Symlink must be refused by restrictPrivateFile and removed without deleting target by removeDirAll.
            val sym = join(priv, "sym.txt")
            symlink(secret, sym)
            assertFailsWith<IoException> { restrictPrivateFile(sym) }
            assertFalse(isOwnerOnly(sym))
            val sub = join(base, "sub")
            createDirAll(sub)
            val subSym = join(sub, "dirlink")
            symlink(priv, subSym)
            removeDirAll(sub)
            assertTrue(exists(secret), "removeDirAll must not traverse directory symlink into target")
        } finally {
            removeDirAll(base)
        }
    }
}
