@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.worktree

import kotlinx.cinterop.convert
import platform.posix.chmod
import rtok.support.tmpDir
import rtok.sys.createDirAll
import rtok.sys.exists
import rtok.sys.parent
import rtok.sys.setModified
import rtok.sys.symlink
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val OLD = 1_000L
private const val LOCKED = 0
private const val OPEN = 0x1ed

class SeedPosixTest {
    private fun touch(
        path: String,
        secs: Long,
    ) {
        parent(path)?.let(::createDirAll)
        writeString(path, path)
        setModified(path, secs)
    }

    @Test fun aFailedSeedLeavesNoPartialCacheAndNoLinkIsASource() {
        val tmp = tmpDir("seed")
        val (main, new) = "$tmp/main" to "$tmp/new"
        touch("$main/target/a", OLD)
        touch("$main/target/locked/b", OLD)
        chmod("$main/target/locked", LOCKED.toUShort().convert())
        createDirAll(new)
        touch("$tmp/elsewhere/secret", OLD)
        symlink("$tmp/elsewhere", "$main/node_modules")
        val seeded = Seed.run(listOf(main, new), new, listOf("target", "node_modules"))
        chmod("$main/target/locked", OPEN.toUShort().convert())
        assertTrue(seeded.isEmpty(), "$seeded")
        assertFalse(exists("$new/target") || exists("$new/node_modules"))
    }
}
