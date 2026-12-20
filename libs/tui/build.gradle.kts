import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

val tessera = providers.gradleProperty("rtok.tessera").orNull == "true"
configure<KotlinMultiplatformExtension> {
    sourceSets.nativeMain {
        kotlin.srcDir(if (tessera) "src/tesseraMain/kotlin" else "src/legacyMain/kotlin")
        if (tessera) {
            dependencies { implementation("io.github.pyrlyn:tessera-terminal") }
        }
    }
    if (tessera) {
        sourceSets.nativeTest {
            kotlin.srcDir("src/tesseraTest/kotlin")
            dependencies { implementation("io.github.pyrlyn:tessera-terminal") }
        }
    }
}
