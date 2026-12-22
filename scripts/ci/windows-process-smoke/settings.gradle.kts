pluginManagement {
    repositories { gradlePluginPortal(); mavenCentral() }
    // The Kotlin pin in mise.toml, passed in by the workflow, so the bootstrap fetches the same toolchain as the main build.
    plugins { kotlin("multiplatform") version (System.getenv("KOTLIN_VERSION") ?: error("set KOTLIN_VERSION")) }
}
dependencyResolutionManagement { repositories { mavenCentral() } }
rootProject.name = "windows-process-smoke"
