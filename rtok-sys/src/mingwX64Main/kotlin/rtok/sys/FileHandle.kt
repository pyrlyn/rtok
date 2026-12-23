@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.winfs.rtok_win_CreateFileW
import rtok.sys.winfs.rtok_win_GetFileInformationByHandle

/** Windows handle-identity wrapper matching `same_file::Handle` (volume serial + 64-bit file index). */
class FileHandle private constructor(
    private val handle: HANDLE,
    private val dev: Long,
    private val ino: Long,
) : AutoCloseable {
    fun sameFile(other: FileHandle?): Boolean = other != null && dev == other.dev && ino == other.ino

    fun readAll(): ByteArray? =
        memScoped {
            val zero = alloc<LARGE_INTEGER>().apply { QuadPart = 0L }
            if (SetFilePointerEx(handle, zero.readValue(), null, FILE_BEGIN.toUInt()) == 0) return@memScoped null
            runCatching { readHandleAll(handle) }.getOrNull()
        }

    private fun readHandleAll(h: HANDLE): ByteArray {
        val chunks = ArrayList<ByteArray>()
        val buf = ByteArray(65536)
        memScoped {
            val got = alloc<DWORDVar>()
            while (true) {
                val ok = buf.usePinned { ReadFile(h, it.addressOf(0), buf.size.toUInt(), got.ptr, null) }
                if (ok == 0) error("ReadFile failed: ${GetLastError()}")
                val n = got.value.toInt()
                if (n <= 0) break
                chunks += buf.copyOf(n)
            }
        }
        val out = ByteArray(chunks.sumOf { it.size })
        var pos = 0
        for (c in chunks) {
            c.copyInto(out, pos)
            pos += c.size
        }
        return out
    }

    override fun close() {
        CloseHandle(handle)
    }

    companion object {
        fun open(path: String): FileHandle? {
            val h = rtok_win_CreateFileW(path, GENERIC_READ, WIN_SHARE_ALL, null, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt())
            if (h == INVALID_HANDLE_VALUE || h == null) return null
            val id =
                memScoped {
                    val info = alloc<BY_HANDLE_FILE_INFORMATION>()
                    if (rtok_win_GetFileInformationByHandle(h, info.ptr) == 0) {
                        null
                    } else {
                        val ino = (info.nFileIndexHigh.toULong() shl 32) or info.nFileIndexLow.toULong()
                        info.dwVolumeSerialNumber.toLong() to ino.toLong()
                    }
                }
            return id?.let { (dev, ino) -> FileHandle(h, dev, ino) } ?: null.also { CloseHandle(h) }
        }
    }
}
