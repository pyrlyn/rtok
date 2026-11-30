package rtok.sys

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.TimeSource

private const val BOUND_MS = 6_000L
private const val POLL_MS = 50

class StreamedChildTest {
    @Test fun aGrandchildHoldingThePipesDoesNotHoldUpTheKill() {
        // The background `sleep` inherits stdout and stderr and outlives the shell by far more than the bound.
        val child = StreamedChild.spawn("/bin/sh", listOf("-c", "sleep 20 & echo ready; wait"))
        val lines = mutableListOf<String>()
        val sink = { _: Boolean, l: String -> lines += l }
        val started = TimeSource.Monotonic.markNow()
        while ("ready" !in lines && started.elapsedNow().inWholeMilliseconds < BOUND_MS) child.pump(POLL_MS, sink)
        val killed = TimeSource.Monotonic.markNow()
        child.kill(sink)
        assertTrue(killed.elapsedNow().inWholeMilliseconds < BOUND_MS, "kill returned only after ${killed.elapsedNow()}")
        assertTrue(child.drained)
        assertTrue("ready" in lines, lines.toString())
    }
}
