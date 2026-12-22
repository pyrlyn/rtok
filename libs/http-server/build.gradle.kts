// rtok's own HTTP server interface: the only server surface the rest of the code sees (adapter in :http-server-ktor).
if (providers.gradleProperty("rtok.windowsExe").orNull == "true") {
    configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> { mingwX64() }
}
