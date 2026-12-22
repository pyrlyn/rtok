package rtok.sys

/** Whole UTC Unix seconds, matching `rtok_log::now` and `time(null)`. */
expect fun unixNow(): Long

/** Sleeps for at least [millis] nonnegative milliseconds. */
expect fun sleepMillis(millis: Long)
