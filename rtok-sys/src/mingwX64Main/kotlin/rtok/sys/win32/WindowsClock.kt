@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys.win32

import kotlinx.cinterop.*
import platform.windows.*

private const val UNIX_EPOCH_FILETIME_TICKS = 116_444_736_000_000_000L
private const val FILETIME_TICKS_PER_SECOND = 10_000_000L

/** Whole UTC Unix seconds, matching the Store's current time(null) contract. */
internal fun windowsUnixNow(): Long =
    memScoped {
        val ft = alloc<FILETIME>()
        GetSystemTimeAsFileTime(ft.ptr)
        val ticks = (ft.dwHighDateTime.toULong() shl 32) or ft.dwLowDateTime.toULong()
        require(ticks <= Long.MAX_VALUE.toULong()) { "Invalid system FILETIME" }
        (ticks.toLong() - UNIX_EPOCH_FILETIME_TICKS).floorDiv(FILETIME_TICKS_PER_SECOND)
    }

/** Monotonic elapsed milliseconds; not a wall clock. */
internal fun windowsMonotonicMillis(): ULong = GetTickCount64()

/** Bounded delay, never passes Win32's reserved INFINITE timeout or wraps a negative value. */
internal fun windowsSleepMillis(millis: Long) {
    require(millis in 0..Int.MAX_VALUE.toLong()) { "Sleep duration must be a nonnegative bounded millisecond value" }
    val start = windowsMonotonicMillis()
    var remaining = millis.toULong()
    do {
        Sleep(remaining.toUInt())
        val elapsed = windowsMonotonicMillis() - start
        remaining = if (elapsed >= millis.toULong()) 0uL else millis.toULong() - elapsed
    } while (remaining != 0uL)
}
