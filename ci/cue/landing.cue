// Static landing is isolated from native RTOK CI and the existing GitHub Pages website.
// Branch builds validate the source; only an explicit manual main dispatch can deploy to Pages.
package ci

import "github.com/pyrlyn/ci/steps"

_landingPaths: ["landing/**", "ci/cue/landing.cue", ".github/workflows/landing.yml"]
_landingMise: steps.#MiseInstall & {with: {version: "2026.12.15", install: false}}
_landingCheckout: steps.#Checkout & {with: {"persist-credentials": false}}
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
			"timeout-minutes": 20
			defaults: run: "working-directory": "landing"
			steps: [
				_landingCheckout,
				_landingMise,
				{name: "Install pinned landing Node", run: "mise install node@24.24.0"},
				{name: "Install locked landing dependencies", run: "mise exec node@24.24.0 -- npm ci --no-audit --no-fund"},
				{name: "Unit and static output tests", run: "mise exec node@24.24.0 -- npm test"},
				{name: "Install Chromium for browser acceptance", run: "mise exec node@24.24.0 -- npx --no-install playwright install --with-deps chromium"},
				{name: "Browser acceptance", run: "mise exec node@24.24.0 -- npm run test:e2e"},
				{name: "Build preview", run: "mise exec node@24.24.0 -- npm run build"},
				{name: "Build verified production origin", if: "github.event_name == 'workflow_dispatch' && github.ref == 'refs/heads/main'", env: SITE_URL: "https://rtok.dev", run: "mise exec node@24.24.0 -- npm run build"},
				{name: "Upload checked static landing", uses: "actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9", with: {name: "static-landing-${{ github.sha }}", path: "landing/dist", "if-no-files-found": "error", "retention-days": 7}},
			]
		}
		deploy: {
			if: "github.event_name == 'workflow_dispatch' && github.ref == 'refs/heads/main' && inputs.deploy == true"
			needs: ["build"]
			"runs-on": "ubuntu-latest"
			"timeout-minutes": 15
			permissions: {actions: "read", contents: "read"}
			steps: [
				{name: "Download checked static landing", uses: "actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333", with: {name: "static-landing-${{ github.sha }}", path: "site"}},
				_landingMise,
				{name: "Install pinned Node", run: "mise install node@24.24.0"},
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
