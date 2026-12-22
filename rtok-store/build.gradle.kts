import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.konan.target.KonanTarget

plugins { id("app.cash.sqldelight") version "2.4.1" }

sqldelight {
    // Keep using the application's bundled SQLite through KitSqlDriver.
    linkSqlite.set(false)
    databases {
        create("NoteFilesDatabase") {
            packageName.set("rtok.store.queries")
            dialect("app.cash.sqldelight:sqlite-3-38-dialect:2.4.1")
        }
    }
}

// migrations/<version>/up.sql are copied verbatim from crates/rtok-store/migrations and embedded
// (like diesel's embed_migrations!), one constant per migration, sorted by version.
val genDir = layout.buildDirectory.dir("generated/migrations")
val genMigrations by tasks.registering {
    val src = layout.projectDirectory.dir("migrations")
    val out = genDir
    inputs.dir(src)
    outputs.dir(out)
    doLast {
        val dirs =
            src.asFile
                .listFiles()!!
                .filter { it.isDirectory }
                .sortedBy { it.name }

        fun esc(t: String) =
            t
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\$", "\\\$")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
        val sb = StringBuilder("// GENERATED from migrations/ — do not edit.\npackage rtok.store\n\n")
        dirs.forEachIndexed { i, d -> sb.append("private const val M$i: String = \"${esc(File(d, "up.sql").readText().replace("\r\n", "\n"))}\"\n") }
        sb.append("\ninternal val EMBEDDED_MIGRATIONS: List<Pair<String, String>> = listOf(\n")
        dirs.forEachIndexed { i, d -> sb.append("    \"${d.name}\" to M$i,\n") }
        sb.append(")\n")
        val f = out.get().file("rtok/store/Migrations.gen.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(sb.toString())
    }
}
val windowsStore = providers.gradleProperty("rtok.storeWindows").orNull == "true" || providers.gradleProperty("rtok.windowsExe").orNull == "true"
configure<KotlinMultiplatformExtension> {
    if (windowsStore) mingwX64()
    targets.withType<KotlinNativeTarget>().configureEach {
        val windows = konanTarget == KonanTarget.MINGW_X64
        compilations.named("main") {
            defaultSourceSet.apply {
                if (!windows) kotlin.srcDir("src/roomMain/kotlin")
                dependencies {
                    implementation(if (windows) "pyrlyn.kit:db-native" else "pyrlyn.kit:db-room")
                }
            }
        }
        compilations.named("test") {
            defaultSourceSet.apply {
                if (!windows) kotlin.srcDir("src/roomTest/kotlin")
            }
        }
    }
    sourceSets.commonMain {
        kotlin.srcDir(genMigrations.map { genDir.get() })
        dependencies {
            api("pyrlyn.kit:db")
            implementation("pyrlyn.kit:db-sqldelight")
            api(project(":rtok-plugin-sdk"))
            api(project(":rtok-sys"))
            implementation(project(":humantime"))
        }
    }
}
// schema.rs + schema_snapshot.txt copied from the Rust crate: the drift test checks the Kotlin-migrated
// database against the same golden files, so both builds keep one on-disk schema.
// Tests install the same platform adapter as the CLI; store queries only use db.Db.
val storeFixtures =
    layout.projectDirectory
        .dir("src/nativeTest/fixtures")
        .asFile.absolutePath
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest>().configureEach { environment("RTOK_FIXTURES", storeFixtures) }
tasks.withType<org.gradle.api.tasks.testing.AbstractTestTask>().matching { it.name == "mingwX64Test" }.configureEach {
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
}
