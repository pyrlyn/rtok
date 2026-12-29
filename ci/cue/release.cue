package ci

import (
	"list"

	shared "github.com/pyrlyn/ci/steps"
)

// Release of rtok, started by hand (workflow_dispatch). Stages:
//
//   checks  -> compute the next stable or prerelease version, write Version.kt and
//              CHANGELOG.md and plugin manifests, hand on a single Git patch
//   verify  -> full test suite on macOS arm64 and Linux x64 (same commands as CI, #253)
//   build   -> release binaries per target, archives and Linux native packages + sha256
//   release -> only if everything above is green, under the
//              `release` environment: commits the bump on a release/<tag> branch, pushes
//              a tag for legacy prereleases, stages a DRAFT release, opens a PR for the bump
//   npm     -> after the draft release exists: publish the binaries to npm as rtok and
//              one package per platform, with the release version (docs/npm.md)
//
// A red verify or build stops the run before the `release` job; nothing is tagged or published.
// `dry-run: true` (default) stops after build.

_konanBootstrap: "KOTLIN_VERSION=$(mise current kotlin) ./gradlew -p scripts/ci/konan-bootstrap linkDebugExecutableLinuxX64 linkDebugExecutableLinuxArm64 --console=plain"

_downloadBump: {
	uses: shared.#Actions.downloadArtifact.ref
	with: {
		name: "bump"
		path: "${{ runner.temp }}/bump"
	}
}

// Shared by verify and build: sources, shared builds, the bump, toolchains and the konan cache.
_releaseSetUp: [
	// Later steps run release code; none of them needs the token.
	for step in [_commonSteps.checkout, _commonSteps.packages, _commonSteps.tessera] {
		step & {with: "persist-credentials": false}
	},
	_downloadBump,
	{
		name: "Apply release bump"
		run:  #"git apply "$RUNNER_TEMP/bump/bump.patch""#
	},
	_commonSteps.mise,
	{
		uses: shared.#Actions.setupGradle.ref
		with: "cache-read-only": "true"
	},
	_commonSteps.konanCache,
	{
		name: "Prepare the Kotlin/Native toolchain"
		run:  "${{ matrix.prepare }}"
		if:   "matrix.prepare"
	},
]

