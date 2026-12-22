@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.ULARGE_INTEGER
import rtok.sys.winfs.rtok_win_GetDiskFreeSpaceExW
import rtok.sys.winfs.rtok_win_last_error

/** Free bytes available to the calling user on the volume containing [path]. */
fun freeBytes(path: String): Long =
    memScoped {
        val avail = alloc<ULARGE_INTEGER>()
        if (rtok_win_GetDiskFreeSpaceExW(path, avail.ptr) == 0) {
            throw IoException(winIoKind(rtok_win_last_error()), "GetDiskFreeSpaceExW $path failed")
        }
        avail.QuadPart.toLong()
    }
