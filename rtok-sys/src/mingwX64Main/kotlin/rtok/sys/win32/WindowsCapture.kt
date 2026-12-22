@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys.win32

import kotlinx.cinterop.*
import platform.windows.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

internal class WindowsCapture(
    val stdout: ByteArray,
    val stderr: ByteArray,
    val exitCode: UInt,
    val dropped: Long,
)

private const val CAPTURE_CHUNK = 64 * 1024
private const val AFTER_EXIT_MILLIS = 200
private const val REAP_MILLIS = 5_000
private const val POLL_MILLIS = 10u

/** Invoke a known executable without a shell. Only its three explicit standard handles can be inherited. */
internal fun captureWindows(
    executable: String,
    arguments: List<String>,
    workingDirectory: String? = null,
    cap: Int = CAPTURE_CHUNK,
    timeoutMillis: Int? = null,
    stdinFile: String? = null,
    environment: Map<String, String> = emptyMap(),
): WindowsCapture {
    require(stdinFile == null || '\u0000' !in stdinFile)
    require(cap >= 0)
    require(timeoutMillis == null || timeoutMillis >= 0)
    return ChildStreams().use { streams ->
        streams.open(stdinFile)
        WindowsProcess
            .startRedirected(executable, arguments, workingDirectory, streams.inputHandle, streams.childOutputs, environment)
            .use { child ->
                streams.closeChildHandles()
                collectOutput(child, streams.parentOutputs, cap, timeoutMillis)
            }
    }
}

private class ChildStreams : AutoCloseable {
    private var input: HANDLE? = null
    private val readers = mutableListOf<HANDLE>()
    private val writers = mutableListOf<HANDLE>()

    val inputHandle: HANDLE get() = checkNotNull(input)
    val childOutputs: List<HANDLE> get() = writers
    val parentOutputs: List<OutputPipe> get() = readers.map(::OutputPipe)

    fun open(path: String?) =
        memScoped {
            val attributes = alloc<SECURITY_ATTRIBUTES>()
            attributes.nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
            attributes.lpSecurityDescriptor = null
            attributes.bInheritHandle = 1
            repeat(2) { openPipe(attributes.ptr) }
            val handle =
                CreateFileW(
                    path ?: "NUL",
                    GENERIC_READ,
                    (FILE_SHARE_READ or FILE_SHARE_WRITE).toUInt(),
                    attributes.ptr,
                    OPEN_EXISTING.toUInt(),
                    FILE_ATTRIBUTE_NORMAL.toUInt(),
                    null,
                )
            if (handle == null || handle == INVALID_HANDLE_VALUE) win32Failure("CreateFileW(stdin)")
            input = handle
        }

    private fun openPipe(attributes: CPointer<SECURITY_ATTRIBUTES>) =
        memScoped {
            val read = alloc<CPointerVarOf<HANDLE>>()
            val write = alloc<CPointerVarOf<HANDLE>>()
            if (CreatePipe(read.ptr, write.ptr, attributes, 0u) == 0) win32Failure("CreatePipe")
            val parent = checkNotNull(read.value)
            readers.add(parent)
            writers.add(checkNotNull(write.value))
            if (SetHandleInformation(parent, HANDLE_FLAG_INHERIT.toUInt(), 0u) == 0) win32Failure("SetHandleInformation")
        }

    fun closeChildHandles() {
        writers.forEach { CloseHandle(it) }
        writers.clear()
        input?.let { CloseHandle(it) }
        input = null
    }

    override fun close() {
        closeChildHandles()
        readers.forEach { CloseHandle(it) }
        readers.clear()
    }
}

private fun collectOutput(
    child: WindowsProcess,
    pipes: List<OutputPipe>,
    cap: Int,
    timeoutMillis: Int?,
): WindowsCapture {
    val deadline = timeoutMillis?.let { TimeSource.Monotonic.markNow() + it.milliseconds }
    val capture = OutputCollector(pipes, cap)
    var complete = false
    try {
        var code = child.waitFor(0)
        while (code == null) {
            if (deadline?.hasPassedNow() == true) error("Windows child timed out after ${timeoutMillis}ms")
            val consumed = capture.pump()
            code = child.waitFor(if (consumed == 0) POLL_MILLIS.toInt() else 0)
        }
        capture.drain()
        complete = true
        return capture.result(code)
    } finally {
        if (!complete) {
            // Preserve the original exception while still reaping a child whose
            // read failed or deadline passed.
            runCatching {
                if (child.waitFor(0) == null) {
                    child.terminate()
                    child.waitFor(REAP_MILLIS)
                }
            }.getOrNull()
        }
    }
}

private class OutputCollector(
    private val pipes: List<OutputPipe>,
    private var budget: Int,
) {
    private var dropped = 0L

    fun pump(): Int {
        var consumed = 0
        for (pipe in pipes) {
            val n = pipe.take(budget)
            consumed += n
            val keep = minOf(n, budget)
            budget -= keep
            dropped += n - keep
        }
        return consumed
    }

    fun drain() {
        val deadline = TimeSource.Monotonic.markNow() + AFTER_EXIT_MILLIS.milliseconds
        while (pipes.any { it.open } && !deadline.hasPassedNow()) {
            if (pump() == 0 && pipes.any { it.open }) Sleep(POLL_MILLIS)
        }
    }

    fun result(code: UInt) = WindowsCapture(pipes[0].bytes(), pipes[1].bytes(), code, dropped)
}

private class OutputPipe(
    private val handle: HANDLE,
) {
    var open = true
        private set
    private val chunks = mutableListOf<ByteArray>()
    private val buffer = ByteArray(CAPTURE_CHUNK)

    fun take(budget: Int): Int =
        memScoped {
            if (!open) return 0
            val available = alloc<DWORDVar>()
            if (PeekNamedPipe(handle, null, 0u, null, available.ptr, null) == 0) {
                val error = GetLastError()
                if (error == ERROR_BROKEN_PIPE.toUInt() || error == ERROR_PIPE_NOT_CONNECTED.toUInt()) {
                    open = false
                    return 0
                }
                error("PeekNamedPipe failed with Win32 error $error")
            }
            val requested = minOf(available.value, buffer.size.toUInt())
            if (requested == 0u) return 0
            val read = alloc<DWORDVar>()
            if (buffer.usePinned { ReadFile(handle, it.addressOf(0), requested, read.ptr, null) } == 0) {
                val error = GetLastError()
                if (error == ERROR_BROKEN_PIPE.toUInt() || error == ERROR_PIPE_NOT_CONNECTED.toUInt()) {
                    open = false
                    return 0
                }
                error("ReadFile failed with Win32 error $error")
            }
            val n = read.value.toInt()
            val keep = minOf(n, budget)
            if (keep > 0) chunks.add(buffer.copyOf(keep))
            n
        }

    fun bytes(): ByteArray {
        val result = ByteArray(chunks.sumOf { it.size })
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(result, offset)
            offset += chunk.size
        }
        return result
    }
}
