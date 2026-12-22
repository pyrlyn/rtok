@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.native.concurrent.ObsoleteWorkersApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import kotlin.concurrent.AtomicInt
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker

private const val WATCH_BUF_BYTES = 64 * 1024
private val WATCH_FILTER: UInt =
    (FILE_NOTIFY_CHANGE_FILE_NAME or FILE_NOTIFY_CHANGE_DIR_NAME or FILE_NOTIFY_CHANGE_LAST_WRITE or FILE_NOTIFY_CHANGE_CREATION or FILE_NOTIFY_CHANGE_SIZE).toUInt()
private const val WATCH_STOP_WAIT_MS = 250u

private class WindowsWatch(
    private val root: String,
    private val dirHandle: HANDLE,
    private val stopEvent: HANDLE,
) : FsWatch {
    private val queue = FsEventQueue()
    private val stop = AtomicInt(0)
    private val worker = Worker.start(name = "rtok-win-watch")

    init {
        val dirVal = dirHandle.rawValue.toLong()
        val stopVal = stopEvent.rawValue.toLong()
        worker.execute(TransferMode.SAFE, { Triple(root, Triple(dirVal, stopVal, stop), queue) }) { (r, state, q) ->
            val (dv, sv, flag) = state
            watchLoop(r, dv.toCPointer()!!, sv.toCPointer()!!, flag, q)
        }
    }

    override fun next(timeoutMs: Long): FsEvent? = queue.next(timeoutMs)

    override fun close() {
        stop.value = 1
        SetEvent(stopEvent)
        CancelIoEx(dirHandle, null)
        worker.requestTermination(processScheduledJobs = false).result
        queue.end()
        CloseHandle(stopEvent)
        CloseHandle(dirHandle)
    }
}

private fun watchLoop(
    root: String,
    dirHandle: HANDLE,
    stopEvent: HANDLE,
    stop: AtomicInt,
    queue: FsEventQueue,
) = memScoped {
    val buf = ByteArray(WATCH_BUF_BYTES)
    val ioEvent =
        CreateEventW(null, 1, 0, null) ?: run {
            queue.end()
            return@memScoped
        }
    try {
        val overlapped = alloc<OVERLAPPED>()
        val transferred = alloc<DWORDVar>()
        val handles = allocArray<HANDLEVar>(2)
        handles[0] = ioEvent
        handles[1] = stopEvent
        var active = true
        while (active && stop.value == 0) {
            ResetEvent(ioEvent)
            overlapped.hEvent = ioEvent
            val ok =
                buf.usePinned { pinned ->
                    ReadDirectoryChangesW(dirHandle, pinned.addressOf(0), buf.size.toUInt(), 1, WATCH_FILTER, null, overlapped.ptr, null)
                }
            if (ok == 0) {
                queue.push(FsEvent(emptyList(), rescan = true))
                active = false
            } else {
                active = awaitAndDispatchWatch(dirHandle, overlapped, transferred, handles, stop, queue, root, buf)
            }
        }
    } finally {
        CloseHandle(ioEvent)
        queue.end()
    }
}

private fun awaitAndDispatchWatch(
    dirHandle: HANDLE,
    overlapped: OVERLAPPED,
    transferred: DWORDVar,
    handles: CArrayPointer<HANDLEVar>,
    stop: kotlin.concurrent.AtomicInt,
    queue: FsEventQueue,
    root: String,
    buf: ByteArray,
): Boolean {
    val waited = WaitForMultipleObjects(2u, handles, 0, WATCH_STOP_WAIT_MS)
    return when {
        waited == WAIT_TIMEOUT.toUInt() -> {
            true
        }

        waited != WAIT_OBJECT_0 || stop.value != 0 -> {
            false
        }

        GetOverlappedResult(dirHandle, overlapped.ptr, transferred.ptr, 0) == 0 -> {
            queue.push(FsEvent(emptyList(), rescan = true))
            false
        }

        else -> {
            val n = transferred.value.toInt()
            queue.push(if (n == 0) FsEvent(emptyList(), rescan = true) else parseNotifyBuffer(root, buf, n))
            true
        }
    }
}

private fun parseNotifyBuffer(
    root: String,
    buf: ByteArray,
    size: Int,
): FsEvent {
    val paths = ArrayList<String>()
    buf.usePinned { pin ->
        var off = 0
        while (off < size) {
            val info = (pin.addressOf(off)).reinterpret<FILE_NOTIFY_INFORMATION>().pointed
            val charCount = info.FileNameLength.toInt() / 2
            val rel = CharArray(charCount) { info.FileName[it].toInt().toChar() }.concatToString()
            paths += if (rel.isEmpty()) root else join(root, rel)
            val next = info.NextEntryOffset.toInt()
            if (next == 0) break
            off += next
        }
    }
    return FsEvent(paths, rescan = false)
}

actual fun watchRecursive(root: String): FsWatch {
    val share = (FILE_SHARE_READ or FILE_SHARE_WRITE or FILE_SHARE_DELETE).toUInt()
    val flags = (FILE_FLAG_BACKUP_SEMANTICS or FILE_FLAG_OVERLAPPED).toUInt()
    val dir = CreateFileW(root, FILE_LIST_DIRECTORY.toUInt(), share, null, OPEN_EXISTING.toUInt(), flags, null)
    if (dir == INVALID_HANDLE_VALUE || dir == null) {
        throw IoException(IoException.Kind.Other, "CreateFileW watch $root failed: ${GetLastError()}")
    }
    val stopEvent = CreateEventW(null, 1, 0, null)
    if (stopEvent == null) {
        CloseHandle(dir)
        throw IoException(IoException.Kind.Other, "CreateEventW watch $root failed: ${GetLastError()}")
    }
    return WindowsWatch(root, dir, stopEvent)
}
