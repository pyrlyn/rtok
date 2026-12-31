// Keep this caller on the shared Pages artifact identity/readiness fix without
// changing the pinned shared native CI dependency or other consumers.
package ci

_websitePaths: [
	"website/**",
	"scripts/install.ps1",
	"scripts/uninstall.ps1",
	"scripts/install.sh",
	"scripts/uninstall.sh",
	"docs/**",
	"README.md",
	".github/workflows/website.yml",
]

workflows: website: {
	name: "website"
	on: {
		push: {
			branches: ["main"]
			paths: _websitePaths
		}
		pull_request: paths: _websitePaths
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	jobs: website: {
		permissions: {
			contents: "read"
			actions: "read" // Read only the newly uploaded artifact before deployment.
			pages: "write"
			"id-token": "write"
			"pull-requests": "write"
		}
		uses: "pyrlyn/ci/.github/workflows/website.yml@17d67e018b74f19c413033b2779da47e0766ccaf"
		secrets: "inherit"
	}
}
