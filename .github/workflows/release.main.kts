#!/usr/bin/env kotlin
@file:Repository("https://repo.maven.apache.org/maven2/")
@file:DependsOn("io.github.typesafegithub:github-workflows-kt:4.0.0")

import io.github.typesafegithub.workflows.domain.Concurrency
import io.github.typesafegithub.workflows.domain.Environment
import io.github.typesafegithub.workflows.domain.Mode
import io.github.typesafegithub.workflows.domain.Permission
import io.github.typesafegithub.workflows.domain.RunnerType
import io.github.typesafegithub.workflows.domain.RunnerType.UbuntuLatest
import io.github.typesafegithub.workflows.domain.actions.CustomAction
import io.github.typesafegithub.workflows.domain.triggers.WorkflowDispatch
import io.github.typesafegithub.workflows.domain.triggers.WorkflowDispatch.Input
import io.github.typesafegithub.workflows.dsl.JobBuilder
import io.github.typesafegithub.workflows.dsl.workflow
import io.github.typesafegithub.workflows.yaml.ConsistencyCheckJobConfig
import io.github.typesafegithub.workflows.yaml.Preamble

// Release of rtok, started by hand (workflow_dispatch). Structure follows pyrlyn/ci's
// reusable release.yml (checks -> verify -> build -> release -> notify-failure), adapted to the
// Kotlin/Gradle build. Stages:
//
//   checks  -> compute the next stable or prerelease version, write Version.kt and
//              CHANGELOG.md and plugin manifests, hand on a single Git patch
//   verify  -> full test suite on macOS arm64 and Linux x64 (same commands as CI, #253)
//   build   -> release binaries per target, archives and Linux native packages + sha256
//   release -> only if everything above is green, under the
//              `release` environment: commits the bump on a release/<tag> branch, pushes
//              a tag for legacy prereleases, stages a DRAFT release, opens a PR for the bump
//
// A red verify or build stops the run before the `release` job; nothing is tagged or published.
// `dry-run: true` (default) stops after build.
//
// Actions are pinned to commit SHAs (the tag is in the comment next to each), so they are
// CustomAction rather than typed bindings, which only emit tags.

fun pinned(owner: String, name: String, sha: String, with: Map<String, String> = emptyMap()) =
    CustomAction(actionOwner = owner, actionName = name, actionVersion = sha, inputs = with)

val checkoutSha = "3d3c42e5aac5ba805825da76410c181273ba90b1" // v7.0.1
fun checkout(with: Map<String, String> = emptyMap()) = pinned("actions", "checkout", checkoutSha, with)
fun uploadArtifact(with: Map<String, String>) =
    pinned("actions", "upload-artifact", "cf430e030ddbb5b0abf93d22962f4752f3646cd9", with) // v7.0.2
fun downloadArtifact(with: Map<String, String>) =
    pinned("actions", "download-artifact", "9000827ccba6bdab643e8b6fd33ac0654aef8333", with) // v8.0.2

val bumpArtifact = mapOf("name" to "bump", "path" to "\${{ runner.temp }}/bump")
val bumpPatch = $$""" "$RUNNER_TEMP/bump/bump.patch" """.trim()
val konanBootstrap =
    "KOTLIN_VERSION=$(mise current kotlin) ./gradlew -p scripts/ci/konan-bootstrap linkDebugExecutableLinuxX64 linkDebugExecutableLinuxArm64 --console=plain"
val bashDefaults = mapOf("defaults" to mapOf("run" to mapOf("shell" to "bash")))

