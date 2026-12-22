package rtok.sys

/**
 * A recursive, process-local mutex whose native storage is released by a cleaner after it becomes
 * unreachable, so late callers after closing the guarded resource never touch freed memory.
 */
expect class RecursiveLock() {
    fun lock()

    fun unlock()
}

/** Runs [body] while holding this recursive lock. */
inline fun <T> RecursiveLock.with(body: () -> T): T {
    lock()
    try {
        return body()
    } finally {
        unlock()
    }
}
