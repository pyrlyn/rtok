// Illustrative, table-driven description of rtok's GitHub Actions CI.
// This is not the production source. Production lives in ci/cue/ and
// generates .github/workflows/ci.yml with `mise run ci:gen`.
//
//   cue vet -c ./ci/cue-example
//   cue export ./ci/cue-example --out yaml -e workflows.example
//
// Action pins below match ci/cue/actions.cue (commit SHAs). Test steps
// use the same mise tasks as production (`ci:test-linux`, `ci:test-macos`,
// `test-scripts`). The interesting difference is that the Linux, macOS
// and Windows jobs are computed from a typed OS table.
package example

import "cue.dev/x/githubactions"

// SHA pins, same as production ci/cue/actions.cue.
_checkout: "actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1"
_mise:     "jdx/mise-action@6be3c7ed4c21d4f76b208d351d95aac273ebb76d"
_cache:    "actions/cache@55cc8345863c7cc4c66a329aec7e433d2d1c52a9"

_packagesRef: "cc286918bf40a71aa09dd5cfcf6497fc173d36de"

_sharedEnv: {
	SHARED_SETTINGS_DIR:  "${{ github.workspace }}/packages/shared-settings"
	KOTLIN_WASM_DIR:      "${{ github.workspace }}/packages/pyrlyn-wasm"
	KOTLIN_SNAPSHOT_DIR:  "${{ github.workspace }}/packages/pyrlyn-snapshot"
	KOTLIN_WEBGL_DIR:     "${{ github.workspace }}/packages/pyrlyn-webgl"
	KOTLIN_KIT_DIR:       "${{ github.workspace }}/packages/pyrlyn-kit"
	KOTLIN_TASKBOARD_DIR: "${{ github.workspace }}/packages/pyrlyn-taskboard"
}

// Typed OS/target table. A typo in an id or runner fails cue vet.
// Production is not a GitHub Actions matrix: Linux is the platform gate,
// then macOS and Windows run in parallel with different steps, so a single
// strategy.matrix cannot express the pipeline. The table is the "matrix".
#Target: "linux" | "macos" | "windows"

#Os: {
	id:      #Target
	runner:  string
	timeout: number
	needs:   [...string]
	// Checkout pyrlyn/packages and cache ~/.konan (Kotlin/Native jobs).
	native: bool
	prepare?: string
	test: {
		name:  string
		run:   string
		shell?: string
	}
}

_oses: [#Target]: #Os
_oses: {
	linux: {
		id:      "linux"
		runner:  "ubuntu-latest"
		timeout: 120
		needs:   ["check_yaml_consistency", "check_release_yaml_consistency"]
		native:  true
		prepare: "mise run ci:konan-bootstrap"
		test: {
			name: "Linux tests"
			run:  "mise run ci:test-linux"
		}
	}
	macos: {
		id:      "macos"
		runner:  "macos-15" // Apple Silicon; Intel macOS is not supported.
		timeout: 120
		needs:   ["linux"]
		native:  true
		test: {
			name: "macOS tests and lint"
			run:  "mise run ci:test-macos"
		}
	}
	windows: {
		id:      "windows"
		runner:  "windows-latest"
		timeout: 30
		needs:   ["linux"]
		native:  false
		// No mingwX64 product target yet; portable script tests only.
		test: {
			name:  "Script tests"
			run:   "mise run test-scripts"
			shell: "bash"
		}
	}
}

_checkoutRtok: {uses: _checkout}

_checkoutPackages: {
	uses: _checkout
	with: {
		repository: "pyrlyn/packages"
		ref:        _packagesRef
		path:       "packages"
	}
}

_installMise: {uses: _mise}

_cacheKonan: {
	uses: _cache
	with: {
		path:           "~/.konan"
		key:            "konan-${{ runner.os }}-${{ hashFiles('mise.toml', 'scripts/ci/konan-bootstrap/**') }}"
		"restore-keys": "konan-${{ runner.os }}-"
	}
}

#jobSteps: {
	os: #Os
	steps: [
		_checkoutRtok,
		if os.native {_checkoutPackages},
		_installMise,
		if os.native {_cacheKonan},
		if os.prepare != _|_ {
			{
				name: "Prepare the Kotlin/Native toolchain"
				run:  os.prepare
			}
		},
		{
			name: os.test.name
			run:  os.test.run
			if os.test.shell != _|_ {
				shell: os.test.shell
			}
		},
	]
}

// Jobs computed from the typed OS table, outside #Workflow so the
// comprehensions stay concrete (unifying them inside the closed schema
// leaves os.native as an incomplete bool).
_computedJobs: {
	// Index _oses[id] rather than using the iterator value: a pattern
	// constraint on _oses types the iterator as #Os (native: bool), which
	// leaves the step comprehensions incomplete.
	for id, _ in _oses {
		let row = _oses[id]
		(id): {
			"runs-on":         row.runner
			needs:             row.needs
			"timeout-minutes": row.timeout
			if row.native {
				env: _sharedEnv
			}
			steps: (#jobSteps & {os: row}).steps
		}
	}
}

workflows: example: githubactions.#Workflow & {
	name: "CI (CUE table-driven example)"
	on: {
		push: branches: ["main"]
		pull_request:      {}
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	jobs: {
		check_yaml_consistency: {
			name:      "Check YAML consistency"
			"runs-on": "ubuntu-latest"
			steps: [
				_checkoutRtok,
				_installMise,
				{name: "Vet and regenerate ci.yml from CUE", run: "mise run ci:check"},
			]
		}
		check_release_yaml_consistency: {
			name:      "Check release YAML consistency"
			"runs-on": "ubuntu-latest"
			needs:     ["check_yaml_consistency"]
			steps: [
				_checkoutRtok,
				_installMise,
				{name: "Regenerate release.yml", run: "mise exec -- bash -euo pipefail -c \"rm '.github/workflows/release.yml' && '.github/workflows/release.main.kts'\""},
				{name: "Consistency check", run: "mise exec -- git diff --exit-code '.github/workflows/release.yml'"},
			]
		}

		linux:   _computedJobs.linux
		macos:   _computedJobs.macos
		windows: _computedJobs.windows

		gate: {
			name:      "pipeline / gate"
			"runs-on": "ubuntu-latest"
			needs: ["linux", "macos", "windows"]
			"if": "always()"
			steps: [{
				name: "All required jobs passed"
				run:  """
					test "${{ needs.linux.result }}" = success
					test "${{ needs.macos.result }}" = success
					test "${{ needs.windows.result }}" = success
					"""
			}]
		}
	}
}
