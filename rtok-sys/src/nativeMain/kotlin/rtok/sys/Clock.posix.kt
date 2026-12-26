@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import platform.posix.sleep
import platform.posix.time
import platform.posix.usleep

private const val MILLIS_PER_SECOND = 1_000L
private const val MICROS_PER_MILLI = 1_000L

actual fun unixNow(): Long = time(null)

actual fun sleepMillis(millis: Long) {
    require(millis in 0..Int.MAX_VALUE.toLong()) { "Sleep duration must be a nonnegative bounded millisecond value" }
    val seconds = millis / MILLIS_PER_SECOND
    val remUs = (millis % MILLIS_PER_SECOND) * MICROS_PER_MILLI
    repeat(seconds.toInt()) { sleep(1u) }
    if (remUs > 0L) usleep(remUs.toUInt())
}
