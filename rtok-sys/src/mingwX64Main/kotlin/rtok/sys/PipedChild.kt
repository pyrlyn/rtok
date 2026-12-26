@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.WindowsProcess
import rtok.sys.win32.windowsAbsolutePath
import rtok.sys.winfs.*
import kotlin.time.TimeSource

/** Windows piped child using anonymous pipes + PeekNamedPipe for single-threaded non-blocking I/O. */
class PipedChild private constructor(
    private val proc: WindowsProcess,
    private var inHandle: HANDLE?,
    private var outHandle: HANDLE?,
) {
    val pid: Int get() = proc.pid
    private val queue = ArrayDeque<ByteArray>()
    private var head = 0
    private var status: Int? = null
    private var reaped = false
    private var closeWhenDrained = false

    val pending: Int get() = queue.sumOf { it.size } - head

    fun send(bytes: ByteArray): Boolean {
        if (inHandle == null) return false
        if (bytes.isNotEmpty()) queue.addLast(bytes)
        flush()
        return inHandle != null
    }

    fun finishInput() {
        closeWhenDrained = true
        flush()
    }

    fun closeInput() {
        inHandle?.let { CloseHandle(it) }
        inHandle = null
        queue.clear()
        head = 0
    }

    /** Writes what the child's pipe takes now. When it is full the child has to read, and may be waiting for us to read first. */
    private fun flush() {
        val h = inHandle ?: return
        var wrote = 1
        while (wrote > 0 && queue.isNotEmpty()) {
            val front = queue.first()
            wrote = offer(h, front, head)
            head += maxOf(wrote, 0)
            if (head >= front.size) {
                queue.removeFirst()
                head = 0
            }
        }
        if (wrote < 0 || (closeWhenDrained && queue.isEmpty())) closeInput()
    }

    fun awaitReadable(fd: Int): Pair<Boolean, Boolean> {
        val h = outHandle ?: return true to false
        while (true) {
            flush()
            val childReady = peekAvailable(h) != 0
            val otherReady = fd == 0 && stdinReadable(0)
            if (childReady || otherReady) return childReady to otherReady
            sleepMillis(POLL_SLEEP_MS)
        }
    }

    fun drainInput(): Boolean {
        while (inHandle != null && queue.isNotEmpty()) {
            flush()
            if (queue.isNotEmpty()) sleepMillis(POLL_SLEEP_MS)
        }
        if (closeWhenDrained) closeInput()
        return inHandle != null || closeWhenDrained
    }

    fun read(deadline: TimeSource.Monotonic.ValueTimeMark): ByteArray? {
        val h = outHandle ?: return ByteArray(0)
        var result: ByteArray? = null
        var done = false
        while (!done) {
            flush()
            val avail = peekAvailable(h)
            when {
                avail < 0 -> {
                    CloseHandle(h)
                    outHandle = null
                    result = ByteArray(0)
                    done = true
                }

                avail > 0 -> {
                    result = readPipeChunk(h, minOf(avail, READ_CHUNK))
                    done = true
                }

                deadline.hasPassedNow() -> {
                    done = true
                }

                else -> {
                    sleepMillis(POLL_SLEEP_MS)
                }
            }
        }
        return result
    }

    private fun readPipeChunk(
        h: HANDLE,
        want: Int,
    ): ByteArray {
        val buf = ByteArray(want)
        val n =
            memScoped {
                val got = alloc<DWORDVar>()
                val ok = buf.usePinned { rtok_win_ReadFile(h, it.addressOf(0), want.toUInt(), got.ptr) }
                if (ok == 0) -1 else got.value.toInt()
            }
        return if (n <= 0) {
            CloseHandle(h)
            outHandle = null
            ByteArray(0)
        } else {
            buf.copyOf(n)
        }
    }

    fun tryWait(): Int? {
        if (reaped) return status
        val code = proc.waitFor(0)
        if (code != null) {
            reaped = true
            status = code.toInt()
        }
        return status
    }

    fun waitExit(): Int {
        if (!reaped) {
            status = proc.waitFor(Int.MAX_VALUE)?.toInt() ?: -1
            reaped = true
        }
        return status ?: -1
    }

    fun kill() {
        closeInput()
        outHandle?.let { CloseHandle(it) }
        outHandle = null
        if (!reaped) {
            runCatching { proc.terminate() }
            status = proc.waitFor(KILL_WAIT_MS)?.toInt() ?: -1
            reaped = true
        }
        proc.close()
    }

    companion object {
        private const val READ_CHUNK = 64 * 1024
        private const val POLL_SLEEP_MS = 5L
        private const val KILL_WAIT_MS = 5_000

        private fun peekAvailable(h: HANDLE): Int =
            memScoped {
                val avail = alloc<DWORDVar>()
                if (PeekNamedPipe(h, null, 0u, null, avail.ptr, null) == 0) -1 else avail.value.toInt()
            }

        fun spawn(
            program: String,
            args: List<String>,
            cwd: String? = null,
            extraEnv: Map<String, String> = emptyMap(),
            stderrPath: String? = null,
            inheritStderr: Boolean = false,
            inheritStdout: Boolean = false,
        ): PipedChild =
            memScoped {
                // Resolved before any handle exists, so an unknown command has nothing to leak.
                val executable = resolveExecutable(program)
                val sa =
                    alloc<SECURITY_ATTRIBUTES>().apply {
                        nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
                        bInheritHandle = 1
                    }
                val ours = ArrayList<HANDLE>()
                val childs = ArrayList<HANDLE>()
                var child: PipedChild? = null
                try {
                    val (inRead, inWrite) = pipe(sa.ptr, childReads = true)
                    childs += inRead
                    ours += inWrite
                    val mode = alloc<DWORDVar>().apply { value = PIPE_NOWAIT.toUInt() }
                    if (SetNamedPipeHandleState(inWrite, mode.ptr, null, null) == 0) throw winIoError("non-blocking stdin pipe", GetLastError())
                    var outRead: HANDLE? = null
                    val stdOut =
                        if (inheritStdout) {
                            GetStdHandle(STD_OUTPUT_HANDLE)!!
                        } else {
                            val (read, write) = pipe(sa.ptr, childReads = false)
                            childs += write
                            ours += read
                            outRead = read
                            write
                        }
                    val stdErr =
                        if (inheritStderr) {
                            GetStdHandle(STD_ERROR_HANDLE)!!
                        } else {
                            val disposition = if (stderrPath == null) OPEN_EXISTING else CREATE_ALWAYS
                            openChildStream(stderrPath ?: "NUL", GENERIC_WRITE.toUInt(), sa.ptr, disposition.toUInt()).also { childs += it }
                        }
                    val proc =
                        WindowsProcess.startRedirected(
                            executable = executable,
                            arguments = args,
                            workingDirectory = cwd?.let(::windowsAbsolutePath),
                            stdin = inRead,
                            outputs = listOf(stdOut, stdErr),
                            environment = extraEnv,
                        )
                    PipedChild(proc, inWrite, outRead).also { child = it }
                } finally {
                    childs.forEach { CloseHandle(it) }
                    if (child == null) ours.forEach { CloseHandle(it) }
                }
            }
    }
}

