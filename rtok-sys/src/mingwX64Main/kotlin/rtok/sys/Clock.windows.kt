package rtok.sys

import rtok.sys.win32.windowsSleepMillis
import rtok.sys.win32.windowsUnixNow

actual fun unixNow(): Long = windowsUnixNow()

actual fun sleepMillis(millis: Long) = windowsSleepMillis(millis)
