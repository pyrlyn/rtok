// Dry run of the npm packages (docs/npm.md): on every pull request and by hand, stage the
// npm packages from the archives of the latest GitHub release, run the launcher and run
// npm publish --dry-run for every package. Never publishes and needs no NPM_TOKEN.
package ci

import (
	shared "github.com/pyrlyn/ci/steps"
)

workflows: "npm-dry-run": {
	name: "npm dry run"
	on: {
		pull_request: {}
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	concurrency: {
		group:                "npm-dry-run-${{ github.event.pull_request.number || github.ref }}"
		"cancel-in-progress": true
	}
	jobs: "npm-dry-run": {
		name:      "npm dry run"
		"runs-on": "ubuntu-latest"
		"timeout-minutes": 15
		env: GH_TOKEN: "${{ github.token }}"
		steps: [{
			uses: shared.#Actions.checkout.ref
			with: "persist-credentials": "false"
		}, {
			uses: shared.#Actions.setupNode.ref
			with: "node-version": "24"
		}, {
			name: "Unit tests"
			run:  "python3 -m unittest scripts/test_npm_packages.py"
		}, {
			name: "Stage npm packages from the latest release"
			run: """
				tag="$(gh release view --json tagName --jq .tagName)"
				echo "Using release $tag"
				python3 scripts/ci/npm-packages.py stage-release --tag "$tag" --out "$RUNNER_TEMP/npm" --stub-missing

				"""
		}, {
			name: "Check the launcher on Linux"
			run: """
				python3 scripts/ci/npm-packages.py smoke --packages "$RUNNER_TEMP/npm"

				"""
		}, {
			name: "npm publish --dry-run"
			run: """
				python3 scripts/ci/npm-packages.py publish --packages "$RUNNER_TEMP/npm" --dry-run

				"""
		}]
	}
}
