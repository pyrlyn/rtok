package rtok.sys

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.OsFamily
import kotlin.native.Platform

/** The native host's path and command-shell conventions. */
@OptIn(ExperimentalNativeApi::class)
fun isWindowsHost(): Boolean = Platform.osFamily == OsFamily.WINDOWS