// Shared by verify and build: sources, shared builds, the bump, toolchains and the konan cache.
fun JobBuilder<*>.setUp() {
    uses(action = checkout(mapOf("persist-credentials" to "false")))
    uses(
        action =
            checkout(
                mapOf("repository" to "pyrlyn/packages", "ref" to "cc286918bf40a71aa09dd5cfcf6497fc173d36de", "path" to "packages", "persist-credentials" to "false"),
            ),
    )
    uses(
        action =
            checkout(
                mapOf("repository" to "pyrlyn/tessera", "ref" to "22b18cce4042400d75ba2ac867bc6a64e8e78cfc", "path" to "tessera", "persist-credentials" to "false"),
            ),
    )
    uses(action = downloadArtifact(bumpArtifact))
    run(name = "Apply release bump", command = "git apply $bumpPatch")
    uses(action = pinned("jdx", "mise-action", "ea69a564b0fc6275e517b0f8e00bb1c5cb3cbedd", mapOf("version" to "2026.12.8"))) // v5.6.1
    uses(action = pinned("gradle", "actions/setup-gradle", "e8fca55a592a1b6a1217db26eec54c8faaf5aceb", mapOf("cache-read-only" to "true"))) // v6.5.0
    uses(
        action =
            pinned(
                "actions", "cache", "55cc8345863c7cc4c66a329aec7e433d2d1c52a9", // v6.1.0
                mapOf(
                    "path" to "~/.konan",
                    "key" to "konan-\${{ runner.os }}-\${{ hashFiles('mise.toml', 'scripts/ci/konan-bootstrap/**') }}",
                    "restore-keys" to "konan-\${{ runner.os }}-",
                ),
            ),
    )
    run(name = "Prepare the Kotlin/Native toolchain", condition = "matrix.prepare", command = "\${{ matrix.prepare }}")
}

