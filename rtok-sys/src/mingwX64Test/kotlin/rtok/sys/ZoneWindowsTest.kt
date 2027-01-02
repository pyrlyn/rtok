package rtok.sys

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val KYIV_DST_YEAR = 2026
private const val KYIV_DST_MONTH = 10
private const val KYIV_DST_DAY = 1
private const val KYIV_DST_EPOCH = 1_790_807_400L

class ZoneWindowsTest {
    @Test
    fun namedResolvesCommonIanaZonesAndRejectsUnknown() {
        assertNotNull(Zone.named("UTC"))
        assertNotNull(Zone.named("Etc/UTC"))
        val kyiv = assertNotNull(Zone.named("Europe/Kyiv"))
        assertEquals("Europe/Kyiv", kyiv.iana)
        // 2026-09-30T22:30:00Z is already 2026-10-01 01:30 in Europe/Kyiv (UTC+3 DST).
        assertEquals(CivilDate(KYIV_DST_YEAR, KYIV_DST_MONTH, KYIV_DST_DAY), kyiv.date(KYIV_DST_EPOCH))
        assertEquals("2026-10-01 01:30", kyiv.minute(KYIV_DST_EPOCH))
        assertNotNull(Zone.named("America/New_York"))
        assertNull(Zone.named("Mars/Base"))
    }
}
