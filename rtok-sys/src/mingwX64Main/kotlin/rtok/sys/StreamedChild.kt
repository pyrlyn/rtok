@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.WindowsProcess
import rtok.sys.winfs.*
import kotlin.time.TimeSource

/** Windows streamed child (stdin on NUL, stdout+stderr piped and polled via PeekNamedPipe). */
class StreamedChild private constructor(
    private val proc: WindowsProcess,
    outHandle: HANDLE,
    errHandle: HANDLE,
) {
    val pid: Int get() = proc.pid
    private val handles = arrayOf<HANDLE?>(outHandle, errHandle)
    private val partial = arrayOf(Bytes(), Bytes())
    private var status: Int? = null

    val drained: Boolean get() = handles.all { it == null }

    fun pump(
        timeoutMs: Int,
        line: (Boolean, String) -> Unit,
    ) {
        if (drained) return
        val deadline = TimeSource.Monotonic.markNow() + with(kotlin.time.Duration) { timeoutMs.milliseconds }
        while (true) {
            var didWork = false
            for (i in 0..1) {
                val h = handles[i] ?: continue
                val avail =
                    memScoped {
                        val a = alloc<DWORDVar>()
                        if (PeekNamedPipe(h, null, 0u, null, a.ptr, null) == 0) -1 else a.value.toInt()
                    }
                when {
                    avail < 0 -> {
                        finish(i, line)
                        didWork = true
                    }

                    avail > 0 -> {
                        readOne(i, h, minOf(avail, CHUNK), line)
                        didWork = true
                    }
                }
            }
            if (didWork || deadline.hasPassedNow()) return
            sleepMillis(POLL_SLEEP_MS)
        }
    }

    private fun readOne(
        i: Int,
        h: HANDLE,
        want: Int,
        line: (Boolean, String) -> Unit,
    ) {
        val buf = ByteArray(want)
        val n =
            memScoped {
                val got = alloc<DWORDVar>()
                val ok = buf.usePinned { rtok_win_ReadFile(h, it.addressOf(0), want.toUInt(), got.ptr) }
                if (ok == 0) -1 else got.value.toInt()
            }
        if (n > 0) split(i, buf.copyOf(n), line) else finish(i, line)
    }

    private fun finish(
        i: Int,
        line: (Boolean, String) -> Unit,
    ) {
        handles[i]?.let { CloseHandle(it) }
        handles[i] = null
        partial[i].toByteArray().takeIf { it.isNotEmpty() }?.let { line(i == 1, it.decodeToString()) }
        partial[i] = Bytes()
    }

    private fun split(
        i: Int,
        chunk: ByteArray,
        line: (Boolean, String) -> Unit,
    ) {
        var start = 0
        for (j in chunk.indices) {
            if (chunk[j] != '\n'.code.toByte()) continue
            chunk.copyOfRange(start, j).let { partial[i].write(it, it.size) }
            line(i == 1, partial[i].toByteArray().decodeToString())
            partial[i] = Bytes()
            start = j + 1
        }
        if (start < chunk.size) chunk.copyOfRange(start, chunk.size).let { partial[i].write(it, it.size) }
    }

    fun tryWait(): Int? {
        if (status != null) return status
        proc.waitFor(0)?.let { status = it.toInt() }
        return status
    }

    fun kill(line: (Boolean, String) -> Unit) {
        if (status == null) {
            runCatching { proc.terminate() }
            status = proc.waitFor(KILL_WAIT_MS)?.toInt() ?: -1
        }
        drain(line)
        proc.close()
    }

    fun drain(line: (Boolean, String) -> Unit) {
        var tries = DRAIN_TRIES
        while (!drained && tries-- > 0) pump(DRAIN_MS, line)
        for (i in 0..1) if (handles[i] != null) finish(i, line)
    }

    companion object {
        private const val CHUNK = 64 * 1024
        private const val DRAIN_MS = 100
        private const val DRAIN_TRIES = 20
        private const val POLL_SLEEP_MS = 5L
        private const val KILL_WAIT_MS = 5_000

        fun spawn(
            program: String,
            args: List<String>,
        ): StreamedChild =
            memScoped {
                val sa =
                    alloc<SECURITY_ATTRIBUTES>().apply {
                        nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
                        bInheritHandle = 1
                    }
                val nul = CreateFileW("NUL", GENERIC_READ, WIN_SHARE_ALL, sa.ptr, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt(), null)!!
                val outR = alloc<HANDLEVar>()
                val outW = alloc<HANDLEVar>()
                val errR = alloc<HANDLEVar>()
                val errW = alloc<HANDLEVar>()
                CreatePipe(outR.ptr, outW.ptr, sa.ptr, 0u)
                CreatePipe(errR.ptr, errW.ptr, sa.ptr, 0u)
                SetHandleInformation(outR.value, HANDLE_FLAG_INHERIT.toUInt(), 0u)
                SetHandleInformation(errR.value, HANDLE_FLAG_INHERIT.toUInt(), 0u)
                val proc =
                    try {
                        WindowsProcess.startRedirected(
                            executable = program,
                            arguments = args,
                            workingDirectory = null,
                            stdin = nul,
                            outputs = listOf(outW.value!!, errW.value!!),
                            environment = emptyMap(),
                        )
                    } finally {
                        CloseHandle(nul)
                        CloseHandle(outW.value)
                        CloseHandle(errW.value)
                    }
                StreamedChild(proc, outR.value!!, errR.value!!)
            }

        fun spawnDaemon(
            program: String,
            args: List<String>,
        ): Int? =
            memScoped {
                val sa =
                    alloc<SECURITY_ATTRIBUTES>().apply {
                        nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
                        bInheritHandle = 1
                    }
                val nulIn = CreateFileW("NUL", GENERIC_READ, WIN_SHARE_ALL, sa.ptr, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt(), null) ?: return null
                val nulOut =
                    CreateFileW("NUL", GENERIC_WRITE.toUInt(), WIN_SHARE_ALL, sa.ptr, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt(), null) ?: run {
                        CloseHandle(nulIn)
                        return null
                    }
                val proc =
                    runCatching {
                        WindowsProcess.startRedirected(program, args, null, nulIn, listOf(nulOut, nulOut), emptyMap())
                    }.getOrNull()
                CloseHandle(nulIn)
                CloseHandle(nulOut)
                val id = proc?.pid
                proc?.close()
                id
            }
    }
}
