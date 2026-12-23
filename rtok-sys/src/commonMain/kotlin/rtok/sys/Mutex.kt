package rtok.sys

/** An in-process mutual-exclusion lock; [hold] blocks until it is free. Not reentrant. */
class Mutex {
    private val held = kotlin.concurrent.AtomicInt(0)

    fun lock() {
        while (!held.compareAndSet(0, 1)) sleepMillis(1L)
    }

    fun unlock() {
        held.value = 0
    }

    inline fun <T> hold(body: () -> T): T {
        lock()
        try {
            return body()
        } finally {
            unlock()
        }
    }
}
