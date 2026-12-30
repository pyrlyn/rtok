package ci

import (
	"github.com/pyrlyn/ci/pipeline"
)

// Retain the pinned shared command workflow verbatim except its display name.
workflows: "ci-command": {
	name: "ci command"
	for field, value in pipeline.#CommandWorkflow if field != "name" {
		(field): value
	}
}
