// CI for rtok. .github/workflows/*.yml are generated from this package with `mise run ci:gen`; the rules every
// repository shares (when CI starts, concurrency, the stop step, the manual result) come from github.com/pyrlyn/ci.
// Never edit the YAML by hand. The `check_yaml_consistency` job fails when it is out of date.
package ci

import (
	"github.com/pyrlyn/ci/pipeline"
	"github.com/pyrlyn/ci/steps"
)

// Runners. macos-26 is Apple Silicon; Intel macOS is not supported.
_runners: {
	linux:   "ubuntu-latest"
	macos:   "macos-26"
	windows: "windows-latest"
}

// Cold Kotlin/Native builds are slow; the default of 6 hours only hides a hang.
_timeouts: {
	kotlinNative: 120
	windows:      90
}

// Shared builds from github.com/pyrlyn/packages. Pinned commit; bump when rtok needs newer shared builds.
_sharedRepo: {
	repository: "pyrlyn/packages"
	ref:        "cc286918bf40a71aa09dd5cfcf6497fc173d36de"
	path:       "packages"
}

// The terminal UI library `rtok tui` is built on. Pinned commit; the release builds with the same one.
_tesseraRepo: {
	repository: "pyrlyn/tessera"
	ref:        "97147471ab455f5dad08554b5e63b2baf3e0f555"
	path:       "tessera"
}

// Absolute, since the included pyrlyn-wasm build reads the same variables relative to its own directory.
// KOTLIN_KIT_DIR and KOTLIN_TASKBOARD_DIR are read once settings.gradle.kts includes their builds.
_packagesDir: "${{ github.workspace }}/\(_sharedRepo.path)"
_sharedBuilds: {
	KOTLIN_TESSERA_DIR:   "${{ github.workspace }}/\(_tesseraRepo.path)"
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
_commonSteps: {
	checkout: steps.#Checkout
	packages: steps.#Checkout & {
		with: {repository: _sharedRepo.repository, ref: _sharedRepo.ref, path: _sharedRepo.path}
	}
	tessera: steps.#Checkout & {
		with: {repository: _tesseraRepo.repository, ref: _tesseraRepo.ref, path: _tesseraRepo.path}
	}
	// Installs every tool in mise.toml (JDK, Kotlin, Gradle, Python, Rust, CMake, Ninja, tree-sitter, CUE),
	// so CI and developers build with the same versions; mise-action caches the installs.
	// Rust (wasm demo guest for the WASM plugin tests) comes from this pin too, not a separate action.
	mise: steps.#MiseInstall & {with: version: "2026.12.15"}
	konanCache: steps.#Cache & {
		with: {
			path:           "~/.konan"
			key:            "\(_konanCacheKey)${{ hashFiles('mise.toml', 'scripts/ci/konan-bootstrap/**') }}"
			"restore-keys": _konanCacheKey
		}
	}
}

// Sources, shared builds, toolchain and the konan cache: the start of every Kotlin/Native job.
_setUp: [_commonSteps.checkout, _commonSteps.packages, _commonSteps.tessera, _commonSteps.mise, _commonSteps.konanCache]

#KotlinNativeJob: {
	"runs-on":         string
	env:               _sharedBuilds
	"timeout-minutes": _timeouts.kotlinNative
	...
}

