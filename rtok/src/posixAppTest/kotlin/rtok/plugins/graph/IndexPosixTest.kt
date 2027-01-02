@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.plugins.graph

import rtok.config.Graph
import rtok.plugin.Runtime
import rtok.plugin.sdk.Ctx
import rtok.store.hasSymbolDef
import rtok.support.tmpDir
import rtok.support.withRuntime
import rtok.sys.createDirAll
import rtok.sys.fileStat
import rtok.sys.parent
import rtok.sys.readBytes
import rtok.sys.removeDirAll
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IndexPosixTest {
    private fun put(
        dir: String,
        rel: String,
        text: String,
    ) {
        parent("$dir/$rel")?.let(::createDirAll)
        writeString("$dir/$rel", text)
    }

    private fun k(dir: String) = Index.canon(dir)

    private fun Runtime.has(
        dir: String,
        name: String,
    ) = store.hasSymbolDef(k(dir), name)

    private fun index(
        rt: Runtime,
        dir: String,
        dry: Boolean = false,
        cfg: Graph = Graph(),
    ) = Index.run(Ctx(rt), dir, dry, cfg)

    /** T654: a file unreadable at index time is read once access returns. */
    @Test fun aFileUnreadableAtIndexTimeIsReadOnceAccessReturns() =
        withRuntime("t654") { rt ->
            val dir = tmpDir("t654")
            val file = "$dir/locked.rs"
            put(dir, "locked.rs", "fn hidden_until_readable() {}\n")
            check(platform.posix.system("chmod 000 '$file'") == 0)
            val unreadable = runCatching { readBytes(file) }.isFailure
            index(rt, dir)
            val before = fileStat(file)
            check(platform.posix.system("chmod 644 '$file'") == 0)
            assertEquals(before, fileStat(file), "chmod moved mtime or size")
            if (unreadable) assertFalse(rt.has(dir, "hidden_until_readable"))
            assertEquals(1, index(rt, dir).indexed)
            assertTrue(rt.has(dir, "hidden_until_readable"))
            val warm = index(rt, dir)
            assertEquals(0 to 1, warm.read to warm.skipped, "$warm")
            removeDirAll(dir)
        }
}
