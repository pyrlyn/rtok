# RTOK landing

This is the standalone, dependency-free Context Pipeline landing page. It is separate from the CLI's `rtok web` UI. Serve this directory as the document root rather than opening `index.html` directly, because it uses native JavaScript modules:

```sh
python3 -m http.server 4173 --bind 127.0.0.1 --directory website
```

Open http://127.0.0.1:4173. To check the graph geometry, mode switching, motion lifecycle and install claims:

```sh
node --test website/test/*.test.mjs
```

- `context-field.mjs` owns the pointer-reactive graph and the separate, slower streams of falling symbols. Its inputs are the host element and its pause control. The canvas is decorative and never receives clicks; reduced motion shows the same composition without animation. The frame loop stops when the page is hidden, the hero leaves the viewport, or motion is paused.
- The theme defaults to the operating system and can be changed in the header. The theme and pause setting stay in local browser storage. There are no remote fonts, trackers, backend calls, or third-party scripts.
- `assets/` contains copies of the existing RTOK vector assets under `brand/` so the website can be hosted from this directory alone.
- The install section reflects stable v0.20.1. When bumping the pinned mise examples, review the stable release assets, the [Homebrew formula](https://github.com/pyrlyn/homebrew-tap/blob/main/Formula/rtok.rb), and the [RTOK install documentation](https://github.com/pyrlyn/rtok/blob/main/README.md). Announce Windows or .deb/.rpm only after actual assets are published to the stable release.

The existing Pyrlyn product page and hosting are unchanged.
