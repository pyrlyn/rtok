// Adapter: Ktor client (Darwin on Apple, Curl on Linux, WinHttp on Windows) behind rtok.http.
val ktor = "3.6.0"
configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    // Opt in only to this adapter and :http until the app's other native modules support Windows.
    if (providers.gradleProperty("rtok.httpWindows").orNull == "true" || providers.gradleProperty("rtok.windowsExe").orNull == "true") mingwX64()
    sourceSets.commonMain.dependencies {
        api(project(":http"))
        implementation("io.ktor:ktor-client-core:$ktor")
    }
    sourceSets.appleMain.dependencies { implementation("io.ktor:ktor-client-darwin:$ktor") }
    // linuxMain only exists once the default hierarchy is applied, after this block runs: match it lazily.
    sourceSets.matching { it.name == "linuxMain" }.configureEach { dependencies { implementation("io.ktor:ktor-client-curl:$ktor") } }
    sourceSets.matching { it.name == "mingwX64Main" }.configureEach {
        dependencies { implementation("io.ktor:ktor-client-winhttp:$ktor") }
    }
    sourceSets.matching { it.name == "mingwX64Test" }.configureEach {
        dependencies { implementation("io.ktor:ktor-server-cio:$ktor") }
    }
    sourceSets.commonTest.dependencies { implementation("io.ktor:ktor-client-mock:$ktor") }
}

// Native Kotlin tests otherwise report assertion failures without their messages in CI.
tasks.withType<org.gradle.api.tasks.testing.AbstractTestTask>().matching { it.name == "mingwX64Test" }.configureEach {
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
}
