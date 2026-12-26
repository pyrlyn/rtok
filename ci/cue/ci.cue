// CI for rtok. .github/workflows/ci.yml and ci-command.yml are generated from this package with `mise run ci:gen`;
// never edit the YAML by hand. The `check_yaml_consistency` job fails when it is out of date.
package ci

import (
	"cue.dev/x/githubactions"
	"github.com/pyrlyn/ci/steps"
)

// Runners. macos-26 is Apple Silicon; Intel macOS is not supported.
runners: {
	linux:   "ubuntu-latest"
	macos:   "macos-26"
	windows: "windows-latest"
}

// Cold Kotlin/Native builds are slow; the default of 6 hours only hides a hang.
timeouts: {
	kotlinNative: 120
	windows:      90
}

// Shared builds from github.com/pyrlyn/packages. Pinned commit; bump when rtok needs newer shared builds.
sharedRepo: {
	repository: "pyrlyn/packages"
	ref:        "cc286918bf40a71aa09dd5cfcf6497fc173d36de"
	path:       "packages"
}

// The terminal UI library `rtok tui` is built on. Pinned commit; release.main.kts pins the same one.
tesseraRepo: {
	repository: "pyrlyn/tessera"
	ref:        "97147471ab455f5dad08554b5e63b2baf3e0f555"
	path:       "tessera"
}

// Shared CI actions and reusable workflows of github.com/pyrlyn/ci. Pinned commit; not the CUE module, which
// scripts/ci/cue-ci.sh pins.
_sharedCI: "6ef9d2e4bb1b1e1bcd3b33fad962d0de7e29d106"

// Last step of a job that has another job beside it: stops the whole run when this one fails.
_stopRun:            {if: "failure()", uses: "pyrlyn/ci/.github/actions/stop-run@\(_sharedCI)"}
_stopRunPermissions: {contents: "read", actions: "write"}

// A draft pull request starts no job; the jobs after the first are skipped through `needs`.
_notDraft: "github.event_name != 'pull_request' || !github.event.pull_request.draft"

// Absolute, since the included pyrlyn-wasm build reads the same variables relative to its own directory.
// KOTLIN_KIT_DIR and KOTLIN_TASKBOARD_DIR are read once settings.gradle.kts includes their builds.
_packagesDir: "${{ github.workspace }}/\(sharedRepo.path)"
sharedBuilds: {
	KOTLIN_TESSERA_DIR:   "${{ github.workspace }}/\(tesseraRepo.path)"
	SHARED_SETTINGS_DIR:  "\(_packagesDir)/shared-settings"
	KOTLIN_WASM_DIR:      "\(_packagesDir)/pyrlyn-wasm"
	KOTLIN_SNAPSHOT_DIR:  "\(_packagesDir)/pyrlyn-snapshot"
	KOTLIN_WEBGL_DIR:     "\(_packagesDir)/pyrlyn-webgl"
	KOTLIN_KIT_DIR:       "\(_packagesDir)/pyrlyn-kit"
	KOTLIN_TASKBOARD_DIR: "\(_packagesDir)/pyrlyn-taskboard"
}

// The Kotlin/Native toolchain (~/.konan) is not a Gradle cache; its version follows the Kotlin pin
// in mise.toml, its targets the bootstrap project.
_konanCacheKey: "konan-${{ runner.os }}-"

// Action pins and the step shapes come from the shared module github.com/pyrlyn/ci (package steps);
// what each step does here (which repo, which cache key) is rtok's own.
// Keep the local mise-action pin until the shared module publishes v5.6.1.
actionPins: {
	for name, pin in steps.#Actions if name != "mise" {
		"\(name)": pin
	}
	mise: steps.#Pin & {repo: "jdx/mise-action", sha: "ea69a564b0fc6275e517b0f8e00bb1c5cb3cbedd", tag: "v5.6.1"}
}

commonSteps: {
	checkout: steps.#Checkout
	packages: steps.#Checkout & {
		with: {repository: sharedRepo.repository, ref: sharedRepo.ref, path: sharedRepo.path}
	}
	tessera: steps.#Checkout & {
		with: {repository: tesseraRepo.repository, ref: tesseraRepo.ref, path: tesseraRepo.path}
	}
	// Installs every tool in mise.toml (JDK, Kotlin, Gradle, Python, Rust, CMake, Ninja, tree-sitter, CUE),
	// so CI and developers build with the same versions; mise-action caches the installs.
	// Rust (wasm demo guest for the WASM plugin tests) comes from this pin too, not a separate action.
	mise: {
		uses: actionPins.mise.ref
		with: steps.#With & {version: "2026.12.8"}
	}
	konanCache: steps.#Cache & {
		with: {
			path:           "~/.konan"
			key:            "\(_konanCacheKey)${{ hashFiles('mise.toml', 'scripts/ci/konan-bootstrap/**') }}"
			"restore-keys": _konanCacheKey
		}
	}
}

