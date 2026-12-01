package ci

// Third-party actions, pinned to commit SHAs. The tag each SHA points at is in #tag,
// so a bump changes one place and the generated YAML stays reviewable.
#Pin: {
	repo: string
	sha:  =~"^[0-9a-f]{40}$"
	tag:  string
	ref:  "\(repo)@\(sha)"
}

actions: [string]: #Pin
actions: {
	checkout: {repo: "actions/checkout", sha: "3d3c42e5aac5ba805825da76410c181273ba90b1", tag: "v7.0.1"}
	cache:    {repo: "actions/cache", sha: "55cc8345863c7cc4c66a329aec7e433d2d1c52a9", tag: "v6.1.0"}
	mise:     {repo: "jdx/mise-action", sha: "6be3c7ed4c21d4f76b208d351d95aac273ebb76d", tag: "v5.2.4"}
}
