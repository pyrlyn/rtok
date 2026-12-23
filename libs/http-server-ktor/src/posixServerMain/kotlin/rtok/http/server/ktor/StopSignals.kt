@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.http.server.ktor

import kotlinx.cinterop.staticCFunction
import platform.posix.SIGINT
import platform.posix.SIGPIPE
import platform.posix.SIGTERM
import platform.posix.SIG_IGN
import platform.posix.signal

internal actual fun installStopSignals() {
    stopSignal.value = 0
    val handler = staticCFunction<Int, Unit> { stopSignal.value = 1 }
    signal(SIGINT, handler)
    signal(SIGTERM, handler)
    // A client that hangs up mid-response must fail that write, not end the server for every other client.
    signal(SIGPIPE, SIG_IGN)
}