// Sources, shared builds, toolchain and the konan cache: the start of every Kotlin/Native job.
_setUp: [commonSteps.checkout, commonSteps.packages, commonSteps.tessera, commonSteps.mise, commonSteps.konanCache]

#KotlinNativeJob: {
	"runs-on":         string
	env:               sharedBuilds
	"timeout-minutes": timeouts.kotlinNative
	...
}

// Order: the generated-file checks, then Linux, then macOS and Windows; a failed job stops the rest. A pull request
// starts CI once, when it is opened or marked ready for review. Drafts and later pushes start nothing: comment `/ci`
// or `run ci` on the pull request to run it for the last commit (workflow ci-command below).
workflows: ci: githubactions.#Workflow & {
	name: "CI"
	// workflow_dispatch lets CI run on any branch by hand (`gh workflow run ci.yml --ref <branch>`).
	on: {
		push: branches:      ["main"]
		pull_request: types: ["opened", "reopened", "ready_for_review"]
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	// Every push to main keeps its own run. A pull request and the manual runs on its branch share a group, so a new
	// run replaces the old one.
	concurrency: {
		group:                "ci-${{ github.event_name == 'push' && github.sha || github.event.pull_request.head.label || format('{0}:{1}', github.repository_owner, github.ref_name) }}"
		"cancel-in-progress": "${{ github.event_name != 'push' }}"
	}

	jobs: {
		check_yaml_consistency: {
			name:      "Check YAML consistency"
			if:        _notDraft
			"runs-on": runners.linux
			steps: [
				commonSteps.checkout,
				commonSteps.mise,
				{name: "Vet and regenerate ci.yml and ci-command.yml from CUE", run: "mise run ci:check"},
			]
		}
		// release.yml is generated from release.main.kts; it only runs by hand, so its own consistency check lives here.
		check_release_yaml_consistency: {
			name:      "Check release YAML consistency"
			"runs-on": runners.linux
			needs:     ["check_yaml_consistency"]
			steps: [
				commonSteps.checkout,
				commonSteps.mise,
				{name: "Regenerate release.yml", run: "mise exec -- bash scripts/ci/gen-release.sh"},
				{name: "Consistency check", run: "mise exec -- git diff --exit-code '.github/workflows/release.yml'"},
			]
		}
		// Linux is the platform gate: macOS and Windows start only after this job is green, then run in parallel.
		linux: #KotlinNativeJob & {
			"runs-on": runners.linux
			needs:     ["check_yaml_consistency", "check_release_yaml_consistency"]
			steps: [
				for s in _setUp {s},
				{name: "Prepare the Kotlin/Native toolchain", run: "mise run ci:konan-bootstrap"},
				{name: "Linux tests", run: "mise run ci:test-linux"},
			]
		}
		macos: #KotlinNativeJob & {
			"runs-on":   runners.macos
			needs:       ["linux"]
			permissions: _stopRunPermissions
			steps: [
				for s in _setUp {s},
				{name: "macOS tests and lint", run: "mise run ci:test-macos"},
				_stopRun,
			]
		}
		// Native Windows build and verification of full rtok.exe plus Win32, SQLite, WinHTTP and installer checks.
		windows: {
			"runs-on":         runners.windows
			needs:             ["linux"]
			permissions:       _stopRunPermissions
			env:               sharedBuilds
			"timeout-minutes": timeouts.windows
			steps: [
				commonSteps.checkout,
				commonSteps.packages,
				commonSteps.tessera,
				commonSteps.mise,
				commonSteps.konanCache,
				{name: "Win32 child process (native)", shell: "powershell", run: #"""
					$env:KOTLIN_VERSION = mise current kotlin
					if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
					.\gradlew.bat -p scripts/ci/windows-process-smoke win32Smoke --console=plain
					"""#},
				{name: "MinGW system and portable library tests", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.sysWindows=true' --project-prop 'rtok.windowsLibraries=true' :rtok-sys:mingwX64Test :rtok-plugin-sdk:mingwX64Test :rtok-shaping:mingwX64Test :rtok-provider-wire:mingwX64Test :humantime:mingwX64Test :globset:mingwX64Test :json-strict:mingwX64Test :zstd-native:mingwX64Test :zstd:compileKotlinMingwX64 :treesitter:compileKotlinMingwX64 -x ktlintCheck -x detekt --console=plain"},
				{name: "MinGW store SQLite tests", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.sysWindows=true' --project-prop 'rtok.windowsLibraries=true' --project-prop 'rtok.storeWindows=true' :rtok-store:mingwX64Test -x ktlintCheck -x detekt --console=plain"},
				{name: "WinHTTP loopback tests", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.httpWindows=true' :http-ktor:mingwX64Test --console=plain"},
				{name: "Build native Windows rtok.exe", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.windowsExe=true' :tui:mingwX64Test :rtok:linkDebugExecutableMingwX64 -x ktlintCheck -x detekt --console=plain"},
				{name: "Run rtok.exe tui in a pseudoconsole", shell: "pwsh", run: "python scripts/ci/tui-windows-smoke.py rtok/build/bin/mingwX64/debugExecutable/rtok.exe"},
				{name: "Verify native Windows rtok.exe and E2E installers", shell: "powershell", run: "./scripts/ci/verify-windows-exe.ps1 -ExePath rtok/build/bin/mingwX64/debugExecutable/rtok.exe"},
				{name: "Script tests", shell: "bash", run: "mise run test-scripts"},
				{name: "Windows installer (PowerShell 5.1)", shell: "powershell", run: "./scripts/test-windows-installer.ps1"},
				{name: "Windows installer (CMD launcher)", shell: "cmd", run: #"""
					@echo off
					setlocal
					call scripts\install-windows.bat -?
					if errorlevel 1 exit /b 1
					set "fixture=%RUNNER_TEMP%\RTOK installer smoke"
					mkdir "%fixture%"
					if errorlevel 1 exit /b 1
					copy /y "scripts\install-windows.bat" "%fixture%\install-windows.bat" >nul
					if errorlevel 1 exit /b 1
					>"%fixture%\install-windows.ps1" echo param^([switch]$AddToPath^)
					>>"%fixture%\install-windows.ps1" echo if ^($AddToPath^) { exit 23 }
					>>"%fixture%\install-windows.ps1" echo exit 31
					call "%fixture%\install-windows.bat" -AddToPath
					if not "%ERRORLEVEL%"=="23" exit /b 1
					echo PASS Windows CMD launcher forwarded the argument and returned 23
					exit /b 0
					"""#},
				_stopRun,
			]
		}
		gate: {
			name:      "pipeline / gate"
			"runs-on": runners.linux
			needs:     ["linux", "macos", "windows"]
			if:        "always() && (\(_notDraft))"
			steps: [{
				name: "All required jobs passed"
				run: """
					test "${{ needs.linux.result }}" = success
					test "${{ needs.macos.result }}" = success
					test "${{ needs.windows.result }}" = success
					"""
			}]
		}
		// GitHub does not count a manual run on the pull request, so this copies its result to the commit.
		"manual-result": {
			name:  "manual result"
			needs: ["check_yaml_consistency", "check_release_yaml_consistency", "linux", "macos", "windows", "gate"]
			if:    "always() && github.event_name == 'workflow_dispatch'"
			permissions: statuses: "write"
			uses: "pyrlyn/ci/.github/workflows/ci-report.yml@\(_sharedCI)"
			with: needs: "${{ toJSON(needs) }}"
		}
	}
}

// Comment `/ci`, `run ci` or `запусти ci` on a pull request to run ci.yml for its last commit. Needs write access to
// the repository; the shared workflow checks that and never runs code of the pull request. GitHub starts this workflow
// from the default branch.
workflows: "ci-command": githubactions.#Workflow & {
	name: "CI command"
	on: issue_comment: types: ["created"]
	permissions: {}
	// One group per comment, so that a later comment never drops the command.
	concurrency: {
		group:                "ci-command-${{ github.event.comment.id }}"
		"cancel-in-progress": true
	}
	jobs: command: {
		permissions: {
			actions:         "write"
			contents:        "read"
			"pull-requests": "write"
			statuses:        "write"
		}
		uses: "pyrlyn/ci/.github/workflows/ci-command.yml@\(_sharedCI)"
	}
}
