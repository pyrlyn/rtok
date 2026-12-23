@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*
import rtok.sys.win32.*
import rtok.sys.winfs.*

private const val FSCTL_GET_REPARSE_POINT = 0x000900A8u
private const val REPARSE_BUFFER_BYTES = 16 * 1024
private const val IO_REPARSE_TAG_SYMLINK = 0xA000000Cu
private const val IO_REPARSE_TAG_MOUNT_POINT = 0xA0000003u
private const val SUBSTITUTE_OFFSET = 8
private const val SUBSTITUTE_LENGTH = 10
private const val SYMLINK_PATHS = 20
private const val MOUNT_POINT_PATHS = 16
private const val UNIX_EPOCH_FILETIME_TICKS = 116_444_736_000_000_000L
private const val NANOS_PER_FILETIME_TICK = 100L
private const val HIGH_WORD_SHIFT = 32
private const val LOW_WORD_MASK = 0xFFFF_FFFFuL

actual fun entryKind(p: String): EntryKind? {
    val info = runCatching { windowsPathInfo(p, followReparse = false) }.getOrNull() ?: return null
    return when {
        info.reparsePoint -> EntryKind.Symlink
        info.directory -> EntryKind.Dir
        else -> EntryKind.File
    }
}

actual fun readLink(p: String): String? {
    val flags = (FILE_FLAG_BACKUP_SEMANTICS or FILE_FLAG_OPEN_REPARSE_POINT).toUInt()
    val h = rtok_win_CreateFileW(p, FILE_READ_ATTRIBUTES.toUInt(), WIN_SHARE_ALL, null, OPEN_EXISTING.toUInt(), flags)
    if (h == INVALID_HANDLE_VALUE || h == null) return null
    try {
        return readReparseTarget(h)
    } finally {
        CloseHandle(h)
    }
}

private fun readReparseTarget(h: HANDLE): String? =
    memScoped {
        val buf = ByteArray(REPARSE_BUFFER_BYTES)
        val got = alloc<DWORDVar>()
        val ok = buf.usePinned { rtok_win_DeviceIoControl(h, FSCTL_GET_REPARSE_POINT, it.addressOf(0), buf.size.toUInt(), got.ptr) }
        if (ok == 0) return@memScoped null
        val data = buf.copyOf(got.value.toInt())
        val tag = if (data.size >= SYMLINK_PATHS) readU32(data, 0) else 0u
        val pathsOffset =
            when (tag) {
                IO_REPARSE_TAG_SYMLINK -> SYMLINK_PATHS
                IO_REPARSE_TAG_MOUNT_POINT -> MOUNT_POINT_PATHS
                else -> return@memScoped null
            }
        val offset = pathsOffset + readU16(data, SUBSTITUTE_OFFSET)
        val len = readU16(data, SUBSTITUTE_LENGTH)
        if (offset + len > data.size) return@memScoped null
        val raw = CharArray(len / 2) { readU16(data, offset + it * 2).toChar() }.concatToString()
        stripNtPrefix(raw)
    }

private const val NT_PREFIX_LEN = 4
private const val BYTE_MASK = 0xFF
private const val BYTE_SHIFT = 8
private const val WORD_SHIFT = 16

private fun stripNtPrefix(nt: String): String {
    if (!nt.startsWith("\\??\\")) return nt
    val rest = nt.substring(NT_PREFIX_LEN)
    return when {
        rest.length >= 2 && rest[1] == ':' && rest[0].isLetter() -> rest
        rest.startsWith("UNC\\") -> "\\\\" + rest.substring(NT_PREFIX_LEN)
        else -> "\\\\?\\" + rest
    }
}

private fun readU16(
    data: ByteArray,
    at: Int,
): Int = (data[at].toInt() and BYTE_MASK) or ((data[at + 1].toInt() and BYTE_MASK) shl BYTE_SHIFT)

private fun readU32(
    data: ByteArray,
    at: Int,
): UInt = (readU16(data, at) or (readU16(data, at + 2) shl WORD_SHIFT)).toUInt()

actual fun copyFile(
    src: String,
    dest: String,
) = writeBytes(dest, readBytes(src))

actual fun symlinkMeta(p: String): Meta =
    memScoped {
        val flags = (FILE_FLAG_BACKUP_SEMANTICS or FILE_FLAG_OPEN_REPARSE_POINT).toUInt()
        val h = rtok_win_CreateFileW(p, FILE_READ_ATTRIBUTES.toUInt(), WIN_SHARE_ALL, null, OPEN_EXISTING.toUInt(), flags)
        if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("stat $p")
        try {
            val info = alloc<BY_HANDLE_FILE_INFORMATION>()
            if (rtok_win_GetFileInformationByHandle(h, info.ptr) == 0) throw winIoError("GetFileInformationByHandle $p")
            val attr = info.dwFileAttributes
            val kind =
                when {
                    attr and FILE_ATTRIBUTE_REPARSE_POINT.toUInt() != 0u -> EntryKind.Symlink
                    attr and FILE_ATTRIBUTE_DIRECTORY.toUInt() != 0u -> EntryKind.Dir
                    else -> EntryKind.File
                }
            val size = ((info.nFileSizeHigh.toULong() shl HIGH_WORD_SHIFT) or info.nFileSizeLow.toULong()).toLong()
            val ticks = (info.ftLastWriteTime.dwHighDateTime.toULong() shl HIGH_WORD_SHIFT) or info.ftLastWriteTime.dwLowDateTime.toULong()
            val mtimeNanos = (ticks.toLong() - UNIX_EPOCH_FILETIME_TICKS) * NANOS_PER_FILETIME_TICK
            val ino = ((info.nFileIndexHigh.toULong() shl HIGH_WORD_SHIFT) or info.nFileIndexLow.toULong()).toLong()
            Meta(kind, size, size, info.nNumberOfLinks.toLong(), info.dwVolumeSerialNumber.toLong(), ino, mtimeNanos)
        } finally {
            CloseHandle(h)
        }
    }

actual fun setModified(
    p: String,
    nanos: Long,
) = memScoped {
    val flags = (FILE_FLAG_BACKUP_SEMANTICS or FILE_FLAG_OPEN_REPARSE_POINT).toUInt()
    val h = rtok_win_CreateFileW(p, FILE_WRITE_ATTRIBUTES.toUInt(), WIN_SHARE_ALL, null, OPEN_EXISTING.toUInt(), flags)
    if (h == INVALID_HANDLE_VALUE || h == null) throw winIoError("open for setModified $p")
    try {
        val ticks = (nanos / NANOS_PER_FILETIME_TICK + UNIX_EPOCH_FILETIME_TICKS).toULong()
        val ft = alloc<FILETIME>()
        ft.dwLowDateTime = (ticks and LOW_WORD_MASK).toUInt()
        ft.dwHighDateTime = (ticks shr HIGH_WORD_SHIFT).toUInt()
        if (rtok_win_SetFileTime(h, ft.ptr, ft.ptr) == 0) throw winIoError("SetFileTime $p")
    } finally {
        CloseHandle(h)
    }
}

actual fun moveToTrash(path: String) =
    memScoped {
        val abs = windowsAbsolutePath(path)
        val wide = allocArray<UShortVar>(abs.length + 2)
        abs.forEachIndexed { i, c -> wide[i] = c.code.toUShort() }
        wide[abs.length] = 0u
        wide[abs.length + 1] = 0u
        val rc = rtok_win_move_to_trash(wide)
        if (rc != 0) throw IoException(IoException.Kind.Other, "trash $path failed: Win32 error $rc")
    }
