// Static landing is isolated from native RTOK CI and the existing GitHub Pages website.
// Branch builds validate the source; only an explicit manual main dispatch can deploy to Pages.
package ci

import "github.com/pyrlyn/ci/steps"

_landingPaths: ["landing/**", "ci/cue/landing.cue", ".github/workflows/landing.yml"]
_landingMise: steps.#MiseInstall & {with: {version: "2026.12.15", install: false}}
_landingCheckout: steps.#Checkout & {with: {"persist-credentials": false}}
_landingKitRevision: "92cca391cb8a4245d6b8b5965f68759a28b4a005"
_landingKitTree: "24ba43068e96f7f843760a560031ed71d13b320f"
workflows: landing: {
	name: "landing"
	on: {
		push: {branches: ["main"], paths: _landingPaths}
		pull_request: {paths: _landingPaths}
		workflow_dispatch: inputs: deploy: {
			description: "Deploy checked landing to Cloudflare Pages (false = artifact only)"
			type: "boolean"
			required: true
			default: false
		}
	}
	permissions: contents: "read"
	concurrency: {group: "rtok-landing-${{ github.ref }}", "cancel-in-progress": false}
	jobs: {
		build: {
			"runs-on": "ubuntu-latest"
			container: image: "mcr.microsoft.com/playwright@sha256:6e4815b5ff11cda4a541946976a4d75be8ad3aa034198628327e1e251067d79e"
			"timeout-minutes": 20
			defaults: run: "working-directory": "landing"
			outputs: {
				static_artifact_id: "${{ steps.landing_static.outputs.artifact-id }}"
				proof_artifact_id: "${{ steps.landing_proof.outputs.artifact-id }}"
			}
			steps: [
				_landingCheckout,
				_landingMise,
				{name: "Install pinned landing Node", run: "mise install node@24.24.0"},
				{name: "Install locked landing dependencies", run: "mise exec node@24.24.0 -- npm ci --no-audit --no-fund"},
				{name: "Unit and static output tests", run: "mise exec node@24.24.0 -- npm test"},
				{name: "Check pinned renderer browser", run: "mise exec node@24.24.0 -- node -e \"const {chromium}=require('playwright');require('node:fs').accessSync(chromium.executablePath())\""},
				{name: "Build final preview or production artifact", env: SITE_URL: "${{ github.event_name == 'workflow_dispatch' && github.ref == 'refs/heads/main' && 'https://rtok.dev' || '' }}", run: "mise exec node@24.24.0 -- npm run build"},
				{name: "Record, test and verify final landing artifact", shell: "bash", env: SITE_URL: "${{ github.event_name == 'workflow_dispatch' && github.ref == 'refs/heads/main' && 'https://rtok.dev' || '' }}", run: #"""
					set -euo pipefail
					mkdir -p build
					test ! -e build/landing-proof.json
					mise exec node@24.24.0 -- ./node_modules/.bin/landing-kit manifest --dir dist --out build/landing-proof.json --commit "$GITHUB_SHA"
					proof_sha="$(sha256sum build/landing-proof.json)"
					mise exec node@24.24.0 -- npm run test:e2e
					mise exec node@24.24.0 -- npm run test:visual
					test "$(sha256sum build/landing-proof.json)" = "$proof_sha"
					mise exec node@24.24.0 -- ./node_modules/.bin/landing-kit verify --dir dist --manifest build/landing-proof.json --commit "$GITHUB_SHA"
					"""#},
				{name: "Upload exact checked static landing", id: "landing_static", uses: "actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9", with: {name: "static-site-${{ github.sha }}-${{ github.run_id }}-${{ github.run_attempt }}", path: "landing/dist", "if-no-files-found": "error", "include-hidden-files": true, "retention-days": 7}},
				{name: "Upload exact landing proof", id: "landing_proof", uses: "actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9", with: {name: "landing-proof-${{ github.sha }}-${{ github.run_id }}-${{ github.run_attempt }}", path: "landing/build/landing-proof.json", "if-no-files-found": "error", "retention-days": 7}},
			]
		}
		deploy: {
			if: "github.event_name == 'workflow_dispatch' && github.ref == 'refs/heads/main' && inputs.deploy == true"
			needs: ["build"]
			"runs-on": "ubuntu-latest"
			"timeout-minutes": 15
			permissions: {actions: "read", contents: "read"}
			steps: [
				{name: "Validate exact landing artifact identities", env: {
					GH_TOKEN: "${{ github.token }}", REPOSITORY_ID: "${{ github.repository_id }}",
					STATIC_ID: "${{ needs.build.outputs.static_artifact_id }}",
					PROOF_ID: "${{ needs.build.outputs.proof_artifact_id }}",
				}, run: #"""
					set -euo pipefail
					[[ "$STATIC_ID" =~ ^[1-9][0-9]{0,18}$ && "$PROOF_ID" =~ ^[1-9][0-9]{0,18}$ && "$STATIC_ID" != "$PROOF_ID" ]]
					gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/attempts/$GITHUB_RUN_ATTEMPT" > "$RUNNER_TEMP/rtok-attempt.json"
					jq -e --argjson run "$GITHUB_RUN_ID" --argjson attempt "$GITHUB_RUN_ATTEMPT" --argjson repo "$REPOSITORY_ID" --arg sha "$GITHUB_SHA" '
					  .id == $run and .run_attempt == $attempt and .repository.id == $repo and
					  .head_repository.id == $repo and .head_sha == $sha and
					  .head_branch == "main" and .event == "workflow_dispatch" and
					  (.run_started_at | fromdateiso8601 | type == "number")
					' "$RUNNER_TEMP/rtok-attempt.json" > /dev/null
					started="$(jq -er .run_started_at "$RUNNER_TEMP/rtok-attempt.json")"
					for pair in "static-site:$STATIC_ID" "landing-proof:$PROOF_ID"; do
					  prefix="${pair%%:*}"; id="${pair#*:}"
					  gh api "repos/$GITHUB_REPOSITORY/actions/artifacts/$id" |
					    jq -e --arg name "$prefix-$GITHUB_SHA-$GITHUB_RUN_ID-$GITHUB_RUN_ATTEMPT" --arg sha "$GITHUB_SHA" --arg started "$started" --argjson id "$id" --argjson repo "$REPOSITORY_ID" --argjson run "$GITHUB_RUN_ID" '
					      .id == $id and .name == $name and .expired == false and .size_in_bytes > 0 and
					      ((.created_at | fromdateiso8601) >= ($started | fromdateiso8601)) and
					      ((.expires_at | fromdateiso8601) > now) and
					      (.digest | test("^sha256:[a-f0-9]{64}$")) and
					      .workflow_run.id == $run and .workflow_run.repository_id == $repo and
					      .workflow_run.head_repository_id == $repo and
					      .workflow_run.head_sha == $sha and .workflow_run.head_branch == "main"
					    ' > /dev/null
					done
					"""#},
				{name: "Download exact static landing", uses: "actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333", with: {
					"artifact-ids": "${{ needs.build.outputs.static_artifact_id }}", path: "site",
					"github-token": "${{ github.token }}", repository: "${{ github.repository }}", "run-id": "${{ github.run_id }}", "digest-mismatch": "error"
				}},
				{name: "Download exact landing proof", uses: "actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333", with: {
					"artifact-ids": "${{ needs.build.outputs.proof_artifact_id }}", path: "proof",
					"github-token": "${{ github.token }}", repository: "${{ github.repository }}", "run-id": "${{ github.run_id }}", "digest-mismatch": "error"
				}},
				_landingMise,
				{name: "Install pinned Node", run: "mise install node@24.24.0"},
				{name: "Verify exact landing bytes with trusted public kit", env: {KIT_REVISION: _landingKitRevision, KIT_TREE: _landingKitTree}, run: #"""
					set -euo pipefail
					[[ "$KIT_REVISION" =~ ^[a-f0-9]{40}$ && "$KIT_TREE" =~ ^[a-f0-9]{40}$ ]]
					export GIT_TERMINAL_PROMPT=0 GIT_ASKPASS=/bin/false SSH_ASKPASS=/bin/false GIT_CONFIG_NOSYSTEM=1 GIT_CONFIG_GLOBAL=/dev/null
					unset GIT_CONFIG_COUNT GIT_CONFIG_PARAMETERS
					kit="$RUNNER_TEMP/rtok-landing-kit"
					mkdir "$kit"
					git -C "$kit" init --quiet --template=
					git -C "$kit" -c credential.helper= -c core.hooksPath=/dev/null -c protocol.allow=never -c protocol.https.allow=always fetch --quiet --depth=1 --no-tags --no-recurse-submodules https://github.com/pyrlyn/landing-kit.git "$KIT_REVISION"
					git -C "$kit" -c core.hooksPath=/dev/null checkout --quiet --detach FETCH_HEAD
					[[ "$(git -C "$kit" rev-parse HEAD)" == "$KIT_REVISION" && "$(git -C "$kit" rev-parse 'HEAD^{tree}')" == "$KIT_TREE" ]]
					test -d proof && test ! -L proof
					test -s proof/landing-proof.json && test -f proof/landing-proof.json && test ! -L proof/landing-proof.json
					[[ "$(stat -c %s proof/landing-proof.json)" -le 16777216 ]]
					[[ "$(find proof -mindepth 1 -print | wc -l)" == 1 ]]
					mise exec node@24.24.0 -- node "$kit/bin/landing-kit.mjs" verify --dir site --manifest proof/landing-proof.json --commit "$GITHUB_SHA"
					"""#},
				{name: "Install pinned Wrangler", run: #"mise exec node@24.24.0 -- npm install --prefix "$RUNNER_TEMP/pages-tools" --ignore-scripts --no-audit --no-fund --save-exact wrangler@4.177.0"#},
				{name: "Deploy checked landing to Pages", env: {
					CLOUDFLARE_ACCOUNT_ID: "${{ vars.CLOUDFLARE_ACCOUNT_ID }}"
					CLOUDFLARE_API_TOKEN: "${{ secrets.CLOUDFLARE_STATIC_API_TOKEN }}"
					WRANGLER_SEND_METRICS: "false"
				}, run: #"""
					set -euo pipefail
					[[ -n "$CLOUDFLARE_ACCOUNT_ID" && -n "$CLOUDFLARE_API_TOKEN" ]] || { echo "Configure dedicated Pages deployment credentials first." >&2; exit 1; }
					test -f site/index.html
					test -f site/_redirects
					mise exec node@24.24.0 -- "$RUNNER_TEMP/pages-tools/node_modules/.bin/wrangler" pages deploy site --project-name rtok-landing --branch main
					"""#},
			]
		}
	}
}
