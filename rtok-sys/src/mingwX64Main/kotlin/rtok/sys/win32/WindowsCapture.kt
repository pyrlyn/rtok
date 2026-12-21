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

/** Invoke a known executable without a shell. Only its three explicit standard handles can be inherited. */
internal fun captureWindows(
    executable: String,
    arguments: List<String>,
    workingDirectory: String? = null,
    cap: Int = 64 * 1024,
    timeoutMillis: Int? = null,
    stdinFile: String? = null,
    environment: Map<String, String> = emptyMap(),
): WindowsCapture {
    require(stdinFile == null || '\u0000' !in stdinFile)
    require(cap >= 0)
    require(timeoutMillis == null || timeoutMillis >= 0)
    return memScoped {
        val attributes = alloc<SECURITY_ATTRIBUTES>()
        attributes.nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
        attributes.lpSecurityDescriptor = null
        attributes.bInheritHandle = 1
        val readHandles = mutableListOf<HANDLE>()
        val writeHandles = mutableListOf<HANDLE>()
        val readers = mutableListOf<OutputPipe>()
        var stdin: HANDLE? = null
        try {
            repeat(2) {
                val read = alloc<CPointerVarOf<HANDLE>>()
                val write = alloc<CPointerVarOf<HANDLE>>()
                if (CreatePipe(read.ptr, write.ptr, attributes.ptr, 0u) == 0) win32Failure("CreatePipe")
                val r = checkNotNull(read.value)
                val w = checkNotNull(write.value)
                readHandles.add(r)
                writeHandles.add(w)
                if (SetHandleInformation(r, HANDLE_FLAG_INHERIT.toUInt(), 0u) == 0) {
                    win32Failure("SetHandleInformation")
                }
                readers.add(OutputPipe(r))
            }
            stdin = CreateFileW(
                stdinFile ?: "NUL",
                GENERIC_READ,
                (FILE_SHARE_READ or FILE_SHARE_WRITE).toUInt(),
                attributes.ptr,
                OPEN_EXISTING.toUInt(),
                FILE_ATTRIBUTE_NORMAL.toUInt(),
                null,
            )
            if (stdin == null || stdin == INVALID_HANDLE_VALUE) win32Failure("CreateFileW(stdin)")
            WindowsProcess.startRedirected(executable, arguments, workingDirectory, stdin, writeHandles, environment).use { child ->
                writeHandles.forEach { CloseHandle(it) }
                writeHandles.clear()
                CloseHandle(stdin)
                stdin = null
                try {
                    collectOutput(child, readers, cap, timeoutMillis)
                } catch (failure: Exception) {
                    runCatching {
                        if (child.waitFor(0) == null) {
                            child.terminate()
                            child.waitFor(5_000)
                        }
                    }.exceptionOrNull()?.let { failure.addSuppressed(it) }
                    throw failure
                }
            }
        } finally {
            readHandles.forEach { CloseHandle(it) }
            writeHandles.forEach { CloseHandle(it) }
            if (stdin != null && stdin != INVALID_HANDLE_VALUE) CloseHandle(stdin)
        }
    }
}

private fun collectOutput(
    child: WindowsProcess,
    pipes: List<OutputPipe>,
    cap: Int,
    timeoutMillis: Int?,
): WindowsCapture {
    var budget = cap
    var dropped = 0L
    var code: UInt? = null
    val deadline = timeoutMillis?.let { TimeSource.Monotonic.markNow() + it.milliseconds }
    var drainDeadline: TimeSource.Monotonic.ValueTimeMark? = null
    while (true) {
        if (code == null) {
            code = child.waitFor(0)
            if (code != null) drainDeadline = TimeSource.Monotonic.markNow() + 200.milliseconds
        }
        if (code != null && (pipes.none { it.open } || drainDeadline?.hasPassedNow() == true)) break
        if (code == null && deadline?.hasPassedNow() == true) {
            child.terminate()
            check(child.waitFor(5_000) != null) { "Timed-out child could not be reaped" }
            error("Windows child timed out after ${timeoutMillis}ms")
        }
        var consumed = 0
        for (pipe in pipes) {
            val n = pipe.take(budget)
            consumed += n
            val keep = minOf(n, budget)
            budget -= keep
            dropped += n - keep
        }
        if (consumed == 0 && (code == null || pipes.any { it.open })) Sleep(10u)
    }
    return WindowsCapture(pipes[0].bytes(), pipes[1].bytes(), checkNotNull(code), dropped)
}

private class OutputPipe(private val handle: HANDLE) {
    var open = true
        private set
    private val chunks = mutableListOf<ByteArray>()
    private val buffer = ByteArray(64 * 1024)

    fun take(budget: Int): Int = memScoped {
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