private const val PIPE_BUFFER_BYTES = 64 * 1024
private const val WRITE_CHUNK = 4 * 1024

/** Bytes of [body] from [from] that the non-blocking pipe [h] took, 0 when it is full, -1 when it is broken. */
private fun offer(
    h: HANDLE,
    body: ByteArray,
    from: Int,
): Int =
    memScoped {
        // Such a pipe takes nothing at all when a write exceeds its free space, so offer small pieces.
        val len = minOf(body.size - from, WRITE_CHUNK)
        val put = alloc<DWORDVar>()
        val ok = body.usePinned { rtok_win_WriteFile(h, it.addressOf(from), len.toUInt(), put.ptr) }
        if (ok == 0) -1 else put.value.toInt()
    }

/** An anonymous pipe as (read, write) of which only the child's end is inheritable. */
internal fun MemScope.pipe(
    inheritable: LPSECURITY_ATTRIBUTES,
    childReads: Boolean,
): Pair<HANDLE, HANDLE> {
    val read = alloc<HANDLEVar>()
    val write = alloc<HANDLEVar>()
    if (CreatePipe(read.ptr, write.ptr, inheritable, PIPE_BUFFER_BYTES.toUInt()) == 0) throw winIoError("CreatePipe", GetLastError())
    val ends = read.value!! to write.value!!
    SetHandleInformation(if (childReads) ends.second else ends.first, HANDLE_FLAG_INHERIT.toUInt(), 0u)
    return ends
}

/** [path] opened as an inheritable standard stream of a child. */
internal fun openChildStream(
    path: String,
    access: UInt,
    inheritable: LPSECURITY_ATTRIBUTES,
    disposition: UInt = OPEN_EXISTING.toUInt(),
): HANDLE {
    val h = rtok_win_CreateFileW(path, access, WIN_SHARE_ALL, inheritable, disposition, FILE_ATTRIBUTE_NORMAL.toUInt())
    if (h == null || h == INVALID_HANDLE_VALUE) throw winIoError("open $path")
    return h
}
