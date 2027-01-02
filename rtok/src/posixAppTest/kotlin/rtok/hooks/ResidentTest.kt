@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.native.concurrent.ObsoleteWorkersApi::class)

package rtok.hooks

import kotlinx.cinterop.*
import platform.posix.*
import rtok.VERSION
import rtok.hook.*
import rtok.sys.*
import kotlin.native.concurrent.*
import kotlin.test.*

private const val POLL_MS = 5L
private const val TEST_FINGERPRINT = 42uL
private const val OTHER_FINGERPRINT = 7uL

private fun waitFor(
    ms: Long,
    ok: () -> Boolean,
): Boolean {
    var t = 0L
    while (t < ms) {
        if (ok()) return true
        sleepMillis(POLL_MS)
        t += POLL_MS
    }
    return ok()
}

class ResidentTest {
    @Test fun bindPrivateLandsAtSocketModeWithoutLeftovers() {
        val dir = "${tempDir()}/rtok-hs-${pid()}"
        removeDirAll(dir)
        createDirAll(dir)
        val ep = "$dir/hook.sock"
        val fd = assertNotNull(Resident.bindPrivate(ep))
        val mode =
            memScoped {
                val st = alloc<stat>()
                stat(ep, st.ptr)
                st.st_mode.toInt() and 0x1ff
            }
        val names = listDir(dir)
        close(fd)
        removeDirAll(dir)
        assertEquals(SOCKET_MODE, mode)
        assertEquals(listOf("hook.sock"), names)
    }

    @Test fun answersOwnFingerprintRefusesOthersAndFlagsStaleVersions() {
        val dir = "${tempDir()}/rtok-hr-${pid()}"
        removeDirAll(dir)
        createDirAll(dir)
        val ep = "$dir/hook.sock"
        // answer() chdirs into the request cwd (a resident server does); restore it so later tests keep a live cwd.
        val prevCwd = cwd()
        val lfd = assertNotNull(Resident.bindPrivate(ep))
        Resident.runner = { r -> "out:${r.event}".encodeToByteArray() }
        val w = Worker.start()

        fun call(req: Request): Pair<Result<ByteArray?>?, Boolean> {
            val f =
                w.execute(TransferMode.SAFE, { lfd }) { l ->
                    val c = accept(l, null, null)
                    try {
                        Resident.answer(c, TEST_FINGERPRINT)
                    } finally {
                        close(c)
                    }
                }
            val c = assertNotNull(connect(ep))
            val got = exchange(c, req.encode())
            close(c)
            return got to f.result
        }
        val (ok, s1) = call(Request(VERSION, TEST_FINGERPRINT, "PreToolUse", "", dir, ByteArray(0)))
        assertEquals("out:PreToolUse", ok!!.getOrNull()!!.decodeToString())
        assertFalse(s1)
        val (refused, s2) = call(Request(VERSION, OTHER_FINGERPRINT, "PreToolUse", "", dir, ByteArray(0)))
        assertNull(refused!!.getOrNull())
        assertFalse(s2)
        val (_, s3) = call(Request("0.0.0", TEST_FINGERPRINT, "PreToolUse", "", dir, ByteArray(0)))
        assertTrue(s3)
        w.requestTermination().result
        close(lfd)
        Resident.runner = null
        setCwd(prevCwd)
        removeDirAll(dir)
    }

    @Test fun aStalledClientTimesOutInsteadOfHoldingTheResident() {
        val dir = "${tempDir()}/rtok-hst-${pid()}"
        removeDirAll(dir)
        createDirAll(dir)
        val ep = "$dir/hook.sock"
        val lfd = assertNotNull(Resident.bindPrivate(ep))
        val w = Worker.start()
        val f =
            w.execute(TransferMode.SAFE, { lfd }) { l ->
                val c = accept(l, null, null)
                try {
                    Resident.answer(c, TEST_FINGERPRINT, readTimeoutMs = 200)
                } finally {
                    close(c)
                }
            }
        // Connected, but never sends a request.
        val c = assertNotNull(connect(ep))
        val gaveUp = waitFor(5000) { f.state == FutureState.COMPUTED }
        // Closed before waiting on the result, so a resident without the timeout ends the test instead of hanging it.
        close(c)
        assertFalse(f.result)
        w.requestTermination().result
        close(lfd)
        removeDirAll(dir)
        assertTrue(gaveUp, "answer must give up on a silent client")
    }
}
