@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@file:Suppress("MagicNumber")

package rtok.otel

import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import platform.posix.AF_INET
import platform.posix.SOCK_STREAM
import platform.posix.bind
import platform.posix.close
import platform.posix.getsockname
import platform.posix.listen
import platform.posix.sockaddr
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.socklen_tVar
import rtok.config.Config
import rtok.plugin.Runtime
import rtok.support.tmpDir
import rtok.sys.removeDirAll
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class ExportPosixTest {
    private val dirs = ArrayList<String>()

    private fun config(
        name: String,
        endpoint: String,
        flushSecs: UInt = 30u,
    ): Config {
        val dir = tmpDir("otel-$name").also(dirs::add)
        val c = Config()
        return c
            .copy(
                core = c.core.copy(dbPath = "$dir/rtok.db", archiveDir = "$dir/archive"),
                otel = c.otel.copy(endpoint = endpoint, flushSecs = flushSecs),
            ).also { it.home = dir }
    }

    /** A listening socket nobody accepts from: the client connects, then waits for a reply that never comes. */
    private fun hungCollector(): Pair<Int, String> =
        memScoped {
            val fd = socket(AF_INET, SOCK_STREAM, 0)
            val addr = alloc<sockaddr_in>()
            addr.sin_family = AF_INET.convert()
            addr.sin_addr.s_addr = 0x0100007Fu // 127.0.0.1, network order
            addr.sin_port = 0u
            check(bind(fd, addr.ptr.reinterpret<sockaddr>(), sizeOf<sockaddr_in>().convert()) == 0)
            check(listen(fd, 16) == 0)
            val len = alloc<socklen_tVar>().also { it.value = sizeOf<sockaddr_in>().convert() }
            getsockname(fd, addr.ptr.reinterpret(), len.ptr)
            val port = ((addr.sin_port.toInt() and 0xff) shl 8) or (addr.sin_port.toInt() shr 8)
            fd to "http://127.0.0.1:$port"
        }

    /** T143: a collector that never answers must not hold the flush lock forever: `flush_secs` bounds each POST. */
    @Test fun aHungCollectorStillReleasesTheLockWithinTheTimeout() {
        val (fd, url) = hungCollector()
        try {
            Runtime.open(config("hung", url, flushSecs = 1u), "s1").use { cx ->
                cx.log("info", "test", "seed", "one log row")
                val start = TimeSource.Monotonic.markNow()
                val r = Export.flush(cx)
                assertNotNull(r.error, "a hang must surface as an error: $r")
                assertTrue(start.elapsedNow() < 10.seconds, "took ${start.elapsedNow()}")
                val again = TimeSource.Monotonic.markNow()
                assertNotNull(Export.flush(cx).error)
                assertTrue(again.elapsedNow() < 10.seconds, "the first flush's lock must already be released")
            }
        } finally {
            close(fd)
            dirs.forEach(::removeDirAll)
        }
    }
}
