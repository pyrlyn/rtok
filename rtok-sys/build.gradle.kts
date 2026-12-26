// posix_spawn comes from the system <spawn.h>; see src/nativeInterop/cinterop/spawn.def.
// The rtok_* C helpers are compiled into one librtok_spawn.a per Kotlin/Native target (build/native/<target>) with
// that target's C toolchain (buildSrc CrossCc: xcrun clang on macOS, Kotlin/Native's own clang + sysroot for Linux)
// and linked via cinterop `staticLibraries` (docs/experiments/binary-split.md).
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.konan.target.Family

val cDir = layout.projectDirectory.dir("src/nativeInterop/c")
val windowsSys = providers.gradleProperty("rtok.sysWindows").orNull == "true" || providers.gradleProperty("rtok.windowsExe").orNull == "true"
configure<KotlinMultiplatformExtension> {
    if (windowsSys) {
        mingwX64()
        applyDefaultHierarchyTemplate()
        // The existing OS files implement POSIX. Create an explicit boundary for the
        // Windows target without changing the existing macOS/Linux source on default builds.
        val nativeMain = sourceSets.getByName("nativeMain")
        val nativeTest = sourceSets.getByName("nativeTest")
        val posixSystemMain =
            sourceSets.create("posixSystemMain") {
                dependsOn(nativeMain)
                kotlin.srcDir("src/nativeMain/kotlin")
            }
        val posixSystemTest =
            sourceSets.create("posixSystemTest") {
                dependsOn(nativeTest)
                kotlin.srcDir("src/nativeTest/kotlin")
            }
        nativeMain.kotlin.setSrcDirs(emptyList<String>())
        nativeTest.kotlin.setSrcDirs(emptyList<String>())
        // The intermediate source sets own the POSIX expect/actual declarations.
        sourceSets
            .matching { it.name == "macosMain" || it.name == "linuxMain" }
            .configureEach { dependsOn(posixSystemMain) }
        sourceSets
            .matching { it.name == "macosTest" || it.name == "linuxTest" }
            .configureEach { dependsOn(posixSystemTest) }
    }

    targets.withType<KotlinNativeTarget>().configureEach {
        if (konanTarget.family == Family.MINGW) {
            compilations.getByName("main").cinterops.maybeCreate("win_fs").apply {
                definitionFile.set(project.file("src/nativeInterop/cinterop/win_fs.def"))
            }
            return@configureEach
        }
        val target = this
        val cap = target.name.replaceFirstChar(Char::uppercase)
        val libDir = layout.buildDirectory.dir("native/${target.name}")
        val compile =
            tasks.register<Exec>("compileRtokSpawnC$cap") {
                description = "Compiles librtok_spawn.a for ${target.name}."
                inputs.dir(cDir)
                outputs.dir(libDir)
                val out = libDir.get().asFile
                val cc = CrossCc.forTarget(target.konanTarget.name)
                doFirst { out.mkdirs() }
                commandLine(
                    "sh",
                    "-c",
                    cc.compile(cDir.file("rtok_spawn.c").asFile.path, "$out/rtok_spawn.o", listOf("-I${cDir.asFile}")) +
                        " && " + cc.archive("$out/librtok_spawn.a", "'$out/rtok_spawn.o'"),
                )
            }
        compilations.getByName("main").cinterops.maybeCreate("spawn").apply {
            includeDirs(cDir)
            extraOpts("-libraryPath", libDir.get().asFile.absolutePath)
        }
        tasks.matching { it.name == "cinteropSpawn$cap" }.configureEach { dependsOn(compile) }
    }
}

tasks.withType<org.gradle.api.tasks.testing.AbstractTestTask>().matching { it.name == "mingwX64Test" }.configureEach {
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
}