// Order: the generated-file check, then Linux, then macOS and Windows; a failed job stops the rest. A pull request
// starts CI once, when it is opened or marked ready for review. Drafts and later pushes start nothing: comment `/ci`
// or `run ci` on the pull request to run it for the last commit (ci-command.cue).
workflows: ci: {
	name: "ci"
	// workflow_dispatch lets CI run on any branch by hand (`gh workflow run ci.yml --ref <branch>`).
	on: {
		push: branches:      ["main"]
		pull_request: types: pipeline.#PullRequestTypes
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	// Every push to main keeps its own run. A pull request and the manual runs on its branch share a group, so a new
	// run replaces the old one.
	concurrency: pipeline.#Concurrency & {
		#push:                "sha"
		"cancel-in-progress": "${{ github.event_name != 'push' }}"
	}

	jobs: {
		check_yaml_consistency: pipeline.#Generated & {name: "Check YAML consistency"}
		// Linux is the platform gate: macOS and Windows start only after this job is green, then run in parallel.
		linux: #KotlinNativeJob & {
			"runs-on": _runners.linux
			needs:     ["check_yaml_consistency"]
			steps: [
				for s in _setUp {s},
				{name: "Prepare the Kotlin/Native toolchain", run: "mise run ci:konan-bootstrap"},
				{name: "POSIX installer tests", run: "mise exec -- python3 -m unittest discover -s scripts -p test_posix_installers.py"},
				{name: "Linux tests", run: "mise run ci:test-linux"},
			]
		}
		macos: #KotlinNativeJob & {
			"runs-on":   _runners.macos
			needs:       ["linux"]
			permissions: pipeline.#StopPermissions
			steps: [
				for s in _setUp {s},
				{name: "POSIX installer tests", run: "mise exec -- python3 -m unittest discover -s scripts -p test_posix_installers.py"},
				{name: "macOS tests and lint", run: "mise run ci:test-macos"},
				pipeline.#StopRun,
			]
		}
		// Native Windows build and verification of full rtok.exe plus Win32, SQLite, WinHTTP and installer checks.
		windows: {
			"runs-on":         _runners.windows
			needs:             ["linux"]
			permissions:       pipeline.#StopPermissions
			env:               _sharedBuilds
			"timeout-minutes": _timeouts.windows
			steps: [
				_commonSteps.checkout,
				_commonSteps.packages,
				_commonSteps.tessera,
				_commonSteps.mise,
				_commonSteps.konanCache,
				{name: "Win32 child process (native)", shell: "powershell", run: #"""
					$env:KOTLIN_VERSION = mise current kotlin
					if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
					.\gradlew.bat -p scripts/ci/windows-process-smoke win32Smoke --console=plain
					"""#},
				{name: "MinGW system and portable library tests", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.sysWindows=true' --project-prop 'rtok.windowsLibraries=true' :rtok-sys:mingwX64Test :rtok-plugin-sdk:mingwX64Test :rtok-shaping:mingwX64Test :rtok-provider-wire:mingwX64Test :humantime:mingwX64Test :globset:mingwX64Test :json-strict:mingwX64Test :zstd-native:mingwX64Test :zstd:compileKotlinMingwX64 :treesitter:compileKotlinMingwX64 -x ktlintCheck -x detekt --console=plain"},
				{name: "MinGW store SQLite tests", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.sysWindows=true' --project-prop 'rtok.windowsLibraries=true' --project-prop 'rtok.storeWindows=true' :rtok-store:mingwX64Test -x ktlintCheck -x detekt --console=plain"},
				{name: "WinHTTP loopback tests", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.httpWindows=true' :http-ktor:mingwX64Test --console=plain"},
				{name: "Build native Windows rtok.exe", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.windowsExe=true' :tui:mingwX64Test :rtok:linkDebugExecutableMingwX64 -x ktlintCheck -x detekt --console=plain"},
				{name: "Run full :rtok test suite on Windows", shell: "pwsh", run: "mise exec -- ./gradlew.bat --project-prop 'rtok.windowsExe=true' :rtok:mingwX64Test :rtok:cliTest -x ktlintCheck -x detekt --continue --console=plain"},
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
					copy /y "scripts\uninstall-windows.bat" "%fixture%\uninstall-windows.bat" >nul
					if errorlevel 1 exit /b 1
					>"%fixture%\uninstall-windows.ps1" echo exit 17
					call "%fixture%\uninstall-windows.bat"
					if not "%ERRORLEVEL%"=="17" exit /b 1
					echo PASS Windows CMD uninstaller returned 17
					exit /b 0
					"""#},
				pipeline.#StopRun,
			]
		}
		gate: {
			name:      "pipeline / gate"
			"runs-on": _runners.linux
			needs:     ["linux", "macos", "windows"]
			if:        "always() && (\(pipeline.#NotDraft))"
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
		"manual-result": pipeline.#ManualResult & {
			needs: ["check_yaml_consistency", "linux", "macos", "windows", "gate"]
		}
	}
}