workflow(
    name = "release",
    on =
        listOf(
            WorkflowDispatch(
                inputs =
                    mapOf(
                        "bump" to Input(
                            description = "Version component to increase when starting a release cycle.",
                            required = false,
                            type = Input.Type.Choice,
                            options = listOf("major", "minor", "patch"),
                            default = "minor",
                        ),
                        "release-kind" to Input(
                            description = "Stable starts a new version; prerelease may continue an open cycle.",
                            required = false,
                            type = Input.Type.Choice,
                            options = listOf("prerelease", "stable"),
                            default = "prerelease",
                        ),
                        "pre-id" to Input(
                            description = "Prerelease identifier (X.Y.Z-<pre-id>.N).",
                            required = false,
                            type = Input.Type.String,
                            default = "alpha",
                        ),
                        "dry-run" to Input(
                            description = "Run checks, verify and build only; never tag or create a release.",
                            required = false,
                            type = Input.Type.Boolean,
                            default = "true",
                        ),
                    ),
            ),
        ),
    permissions = mapOf(Permission.Contents to Mode.Read),
    concurrency = Concurrency(group = "release", cancelInProgress = false),
    env =
        mapOf(
            "SHARED_SETTINGS_DIR" to "\${{ github.workspace }}/packages/shared-settings",
            "KOTLIN_WASM_DIR" to "\${{ github.workspace }}/packages/pyrlyn-wasm",
            "KOTLIN_SNAPSHOT_DIR" to "\${{ github.workspace }}/packages/pyrlyn-snapshot",
            "KOTLIN_WEBGL_DIR" to "\${{ github.workspace }}/packages/pyrlyn-webgl",
            "KOTLIN_KIT_DIR" to "\${{ github.workspace }}/packages/pyrlyn-kit",
            "KOTLIN_TESSERA_DIR" to "\${{ github.workspace }}/tessera",
            "KOTLIN_TASKBOARD_DIR" to "\${{ github.workspace }}/packages/pyrlyn-taskboard",
            "VERSION_FILE" to "rtok/src/commonMain/kotlin/rtok/Version.kt",
        ),
    sourceFile = __FILE__,
    targetFileName = "release.yml",
    preamble = Preamble.WithOriginalAfter("DO NOT EDIT: generated from release.main.kts; edit that file and run it to regenerate."),
    // A consistency job here would only run on a release; the CI workflow (ci/cue) checks release.yml on every push and PR instead.
    consistencyCheckJobConfig = ConsistencyCheckJobConfig.Disabled,
) {
    val checks =
        job(
            id = "checks",
            runsOn = UbuntuLatest,
            timeoutMinutes = 15,
            _customArguments =
                mapOf(
                    "outputs" to
                        mapOf(
                            "version" to "\${{ steps.version.outputs.version }}",
                            "tag" to "\${{ steps.version.outputs.tag }}",
                        ),
                ),
        ) {
            uses(action = checkout(mapOf("fetch-depth" to "0", "persist-credentials" to "false")))
            run(
                name = "Ref",
                command = $$"""[ "$GITHUB_REF" = "refs/heads/main" ] || { echo "::error title=release::run from main, not $GITHUB_REF"; exit 1; }""" + "\n",
            )
            run(
                id = "version",
                name = "Next version",
                env = mapOf(
                    "BUMP" to "\${{ inputs.bump }}",
                    "PRE" to "\${{ inputs.pre-id }}",
                    "RELEASE_KIND" to "\${{ inputs.release-kind }}",
                ),
                command = "python3 scripts/ci/release-version.py",
            )
            run(
                name = "Prepare version, plugin manifests, and changelog",
                env = mapOf("VERSION" to "\${{ steps.version.outputs.version }}"),
                command =
                    $$"""
                    set -euo pipefail
                    python3 scripts/ci/bump-release-files.py "$VERSION_FILE" "$VERSION"
                    # The previous release tag sits on its release/<tag> branch commit, not on main, so
                    # `git describe` from main never sees it. Take the highest released version among
                    # all tags instead (a prerelease sorts before its final release: versionsort.suffix=-)
                    # and list main's commits it does not contain; the release: bump commits are skipped.
                    last="$(git -c versionsort.suffix=- tag -l 'v[0-9]*' --sort=-v:refname | grep -vxF "v$VERSION" | head -n1 || true)"
                    range="${last:+$last..}HEAD"
                    {
                      echo "# Changelog"
                      echo
                      echo "## $VERSION - $(date -u +%Y-%m-%d)"
                      echo
                      echo "Changes since ${last:-the first commit}."
                      echo
                      git log --no-merges --format='- %s (%h)' "$range" | grep -vE '^- release: [0-9]+\.[0-9]+\.[0-9]+' || true
                      echo
                      [ -f CHANGELOG.md ] && sed -e '1{' -e '/^# Changelog$/d' -e '}' CHANGELOG.md
                    } > "$RUNNER_TEMP/CHANGELOG.md"
                    mv "$RUNNER_TEMP/CHANGELOG.md" CHANGELOG.md
                    # A visible patch preserves all files under hidden plugin paths in the artifact.
                    mkdir -p "$RUNNER_TEMP/bump"
                    git diff --binary -- CHANGELOG.md "$VERSION_FILE" plugins > "$RUNNER_TEMP/bump/bump.patch"
                    test -s "$RUNNER_TEMP/bump/bump.patch"
                    git diff --stat
                    """.trimIndent() + "\n",
            )
            uses(
                action =
                    uploadArtifact(
                        mapOf("name" to "bump", "path" to "\${{ runner.temp }}/bump/bump.patch", "if-no-files-found" to "error"),
                    ),
            )
        }

    val verify =
        job(
            id = "verify",
            needs = listOf(checks),
            runsOn = RunnerType.Custom("\${{ matrix.os }}"),
            timeoutMinutes = 120,
            _customArguments =
                mapOf(
                    "strategy" to
                        mapOf(
                            "fail-fast" to true,
                            "matrix" to
                                mapOf(
                                    "include" to
                                        listOf(
                                            // macos-15 is Apple Silicon.
                                            mapOf(
                                                "os" to "macos-15",
                                                "command" to "./gradlew macosArm64Test cliTest e2eTest --console=plain",
                                            ),
                                            mapOf(
                                                "os" to "ubuntu-latest",
                                                "prepare" to konanBootstrap,
                                                "command" to
                                                    "./gradlew -Prtok.allTargets=true linuxX64Test cliTest e2eTest -x ktlintCheck -x detekt --continue --console=plain",
                                            ),
                                        ),
                                ),
                        ),
                ) + bashDefaults,
        ) {
            setUp()
            run(name = "Test", command = "\${{ matrix.command }}")
        }

    val build =
        job(
            id = "build",
            name = "build \${{ matrix.target }}",
            needs = listOf(checks, verify),
            runsOn = RunnerType.Custom("\${{ matrix.os }}"),
            timeoutMinutes = 120,
            env = mapOf("TARGET" to "\${{ matrix.target }}", "TAG" to "\${{ needs.checks.outputs.tag }}"),
            _customArguments =
                mapOf(
                    "strategy" to
                        mapOf(
                            "fail-fast" to true,
                            "matrix" to
                                mapOf(
                                    "include" to
                                        listOf(
                                            mapOf(
                                                "os" to "macos-15",
                                                "target" to "macosArm64",
                                                "task" to ":rtok:linkReleaseExecutableMacosArm64",
                                                "gradle-flags" to "",
                                            ),
                                            mapOf(
                                                "os" to "ubuntu-latest",
                                                "target" to "linuxX64",
                                                "task" to ":rtok:linkReleaseExecutableLinuxX64",
                                                "gradle-flags" to "-Prtok.allTargets=true -x ktlintCheck -x detekt",
                                                "prepare" to konanBootstrap,
                                            ),
                                            mapOf(
                                                "os" to "windows-latest",
                                                "target" to "mingwX64",
                                                "task" to ":rtok:linkReleaseExecutableMingwX64",
                                                "gradle-flags" to "-Prtok.windowsExe=true -x ktlintCheck -x detekt",
                                            ),
                                        ),
                                ),
                        ),
                ) + bashDefaults,
        ) {
            setUp()
            run(name = "Build", command = "./gradlew \${{ matrix.gradle-flags }} \${{ matrix.task }} --console=plain")
            run(
                name = "Smoke test",
                command =
                    $$"""
                    set -euo pipefail
                    if [[ "$TARGET" == mingwX64 ]]; then
                      bin="rtok/build/bin/$TARGET/releaseExecutable/rtok.exe"
                    else
                      bin="rtok/build/bin/$TARGET/releaseExecutable/rtok.kexe"
                    fi
                    out="$("$bin" --version)"
                    echo "$out"
                    [[ "$out" == "rtok ${TAG#v}" ]] || { echo "::error::expected exact version rtok ${TAG#v}"; exit 1; }
                    """.trimIndent() + "\n",
            )
            run(
                name = "Package",
                command =
                    $$"""
                    set -euo pipefail
                    name="rtok-$TAG-$TARGET"
                    stage="$RUNNER_TEMP/stage/$name"; mkdir -p "$stage" "$RUNNER_TEMP/dist"
                    if [[ "$TARGET" == mingwX64 ]]; then
                      cp "rtok/build/bin/$TARGET/releaseExecutable/rtok.exe" "$stage/rtok.exe"
                    else
                      cp "rtok/build/bin/$TARGET/releaseExecutable/rtok.kexe" "$stage/rtok"
                    fi
                    cp README.md CHANGELOG.md "$stage/"
                    cp -R plugins skills "$stage/"
                    # Relative names: GNU tar on Windows reads the colon of `D:\...` as a remote host.
                    (cd "$RUNNER_TEMP/stage" && tar -czf "../dist/$name.tar.gz" "$name")
                    if [[ "$TARGET" == linuxX64 ]]; then
                        sudo apt-get update
                        sudo apt-get install --yes --no-install-recommends rpm cpio
                        SOURCE_DATE_EPOCH="$(git log -1 --format=%ct)" bash scripts/ci/package-linux.sh all "$TAG" "$stage" "$RUNNER_TEMP/dist"
                    fi
                    cd "$RUNNER_TEMP/dist"
                    if command -v sha256sum >/dev/null; then sha256sum "$name.tar.gz" > "$name.tar.gz.sha256"
                    else shasum -a 256 "$name.tar.gz" > "$name.tar.gz.sha256"; fi
                    cat "$name.tar.gz.sha256"
                    echo "DIST_DIR=$RUNNER_TEMP/dist" >> "$GITHUB_ENV"
                    """.trimIndent() + "\n",
            )
            uses(
                action =
                    uploadArtifact(
                        mapOf("name" to "release-\${{ matrix.target }}", "path" to "\${{ env.DIST_DIR }}", "if-no-files-found" to "error"),
                    ),
            )
        }

    job(
        id = "release",
        needs = listOf(checks, verify, build),
        // Runs only when every verify and build job is green, under the release environment.
        condition = "\${{ !inputs.dry-run && needs.verify.result == 'success' && needs.build.result == 'success' }}",
        runsOn = UbuntuLatest,
        timeoutMinutes = 15,
        environment = Environment("release"),
        permissions = mapOf(Permission.Contents to Mode.Write, Permission.PullRequests to Mode.Write),
        env = mapOf("TAG" to "\${{ needs.checks.outputs.tag }}", "VERSION" to "\${{ needs.checks.outputs.version }}"),
    ) {
        uses(action = checkout(mapOf("fetch-depth" to "0")))
        uses(action = downloadArtifact(bumpArtifact))
        uses(action = downloadArtifact(mapOf("pattern" to "release-*", "path" to "dist", "merge-multiple" to "true")))
        run(
            name = "Stage draft release and bump PR",
            env = mapOf(
                "GH_TOKEN" to "\${{ github.token }}",
                "RELEASE_KIND" to "\${{ inputs.release-kind }}",
            ),
            command =
                $$"""
                set -euo pipefail
                git config user.name "github-actions[bot]"
                git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
                branch="release/$TAG"
                git switch -c "$branch"
                git apply --index "$RUNNER_TEMP/bump/bump.patch"
                git commit -m "release: $VERSION"
                (cd dist && cat ./*.sha256 > SHA256SUMS && sha256sum --check SHA256SUMS)
                awk -v v="$VERSION" '$0 ~ "^## "v" " {on=1; next} /^## / && on {exit} on' CHANGELOG.md > "$RUNNER_TEMP/notes.md"
                case "$RELEASE_KIND" in
                  prerelease)
                    git tag -a "$TAG" -m "rtok $VERSION"
                    git push --atomic origin "$branch" "refs/tags/$TAG"
                    gh release create "$TAG" --draft --prerelease --latest=false --verify-tag \
                      --title "rtok $VERSION" --notes-file "$RUNNER_TEMP/notes.md" \
                      dist/*.tar.gz dist/*.deb dist/*.rpm dist/SHA256SUMS ;;
                  stable)
                    if git ls-remote --exit-code origin "refs/tags/$TAG" >/dev/null; then
                      echo "::error::Tag $TAG already exists; refusing to stage a stable release"
                      exit 1
                    else
                      [ "$?" = 2 ] || exit 1
                    fi
                    commit_sha="$(git rev-parse HEAD)"
                    if git ls-remote --exit-code origin "refs/heads/$branch" >/dev/null; then
                      git fetch --no-tags origin "refs/heads/$branch"
                      # Reuse a previous branch only if its parent and snapshot are identical.
                      [ "$(git show -s --format=%P FETCH_HEAD)" = "$(git show -s --format=%P HEAD)" ] &&
                      [ "$(git rev-parse 'FETCH_HEAD^{tree}')" = "$(git rev-parse 'HEAD^{tree}')" ] ||
                        { echo "::error::Existing $branch does not match the tested release"; exit 1; }
                      commit_sha="$(git rev-parse FETCH_HEAD)"
                    else
                      [ "$?" = 2 ] || exit 1
                      git push origin "$commit_sha:refs/heads/$branch"
                    fi
                    # GitHub creates the tag at this exact commit when the draft is published.
                    gh release create "$TAG" --draft --target "$commit_sha" \
                      --title "rtok $VERSION" --notes-file "$RUNNER_TEMP/notes.md" \
                      dist/*.tar.gz dist/*.deb dist/*.rpm dist/SHA256SUMS ;;
                  *) echo "::error::invalid release kind"; exit 1 ;;
                esac
                gh pr create --base main --head "$branch" --title "release: $VERSION" \
                  --body "CLI version, plugin manifests and changelog for draft release $TAG." \
                  || echo "::warning title=release::Actions may not open PRs here; open one by hand: $GITHUB_SERVER_URL/$GITHUB_REPOSITORY/compare/main...$branch"
                echo "Draft release $TAG created; publish it by hand after review." >> "$GITHUB_STEP_SUMMARY"
                """.trimIndent() + "\n",
        )
    }
}
