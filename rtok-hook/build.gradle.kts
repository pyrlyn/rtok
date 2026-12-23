import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

val windowsExe = providers.gradleProperty("rtok.windowsExe").orNull == "true"
configure<KotlinMultiplatformExtension> {
    if (windowsExe) {
        mingwX64()
        applyDefaultHierarchyTemplate()
        val posixHookMain =
            sourceSets.create("posixHookMain") {
                dependsOn(sourceSets.getByName("nativeMain"))
            }
        sourceSets
            .matching { it.name == "macosMain" || it.name == "linuxMain" }
            .configureEach { dependsOn(posixHookMain) }
        sourceSets.getByName("mingwX64Main").dependencies {
            implementation(project(":rtok-sys"))
        }
    } else {
        sourceSets.nativeMain { kotlin.srcDir("src/posixHookMain/kotlin") }
    }
}
