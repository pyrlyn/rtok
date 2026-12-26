import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

val windowsExe = providers.gradleProperty("rtok.windowsExe").orNull == "true"
configure<KotlinMultiplatformExtension> {
    if (windowsExe) mingwX64()
    sourceSets.commonMain.dependencies {
        api(project(":rtok-sys"))
        api(project(":json-strict"))
    }
}
