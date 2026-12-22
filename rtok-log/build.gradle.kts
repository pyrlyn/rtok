import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

val windowsExe = providers.gradleProperty("rtok.windowsExe").orNull == "true"
configure<KotlinMultiplatformExtension> {
    if (windowsExe) {
        mingwX64()
        applyDefaultHierarchyTemplate()
        val posixLogMain =
            sourceSets.create("posixLogMain") {
                dependsOn(sourceSets.getByName("nativeMain"))
            }
        sourceSets
            .matching { it.name == "macosMain" || it.name == "linuxMain" }
            .configureEach { dependsOn(posixLogMain) }
    } else {
        sourceSets.nativeMain { kotlin.srcDir("src/posixLogMain/kotlin") }
    }
    sourceSets.commonMain.dependencies {
        implementation(project(":rtok-sys"))
    }
}
