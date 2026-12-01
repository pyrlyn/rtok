#!/usr/bin/env kotlin
@file:Repository("https://repo.maven.apache.org/maven2/")
@file:DependsOn("io.github.typesafegithub:github-workflows-kt:4.0.0")

@file:Repository("https://bindings.krzeminski.it")
@file:DependsOn("actions:checkout:v7.0.1")
@file:DependsOn("actions:cache:v6.1.0")
@file:DependsOn("jdx:mise-action:v5.2.4")

import io.github.typesafegithub.workflows.actions.actions.Cache
import io.github.typesafegithub.workflows.actions.actions.Checkout
import io.github.typesafegithub.workflows.actions.jdx.MiseAction_Untyped
import io.github.typesafegithub.workflows.domain.Job
import io.github.typesafegithub.workflows.domain.Mode
import io.github.typesafegithub.workflows.domain.Permission
import io.github.typesafegithub.workflows.domain.RunnerType
import io.github.typesafegithub.workflows.domain.RunnerType.Macos15
import io.github.typesafegithub.workflows.domain.RunnerType.UbuntuLatest
import io.github.typesafegithub.workflows.domain.RunnerType.WindowsLatest
import io.github.typesafegithub.workflows.domain.Shell
import io.github.typesafegithub.workflows.domain.triggers.PullRequest
import io.github.typesafegithub.workflows.domain.triggers.Push
import io.github.typesafegithub.workflows.dsl.JobBuilder
import io.github.typesafegithub.workflows.dsl.workflow
import io.github.typesafegithub.workflows.yaml.ConsistencyCheckJobConfig
import io.github.typesafegithub.workflows.yaml.Preamble

// Shared builds from github.com/pyrlyn/packages, checked out by setUp; absolute, since the
// included pyrlyn-wasm build reads the same variables relative to its own directory.
// KOTLIN_KIT_DIR and KOTLIN_TASKBOARD_DIR are read once settings.gradle.kts includes their builds.
val sharedBuilds =
    mapOf(
        "SHARED_SETTINGS_DIR" to "\${{ github.workspace }}/packages/shared-settings",
        "KOTLIN_WASM_DIR" to "\${{ github.workspace }}/packages/pyrlyn-wasm",
        "KOTLIN_SNAPSHOT_DIR" to "\${{ github.workspace }}/packages/pyrlyn-snapshot",
        "KOTLIN_WEBGL_DIR" to "\${{ github.workspace }}/packages/pyrlyn-webgl",
        "KOTLIN_KIT_DIR" to "\${{ github.workspace }}/packages/pyrlyn-kit",
        "KOTLIN_TASKBOARD_DIR" to "\${{ github.workspace }}/packages/pyrlyn-taskboard",
    )

fun JobBuilder<*>.installMise() {
    // Installs every tool in mise.toml (JDK, Kotlin, Gradle, Python, CMake, Ninja, ...),
    // so CI and developers build with the same versions. Subsequent steps run via `mise exec`.
    uses(action = MiseAction_Untyped())
}

fun JobBuilder<*>.setUp() {
    uses(action = Checkout())
    // Pinned release tag; bump when rtok-kotlin needs newer shared builds.
    uses(action = Checkout(repository = "pyrlyn/packages", ref = "cc286918bf40a71aa09dd5cfcf6497fc173d36de", path = "packages"))
    installMise()
    // The Kotlin/Native toolchain (~/.konan) is not a Gradle cache; its version follows the Kotlin pin in mise.toml, its targets the bootstrap project.
    uses(
        action =
            Cache(
                path = listOf("~/.konan"),
                key = "konan-\${{ runner.os }}-\${{ hashFiles('mise.toml', 'scripts/ci/konan-bootstrap/**') }}",
                restoreKeys = listOf("konan-\${{ runner.os }}-"),
            ),
    )
}

fun jobFor(
    workflowBuilder: io.github.typesafegithub.workflows.dsl.WorkflowBuilder,
    id: String,
    runner: RunnerType,
    command: String,
    needs: List<Job<*>>,
    prepare: String? = null,
) = workflowBuilder.job(
    id = id,
    runsOn = runner,
    needs = needs,
    env = sharedBuilds,
    // Cold Kotlin/Native builds are slow; the default of 6 hours only hides a hang.
    timeoutMinutes = 120,
) {
    setUp()
    if (prepare != null) run(name = "Prepare the Kotlin/Native toolchain", command = prepare)
    run(command = command)
}

