@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.experimental.ExperimentalNativeApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.posix.*
import kotlin.native.ref.createCleaner

actual class RecursiveLock {
    private class NativeMutex {
        val m = nativeHeap.alloc<pthread_mutex_t>()

        init {
            memScoped {
                val a = alloc<pthread_mutexattr_t>()
                pthread_mutexattr_init(a.ptr)
                pthread_mutexattr_settype(a.ptr, PTHREAD_MUTEX_RECURSIVE.convert())
                pthread_mutex_init(m.ptr, a.ptr)
                pthread_mutexattr_destroy(a.ptr)
            }
        }

        fun destroyAndFree() {
            pthread_mutex_destroy(m.ptr)
            nativeHeap.free(m)
        }
    }

    private val native = NativeMutex()

    @Suppress("unused")
    private val cleaner = createCleaner(native) { it.destroyAndFree() }

    actual fun lock() {
        pthread_mutex_lock(native.m.ptr)
    }

    actual fun unlock() {
        pthread_mutex_unlock(native.m.ptr)
    }
}
