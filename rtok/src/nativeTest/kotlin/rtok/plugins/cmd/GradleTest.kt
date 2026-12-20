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

    @Test fun keepsUnknownTaskOutputAndDiagnosticsAcrossAdviceAndDeprecations() {
        val log =
            """
            Reusing configuration cache.
            > Task :generate
            warning: generated code used a stale schema
            result: retained task output
            > Task :test
            ##teamcity[testFailed name='parses JSON' message='unexpected EOF']
            ##teamcity[testFinished name='parses JSON' result_status='Failure']
            FAILURE: Build completed with 2 failures.
            * What went wrong:
            > First cause.

            A second paragraph explains the cause.
            * Try:
            > Run with --stacktrace option to get the stack trace.
            error: compiler exited unexpectedly
            Deprecated Gradle features were used in this build, making it incompatible with Gradle 10.
            src/main/Foo.java:12: error: broken
            BUILD FAILED in 25s
            """.trimIndent()
        val formatted = Formatters.compress(settings, listOf("./gradlew", "test"), log, 1, "deadbeef")
        assertEquals("formatter", formatted.kind)
        val text = formatted.text
        assertTrue("warning: generated code used a stale schema" in text, text)
        assertTrue("result: retained task output" in text, text)
        assertTrue("testFailed name='parses JSON'" in text, text)
        assertTrue("result_status='Failure'" in text, text)
        assertTrue("A second paragraph explains the cause." in text, text)
        assertTrue("error: compiler exited unexpectedly" in text, text)
        assertTrue("Foo.java:12: error: broken" in text, text)
        assertFalse("--stacktrace" in text, text)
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