workflows: release: {
	name: "release"
	on: workflow_dispatch: inputs: {
		bump: {
			description: "Version component to increase when starting a release cycle."
			type:        "choice"
			required:    false
			default:     "minor"
			options: [
				"major",
				"minor",
				"patch",
			]
		}
		"release-kind": {
			description: "Stable starts a new version; prerelease may continue an open cycle."
			type:        "choice"
			required:    false
			default:     "prerelease"
			options: [
				"prerelease",
				"stable",
			]
		}
		"pre-id": {
			description: "Prerelease identifier (X.Y.Z-<pre-id>.N)."
			type:        "string"
			required:    false
			default:     "alpha"
		}
		"dry-run": {
			description: "Run checks, verify and build only; never tag or create a release."
			type:        "boolean"
			required:    false
			default:     true
		}
	}
	permissions: contents: "read"
	concurrency: {
		group:                "release"
		"cancel-in-progress": false
	}
	env: _sharedBuilds & {
		VERSION_FILE: "rtok/src/commonMain/kotlin/rtok/Version.kt"
	}
	jobs: {
		checks: {
			"runs-on":         "ubuntu-latest"
			"timeout-minutes": 15
			outputs: {
				version: "${{ steps.version.outputs.version }}"
				tag:     "${{ steps.version.outputs.tag }}"
			}
			steps: [{
				uses: shared.#Actions.checkout.ref
				with: {
					"fetch-depth":         "0"
					"persist-credentials": "false"
				}
			}, {
				name: "Ref"
				run: """
					[ "$GITHUB_REF" = "refs/heads/main" ] || { echo "::error title=release::run from main, not $GITHUB_REF"; exit 1; }

					"""
			}, {
				id:   "version"
				name: "Next version"
				env: {
					BUMP:         "${{ inputs.bump }}"
					PRE:          "${{ inputs.pre-id }}"
					RELEASE_KIND: "${{ inputs.release-kind }}"
				}
				run: "python3 scripts/ci/release-version.py"
			}, {
				name: "Prepare version, plugin manifests, and changelog"
				env: VERSION: "${{ steps.version.outputs.version }}"
				run: """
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
					  git log --no-merges --format='- %s (%h)' "$range" | grep -vE '^- release: [0-9]+\\.[0-9]+\\.[0-9]+' || true
					  echo
					  [ -f CHANGELOG.md ] && sed -e '1{' -e '/^# Changelog$/d' -e '}' CHANGELOG.md
					} > "$RUNNER_TEMP/CHANGELOG.md"
					mv "$RUNNER_TEMP/CHANGELOG.md" CHANGELOG.md
					# A visible patch preserves all files under hidden plugin paths in the artifact.
					mkdir -p "$RUNNER_TEMP/bump"
					git diff --binary -- CHANGELOG.md "$VERSION_FILE" plugins > "$RUNNER_TEMP/bump/bump.patch"
					test -s "$RUNNER_TEMP/bump/bump.patch"
					git diff --stat

					"""
			}, {
				uses: shared.#Actions.uploadArtifact.ref
				with: {
					name:                "bump"
					path:                "${{ runner.temp }}/bump/bump.patch"
					"if-no-files-found": "error"
				}
			}]
		}
		verify: {
			"runs-on":         "${{ matrix.os }}"
			needs:             ["checks"]
			"timeout-minutes": 120
			strategy: {
				"fail-fast": true
				matrix: include: [{
					// macos-15 is Apple Silicon.
					os:      "macos-15"
					command: "./gradlew macosArm64Test cliTest e2eTest --console=plain"
				}, {
					os:      "ubuntu-latest"
					prepare: _konanBootstrap
					command: "./gradlew -Prtok.allTargets=true linuxX64Test cliTest e2eTest -x ktlintCheck -x detekt --continue --console=plain"
				}]
			}
			defaults: run: shell: "bash"
			steps: list.Concat([_releaseSetUp, [{
				name: "Test"
				run:  "${{ matrix.command }}"
			}]])
		}
		build: {
			name:      "build ${{ matrix.target }}"
			"runs-on": "${{ matrix.os }}"
			needs: [
				"checks",
				"verify",
			]
			env: {
				TARGET: "${{ matrix.target }}"
				TAG:    "${{ needs.checks.outputs.tag }}"
			}
			"timeout-minutes": 120
			strategy: {
				"fail-fast": true
				matrix: include: [{
					os:             "macos-15"
					target:         "macosArm64"
					task:           ":rtok:linkReleaseExecutableMacosArm64"
					"gradle-flags": ""
				}, {
					os:             "ubuntu-latest"
					target:         "linuxX64"
					task:           ":rtok:linkReleaseExecutableLinuxX64"
					"gradle-flags": "-Prtok.allTargets=true -x ktlintCheck -x detekt"
					prepare:        _konanBootstrap
				}, {
					os:             "windows-latest"
					target:         "mingwX64"
					task:           ":rtok:linkReleaseExecutableMingwX64"
					"gradle-flags": "-Prtok.windowsExe=true -x ktlintCheck -x detekt"
				}]
			}
			defaults: run: shell: "bash"
			steps: list.Concat([_releaseSetUp, [{
				name: "Build"
				run:  "./gradlew ${{ matrix.gradle-flags }} ${{ matrix.task }} --console=plain"
			}, {
				name: "Smoke test"
				run: """
					set -euo pipefail
					if [[ "$TARGET" == mingwX64 ]]; then
					  bin="rtok/build/bin/$TARGET/releaseExecutable/rtok.exe"
					else
					  bin="rtok/build/bin/$TARGET/releaseExecutable/rtok.kexe"
					fi
					out="$("$bin" --version)"
					echo "$out"
					[[ "$out" == "rtok ${TAG#v}" ]] || { echo "::error::expected exact version rtok ${TAG#v}"; exit 1; }

					"""
			}, {
				name: "Package"
				run: """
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
					# Relative names: GNU tar on Windows reads the colon of `D:\\...` as a remote host.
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

					"""
			}, {
				uses: shared.#Actions.uploadArtifact.ref
				with: {
					name:                "release-${{ matrix.target }}"
					path:                "${{ env.DIST_DIR }}"
					"if-no-files-found": "error"
				}
			}]])
		}
		release: {
			"runs-on": "ubuntu-latest"
			permissions: {
				contents:        "write"
				"pull-requests": "write"
			}
			needs: [
				"checks",
				"verify",
				"build",
			]
			env: {
				TAG:     "${{ needs.checks.outputs.tag }}"
				VERSION: "${{ needs.checks.outputs.version }}"
			}
			// Runs only when every verify and build job is green, under the release environment.
			if:                "${{ !inputs.dry-run && needs.verify.result == 'success' && needs.build.result == 'success' }}"
			"timeout-minutes": 15
			environment: name: "release"
			steps: [{
				uses: shared.#Actions.checkout.ref
				with: "fetch-depth": "0"
			}, _downloadBump, {
				uses: shared.#Actions.downloadArtifact.ref
				with: {
					pattern:          "release-*"
					path:             "dist"
					"merge-multiple": "true"
				}
			}, {
				name: "Stage draft release and bump PR"
				env: {
					GH_TOKEN:     "${{ github.token }}"
					RELEASE_KIND: "${{ inputs.release-kind }}"
				}
				run: """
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
					    gh release create "$TAG" --draft --prerelease --latest=false --verify-tag \\
					      --title "rtok $VERSION" --notes-file "$RUNNER_TEMP/notes.md" \\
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
					    gh release create "$TAG" --draft --target "$commit_sha" \\
					      --title "rtok $VERSION" --notes-file "$RUNNER_TEMP/notes.md" \\
					      dist/*.tar.gz dist/*.deb dist/*.rpm dist/SHA256SUMS ;;
					  *) echo "::error::invalid release kind"; exit 1 ;;
					esac
					gh pr create --base main --head "$branch" --title "release: $VERSION" \\
					  --body "CLI version, plugin manifests and changelog for draft release $TAG." \\
					  || echo "::warning title=release::Actions may not open PRs here; open one by hand: $GITHUB_SERVER_URL/$GITHUB_REPOSITORY/compare/main...$branch"
					echo "Draft release $TAG created; publish it by hand after review." >> "$GITHUB_STEP_SUMMARY"

					"""
			}]
		}
		// npm packages with the release binaries (docs/npm.md). Runs only after the `release`
		// job staged the draft GitHub release; a dry run or a failed release publishes nothing.
		npm: {
			"runs-on": "ubuntu-latest"
			needs: [
				"checks",
				"build",
				"release",
			]
			if: "${{ !inputs.dry-run && needs.release.result == 'success' && needs.build.result == 'success' }}"
			permissions: {
				contents:   "read"
				"id-token": "write"
			}
			"timeout-minutes": 20
			env: TAG: "${{ needs.checks.outputs.tag }}"
			steps: [{
				uses: shared.#Actions.checkout.ref
				with: "persist-credentials": "false"
			}, {
				uses: shared.#Actions.downloadArtifact.ref
				with: {
					pattern:          "release-*"
					path:             "dist"
					"merge-multiple": "true"
				}
			}, {
				uses: shared.#Actions.setupNode.ref
				with: {
					"node-version": "24"
					"registry-url": "https://registry.npmjs.org"
				}
			}, {
				name: "Check that the draft GitHub release exists"
				env: GH_TOKEN: "${{ github.token }}"
				run: """
					gh release view "$TAG" --json isDraft,assets --jq '"draft=\\(.isDraft) assets=\\([.assets[].name] | join(","))"'

					"""
			}, {
				name: "Stage npm packages"
				run: """
					python3 scripts/ci/npm-packages.py stage --dist dist --version "$TAG" --out "$RUNNER_TEMP/npm"

					"""
			}, {
				name: "Check the launcher on Linux"
				run: """
					python3 scripts/ci/npm-packages.py smoke --packages "$RUNNER_TEMP/npm"

					"""
			}, {
				name: "Publish to npm"
				env: NODE_AUTH_TOKEN: "${{ secrets.NPM_TOKEN }}"
				run: """
					python3 scripts/ci/npm-packages.py publish --packages "$RUNNER_TEMP/npm"

					"""
			}]
		}
	}
}
