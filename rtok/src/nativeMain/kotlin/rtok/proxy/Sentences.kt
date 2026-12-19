// Port of the sentence helpers in src/proxy/tools_rewrite.rs: split at `.`/`!`/`?` before whitespace (not after
// `e.g.`/`i.e.`/`vs.`/`cf.` or before a lowercase word), and cut text to a token budget at a sentence end.
package rtok.proxy

import rtok.config.Estimator
import rtok.estimate
import rtok.plugin.sdk.Class
import rtok.shaping.SentenceBoundaries

internal object Sentences {
    internal fun truncateAtSentence(
        text: String,
        max: Int,
        est: Estimator,
    ): String {
        if (estimate(text, Class.Prose, est) <= max) return text
        var out = ""
        var overflow = false
        for (s in SentenceBoundaries.sentences(text)) {
            val cand = out + s
            if (estimate(cand.trim(), Class.Prose, est) > max) {
                overflow = out.isEmpty()
                break
            }
            out = cand
        }
        return if (overflow) prefixTokens(text, max, est) else out.trim()
    }

    private fun prefixTokens(
        text: String,
        max: Int,
        est: Estimator,
    ): String {
        var i = 0
        var keep = 0
        while (i < text.length) {
            val next = if (text[i].isHighSurrogate() && i + 1 < text.length) i + 2 else i + 1
            if (estimate(text.substring(0, next), Class.Prose, est) > max) break
            keep = next
            i = next
        }
        return text.substring(0, keep)
    }
}
