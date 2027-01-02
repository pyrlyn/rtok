@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.sys

import kotlinx.cinterop.*
import platform.windows.*

private const val UNIX_EPOCH_FILETIME_TICKS = 116_444_736_000_000_000L
private const val FILETIME_TICKS_PER_SECOND = 10_000_000L
private const val HIGH_WORD_SHIFT = 32
private const val LOW_WORD_MASK = 0xFFFF_FFFFuL
private const val TZ_KEY_CAP = 128
private const val PROBE_YEAR: UShort = 2026u

// CLDR mapping for common IANA zones used across hosts and tests; resolved via Win32 dynamic TZ rules.
private val IANA_TO_WINDOWS =
    mapOf(
        "UTC" to "UTC",
        "Etc/UTC" to "UTC",
        "Etc/GMT" to "UTC",
        "Europe/Kyiv" to "FLE Standard Time",
        "Europe/Kiev" to "FLE Standard Time",
        "Europe/Helsinki" to "FLE Standard Time",
        "Europe/Riga" to "FLE Standard Time",
        "Europe/Sofia" to "FLE Standard Time",
        "Europe/Tallinn" to "FLE Standard Time",
        "Europe/Vilnius" to "FLE Standard Time",
        "Europe/Bucharest" to "GTB Standard Time",
        "Europe/Athens" to "GTB Standard Time",
        "Europe/Istanbul" to "Turkey Standard Time",
        "Europe/London" to "GMT Standard Time",
        "Europe/Dublin" to "GMT Standard Time",
        "Europe/Lisbon" to "GMT Standard Time",
        "Europe/Berlin" to "W. Europe Standard Time",
        "Europe/Amsterdam" to "W. Europe Standard Time",
        "Europe/Rome" to "W. Europe Standard Time",
        "Europe/Stockholm" to "W. Europe Standard Time",
        "Europe/Vienna" to "W. Europe Standard Time",
        "Europe/Zurich" to "W. Europe Standard Time",
        "Europe/Paris" to "Romance Standard Time",
        "Europe/Brussels" to "Romance Standard Time",
        "Europe/Madrid" to "Romance Standard Time",
        "Europe/Warsaw" to "Central European Standard Time",
        "Europe/Prague" to "Central Europe Standard Time",
        "Europe/Budapest" to "Central Europe Standard Time",
        "Europe/Moscow" to "Russian Standard Time",
        "America/New_York" to "Eastern Standard Time",
        "America/Toronto" to "Eastern Standard Time",
        "America/Chicago" to "Central Standard Time",
        "America/Denver" to "Mountain Standard Time",
        "America/Phoenix" to "US Mountain Standard Time",
        "America/Los_Angeles" to "Pacific Standard Time",
        "America/Vancouver" to "Pacific Standard Time",
        "America/Anchorage" to "Alaskan Standard Time",
        "Pacific/Honolulu" to "Hawaiian Standard Time",
        "America/Sao_Paulo" to "E. South America Standard Time",
        "America/Mexico_City" to "Central Standard Time (Mexico)",
        "Asia/Tokyo" to "Tokyo Standard Time",
        "Asia/Seoul" to "Korea Standard Time",
        "Asia/Shanghai" to "China Standard Time",
        "Asia/Hong_Kong" to "China Standard Time",
        "Asia/Taipei" to "Taipei Standard Time",
        "Asia/Singapore" to "Singapore Standard Time",
        "Asia/Bangkok" to "SE Asia Standard Time",
        "Asia/Kolkata" to "India Standard Time",
        "Asia/Dubai" to "Arabian Standard Time",
        "Asia/Jerusalem" to "Israel Standard Time",
        "Australia/Sydney" to "AUS Eastern Standard Time",
        "Australia/Melbourne" to "AUS Eastern Standard Time",
        "Australia/Perth" to "W. Australia Standard Time",
        "Pacific/Auckland" to "New Zealand Standard Time",
    )

/** Calendar day buckets on Windows with the zone rules in force at each date. */
class Zone private constructor(
    private val name: String?,
    private val winKey: String?,
) {
    companion object {
        fun system() = Zone(null, null)

        fun named(tz: String): Zone? =
            when {
                tz.equals("UTC", ignoreCase = true) || tz.equals("Etc/UTC", ignoreCase = true) || tz.equals("Etc/GMT", ignoreCase = true) -> {
                    Zone("UTC", null)
                }

                else -> {
                    val key = IANA_TO_WINDOWS[tz]
                    if (key != null && hasDynamicZone(key, PROBE_YEAR)) Zone(tz, key) else null
                }
            }

        private fun hasDynamicZone(
            key: String,
            year: UShort,
        ): Boolean =
            memScoped {
                val tzi = alloc<TIME_ZONE_INFORMATION>()
                loadZoneForYear(key, year, tzi)
            }

        private fun MemScope.loadZoneForYear(
            key: String,
            year: UShort,
            out: TIME_ZONE_INFORMATION,
        ): Boolean {
            val dtzi = alloc<DYNAMIC_TIME_ZONE_INFORMATION>()
            platform.posix.memset(dtzi.ptr, 0, sizeOf<DYNAMIC_TIME_ZONE_INFORMATION>().convert())
            val len = minOf(key.length, TZ_KEY_CAP - 1)
            for (i in 0 until len) dtzi.TimeZoneKeyName[i] = key[i].code.toUShort()
            dtzi.TimeZoneKeyName[len] = 0u
            return GetTimeZoneInformationForYear(year, dtzi.ptr, out.ptr) != 0
        }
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
                if (name == "UTC") {
                    local
                } else {
                    val tzi = tzInfoForYear(day.year.toUShort())
                    alloc<SYSTEMTIME>().also { check(TzSpecificLocalTimeToSystemTime(tzi?.ptr, local.ptr, it.ptr) != 0) }
                }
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
        val tzi = tzInfoForYear(utc.wYear)
        return alloc<SYSTEMTIME>().also { check(SystemTimeToTzSpecificLocalTime(tzi?.ptr, utc.ptr, it.ptr) != 0) }
    }

    private fun MemScope.tzInfoForYear(year: UShort): TIME_ZONE_INFORMATION? {
        val key = winKey ?: return null
        val tzi = alloc<TIME_ZONE_INFORMATION>()
        return if (loadZoneForYear(key, year, tzi)) tzi else null
    }
}

private fun two(n: UShort): String = n.toString().padStart(2, '0')
