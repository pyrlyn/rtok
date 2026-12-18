---
title: "Graph plugin — SessionStart repo map"
tags:
  - rtok
  - module
---

# Graph plugin — SessionStart repo map

Code: `rtok/src/nativeMain/kotlin/rtok/plugins/graph/RepoMap.kt`.

## How it works

On `SessionStart`, `RepoMap.inject` reads symbols already in the index (no tree walk on the hook) and injects a
ranked listing. `map_rank = "pagerank"` uses the stored file graph and falls back to reference counts.
Lines are dropped from the end until the text estimates at or under `map_tokens`. The injection counts toward
`plugins.inject.budget_tokens` (800) beside `memory.recall_tokens` (200).

## Enable / disable

The built-in default is `map_tokens = 0` (off). Turning it on adds tokens to every session start. A later
read that the map avoids is not measured by the fixtures in this repo, so the default stays off.

Recommended profile, named `RECOMMENDED_MAP_TOKENS` (200) in `RepoMap.kt`:

```toml
[plugins.graph]
map_tokens = 200
```

`RepoMapTest.recommendedCapTrimsALongIndexAndTheDefaultStaysOff` indexes 80 symbols. The uncapped listing
estimates more tokens than the recommended cap, and the cap stays at or under 200. An empty index injects
nothing even when the cap is non-zero.

`map_tokens = 0` turns the map back off. `plugins.graph.enabled = false` turns the graph plugin off.

## Test

`./gradlew :rtok:macosArm64Test --tests rtok.plugins.graph.RepoMapTest` (Linux: `linuxX64Test` with `-Prtok.allTargets=true`).

## Limitations

- The map is only as fresh as the index. The hook does not walk the tree.
- A cap of 200 can drop every symbol but the first few. It does not replace `graph export --level overview`
  (the compare page measures that export at 158 tokens against a raw rust-sources dump, which is a different
  surface).
- Pagerank needs a stored file graph; otherwise the listing is reference counts.
