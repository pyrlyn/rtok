@file:Suppress("MagicNumber")

// Port of the src/tasks/disk.rs claim-lock tests.

package rtok.tasks

import rtok.store.TaskId
import rtok.sys.PipedChild
import rtok.sys.createDirAll
import rtok.sys.exists
import rtok.sys.isFile
import rtok.sys.listDir
import rtok.sys.pid
import rtok.sys.readBytes
import rtok.sys.readToString
import rtok.sys.removeDirAll
import rtok.sys.removeFile
import rtok.sys.tempDir
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun id(s: String) = TaskId.parse(s)

private fun new(title: String) = NewTask(title)

private fun tmp(name: String): String {
    val dir = "${tempDir()}/rtok-kt-lock-$name-${pid()}"
    runCatching { removeDirAll(dir) }
    return dir
}

class ClaimLockTest {
    @Test fun aLeftoverLockFileIsTakenAndAHeldOneIsKept() {
        val dir = tmp("lock")
        createDirAll(dir)
        val path = "$dir/.claim.lock"
        writeString(path, "")
        lockClaim(dir).close()
        assertTrue(isFile(path), "the lock file is stable, never unlinked")
        val held = lockClaim(dir)
        val err = assertFailsWith<TaskException> { lockClaim(dir) }
        assertTrue("locked" in err.message!!, err.message)
        held.close()
        lockClaim(dir).close()
        removeDirAll(dir)
    }
}
