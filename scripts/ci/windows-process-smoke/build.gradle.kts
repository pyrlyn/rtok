import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType

plugins { kotlin("multiplatform") }

val win32 = kotlin.mingwX64()
win32.binaries.executable("smoke", listOf(NativeBuildType.DEBUG)) {
    entryPoint = "rtok.win32probe.main"
    linkerOpts("-lshell32") // CommandLineToArgvW in the native witness.
}
val smoke = win32.binaries.getExecutable("smoke", NativeBuildType.DEBUG)

// Compile the production adapter and argv encoder, without enabling unfinished product targets.
val rtokSys = rootDir.resolve("../../../rtok-sys/src")
kotlin.sourceSets.named("mingwX64Main") {
    kotlin.srcDir(rtokSys.resolve("commonMain/kotlin/rtok/sys/win32"))
    kotlin.srcDir(rtokSys.resolve("mingwX64Main/kotlin/rtok/sys/win32"))
    kotlin.exclude("WindowsPath.kt")
}

tasks.register<Exec>("win32Smoke") {
    dependsOn(smoke.linkTaskProvider)
    executable(smoke.outputFile)
}
