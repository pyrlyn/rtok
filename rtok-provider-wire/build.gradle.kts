// Provider payload handling uses SDK contracts, independent of HTTP, storage and the CLI.
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

configure<KotlinMultiplatformExtension> { sourceSets.commonMain.dependencies { api(project(":rtok-plugin-sdk")) } }
