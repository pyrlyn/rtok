import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

configure<KotlinMultiplatformExtension> {
    // Screens draw with Tessera's types, so they come with this module.
    sourceSets.commonMain.dependencies { api("io.github.pyrlyn:tessera-ui") }
}
