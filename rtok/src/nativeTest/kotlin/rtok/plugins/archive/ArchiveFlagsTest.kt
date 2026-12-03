package rtok.plugins.archive

import kotlinx.serialization.json.Json
import rtok.config.Config
import rtok.plugin.sdk.Ctx
import rtok.plugin.sdk.Measurement
import rtok.plugin.sdk.WireRequest
import rtok.proxy.AnthropicWire
import rtok.proxy.proxyFixture
import rtok.support.compress
import rtok.support.request
import rtok.support.withRuntime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The proxy six-turn fixtures have this many user turns. */
private const val SIX_USER_TURNS = 6

/** Long enough that several cold L0 lines sit behind the one hot L1 boundary. */
private const val LONG_USER_TURNS = 10

/** Copies of the T51.1 JSON dump, matching `ArchiveTest.liveBlobsShrinkStablyOutsideTheWorkingEdge`. */
private const val DUMP_COPIES = 6

/** Skill bodies, so two sit outside the default `keep_turns` of 4. */
private const val SKILL_COPIES = 6

/** Estimated tokens saved on the six-turn shell fixture with `tiers` off and on. On loses. */
private const val SIX_TURN_TIERS_OFF_SAVED = 9214L
private const val SIX_TURN_TIERS_ON_SAVED = 8920L

/** Same blocks, ten user turns. `tiers` on saves more. */
private const val LONG_TIERS_OFF_SAVED = 27642L
private const val LONG_TIERS_ON_SAVED = 27924L

/** Built-in `live_blobs` on six copies of the JSON dump. */
private const val LIVE_BLOB_SAVED = 10296L

/** Built-in `skills` on six skill bodies (two outside `keep_turns`). */
private const val SKILL_SAVED = 8514L

/** `anthropic_messages_6turns.json` under the built-in flags (`tiers` off). */
private const val ANTHROPIC_WIRE_SAVED = 9214L

/** Token deltas for `[plugins.archive]` flags, on the same payloads `ArchiveTest` already uses. */
class ArchiveFlagsTest {
    @Test fun builtInDefaultsLeaveTiersOffAndShrinkBlobsAndSkills() {
        val archive = Config().plugins.archive
        assertFalse(archive.tiers)
        assertTrue(archive.liveBlobs)
        assertTrue(archive.skills)
    }

    @Test fun tiersLoseOnSixTurnsAndWinOnALongerHistory() {
        val sixOff = tierSaved(SIX_USER_TURNS, false)
        val sixOn = tierSaved(SIX_USER_TURNS, true)
        val longOff = tierSaved(LONG_USER_TURNS, false)
        val longOn = tierSaved(LONG_USER_TURNS, true)
        assertEquals(SIX_TURN_TIERS_OFF_SAVED, sixOff)
        assertEquals(SIX_TURN_TIERS_ON_SAVED, sixOn)
        assertTrue(sixOn < sixOff, "six-turn tiers must not increase the saving: off=$sixOff on=$sixOn")
        assertEquals(LONG_TIERS_OFF_SAVED, longOff)
        assertEquals(LONG_TIERS_ON_SAVED, longOn)
        assertTrue(longOn > longOff, "long history tiers should save more: off=$longOff on=$longOn")
    }

    @Test fun builtInLiveBlobsAndSkillsSaveTokens() {
        val blobs = blobSaved()
        val skills = skillSaved()
        assertEquals(LIVE_BLOB_SAVED, blobs)
        assertEquals(SKILL_SAVED, skills)
    }

    @Test fun anthropicSixTurnFixtureStillShrinks() {
        var saved = 0L
        withRuntime("wire-anth", compress()) { cx ->
            val body = Json.parseToJsonElement(proxyFixture("anthropic_messages_6turns.json").decodeToString())
            val req = WireRequest(AnthropicWire, body)
            saved = saved(ArchivePlugin.proxyFilter(req, Ctx(cx)))
        }
        assertEquals(ANTHROPIC_WIRE_SAVED, saved)
    }

    private fun tierSaved(
        turns: Int,
        tiers: Boolean,
    ): Long {
        var out = 0L
        withRuntime("tiers-$turns-$tiers", compress { it.copy(tiers = tiers) }) { cx ->
            val req = request((1..turns).map { big("t$it") })
            out = saved(rewrite(req.toolResults(), Ctx(cx)))
        }
        return out
    }

    private fun blobSaved(): Long {
        var out = 0L
        withRuntime("blobs-default", compress()) { cx ->
            val req = request(List(DUMP_COPIES) { dump("d") })
            out = saved(rewriteBlobs(req.liveBlobs(), Ctx(cx)))
        }
        return out
    }

    private fun skillSaved(): Long {
        var out = 0L
        withRuntime("skills-default", compress()) { cx ->
            val req = request(List(SKILL_COPIES) { skillText("pixel") })
            out = saved(rewriteSkills(req.skills(), Ctx(cx)))
        }
        return out
    }

    private fun saved(ms: List<Measurement>) = ms.sumOf { it.estBefore.toLong() - it.estAfter.toLong() }
}

/** Same array length as `ArchiveTest`'s dump. */
private const val DUMP_ARRAY_ITEMS = 200

private fun dump(tag: String) = "[" + (1..DUMP_ARRAY_ITEMS).joinToString(",") { """{"id":$it,"name":"$tag-item-$it","ok":true}""" } + "]"

private fun skillText(name: String) = "Base directory for this skill: /s/$name\n\n# $name\n${big(name)}"
