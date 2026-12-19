package rtok.shaping

/** Sentence boundaries used by schema compaction and budgeted descriptions. */
object SentenceBoundaries {
    private fun Char.asciiSpace() = this == ' ' || this == '\t' || this == '\n' || this == '\r' || this == '\u000C'

    fun sentences(text: String): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        for (i in text.indices) {
            val end = text[i] in ".!?" && (i + 1 == text.length || text[i + 1].asciiSpace())
            if (end && !continuesSentence(text, start, i)) {
                out += text.substring(start, i + 1)
                start = i + 1
            }
        }
        if (start < text.length) out += text.substring(start)
        return out
    }

    /** A stop after `e.g.`/`i.e.`/`vs.`/`cf.` or before a lowercase word is not a sentence end. */
    private fun continuesSentence(
        text: String,
        start: Int,
        dot: Int,
    ): Boolean {
        val word =
            text
                .substring(start, dot)
                .split(Regex("\\s"))
                .last()
                .lowercase()
        return word in setOf("e.g", "i.e", "vs", "cf") ||
            text
                .substring(dot + 1)
                .trimStart()
                .firstOrNull()
                ?.isLowerCase() == true
    }
}
