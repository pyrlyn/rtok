package rtok.shaping

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SchemaCompactTest {
    @Test
    fun preservesSchemaNamesAndContractsWhileTrimmingProse() {
        val before =
            Json.parseToJsonElement(
                """{"type":"object","required":["description"],"properties":{"description":{"type":"string","enum":["x","y"],"description":"Choose, e.g. x. More detail.","examples":["x","y"]},"flag":{"type":"boolean","default":false,"description":"Enable. More detail."}}}""",
            )
        val expected =
            """{"type":"object","required":["description"],"properties":{"description":{"type":"string","enum":["x","y"],"description":"Choose, e.g. x."},"flag":{"type":"boolean","description":"Enable."}}}"""
        assertEquals(expected, SchemaCompact.compactSchema(before).toString())
    }

    @Test
    fun returnsTheSameNodeWhenNoRulesApply() {
        val before =
            Json.parseToJsonElement(
                """{"type":"string","description":"No change.","default":"x","examples":["y"]}""",
            )
        assertSame(before, SchemaCompact.compactSchema(before))
    }

    @Test
    fun keepsWhitespaceAndAbbreviationsInTheSentenceSplit() {
        assertEquals(
            listOf("Use e.g. alpha.", " Then retry!", " Tail"),
            SentenceBoundaries.sentences("Use e.g. alpha. Then retry! Tail"),
        )
    }
}
