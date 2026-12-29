package ci

import (
	shared "github.com/pyrlyn/ci/steps"
)

// Publishes the npm packages (docs/npm.md) when a GitHub release is published by hand. The
// `release` workflow only stages a draft, and a version published to npm can never be reused,
// so nothing goes to npm while the release can still be discarded. Dispatch it with the tag of
// a published release to retry; versions already on npm are skipped.
workflows: "npm-publish": {
	name: "npm publish"
	on: {
		release: types: ["published"]
		workflow_dispatch: inputs: tag: {
			description: "Tag of a published GitHub release, e.g. v0.21.0."
			type:        "string"
			required:    true
		}
	}
	permissions: contents: "read"
	concurrency: {
		group:                "npm-publish"
		"cancel-in-progress": false
	}
	jobs: "npm-publish": {
		name:      "npm publish"
		"runs-on": "ubuntu-latest"
		permissions: {
			contents:   "read"
			"id-token": "write"
		}
		"timeout-minutes": 20
		env: TAG: "${{ github.event.release.tag_name || inputs.tag }}"
		steps: [{
			uses: shared.#Actions.checkout.ref
			with: "persist-credentials": "false"
		}, {
			uses: shared.#Actions.setupNode.ref
			with: {
				"node-version": "24"
				"registry-url": "https://registry.npmjs.org"
			}
		}, {
			name: "Download the published release"
			env: GH_TOKEN: "${{ github.token }}"
			run: """
				set -euo pipefail
				[ "$(gh api "repos/$GITHUB_REPOSITORY/releases/tags/$TAG" --jq .draft)" = false ] ||
				  { echo "::error::$TAG is not a published GitHub release"; exit 1; }
				gh release download "$TAG" --pattern 'rtok-*.tar.gz' --pattern SHA256SUMS --dir dist
				(cd dist && sha256sum --check --ignore-missing SHA256SUMS)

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

// Dry run of the npm packages (docs/npm.md): on every pull request and by hand, stage the
// npm packages from the archives of the latest GitHub release, run the launcher and run
// npm publish --dry-run for every package. Never publishes and needs no NPM_TOKEN.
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