workflow(
    name = "CI",
    on = listOf(Push(branches = listOf("main")), PullRequest()),
    permissions = mapOf(Permission.Contents to Mode.Read),
    sourceFile = __FILE__,
    targetFileName = "ci.yml",
    // Ahead of the library's own note, so nobody edits the YAML by hand.
    preamble = Preamble.WithOriginalAfter("DO NOT EDIT: generated from ci.main.kts; edit that file and run it to regenerate."),
    // The library's generated consistency job runs the Kotlin script without mise; we own both
    // consistency jobs so every command goes through `mise exec`.
    consistencyCheckJobConfig = ConsistencyCheckJobConfig.Disabled,
) {
    val checkYaml =
        job(id = "check_yaml_consistency", name = "Check YAML consistency", runsOn = UbuntuLatest) {
            uses(action = Checkout())
            installMise()
            run(name = "Execute script", command = "mise exec -- bash -euo pipefail -c \"rm '.github/workflows/ci.yml' && '.github/workflows/ci.main.kts'\"")
            run(name = "Consistency check", command = "mise exec -- git diff --exit-code '.github/workflows/ci.yml'")
        }
    // release.yml is generated from release.main.kts; it only runs by hand, so its own consistency check lives here.
    val checkReleaseYaml =
        job(
            id = "check_release_yaml_consistency",
            name = "Check release YAML consistency",
            runsOn = UbuntuLatest,
            needs = listOf(checkYaml),
        ) {
            uses(action = Checkout())
            installMise()
            run(name = "Regenerate release.yml", command = "mise exec -- bash -euo pipefail -c \"rm '.github/workflows/release.yml' && '.github/workflows/release.main.kts'\"")
            run(name = "Consistency check", command = "mise exec -- git diff --exit-code '.github/workflows/release.yml'")
        }
    // Linux is the platform gate: macOS and Windows start only after this job is green, then run in parallel.
    val linux =
        jobFor(
            this,
            "linux",
            UbuntuLatest,
            "mise exec -- ./gradlew -Prtok.allTargets=true linuxX64Test cliTest e2eTest -x ktlintCheck -x detekt --continue --console=plain",
            needs = listOf(checkYaml, checkReleaseYaml),
            // On a Linux x64 host cliTest and e2eTest pick linuxX64; allTargets adds the linux targets to the build.
            // Lint stays off here: the test tasks depend on ktlintCheck and detekt of every source set, macOS ones included, and
            // those pull in the macOS C compile (xcrun), which a Linux host cannot run. The macOS job lints.
            // --continue reports every failing Linux test group at once instead of stopping at the first.
            // buildSrc CrossCc needs Kotlin/Native's clang and sysroot in ~/.konan while the build is still configuring, and
            // only linking a Kotlin/Native target downloads them, so a throwaway project does that first (a no-op once cached).
            prepare = "KOTLIN_VERSION=\$(mise current kotlin) mise exec -- ./gradlew -p scripts/ci/konan-bootstrap linkDebugExecutableLinuxX64 linkDebugExecutableLinuxArm64 --console=plain",
        )
    // macos-15 is Apple Silicon; Intel macOS is not supported.
    val macos =
        jobFor(
            this,
            "macos",
            Macos15,
            "mise exec -- ./gradlew macosArm64Test cliTest e2eTest --console=plain",
            needs = listOf(linux),
        )
    // There is no mingwX64 product target yet, so this job cannot run the Kotlin/Native suite.
    // It still installs the pinned toolchain and runs the portable script tests.
    val windows =
        job(
            id = "windows",
            runsOn = WindowsLatest,
            needs = listOf(linux),
            timeoutMinutes = 30,
        ) {
            uses(action = Checkout())
            installMise()
            run(
                name = "Script tests",
                command = "mise run test-scripts",
                shell = Shell.Bash,
            )
        }
    job(
        id = "gate",
        name = "pipeline / gate",
        runsOn = UbuntuLatest,
        needs = listOf(linux, macos, windows),
        condition = "always()",
    ) {
        run(
            name = "All required jobs passed",
            command =
                """
                test "${'$'}{{ needs.linux.result }}" = success
                test "${'$'}{{ needs.macos.result }}" = success
                test "${'$'}{{ needs.windows.result }}" = success
                """.trimIndent(),
        )
    }
}
