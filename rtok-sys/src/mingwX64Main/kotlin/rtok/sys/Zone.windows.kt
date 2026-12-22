@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*

private const val UNIX_EPOCH_FILETIME_TICKS = 116_444_736_000_000_000L
private const val FILETIME_TICKS_PER_SECOND = 10_000_000L
private const val HIGH_WORD_SHIFT = 32
private const val LOW_WORD_MASK = 0xFFFF_FFFFuL

/** Calendar day buckets on Windows via UTC/local FILETIME conversion. */
class Zone private constructor(
    private val name: String?,
) {
    companion object {
        fun system() = Zone(null)

        fun named(tz: String): Zone? = if (tz.equals("UTC", ignoreCase = true) || tz.equals("Etc/UTC", ignoreCase = true)) Zone("UTC") else null
    }

    val iana: String? get() = name

    fun date(epoch: Long): CivilDate =
        memScoped {
            val ticks = (epoch * FILETIME_TICKS_PER_SECOND + UNIX_EPOCH_FILETIME_TICKS).toULong()
            val utcFt = alloc<FILETIME>()
            utcFt.dwLowDateTime = (ticks and LOW_WORD_MASK).toUInt()
            utcFt.dwHighDateTime = (ticks shr HIGH_WORD_SHIFT).toUInt()
            val targetFt =
                if (name == "UTC") {
                    utcFt
                } else {
                    alloc<FILETIME>().also { FileTimeToLocalFileTime(utcFt.ptr, it.ptr) }
                }
            val st = alloc<SYSTEMTIME>()
            FileTimeToSystemTime(targetFt.ptr, st.ptr)
            CivilDate(st.wYear.toInt(), st.wMonth.toInt(), st.wDay.toInt())
        }

    fun minute(epoch: Long): String =
        memScoped {
            val ticks = (epoch * FILETIME_TICKS_PER_SECOND + UNIX_EPOCH_FILETIME_TICKS).toULong()
            val utcFt = alloc<FILETIME>()
            utcFt.dwLowDateTime = (ticks and LOW_WORD_MASK).toUInt()
            utcFt.dwHighDateTime = (ticks shr HIGH_WORD_SHIFT).toUInt()
            val targetFt =
                if (name == "UTC") {
                    utcFt
                } else {
                    alloc<FILETIME>().also { FileTimeToLocalFileTime(utcFt.ptr, it.ptr) }
                }
            val st = alloc<SYSTEMTIME>()
            FileTimeToSystemTime(targetFt.ptr, st.ptr)
            val p = { n: Int -> n.toString().padStart(2, '0') }
            "${CivilDate(st.wYear.toInt(), st.wMonth.toInt(), st.wDay.toInt())} ${p(st.wHour.toInt())}:${p(st.wMinute.toInt())}"
        }

    /** [epoch] (unix seconds) as `HH:MM:SS` in this zone. */
    fun hms(epoch: Long): String =
        memScoped {
            val ticks = (epoch * FILETIME_TICKS_PER_SECOND + UNIX_EPOCH_FILETIME_TICKS).toULong()
            val utcFt = alloc<FILETIME>()
            utcFt.dwLowDateTime = (ticks and LOW_WORD_MASK).toUInt()
            utcFt.dwHighDateTime = (ticks shr HIGH_WORD_SHIFT).toUInt()
            val targetFt =
                if (name == "UTC") {
                    utcFt
                } else {
                    alloc<FILETIME>().also { FileTimeToLocalFileTime(utcFt.ptr, it.ptr) }
                }
            val st = alloc<SYSTEMTIME>()
            FileTimeToSystemTime(targetFt.ptr, st.ptr)
            val p = { n: Int -> n.toString().padStart(2, '0') }
            "${p(st.wHour.toInt())}:${p(st.wMinute.toInt())}:${p(st.wSecond.toInt())}"
        }

    fun startOf(day: CivilDate): Long =
        memScoped {
            val st = alloc<SYSTEMTIME>()
            st.wYear = day.year.toUShort()
            st.wMonth = day.month.toUShort()
            st.wDay = day.day.toUShort()
            val localFt = alloc<FILETIME>()
            SystemTimeToFileTime(st.ptr, localFt.ptr)
            val utcFt =
                if (name == "UTC") {
                    localFt
                } else {
                    alloc<FILETIME>().also { LocalFileTimeToFileTime(localFt.ptr, it.ptr) }
                }
            val ticks = (utcFt.dwHighDateTime.toULong() shl HIGH_WORD_SHIFT) or utcFt.dwLowDateTime.toULong()
            (ticks.toLong() - UNIX_EPOCH_FILETIME_TICKS).floorDiv(FILETIME_TICKS_PER_SECOND)
        }
}
