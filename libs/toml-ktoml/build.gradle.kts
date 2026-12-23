configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    if (providers.gradleProperty("rtok.windowsExe").orNull == "true") mingwX64()
    sourceSets.commonMain.dependencies {
        api("pyrlyn.kit:toml")
        implementation("com.akuleshov7:ktoml-core:0.7.1")
    }
}
