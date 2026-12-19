package rtok.plugins.cmd

import rtok.config.Estimator
import rtok.estimate
import rtok.plugin.sdk.Class
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GradleTest {
    private val settings = Settings.builtin()
    private val rates = Estimator(3.5f, 4.2f, 3.0f, 1.0f)

    @Test fun standsDownOnNonGradleOutput() {
        assertNull(Gradle.format("Gradle 9.8.2\nBuild time: 2026-01-01\n"))
        assertNull(Gradle.format("ok 0\nok 1\n"))
    }

    @Test fun gradleFormatterBeatsGenericRuleWithHugeSavingsAndKeepsDiagnostics() {
        val cases = listOf("gradlew_pass.in", "gradlew_fail.in", "gradle_bare.in")
        var ruleTok = 0L
        var fmtTok = 0L
        for (file in cases) {
            val g = golden(file)
            val formatted = Formatters.compress(settings, g.argv, g.output, g.exit, "deadbeef")
            assertEquals("formatter", formatted.kind, file)
            val fallback = Rules.apply(settings, g.output, g.exit, settings.pick("gradle"), "deadbeef")
            ruleTok += estimate(fallback, Class.Code, rates)
            fmtTok += estimate(formatted.text, Class.Code, rates)
        }
        val minPct = 50L
        val pct = (ruleTok - fmtTok) * 100 / ruleTok
        println("Gradle formatter vs [gradle] rule: $ruleTok -> $fmtTok tok ($pct%)")
        assertTrue(pct >= minPct, "expected >= $minPct% savings over [gradle] rule, got $pct% ($ruleTok -> $fmtTok)")

        val failOut = assertNotNull(Gradle.format(golden("gradlew_fail.in").output))
        assertTrue("Types.kt:3:1" in failOut, failOut)
        assertTrue("Execution failed for task ':rtok:detekt'." in failOut, failOut)
        assertFalse("--stacktrace" in failOut, failOut)
        assertFalse("Deprecated Gradle features" in failOut, failOut)
    }
}
