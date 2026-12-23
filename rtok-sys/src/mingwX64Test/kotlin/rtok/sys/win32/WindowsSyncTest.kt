@file:OptIn(kotlin.native.concurrent.ObsoleteWorkersApi::class)

package rtok.sys.win32

import kotlin.concurrent.AtomicInt
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import kotlin.test.*

private const val RECURSIVE_RESULT = 42
private const val AFTER_ERROR_RESULT = 7
private const val AFTER_CLOSE_RESULT = 9
private const val WORKER_COUNT = 4
private const val ITERATIONS_PER_WORKER = 100
private const val EPOCH_2020_SECONDS = 1_577_836_800L
private const val TEST_SLEEP_MILLIS = 25L

class WindowsSyncTest {
    @Test
    fun recursiveExceptionAndIdempotentClose() {
        val lock = WindowsRecursiveLock()
        assertEquals(RECURSIVE_RESULT, lock.with { lock.with { RECURSIVE_RESULT } })
        assertFailsWith<IllegalStateException> { lock.with { error("failure") } }
        assertEquals(AFTER_ERROR_RESULT, lock.with { AFTER_ERROR_RESULT })
        var closed = 0
        lock.closeWith { lock.with { closed++ } }
        lock.closeWith { error("close action repeated") }
        assertEquals(1, closed)
        assertEquals(AFTER_CLOSE_RESULT, lock.with { AFTER_CLOSE_RESULT })
    }

    @Test
    fun concurrentEntryAndCloseUseOneValidMutex() {
        val lock = WindowsRecursiveLock()
        val active = AtomicInt(0)
        val entries = AtomicInt(0)
        val closes = AtomicInt(0)
        val workers = List(WORKER_COUNT) { Worker.start() }
        try {
            val futures =
                workers.map { worker ->
                    worker.execute(TransferMode.SAFE, { listOf(lock, active, entries, closes) }) { owned ->
                        val mutex = owned[0] as WindowsRecursiveLock
                        val inside = owned[1] as AtomicInt
                        val count = owned[2] as AtomicInt
                        val closeCount = owned[3] as AtomicInt
                        repeat(ITERATIONS_PER_WORKER) {
                            mutex.with {
                                check(inside.addAndGet(1) == 1)
                                check(count.addAndGet(1) > 0)
                                check(inside.addAndGet(-1) == 0)
                            }
                            mutex.closeWith { check(closeCount.addAndGet(1) == 1) }
                        }
                    }
                }
            futures.forEach { it.result }
            assertEquals(WORKER_COUNT * ITERATIONS_PER_WORKER, entries.value)
            assertEquals(1, closes.value)
            assertEquals(0, active.value)
        } finally {
            workers.forEach { it.requestTermination().result }
        }
    }

    @Test
    fun clockAndBoundedDelay() {
        assertTrue(windowsUnixNow() > EPOCH_2020_SECONDS)
        assertFailsWith<IllegalArgumentException> { windowsSleepMillis(-1) }
        assertFailsWith<IllegalArgumentException> { windowsSleepMillis(Int.MAX_VALUE.toLong() + 1) }
        val start = windowsMonotonicMillis()
        windowsSleepMillis(TEST_SLEEP_MILLIS)
        assertTrue(windowsMonotonicMillis() - start >= TEST_SLEEP_MILLIS.toULong())
        windowsSleepMillis(0)
    }
}
