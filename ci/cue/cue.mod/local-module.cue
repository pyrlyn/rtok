// Interim, until github.com/pyrlyn/ci@v0.1.0 is published to GHCR: use a checkout of
// pyrlyn/ci at the commit pinned in scripts/ci/cue-ci.sh, which fetches it into ci/cue/.deps.
// Matches `cue mod tidy --local-only`.
deps: {
	"cue.dev/x/githubactions@v0": {}
	"github.com/pyrlyn/ci@v0": replaceWith: "./.deps/pyrlyn-ci"
}
