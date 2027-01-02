package rtok.tasks

import rtok.sys.PipedChild
import rtok.sys.createDirAll
import rtok.sys.exists
import rtok.sys.pid
import rtok.sys.removeDirAll
import rtok.sys.sleepMillis
import rtok.sys.tempDir
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val LOCK_POLLS = 500
private const val LOCK_POLL_MS = 20L

class ClaimLockPosixTest {
    private fun tmp(name: String) = "${tempDir()}/rtok-$name-${pid()}"

    @Test fun anOldLockFileDoesNotLetASecondClaimantIn() {
        val dir = tmp("lock-held-old")
        val a = lockClaim(dir)
        // A paused holder looks "stale" by mtime; the lock must still exclude.
        PipedChild.spawn("/usr/bin/touch", listOf("-t", "200001010000", "$dir/.claim.lock")).waitExit()
        assertTrue("locked" in assertFailsWith<TaskException> { lockClaim(dir) }.message!!)
        a.close()
        val b = lockClaim(dir)
        assertTrue("locked" in assertFailsWith<TaskException> { lockClaim(dir) }.message!!)
        b.close()
        removeDirAll(dir)
    }

    @Test fun aKilledHolderReleasesTheLock() {
        val dir = tmp("lock-kill")
        createDirAll(dir)
        val ready = "$dir/child-ready"
        val script = "use Fcntl qw(:flock); open(F, '>>', \$ARGV[0]) or die; flock(F, LOCK_EX) or die; open(R, '>', \$ARGV[1]); close(R); sleep 60"
        val child = PipedChild.spawn("/usr/bin/perl", listOf("-e", script, "$dir/.claim.lock", ready))
        repeat(LOCK_POLLS) { if (!exists(ready)) sleepMillis(LOCK_POLL_MS) }
        assertTrue(exists(ready), "child never locked")
        val err = assertFailsWith<TaskException> { lockClaim(dir) }
        assertTrue("locked" in err.message!!, err.message)
        child.kill()
        lockClaim(dir).close()
        removeDirAll(dir)
    }
}
