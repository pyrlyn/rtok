# RTOK landing

This directory is the static source for the [RTOK](https://github.com/pyrlyn/rtok) Context Pipeline landing page. See [pyrlyn.dev/rtok](https://pyrlyn.dev/rtok/) for the product page.


## Design reference

Implement [Figma Concept 05: Context Pipeline (desktop, light)](https://www.figma.com/design/SSto8DkNU2ntHI7RXvxfH0/RTOK-%C2%B7-Context-Pipeline-Landing?node-id=2-2).
Companion artboards: [desktop dark](https://www.figma.com/design/SSto8DkNU2ntHI7RXvxfH0/RTOK-%C2%B7-Context-Pipeline-Landing?node-id=6-1678),
[mobile light](https://www.figma.com/design/SSto8DkNU2ntHI7RXvxfH0/RTOK-%C2%B7-Context-Pipeline-Landing?node-id=2-11),
[mobile dark](https://www.figma.com/design/SSto8DkNU2ntHI7RXvxfH0/RTOK-%C2%B7-Context-Pipeline-Landing?node-id=6-1914).
The editable Figma designs are the visual source of truth; the landing uses their exact exported SVG artwork (not flattened screen images).

## Build and preview

Use the Node 24.24.0 pin in `landing/mise.toml`. [Astro](https://docs.astro.build/en/guides/styling/) generates static HTML; [Tailwind](https://tailwindcss.com/docs/installation/framework-guides/astro) compiles at build time. There is no server runtime or client framework.

```sh
cd landing
mise install
mise exec -- npm ci
mise exec -- npm run dev
mise exec -- npm test
mise exec -- npx playwright install chromium
SITE_URL=https://rtok.dev mise exec -- npm run build
SITE_URL=https://rtok.dev mise exec -- npm run test:e2e
SITE_URL=https://rtok.dev mise exec -- npm run test:visual
mise exec -- npm run preview
```

Vitest checks the animation model, page contracts, and preview vs. production SEO output. Playwright serves the existing `dist/` without rebuilding and checks the actual browser, including no-JavaScript navigation, reduced motion, theme persistence and the copy action. The clipboard is stubbed so the tests never touch your system clipboard.
Use the common pinned landing-kit and reviewed official Playwright renderer for visual checks. The visual suite compares four full-page baselines in Chromium (1440×900 desktop and 390×844 mobile,
light and dark) with reduced motion, no masks and locally loaded fonts. It never creates or updates expected
screenshots in a normal run. After an intentional design change, generate candidates explicitly using
the same pinned Playwright browser and Linux environment as CI, inspect each expected/diff image, and
commit only reviewed baselines. Default/CI checks must fail if a baseline is missing or differs.
The initial four baselines are the exact reviewed PNGs from [capture run 53251082170](https://github.com/pyrlyn/rtok/actions/runs/53251082170) at commit `bb3dc11c09f8392ea08c74088aa18c2ed266dd33`, whose strict comparison passed for both production and preview builds.
The deployment workflow builds its final artifact once (preview, or the production origin on a manual main run),
records the landing-kit proof outside the static directory before functional and visual checks, verifies the manifest is unchanged and the final bytes still match it after both suites, and uploads the exact immutable static/proof artifacts. Deployment checks the downloaded files against the proof using the reviewed trusted kit before Pages receives them.

Publish only the contents of `dist/` at the root of a static host, not the source or npm dependencies. Set `SITE_URL` to the final HTTPS origin of the **landing page** for the production build. The production landing origin is `https://rtok.dev`. This setting controls canonical, social metadata, sitemap and its robots.txt entry. An unset setting produces a `noindex, nofollow` preview without a canonical or sitemap. Crawlers may read the preview HTML and observe its noindex directive, so robots.txt does not disallow the preview.

## Implementation notes

- `src/context-field.mjs` owns the pointer-reactive graph and the separate, slower streams of falling symbols. Its inputs are the host element and its pause control. The canvas is decorative and never receives clicks; reduced motion shows the same composition without animation. The frame loop stops when the page is hidden, the hero leaves the viewport, or motion is paused.
- The theme defaults to the operating system and can be changed in the header. The theme and pause setting stay in local browser storage. There are no remote fonts, trackers, backend calls, or third-party scripts.
- `public/assets/` contains copies of the existing RTOK vector assets from [RTOK’s brand directory](https://github.com/pyrlyn/rtok/tree/main/brand) with the social sharing image also served from this directory.
- The install section reflects stable v0.21.0. When bumping the pinned mise examples, review the stable release assets, the [Homebrew formula](https://github.com/pyrlyn/homebrew-tap/blob/main/Formula/rtok.rb), and the [RTOK install documentation](https://github.com/pyrlyn/rtok/blob/main/README.md). The stable release includes a Windows x64 archive and Linux x86-64 .deb/.rpm assets. The UI links to the tagged official assets and SHA256SUMS. Do not advertise an installation method before it is verified.

## Hosting boundary

The existing `../website/` remains the GitHub Pages documentation site. Before deploying the landing to the apex, maintain the existing documentation under `https://docs.rtok.dev/` and verify the four installer/uninstaller URLs. The static `_redirects` maps the legacy `/docs` and `/docs/*` and those four bootstrap URLs to the documentation origin. It also preserves `/pagefind/*`, `/search-index.json`, `/assets/pyrlyn.css`, and `/assets/site.js`. Landing assets, favicon, and other paths are not broadly redirected. All redirects are temporary HTTP 302 during the initial rollout to allow safe rollback without cached permanent redirects. A later, separately reviewed change may switch documentation/search/legacy asset redirects to HTTP 301 after the new documentation origin is stable; bootstrap redirects stay temporary.

The separate CUE-generated `landing` workflow runs normal branch validation, and manual `deploy: false` on main builds the production-origin static artifact without deploying. Only an explicit `deploy: true` on main with a dedicated Cloudflare account ID and `CLOUDFLARE_STATIC_API_TOKEN` may publish that exact artifact to the `rtok-landing` Pages project. Deployment credentials and DNS state are not part of this repository. Existing root native and website workflows stay independent.
