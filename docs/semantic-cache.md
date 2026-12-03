# Proxy semantic cache

Code: `rtok/src/nativeMain/kotlin/rtok/proxy/SemanticCache.kt`, `CacheAudit.kt`, `CacheKey.kt`.
Config: `[plugins.proxy.semantic_cache]`.

## How it works

Two tiers. The direct tier keys the canonical prompt (provider, model, tools, system, messages) and
replays a stored 2xx response inside `ttl_s` (300). The semantic tier embeds the last user message
with P29 `hashEmbed` (256 dimensions, scheme `hash2`, `ResponseCache.embedVector`) and hits when
cosine similarity is at least `threshold` (0.99) inside the same scope. `embed_backend = "hash"`
(`EMBED_BACKEND_DIRECT`) stores nothing in the semantic tier. `embed_backend = "hash2"`
(`EMBED_BACKEND_P29`) turns that tier on. Any other backend name is rejected by `rtok config validate`.

The agent lane's policy already allows the cache. Other lanes stay off until
`[proxy.lanes.<lane>] semantic_cache = true`. A hit skips the upstream call. Error statuses
(429, 500, 529) are not stored.

## Enable / disable

`enabled` stays **false**. The P9 corpus audit with its stored orthogonal vectors has 0 false hits
(`ResponseCacheTest.p9FixtureAuditZeroFalseHits`). Those vectors are not `hashEmbed`. The P29 audit
(`ResponseCacheTest.p29HashEmbedAuditHasNoFalseHits`) re-embeds the same six requests and requires
0 false hits at 0.99. Until that test is the basis of a default, the cache stays off: a false hit
returns another task's answer.

Recommended profile after that test is green on your tree:

```toml
[plugins.proxy.semantic_cache]
enabled = true
embed_backend = "hash2"
threshold = 0.99
```

`enabled = false` turns both tiers off. `embed_backend = "hash"` keeps a future `enabled = true`
on exact prompts only.

## Test

`./gradlew :rtok:linuxX64Test --tests rtok.proxy.ResponseCacheTest --tests rtok.config.ValidateTest.unitRatioKeysAndEmbedBackendAreRangeChecked`
(macOS: `macosArm64Test`).

## Limitations

- The corpus is six coding prompts with different answers. It does not cover paraphrases of one
  task, so a 0 false-hit result does not prove the tier is safe on a real session.
- `hashEmbed` is a feature hash, not a trained model. Near-duplicate wording can still land above
  0.99.
- A hit serves a response up to `ttl_s` old. `require_empty_tools` and `max_messages` (1) keep
  the eligible set small.
- The proxy must be in `compress` mode for the agent lane to consult the cache
  (`docs/proxy.md`). This branch does not change `proxy.mode`.
