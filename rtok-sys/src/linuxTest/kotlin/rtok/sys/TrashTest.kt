package rtok.sys

import kotlin.test.Test
import kotlin.test.assertEquals

class TrashTest {
    @Test fun deletionDateUsesProvidedTimeZone() {
        val nearMidnightUtc = 1_798_759_800L // 2026-12-31T23:30:00Z
        val utc = Zone.named("UTC") ?: return
        assertEquals("2026-12-31T23:30:00", trashDeletionDate(nearMidnightUtc, utc))
        val tokyo = Zone.named("Asia/Tokyo") ?: return
        assertEquals("2027-01-01T08:30:00", trashDeletionDate(nearMidnightUtc, tokyo))
    }
}
