package rtok.web.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {
    @Test fun fmtHandlesGroupingAndNonFiniteValues() {
        assertEquals("-", fmt(null))
        assertEquals("-", fmt(Double.NaN))
        assertEquals("-", fmt(Double.POSITIVE_INFINITY))
        assertEquals("-", fmt(Double.NEGATIVE_INFINITY))
        assertEquals("1,234,567", fmt(1_234_567.0))
        assertEquals("-42", fmt(-42.0))
        assertEquals("12.5", fmt(12.5))
    }

    @Test fun compactRoundsBeforeUnitSeams() {
        assertEquals("-", compact(null))
        assertEquals("-", compact(Double.NaN))
        assertEquals("-", compact(Double.POSITIVE_INFINITY))
        assertEquals("950", compact(950.0))
        assertEquals("1.0k", compact(999.6))
        assertEquals("9.9k", compact(9_949.0))
        assertEquals("10k", compact(9_999.0))
        assertEquals("999k", compact(999_499.0))
        assertEquals("1.0M", compact(999_500.0))
        assertEquals("1.0M", compact(999_999.0))
        assertEquals("-1.0M", compact(-999_999.0))
        assertEquals("10M", compact(9_999_999.0))
        assertEquals("1.0B", compact(999_500_000.0))
        assertEquals("10B", compact(9_999_999_999.0))
    }
}
