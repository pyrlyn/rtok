// Adapter: Ktor server (CIO engine, every native target) behind rtok.http.server.
val ktor = "3.6.0"
val windowsExe = providers.gradleProperty("rtok.windowsExe").orNull == "true"
configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    if (windowsExe) {
        mingwX64()
        applyDefaultHierarchyTemplate()
        val posixServerMain = sourceSets.create("posixServerMain") { dependsOn(sourceSets.getByName("commonMain")) }
        sourceSets
            .matching { it.name == "macosMain" || it.name == "linuxMain" }
            .configureEach { dependsOn(posixServerMain) }
    } else {
        sourceSets
            .matching { it.name == "macosMain" || it.name == "linuxMain" }
            .configureEach { kotlin.srcDir("src/posixServerMain/kotlin") }
    }
    sourceSets.commonMain.dependencies {
        api(project(":http-server"))
        implementation("io.ktor:ktor-server-core:$ktor")
        implementation("io.ktor:ktor-server-cio:$ktor")
        implementation("io.ktor:ktor-server-websockets:$ktor")
    }
    sourceSets.commonTest.dependencies {
        implementation(project(":http-ktor"))
        implementation("io.ktor:ktor-client-cio:$ktor")
        implementation("io.ktor:ktor-client-websockets:$ktor")
    }
}
