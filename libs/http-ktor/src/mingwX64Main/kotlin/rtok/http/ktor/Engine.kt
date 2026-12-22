package rtok.http.ktor

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.winhttp.WinHttp
import io.ktor.client.engine.winhttp.WinHttpClientEngineConfig

internal actual fun platformEngine(): HttpClientEngine = WinHttp.create()

/** WinHttp passes the socket timeout to WinHttpSetTimeouts as the native receive timeout. */
internal actual val engineEnforcesSocketTimeout: Boolean = true

internal actual fun isPlatformReadTimeout(
    engine: HttpClientEngine,
    error: Exception,
): Boolean = engine.config is WinHttpClientEngineConfig && hasWinHttpReadTimeoutCode(error.message)

// Ktor 3.6.0's internal WinHttpExceptions.kt formats the captured WinHTTP code into the message;
// the native body channel may lose its original exception type. Match the engine's invariant
// operation label and numeric Win32/HRESULT suffix, never the localized system text.
// https://github.com/ktorio/ktor/blob/3.6.0/ktor-client/ktor-client-winhttp/windows/src/io/ktor/client/engine/winhttp/internal/WinHttpExceptions.kt
internal fun hasWinHttpReadTimeoutCode(message: String?): Boolean =
    message != null &&
        (message.startsWith("Failed to query data length: ") || message.startsWith("Failed to read response data: ")) &&
        message.endsWith(". Error 12002 (0x80072ee2)")
