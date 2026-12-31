# Project Website

Static GitHub Pages site for this project, built in the Pyrlyn visual system (`pyrlyn/brand`) and wired directly to the Obsidian documentation vault in `../docs/`.

## Build locally

Requires Node.js 20+ (no external packages needed):

```bash
node website/build.mjs
```

Output is written to `website/dist/`. Preview locally:

```bash
python3 -m http.server -d website/dist 4321
```

## Primary domain

The RTOK documentation site is published at <https://docs.rtok.dev/> via GitHub Pages; the product landing page uses <https://rtok.dev/>. The local build wrapper pins the documentation canonical origin and rewrites only generated canonical links from the previous RTOK apex, the shared Pyrlyn default, or the worktree/checkout fallback. Document paths and queries are preserved. Other projects retain their own generator defaults. To test the rewrite, run `node --test website/canonical.test.mjs`.
