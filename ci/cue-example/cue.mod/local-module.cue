// Interim, like ci/cue: the shared module is not published yet, so use the checkout that
// scripts/ci/cue-ci.sh fetches (run `mise run ci:gen` first). Matches `cue mod tidy --local-only`.
deps: {
	"cue.dev/x/githubactions@v0": {}
	"github.com/pyrlyn/ci@v0": replaceWith: "../cue/.deps/pyrlyn-ci"
}
