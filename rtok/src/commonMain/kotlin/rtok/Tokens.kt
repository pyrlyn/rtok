// Port of src/tokens.rs — token estimator: chars / chars-per-token per text class.
package rtok

import rtok.config.Estimator
import rtok.plugin.sdk.Class
import kotlin.math.ceil

/** Estimated tokens for [text]. Empty text → 0. Counts Unicode scalar values like Rust `chars()`. */
fun estimate(
    text: String,
    cls: Class,
    rates: Estimator,
): Int {
    if (text.isEmpty()) return 0
    val cpt =
        when (cls) {
            Class.Code -> rates.code
            Class.Prose -> rates.prose
            Class.Json -> rates.json
            Class.Cjk -> rates.cjk
        }.coerceAtLeast(0.1f)
    val chars = text.codePointCountCompat().toFloat()
    return ceil(chars / cpt).toInt()
}

/** Tokens saved by shortening before→after; never negative. */
fun tokensSaved(
    before: Int,
    after: Int,
): Int = (before - after).coerceAtLeast(0)

/** One counted probe. [tokens] is the provider's `count_tokens` result. */
data class CalSample(
    val cls: Class,
    val text: String,
    val tokens: Int,
)

/** Classes a calibration covers, in report order. */
val CALIBRATE_CLASSES = listOf(Class.Code, Class.Prose, Class.Json, Class.Cjk)

/** Below this a rate is not a usable divisor. */
const val MIN_CHARS_PER_TOKEN = 0.1f

/**
 * Deterministic probe sent to `count_tokens`. [index] starts at 1. The text is a repeated pattern, not a
 * transcript: the provider count is what gets fitted.
 */
fun calibrateProbe(
    cls: Class,
    index: Int,
): String {
    val n = index.coerceAtLeast(1)
    return when (cls) {
        Class.Code -> "fn f$n() { return $n; }\n".repeat(n)
        Class.Prose -> "The token sample $n is plain prose. ".repeat(n)
        Class.Json -> """{"n":$n,"k":"${"x".repeat(n)}"}"""
        Class.Cjk -> "東京".repeat(n)
    }
}

/**
 * Chars per token for [samples] of [cls], or [fallback] when none of them counted. `count_tokens` counts the
 * whole request, so every sample carries the same message overhead. With two or more probe lengths the rate is
 * the inverse least-squares slope of tokens over chars, which cancels that overhead; with one length it is the
 * plain ratio.
 */
fun fitClassRate(
    cls: Class,
    samples: List<CalSample>,
    fallback: Float,
): Float {
    val rows = samples.filter { it.cls == cls && it.tokens > 0 && it.text.isNotEmpty() }
    val floor = fallback.coerceAtLeast(MIN_CHARS_PER_TOKEN)
    val xs = rows.map { it.text.codePointCountCompat().toDouble() }
    val ys = rows.map { it.tokens.toDouble() }
    val rate =
        when {
            rows.isEmpty() -> {
                null
            }

            xs.distinct().size < 2 -> {
                xs.sum() / ys.sum()
            }

            else -> {
                val mx = xs.average()
                val my = ys.average()
                val slope = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / xs.sumOf { (it - mx) * (it - mx) }
                if (slope > 0.0) 1.0 / slope else null
            }
        }
    return rate?.toFloat()?.coerceAtLeast(MIN_CHARS_PER_TOKEN) ?: floor
}

fun fitEstimator(
    samples: List<CalSample>,
    previous: Estimator,
): Estimator =
    Estimator(
        code = fitClassRate(Class.Code, samples, previous.code),
        prose = fitClassRate(Class.Prose, samples, previous.prose),
        json = fitClassRate(Class.Json, samples, previous.json),
        cjk = fitClassRate(Class.Cjk, samples, previous.cjk),
    )

/**
 * Restate [minTokens] (counted at [oldJsonRate]) in the fitted JSON rate, so the same character floor still
 * trips `archive.min_tokens`.
 */
fun tunedArchiveMinTokens(
    minTokens: UInt,
    oldJsonRate: Float,
    newJsonRate: Float,
): UInt {
    val chars = minTokens.toFloat() * oldJsonRate.coerceAtLeast(MIN_CHARS_PER_TOKEN)
    return ceil(chars / newJsonRate.coerceAtLeast(MIN_CHARS_PER_TOKEN)).toUInt()
}

/** Toml the operator can paste. No key or no samples → `skipped`. */
fun calibrateOrSkip(
    rates: Estimator,
    archiveMinTokens: UInt,
    samples: List<CalSample>?,
): String {
    if (samples.isNullOrEmpty()) return "skipped"
    val fitted = fitEstimator(samples, rates)
    val minTokens = tunedArchiveMinTokens(archiveMinTokens, rates.json, fitted.json)
    return buildString {
        appendLine("[estimator]")
        appendLine("code = ${fitted.code}")
        appendLine("prose = ${fitted.prose}")
        appendLine("json = ${fitted.json}")
        appendLine("cjk = ${fitted.cjk}")
        appendLine()
        appendLine("[plugins.archive]")
        appendLine("min_tokens = $minTokens")
    }.trimEnd()
}

internal fun String.codePointCountCompat(): Int {
    var n = 0
    var i = 0
    while (i < length) {
        if (this[i].isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()) i += 2 else i++
        n++
    }
    return n
}
