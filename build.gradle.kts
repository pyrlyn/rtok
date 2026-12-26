// Dokka's coroutines want org.jetbrains:annotations 23 while Gradle's embedded-Kotlin pin says 13.0
// once KSP and Kotest join the build classpath; annotations are compile-time only, so the newer one is safe.
buildscript { configurations.classpath { resolutionStrategy.force("org.jetbrains:annotations:23.0.0") } }
plugins {
    kotlin("multiplatform") version "2.4.21" apply false; kotlin("plugin.serialization") version "2.4.21" apply false
    // Compose Multiplatform for the web UI (:rtok-web-compose, wasmJs only), approved by Ivan 2026-10-27.
    kotlin("plugin.compose") version "2.4.21" apply false; id("org.jetbrains.compose") version "1.12.2" apply false
    // API docs: `./gradlew dokkaGenerate` only; never wired into build/test (docs/api-docs.md).
    id("org.jetbrains.dokka") version "2.2.0" apply false
    // Tests: Kotest specs next to kotlin.test (docs/testing.md); KSP must come before Kotest.
    id("com.google.devtools.ksp") version "2.3.12" apply false
    id("io.kotest") version "6.2.6" apply false
    // Dev-only coverage (`mise run coverage`, toolchain.md): active only with -Prtok.coverage=true.
    id("org.jetbrains.kotlinx.kover") version "0.9.11" apply false
    // Shared Kotlin/Native dev/release settings: targets, release cache rules, -Prtok.releaseSize, -Prtok.release.fast.
    id("shared.settings.native")
    // Shared project config: KMP/serialization/Dokka/Kotest per subproject, Dokka aggregation, opt-in Kover (-Prtok.coverage=true).
    id("shared.settings.kmp")
}

extensions.configure<org.jetbrains.dokka.gradle.DokkaExtension> { moduleName.set("rtok-kotlin") }

// Enable verified portable libraries independently of the unfinished Windows executable graph.
if (providers.gradleProperty("rtok.windowsLibraries").orNull == "true" || providers.gradleProperty("rtok.windowsExe").orNull == "true") {
    val windowsLibraries = setOf("rtok-plugin-sdk", "rtok-shaping", "rtok-provider-wire", "humantime", "globset", "json-strict", "zstd", "zstd-native", "treesitter")
    subprojects {
        if (name in windowsLibraries) {
            plugins.withId("org.jetbrains.kotlin.multiplatform") {
                extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
                    mingwX64()
                }
            }
        }
    }
}

// Tests never see the real home: every native test run and the e2e suite get a per-module temp HOME and
// RTOK_HOME under build/, and fail if anything created a literal `~` directory in the module (unexpanded path).
subprojects {
    val testHome = layout.buildDirectory.dir("test-home")
    val strayTilde = layout.projectDirectory.dir("~").asFile
    tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest>().configureEach {
        val h = testHome.get().asFile
        doFirst { h.resolve(".rtok").mkdirs() }
        environment("HOME", h.absolutePath)
        environment("RTOK_HOME", h.resolve(".rtok").absolutePath)
        doLast { if (strayTilde.exists()) throw GradleException("test created a literal '~' directory: $strayTilde") }
    }
}

// The Kotest Gradle plugin wires its symbol processor (spec discovery) only into the host's native test
// compilation, so a cross-built Linux test binary would hold no Kotest specs (0 tests). Add it for every other
// native target (`-Prtok.allTargets=true`); the version is the plugin's own.
subprojects {
    plugins.withId("io.kotest") {
        plugins.withId("com.google.devtools.ksp") {
            val kotest = "io.kotest:kotest-framework-symbol-processor:6.2.6"
            extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
                targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget>().configureEach {
                    if (konanTarget.family == org.jetbrains.kotlin.konan.target.Family.LINUX) {
                        dependencies.add("ksp${name.replaceFirstChar(Char::uppercase)}Test", kotest)
                    }
                }
            }
        }
    }
}

// Kotlin/JS (:rtok-web-ui) keeps its yarn.lock under build/, so a gate run writes nothing into the
// source tree (the default is kotlin-js-store/ at the root). The lock is regenerated from Gradle pins.
plugins.withType<org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin> {
    extensions.configure<org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootExtension> {
        lockFileDirectory = layout.buildDirectory.dir("kotlin-js-store").get().asFile
    }
}

// These tasks each run `yarn --mutex network`. On Windows, when two of them start together, one yarn can exit 0
// without doing anything, and the build then fails on the missing build/wasm/yarn.lock. So run them one at a time.
val yarnTasks = listOf("kotlinWasmToolingSetup", "kotlinNpmInstall", "kotlinWasmNpmInstall")
yarnTasks.forEachIndexed { i, name ->
    tasks.named { it == name }.configureEach { mustRunAfter(tasks.named { it in yarnTasks.take(i) }) }
}
