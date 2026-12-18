---
title: "Tools rewrite"
tags:
  - rtok
  - reference
---

# Tools rewrite

Code: `rtok/src/nativeMain/kotlin/rtok/proxy/ToolsRewriter.kt`, `SchemaCompact.kt`.

## How it works
On the agent lane, `[proxy.tools_rewrite]` shortens `tools[]` before the request goes upstream.

- Tool descriptions are cut at a sentence boundary under `max_description_tokens` (60, estimator class Prose). `0` disables the cut.
- `compact_schema` keeps the first sentence of every property `description` and drops `default` / `examples` that only restate the schema. Names, `type`, `required` and `enum` stay. The original `tools[]` is archived; the measurement's `ref_id` expands to it.
- `allow` (empty = keep every name not in `deny`) and `deny` drop tools from the catalog. A later call can still forward a denied name.

Bulk, embeddings, meta and internal lanes stay off until `[proxy.lanes.<lane>] tools_rewrite = true`. Batch and files are never rewritten.

Measured on `rtok/src/commonTest/fixtures/mcp_catalog_github.json` (10 or more tools). `ToolsRewriteTest` estimates the `tools[]` JSON before and after the built-in defaults and requires at least a 30 percent cut. That is the same floor as `compactSchemaCutsARealisticCatalogBy30PercentAndKeepsTheShape`.

## Enable / disable
Both switches are on by default.

```toml
[proxy.tools_rewrite]
enabled = false          # request bytes stay identical
# compact_schema = false # descriptions still truncate while enabled is true
# max_description_tokens = 60
# deny = ["Bash"]
```

## Test
`./gradlew :rtok:linuxX64Test :rtok-config:linuxX64Test` (macOS: `macosArm64Test`) runs `ToolsRewriteTest`, `ToolsSchemaCompactTest`, `ProxyToolsRewriteTest` and `ConfigTest.toolsRewriteDefaultsOverlayAndUnknownKey`.

## Limitations
- The tools prefix no longer matches a cache entry built from the full catalog. Replays of the rewritten catalog are stable.
- A description that is already one short sentence is unchanged, so a tiny catalog can save nothing. The 30 percent floor is for the GitHub fixture, not for every catalog. An unchanged `tools[]` is not recorded: `Shape.rewriteTools` returns the original bytes and writes no `tools_rewrite` row. `ProxyCompressTest.proxyAnthropicContextEditsArmPlatformPath` sends a name-only Bash tool and still expects only the `context_management` row.
- `compact_schema` does not rewrite a property whose name is `description` inside `properties` (that name is a schema key, not prose).
