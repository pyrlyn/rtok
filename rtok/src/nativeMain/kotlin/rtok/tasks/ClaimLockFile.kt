@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

// Port of the lock, clock and skip-warning helpers of src/tasks/disk.rs, shared by both disk layouts.

package rtok.tasks

import rtok.sys.createDirAll
import rtok.sys.releaseLock
import rtok.sys.sleepMillis
import rtok.sys.tryLockExclusive
import rtok.sys.unixNow

private const val LOCK_TRIES = 50
private const val LOCK_WAIT_MS = 20L

private val warned = mutableSetOf<String>()
private val warnedLock = rtok.sys.Mutex()

/** Where skipped-task warnings go; Rust logs them through `log::warn`. Set by the CLI, silent by default. */
var taskWarningSink: (String) -> Unit = {}

/** Warn that a task file was left out of a read, once per process per message. */
internal fun warnSkipped(error: Exception) = warnOnce("skipping a task that does not parse: ${error.message.orEmpty()}")

internal fun warnOnce(message: String) {
    if (warnedLock.hold { warned.add(message) }) taskWarningSink(message)
}

/** Holds the exclusive `flock` on `<dir>/.claim.lock`; the file is never unlinked. */
internal class DiskGuard(
    private val fd: Int,
) : AutoCloseable {
    override fun close() {
        releaseLock(fd)
    }
}

/** An exclusive flock on the stable `<dir>/.claim.lock` of the old layouts, polled for a bounded time. */
internal fun lockClaim(dir: String): DiskGuard {
    createDirAll(dir)
    val path = "$dir/.claim.lock"
    repeat(LOCK_TRIES) {
        tryLockExclusive(path)?.let { return DiskGuard(it) }
        sleepMillis(LOCK_WAIT_MS)
    }
    bail("disk tasks: $path is locked")
}

internal fun nowSecs(): Long = unixNow()
