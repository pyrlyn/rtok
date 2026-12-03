// Port of src/tokens.rs tests.
package rtok

import rtok.config.Estimator
import rtok.plugin.sdk.Class
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ARCHIVE_MIN_TOKENS = 1500u

/** Counted tokens are the probe length divided by this, so the fitted rate is known. */
private const val PROBE_CHARS_PER_COUNTED_TOKEN = 2

/** Fixed tokens `count_tokens` adds for the message wrapper in the overhead test. */
private const val MESSAGE_OVERHEAD_TOKENS = 7

private const val CALIBRATE_PROBES_PER_CLASS = 8

private const val RATE_TOLERANCE = 0.05f

class TokensTest {
    private val rates = Estimator(code = 3.5f, prose = 4.2f, json = 3.0f, cjk = 1.0f)

    @Test fun emptyIsZero() {
        assertEquals(0, estimate("", Class.Code, rates))
        assertEquals(0, estimate("", Class.Cjk, rates))
    }

    @Test fun fixtures() {
        assertEquals(10, estimate("fn main() { println!(\"hi there\"); }", Class.Code, rates))
        assertEquals(11, estimate("The quick brown fox jumps over the lazy dog", Class.Prose, rates))
        assertEquals(10, estimate("""{"a":1,"b":[1,2,3],"c":"xyz"}""", Class.Json, rates))
        assertEquals(6, estimate("東京都渋谷区", Class.Cjk, rates))
    }

    @Test fun savedNeverNegative() {
        assertEquals(60, tokensSaved(100, 40))
        assertEquals(0, tokensSaved(40, 100))
    }

    @Test fun skipWithoutSamples() {
        assertEquals("skipped", calibrateOrSkip(rates, ARCHIVE_MIN_TOKENS, null))
        assertEquals("skipped", calibrateOrSkip(rates, ARCHIVE_MIN_TOKENS, emptyList()))
    }

    @Test fun fittedJsonRateRestatesArchiveMinTokens() {
        val samples =
            CALIBRATE_CLASSES.map { cls ->
                val text = calibrateProbe(cls, 1)
                CalSample(cls, text, text.length / PROBE_CHARS_PER_COUNTED_TOKEN)
            }
        val json = calibrateProbe(Class.Json, 1)
        val counted = json.length / PROBE_CHARS_PER_COUNTED_TOKEN
        val rate = json.length.toFloat() / counted
        val fitted = fitEstimator(samples, rates)
        assertEquals(rate, fitted.json)
        val tuned = tunedArchiveMinTokens(ARCHIVE_MIN_TOKENS, rates.json, fitted.json)
        val charsFloor = ARCHIVE_MIN_TOKENS.toFloat() * rates.json
        assertEquals(kotlin.math.ceil(charsFloor / rate).toUInt(), tuned)
        val text = calibrateOrSkip(rates, ARCHIVE_MIN_TOKENS, samples)
        assertTrue(text.contains("json = ${fitted.json}"), text)
        assertTrue(text.contains("min_tokens = $tuned"), text)
    }

    @Test fun messageOverheadIsFittedOut() {
        val samples =
            (1..CALIBRATE_PROBES_PER_CLASS).map { n ->
                val text = calibrateProbe(Class.Prose, n)
                CalSample(Class.Prose, text, MESSAGE_OVERHEAD_TOKENS + text.length / PROBE_CHARS_PER_COUNTED_TOKEN)
            }
        val rate = fitClassRate(Class.Prose, samples, rates.prose)
        assertTrue(kotlin.math.abs(rate - PROBE_CHARS_PER_COUNTED_TOKEN) < RATE_TOLERANCE, "rate $rate")
    }
}
