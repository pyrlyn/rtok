import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

val tessera = providers.gradleProperty("rtok.tessera").orNull == "true"
val windowsExe = providers.gradleProperty("rtok.windowsExe").orNull == "true"
configure<KotlinMultiplatformExtension> {
    if (windowsExe) {
        mingwX64()
        applyDefaultHierarchyTemplate()
        sourceSets.create("posixTuiMain") {
            dependsOn(sourceSets.getByName("nativeMain"))
            kotlin.srcDir(if (tessera) "src/tesseraMain/kotlin" else "src/legacyMain/kotlin")
        }
        val posixTuiMain = sourceSets.getByName("posixTuiMain")
        sourceSets
            .matching { it.name == "macosMain" || it.name == "linuxMain" }
            .configureEach { dependsOn(posixTuiMain) }
    } else {
        sourceSets.nativeMain {
            kotlin.srcDir(if (tessera) "src/tesseraMain/kotlin" else "src/legacyMain/kotlin")
        }
    }
    if (tessera) {
        sourceSets.nativeMain {
            dependencies { implementation("io.github.pyrlyn:tessera-terminal") }
        }
        sourceSets.nativeTest {
            kotlin.srcDir("src/tesseraTest/kotlin")
            dependencies { implementation("io.github.pyrlyn:tessera-terminal") }
        }
    }
}
