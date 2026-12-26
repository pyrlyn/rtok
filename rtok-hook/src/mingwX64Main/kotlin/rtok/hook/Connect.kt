@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.hook

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.withOwnerOnlySecurityAttributes

private const val PIPE_PREFIX = "\\\\.\\pipe\\rtok-hook-"
private const val PIPE_TIMEOUT_MS = 250u
private const val MAX_PIPE_SUFFIX = 120

private val openPipes = mutableMapOf<Int, HANDLE>()
private var nextPipeId = 1

private fun pipeNameOf(endpoint: String): String {
    val clean = endpoint.replace('/', '_').replace('\\', '_').replace(':', '_')
    return PIPE_PREFIX + clean.takeLast(MAX_PIPE_SUFFIX)
}

fun connect(endpoint: String): Int? {
    val name = pipeNameOf(endpoint)
    val ready = WaitNamedPipeW(name, PIPE_TIMEOUT_MS) != 0 || GetLastError() == ERROR_SEM_TIMEOUT.toUInt()
    val h = if (ready) CreateFileW(name, GENERIC_READ or GENERIC_WRITE.toUInt(), 0u, null, OPEN_EXISTING.toUInt(), 0u, null) else null
    return if (h == null || h == INVALID_HANDLE_VALUE) null else nextPipeId++.also { openPipes[it] = h }
}

fun bindUnix(path: String): Int? {
    val name = pipeNameOf(path)
    val h =
        runCatching {
            withOwnerOnlySecurityAttributes(inheritForDir = false) { sa ->
                CreateNamedPipeW(
                    name,
                    (PIPE_ACCESS_DUPLEX or FILE_FLAG_FIRST_PIPE_INSTANCE).toUInt(),
                    (PIPE_TYPE_BYTE or PIPE_READMODE_BYTE or PIPE_WAIT).toUInt(),
                    PIPE_UNLIMITED_INSTANCES.toUInt(),
                    65536u,
                    65536u,
                    0u,
                    sa,
                )
            }
        }.getOrNull()
    return if (h == null || h == INVALID_HANDLE_VALUE) null else nextPipeId++.also { openPipes[it] = h }
}

internal fun closePipeHandle(id: Int) {
    openPipes.remove(id)?.let { CloseHandle(it) }
}

fun writeAll(
    fd: Int,
    data: ByteArray,
): Boolean {
    val h = openPipes[fd] ?: return false
    var off = 0
    var okAll = true
    memScoped {
        val put = alloc<DWORDVar>()
        data.usePinned { p ->
            while (okAll && off < data.size) {
                val ok = WriteFile(h, p.addressOf(off), (data.size - off).toUInt(), put.ptr, null)
                if (ok == 0 || put.value == 0u) okAll = false else off += put.value.toInt()
            }
        }
    }
    return okAll
}

fun readExact(
    fd: Int,
    n: Int,
): ByteArray {
    val out = ByteArray(n)
    if (n == 0) return out
    val h = openPipes[fd] ?: throw FrameException("eof")
    var off = 0
    memScoped {
        val got = alloc<DWORDVar>()
        out.usePinned { p ->
            while (off < n) {
                val ok = ReadFile(h, p.addressOf(off), (n - off).toUInt(), got.ptr, null)
                if (ok == 0 || got.value == 0u) throw FrameException("eof")
                off += got.value.toInt()
            }
        }
    }
    return out
}

fun exchange(
    fd: Int,
    frame: ByteArray,
): Result<ByteArray?>? {
    if (!writeAll(fd, frame)) return null
    return runCatching { decodeResponse(readFrame { readExact(fd, it) }) }.getOrNull()
}
