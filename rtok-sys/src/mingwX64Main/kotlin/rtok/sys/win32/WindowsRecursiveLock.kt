@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.experimental.ExperimentalNativeApi::class)

package rtok.sys.win32

import kotlinx.cinterop.*
import platform.windows.*
import kotlin.concurrent.AtomicInt
import kotlin.native.ref.createCleaner

/** A recursive, process-local mutex. `closeWith` closes the guarded resource, not the mutex. */
internal class WindowsRecursiveLock {
    private class NativeMutex {
        val section = nativeHeap.alloc<CRITICAL_SECTION>()

        init {
            // Unlike InitializeCriticalSection, the Ex entry point reports initialization failure.
            if (InitializeCriticalSectionEx(section.ptr, 0u, 0u) == 0) {
                val code = GetLastError()
                nativeHeap.free(section)
                error("InitializeCriticalSectionEx failed with Win32 error $code")
            }
        }

        fun destroyAndFree() {
            DeleteCriticalSection(section.ptr)
            nativeHeap.free(section)
        }
    }

    private val native = NativeMutex()
    private val closed = AtomicInt(0)

    @Suppress("unused")
    private val cleaner = createCleaner(native) { it.destroyAndFree() }

    fun lock() {
        EnterCriticalSection(native.section.ptr)
    }

    fun unlock() {
        LeaveCriticalSection(native.section.ptr)
    }

    inline fun <T> with(body: () -> T): T {
        lock()
        try {
            return body()
        } finally {
            unlock()
        }
    }

    fun closeWith(body: () -> Unit) {
        with {
            if (closed.compareAndSet(0, 1)) body()
        }
    }
}
