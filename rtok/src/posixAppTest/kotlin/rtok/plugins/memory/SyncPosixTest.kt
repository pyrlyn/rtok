@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.plugins.memory

import kotlinx.cinterop.convert
import rtok.config.Config
import rtok.plugin.Runtime
import rtok.projectName
import rtok.store.insertNote
import rtok.store.kvGet
import rtok.support.diskConfig
import rtok.sys.cwd
import rtok.sys.isDir
import rtok.sys.listDir
import rtok.sys.readBytes
import rtok.sys.readToString
import rtok.sys.removeDirAll
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

private const val MODE_0644: UShort = 420u

class SyncPosixTest {
    private fun digest(
        cfg: Config,
        f: String,
    ) = Runtime.open(cfg, "probe").use { it.store.kvGet(Sync.kvKey(f)) }

    private fun tree(dir: String): List<String> {
        val out = mutableListOf<String>()
        val stack = ArrayDeque(listOf(dir))
        while (stack.isNotEmpty()) {
            val d = stack.removeLast()
            for (e in listDir(d)) {
                val p = "$d/$e"
                out += p
                if (isDir(p)) stack += p
            }
        }
        return out.sorted()
    }

    private fun seedNote(
        cfg: Config,
        title: String,
    ) = Runtime.open(cfg, "seed").use { it.store.insertNote(projectName(cwd()), "note", title, "body") }

    @Test fun anUnreadableHostFileAbortsSyncWithoutTouchingAnything() {
        val (c, dir) = diskConfig("t562-unreadable")
        val f = "$dir/CLAUDE.md"
        writeString(f, "# host\nkeep\n")
        platform.posix.chmod(f, 0u)
        if (runCatching { readBytes(f) }.isSuccess) {
            platform.posix.chmod(f, MODE_0644.convert())
            removeDirAll(dir)
            return
        }
        seedNote(c, "one")
        val d0 = digest(c, f)
        val t0 = tree(dir)
        for ((dry, remove, force) in listOf(Triple(false, false, false), Triple(true, false, false), Triple(false, true, false), Triple(false, false, true))) {
            assertTrue("CLAUDE.md" in assertFails { Sync.run(c, f, null, dry, remove, force) {} }.message!!)
            assertEquals(d0, digest(c, f))
            assertEquals(t0, tree(dir))
        }
        platform.posix.chmod(f, MODE_0644.convert())
        assertEquals("# host\nkeep\n", readToString(f))
        removeDirAll(dir)
    }
}
