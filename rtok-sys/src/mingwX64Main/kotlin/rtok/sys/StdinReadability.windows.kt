@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

private const val POLL_SLEEP_MS = 5L

internal fun consoleReadable(
    h: HANDLE,
    timeoutMs: Int,
): Boolean =
    WaitForSingleObject(h, timeoutMs.coerceAtLeast(0).toUInt()) == WAIT_OBJECT_0 &&
        memScoped {
            val events = alloc<DWORDVar>()
            GetNumberOfConsoleInputEvents(h, events.ptr) == 0 || events.value > 0u
        }

internal fun pipeReadable(
    h: HANDLE,
    timeoutMs: Int,
): Boolean {
    val deadline = TimeSource.Monotonic.markNow() + timeoutMs.coerceAtLeast(0).milliseconds
    return memScoped {
        val avail = alloc<DWORDVar>()
        var ready: Boolean? = null
        while (ready == null) {
            ready =
                when {
                    PeekNamedPipe(h, null, 0u, null, avail.ptr, null) == 0 -> {
                        true
                    }

                    avail.value > 0u -> {
                        true
                    }

                    deadline.hasPassedNow() -> {
                        false
                    }

                    else -> {
                        sleepMillis(POLL_SLEEP_MS)
                        null
                    }
                }
        }
        ready
    }
}
