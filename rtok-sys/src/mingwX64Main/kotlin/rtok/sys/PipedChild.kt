@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.WindowsProcess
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

    private fun flush() {
        val h = inHandle ?: return
        while (queue.isNotEmpty()) {
            val front = queue.first()
            val len = front.size - head
            val wrote =
                memScoped {
                    val put = alloc<DWORDVar>()
                    val ok = front.usePinned { rtok_win_WriteFile(h, it.addressOf(head), len.toUInt(), put.ptr) }
                    if (ok == 0) -1 else put.value.toInt()
                }
            if (wrote <= 0) {
                closeInput()
                return
            }
            head += wrote
            if (head >= front.size) {
                queue.removeFirst()
                head = 0
            }
        }
        if (closeWhenDrained && queue.isEmpty()) closeInput()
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
                val sa =
                    alloc<SECURITY_ATTRIBUTES>().apply {
                        nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
                        bInheritHandle = 1
                    }
                val inRead = alloc<HANDLEVar>()
                val inWrite = alloc<HANDLEVar>()
                if (CreatePipe(inRead.ptr, inWrite.ptr, sa.ptr, 0u) == 0) throw winIoError("CreatePipe stdin")
                SetHandleInformation(inWrite.value, HANDLE_FLAG_INHERIT.toUInt(), 0u)
                val outRead = alloc<HANDLEVar>()
                val outWrite = alloc<HANDLEVar>()
                if (!inheritStdout) {
                    if (CreatePipe(outRead.ptr, outWrite.ptr, sa.ptr, 0u) == 0) {
                        CloseHandle(inRead.value)
                        CloseHandle(inWrite.value)
                        throw winIoError("CreatePipe stdout")
                    }
                    SetHandleInformation(outRead.value, HANDLE_FLAG_INHERIT.toUInt(), 0u)
                }
                val stdOut = if (inheritStdout) GetStdHandle(STD_OUTPUT_HANDLE)!! else outWrite.value!!
                val stdErr =
                    when {
                        inheritStderr -> {
                            GetStdHandle(STD_ERROR_HANDLE)!!
                        }

                        stderrPath != null -> {
                            rtok_win_CreateFileW(stderrPath, GENERIC_WRITE.toUInt(), WIN_SHARE_ALL, sa.ptr, CREATE_ALWAYS.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
                                ?: throw winIoError("open stderr $stderrPath")
                        }

                        else -> {
                            CreateFileW("NUL", GENERIC_WRITE.toUInt(), WIN_SHARE_ALL, sa.ptr, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt(), null)!!
                        }
                    }
                val proc =
                    try {
                        WindowsProcess.startRedirected(
                            executable = program,
                            arguments = args,
                            workingDirectory = cwd,
                            stdin = inRead.value!!,
                            outputs = listOf(stdOut, stdErr),
                            environment = extraEnv,
                        )
                    } finally {
                        CloseHandle(inRead.value)
                        if (!inheritStdout) CloseHandle(outWrite.value)
                        if (!inheritStderr) CloseHandle(stdErr)
                    }
                PipedChild(proc, inWrite.value, if (inheritStdout) null else outRead.value)
            }
    }
}
