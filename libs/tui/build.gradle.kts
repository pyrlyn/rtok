import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

val windowsExe = providers.gradleProperty("rtok.windowsExe").orNull == "true"
configure<KotlinMultiplatformExtension> {
    if (windowsExe) mingwX64()
    // Screens draw with Tessera's types, so they come with this module.
    sourceSets.commonMain.dependencies { api("io.github.pyrlyn:tessera-ui") }
}
