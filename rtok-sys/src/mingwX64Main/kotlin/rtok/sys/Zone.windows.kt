@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*

private const val UNIX_EPOCH_FILETIME_TICKS = 116_444_736_000_000_000L
private const val FILETIME_TICKS_PER_SECOND = 10_000_000L
private const val HIGH_WORD_SHIFT = 32
private const val LOW_WORD_MASK = 0xFFFF_FFFFuL

/** Calendar day buckets on Windows with the zone rules in force at each date. */
class Zone private constructor(
    private val name: String?,
) {
    companion object {
        fun system() = Zone(null)

        fun named(tz: String): Zone? = if (tz.equals("UTC", ignoreCase = true) || tz.equals("Etc/UTC", ignoreCase = true)) Zone("UTC") else null
    }

    val iana: String? get() = name

    fun date(epoch: Long): CivilDate = memScoped { civil(epoch).let { CivilDate(it.wYear.toInt(), it.wMonth.toInt(), it.wDay.toInt()) } }

    fun minute(epoch: Long): String =
        memScoped {
            val st = civil(epoch)
            "${CivilDate(st.wYear.toInt(), st.wMonth.toInt(), st.wDay.toInt())} ${two(st.wHour)}:${two(st.wMinute)}"
        }

    /** [epoch] (unix seconds) as `HH:MM:SS` in this zone. */
    fun hms(epoch: Long): String = memScoped { civil(epoch).let { "${two(it.wHour)}:${two(it.wMinute)}:${two(it.wSecond)}" } }

    fun startOf(day: CivilDate): Long =
        memScoped {
            val local = alloc<SYSTEMTIME>()
            platform.posix.memset(local.ptr, 0, sizeOf<SYSTEMTIME>().convert())
            local.wYear = day.year.toUShort()
            local.wMonth = day.month.toUShort()
            local.wDay = day.day.toUShort()
            val utc =
                if (name == "UTC") local else alloc<SYSTEMTIME>().also { check(TzSpecificLocalTimeToSystemTime(null, local.ptr, it.ptr) != 0) }
            val ft = alloc<FILETIME>()
            check(SystemTimeToFileTime(utc.ptr, ft.ptr) != 0) { "invalid date $day" }
            val ticks = (ft.dwHighDateTime.toULong() shl HIGH_WORD_SHIFT) or ft.dwLowDateTime.toULong()
            (ticks.toLong() - UNIX_EPOCH_FILETIME_TICKS).floorDiv(FILETIME_TICKS_PER_SECOND)
        }

    /** The wall clock at [epoch]. The offset is the one in force then; `FileTimeToLocalFileTime` applies today's to every date. */
    private fun MemScope.civil(epoch: Long): SYSTEMTIME {
        val ticks = (epoch * FILETIME_TICKS_PER_SECOND + UNIX_EPOCH_FILETIME_TICKS).toULong()
        val ft = alloc<FILETIME>()
        ft.dwLowDateTime = (ticks and LOW_WORD_MASK).toUInt()
        ft.dwHighDateTime = (ticks shr HIGH_WORD_SHIFT).toUInt()
        val utc = alloc<SYSTEMTIME>()
        check(FileTimeToSystemTime(ft.ptr, utc.ptr) != 0) { "invalid time $epoch" }
        if (name == "UTC") return utc
        return alloc<SYSTEMTIME>().also { check(SystemTimeToTzSpecificLocalTime(null, utc.ptr, it.ptr) != 0) }
    }
}

private fun two(n: UShort): String = n.toString().padStart(2, '0')
