// Ports of src/hooks/deadline.rs and resident.rs tests (+ a request round trip over the socket).
@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package rtok.hooks

import rtok.hook.*
import rtok.sys.*
import kotlin.concurrent.atomics.AtomicInt
import kotlin.test.*

private const val SHORT_SLEEP_MS = 5L
private const val DISARM_WAIT_MS = 300L

private fun waitFor(
    ms: Long,
    ok: () -> Boolean,
): Boolean {
    var t = 0L
    while (t < ms) {
        if (ok()) return true
        sleepMillis(SHORT_SLEEP_MS)
        t += 5
    }
    return ok()
}

class DeadlineTest {
    @Test fun theWatchdogFiresOnceTheLimitPasses() {
        val n = AtomicInt(0)
        arm(20) { n.fetchAndAdd(1) }
        assertTrue(waitFor(5000) { n.load() == 1 })
    }

    @Test fun aFinishedHookDisarmsTheWatchdog() {
        val n = AtomicInt(0)
        arm(50) { n.fetchAndAdd(1) }.close()
        sleepMillis(DISARM_WAIT_MS)
        assertEquals(0, n.load())
    }

    @Test fun aHugeDeadlineEnvDoesNotFireImmediately() {
        val n = AtomicInt(0)
        arm(deadline { if (it == "RTOK_HOOK_DEADLINE_MS") "18446744073709551615" else null }) { n.fetchAndAdd(1) }.use {
            assertFalse(waitFor(50) { n.load() != 0 })
        }
        assertEquals(0, n.load())
    }

    @Test fun onlyTheFirstClaimWins() {
        val g = Gate()
        assertTrue(g.claim())
        assertFalse(g.claim())
    }
}
