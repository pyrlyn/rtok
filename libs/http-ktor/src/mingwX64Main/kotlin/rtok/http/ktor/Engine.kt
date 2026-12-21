package rtok.http.ktor

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.winhttp.WinHttp

internal actual fun platformEngine(): HttpClientEngine = WinHttp.create()

/** WinHttp passes the socket timeout to WinHttpSetTimeouts as the native receive timeout. */
internal actual val engineEnforcesSocketTimeout: Boolean = true
