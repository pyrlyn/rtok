@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.http.server.ktor

import kotlinx.cinterop.staticCFunction
import platform.windows.CTRL_BREAK_EVENT
import platform.windows.CTRL_CLOSE_EVENT
import platform.windows.CTRL_C_EVENT
import platform.windows.DWORD
import platform.windows.SetConsoleCtrlHandler
import platform.windows.TRUE
import platform.windows.WINBOOL

internal actual fun installStopSignals() {
    stopSignal.value = 0
    val handler =
        staticCFunction<DWORD, WINBOOL> { event ->
            val ctrl = event.toInt()
            if (ctrl == CTRL_C_EVENT || ctrl == CTRL_BREAK_EVENT || ctrl == CTRL_CLOSE_EVENT) {
                stopSignal.value = 1
                TRUE
            } else {
                0
            }
        }
    SetConsoleCtrlHandler(handler, TRUE)
}
