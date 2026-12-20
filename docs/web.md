---
title: "Web UI, dashboard and TUI (rtok web, rtok dashboard, rtok tui)"
tags:
  - rtok
  - reference
---

# Web UI, dashboard and TUI (`rtok web`, `rtok dashboard`, `rtok tui`)

## Current operation

`rtok web` starts a local browser UI (default `127.0.0.1:3333`);
`rtok dashboard` is its deprecated spelling. `rtok tui` starts a text-terminal
view of the same operator snapshot; use `--tab` and `--tick-secs` to change
its opening view and refresh cadence. The web server embeds the Compose
Wasm/JS frontend, not the earlier HTML UI or a React bundle. Keep it local
unless you reviewed the token and remote-bind settings.

The snapshot exposes calls, sessions, logs, configuration, hosts,
projects, tasks, worktrees, graphs, plugins and usage. The surfaces share
data, not browser-only rendering or every interaction. The development
record below preserves pre-Compose names and status at each step; it is not
a current availability checklist.

## Tessera terminal backend (opt-in build)

The existing `rtok tui` command can use [Tessera](https://github.com/pyrlyn/tessera)
for terminal input, raw mode and frame rendering. Tabs, keyboard shortcuts, actions,
`--tab`, `--tick-secs` and the shared web snapshot remain unchanged. Tessera handles
color capabilities and terminal restoration; pasted text does not run shortcuts.

Tessera is a source dependency for this build. Use a separate checkout at
`e1af8e55ecefdc5ae2434e22244107cbb98fd4c8`, then run, on Apple Silicon:

```sh
export KOTLIN_TESSERA_DIR=/absolute/path/to/tessera
mise exec -- ./gradlew -Prtok.tessera=true :tui:macosArm64Test :rtok:linkReleaseExecutableMacosArm64
rtok/build/bin/macosArm64/releaseExecutable/rtok.kexe tui
```

On Linux x86-64 use `-Prtok.allTargets=true`, `:tui:linuxX64Test` and
`:rtok:linkReleaseExecutableLinuxX64`. CI checks the opt-in TUI tests and
application compilation on both platforms; the official release link does
not enable Tessera. These are POSIX targets only; RTOK has no native Windows executable.
Builds without `-Prtok.tessera=true` still use the existing terminal backend and don't
need a Tessera checkout.

## Implementation history: original plan
1. (done, #103) `:rtok-web` core: `WebToken` (src/web/token.rs, S2 token file, 0600, constant-time compare,
   Bearer/`?token=`) and `checkRemoteBind` (`RTOK_WEB_ALLOW_REMOTE`).
2. (done, #105) `/health`, `/auth`, SPA static serving over `:http-server` (Ktor CIO), `rtok web --host --port` CLI.
3. (done, #107) WebSocket on `:http-server` (`ktor-server-websockets`, same Ktor version), origin check, snapshot ticks
   with build coalescing (T206), `protocol.rs` frames via kotlinx.serialization.
4. (in progress) Operator model (`src/model`, D23) shared by web and TUI: snapshot built from `:rtok-store`
   (calls, usage, sessions, projects, tasks, worktrees), config, agents, doctor, junk.
5. Inbound actions: `set`, `expand`, `project`, `doctor`, `junk`, `graph`, `diff`, `export`, `import`, `calls`;
   live graph calls (`live.rs`), calls store/view.
6. (in progress, #128 #130 #132) Frontend: a Kotlin/JS module `:rtok-web-ui` (kotlinx.html for the DOM, kotlin-css for styles), speaking the
   same `/ws` protocol. Charts are drawn by our own small SVG
   helpers in Kotlin (no JS chart library); the graph view uses our own Canvas/SVG force layout. The built
   bundle is embedded in the binary as an `Assets` source; `RTOK_WEB_DIST` still overrides it for development.
7. `rtok tui` / `rtok dashboard`: the same model rendered in a terminal. Own small `:tui` module over
   termios + ANSI (no stable Kotlin/Native ratatui equivalent; Mosaic is Compose-based and heavy).

## Implementation history: original status
- Step 2: `rtok web` serves `/health`, `/auth` and the UI files from `RTOK_WEB_DIST` (SPA routing, br/gzip
  variants, ETag, CSP). Since step 6 the binary embeds the Kotlin/JS UI (`:rtok-web-ui`, `EmbeddedAssets`); a build without it answers page routes with 503 and a hint.
- Step 3: `/ws` is admitted under the same token and origin gate as `/auth`, then sends a snapshot at once, every
  2 s and after each inbound frame; concurrent ticks share one build (T206). Until step 4 the snapshot is
  `{"type":"snapshot"}`.
- Step 4, slice 1: `rtok.model.Snapshot` sends `calls`, `ref_ids`, `sessions` and `logs`; the other pages go out
  as their "not yet" values (`doctor_pending: true`, `hosts: "probing hosts…"`, nulls) until their slices land.
- Step 4, slice 2: `usage` (Overview: totals, CTT, turns, plain-proxy alerts, 14-day savings trend).
- Step 4, slice 3: `plugins` (catalogue pages, memory/checkpoint live fields, config fields, grouped stats).
- Step 4, slice 4: `graph` (status + capped dead list, `[project]` tags over a linked scope) and `projects`.
- Step 4, slice 5: `config` (`config show --sources` rows, secrets redacted, never writes the user file).
- Step 4, slice 6: `hosts` (`agents list` blocks through a `Background` worker cache, 30 s TTL; the junk
  section reads "measuring folders…" until the junk section is filled).
- Step 4, slice 7: `agent_usage` (`agents usage` text and JSON rows, read off the tick, 120 s TTL).
- Step 4, slice 8: `worktrees` (`worktree list` table, 300 s `WORKTREES_TTL` worker cache) and `junk` (one cached
  `agents junk` report: the Hosts page's junk section text and the `JunkCard` JSON, same TTL).
  Still to come: `tasks`, `skills`, `stats`, `doctor`.
- Step 5, slice 1: `rtok.web.Answer` replies to `expand` and `set` (allowlisted `plugins.<id>.enabled`, config
  reloaded for the next snapshot), tags replies with `req` (T623), and answers malformed requests with protocol error notices.
- Step 5, slice 2: `rtok.web.GraphAnswer` answers the graph page: `project` (select, link/unlink, reindex on the
  `Jobs` worker, remove as a `project_plan` dry run until `confirmed`), `graph` (drill-down), `diff` (Compare mode),
  `export` (JSON/SVG; PNG still errors) and `import` (parse only). `doctor` and `junk` are not wired on `/ws` yet.
- Step 5, slice 3: `rtok.web.CallsStore` (calls_store.rs: running/feed, interrupt sweep, windowed totals,
  sparklines, scope and folded counters, feed filters), `CallsView` (calls_view.rs, the `calls` frame) and
  `coalesce`/`CallBatch` from live.rs. Pure logic; the poller, `Reader` and the `calls` subscription come next.
- Step 5, slice 4: live calls on `/ws` (live.rs): `Reader` (cursor at the newest event, replay since the server
  started, caller names from agents/sessions), `LiveCalls` (one poller while a socket listens, a `StateFlow` of
  `calls` frames, published only on change) and `{"calls":{"subscribe":bool}}` handled by the socket loop.
- Step 6, part 1 (#128): `:rtok-web-ui` scaffold. No npm bundler: the JS production executable is one
  whole-program file; `webDist` writes index.html, theme-init.js and `assets/app-<hash>.js`, and `:rtok-web`
  embeds that directory (`embedDir` in buildSrc) as `EmbeddedAssets` with content-hash ETags. Shell, `/ws` link
  (token, backoff, Offline screen), theme toggle. A page that is not built yet shows its snapshot field as JSON.
- Step 6, part 2 (#130): Overview (format.ts, model.ts `overview`) and our own SVG charts.
- Step 6, part 3 (#132): Calls, Sessions and Logs with filters kept in the URL query.
- Step 6, part 4: Config and Hosts (text.ts `parseConfig`/`parseHosts`, raw-text switch in `?raw=`).
- Step 6, part 5: Services (text.ts `parseServices`, otel exporter tiles).
- Step 6, part 6 (#137-#143): Plugins (switch sends `set`), Usage, Graph (projects, alerts, status, dead
  symbols), the live graph-calls feed (`{"calls":{"subscribe":...}}` while the Graph page is open) and the
  command palette with `g <key>` shortcuts. Doctor, Stats, Skills, Worktrees, Tasks and the Hosts junk card
  show "not ready" while the server sends null for their field.
- Step 6, part 2: the Worktrees page (Worktrees.tsx: state filter, search, totals).
- Step 6, part 3: the Hosts junk card (Junk.tsx, junkState.ts) and `{"junk":{"action":"plan"|"apply"}}` on `/ws`
  (`rtok.agents.JunkWeb`, junk_web.rs): `plan` is the dry run of `agents junk clear` for every agent, `apply`
  re-plans and removes only the confirmed paths, then drops the cached card.
- Step 6, next: full Doctor (plan/fix), Stats, Skills and Tasks once their backends
  reach the snapshot; Graph 2D force layout, drill, compare, export/import. Pure logic goes to commonMain so
  the native gate tests it.
- Step 7, part 1: `libs/tui` (`:tui`), no dependencies: styles/SGR, display width, a cell buffer with
  diff rendering, layout, widgets (block, paragraph, tabs, table, sparkline), key decoding, and a
  termios/ANSI `Terminal` (raw mode, alternate screen, size, poll).
- Step 7, part 2: `rtok tui [--tab] [--tick-secs]`: tabs from model::pages(), re-read of the same Snapshot
  every tick and on `r`, tables for plugins/calls/sessions, logs and the CLI text pages, overview totals with a
  ctx sparkline, `?` help, the tty guard. Part 3: Plugins Space/Enter toggle through `Validate.set`
  (app.rs T15.4, status in the key line) and the Hosts `c`/`y` clear-safe-junk panel over `JunkWeb` (junk_clear.rs
  T479), both through `rtok.tui.TuiActions`. Part 4: Sessions `l` live-only filter (T60.10), Config `/` filter
  (T228) and the Calls `e` expand pane with its own `/` filter (T60.4), an open filter owning every key (T637).
  Part 5: the Calls Enter/z detail pane (view.rs `call_detail`, T15.5) and the Sessions Enter pane
  (`session_pane` over model::session_detail, T60.3). Part 6: the Graph tab's registry (projects.rs T476/T477:
  select, link/unlink with a target picker, re-index on the `Jobs` worker, remove after its dry run; all through
  `GraphAnswer.projectWrite`, the page's own write), the health cells and breakdown (health.rs T481) and `d` drill
  (drill.rs T561, loaded on the key until the loop has a worker). Part 7: the panel shell the Graph tab's panels
  share (panel.rs T329.48) and `c` compare (compare.rs T485) over `GraphDiffs.pageOf`, a typed ref list or a saved
  export path. Part 8: `e` export form and `v` saved-export view (exporter.rs T329.41) over `ExportView.write`/`read`;
  png is refused as `graph export` refuses it in this build. Panel text wraps to the width (`tui.wrap`). Part 9: the live
  calls pane (live_calls.rs T480) under the Graph tab: the web's `Reader` polled from the loop every `POLL_MS` while
  the tab is up, folded by the web's `CallsStore` (`copy()` holds a freeze), `f`/`w`/`a`/`t`/`o`, the scope mark and
  the drill's folded counters. Part 10: model reads and the Graph drill run on `TuiWorker` (app.rs `Worker`: one thread, queued requests collapse to the newest, inline when the thread will not start), the key line shows `◌ loading` mid-read. Part 11: the one key table (app.rs `KEYS`, T60.8) the footer and the per-page `?` overlay (view.rs `render_help`, centred, `keys — <page>`, compare/export panels own the Graph page's keys) render from. Part 12: the Doctor tab's `f` fix checklist (doctor_fix.rs T478) over `DoctorWeb.planHere`/`applyHere`, the web page's pair: Space toggles, `k` keeps a copy, Enter then `y` writes the confirmed token, a stale preview is replaced and needs its own `y`; a write re-reads the model. Step 8: `/ws` `doctor` (mod.rs `doctor_reply`, `doctorplan`/`doctorfixed` frames over `DoctorWeb.planHere`/`applyHere`) and the Doctor page's "Fix selected" panel (DoctorFix.tsx, fixState.ts as `Fix.kt`): checkboxes, keep this copy, the diff, confirm with the plan's token, a stale preview replaced. Step 8, part 2: the snapshot's `doctor`/`doctor_pending` (model `doctor_for_snapshot`: `DoctorPage` over `Page.page` on a Background worker, 30 s TTL, keyed on the doctor paths, `doctor probe failed` in `error`), the Doctor page (Doctor.tsx: summary tiles, checks, hooks bars, proxy chains, MCP servers, environment, instructions, agents × modules) and the tui Doctor tab (view.rs `doctor`: `Report.toText()` of the cached report). Step 8, part 3: the snapshot's `tasks` (model/tasks.rs `page` as `TasksPage`: `rtok task list --all` through `TaskProject` on a Background worker, 5 s disk / 120 s remote TTL, `reading`/`unconfigured`/`failed`/`ready`, 50 finished per status, http(s)-only issue links), the Tasks page (Tasks.tsx: board and list views, markers, search, detail) and the tui Tasks tab (view.rs `tasks_page`: the snapshot's `tasks.text`). Next: Stats/Skills once `rtok stats` and the skills page are ready.

## Implementation history: audit after #186
Snapshot fields, `/ws` actions and every TUI tab are in place. The web Graph page still lacks the parts of
`web/src/pages/graph3d` the TUI already has:
- [x] health ring words, grouped alerts and alert toasts logic (health.ts, alerts.ts) — `GraphHealth.kt`
- [x] drill state in the URL, breadcrumbs, editor links (drillState.ts) — `DrillState.kt`
- [x] drill view and panel (DrillView.tsx, DrillPanel.tsx) over the `graph` reply — `GraphDrill.kt`, `DrillModel.kt`; the node list is the click target (the SVG has tooltips only)
- [x] compare panel and `markGraph` (ComparePanel.tsx, compare.ts) over the `diff` reply (refs or a saved export) — `Compare.kt`, `GraphDrillPanels.kt`
- [x] export menu (JSON/SVG, overview/symbols, focus) and imported view (ExportMenu.tsx, ImportedView.tsx); PNG waits on Ivan
- [x] projects with health rings, `drill →` and the remove dry run (`project_plan`) (ProjectsOverview.tsx, HealthRing.tsx)
- [x] 2D scene (Scene2D.tsx, layout.ts) as our own SVG over a deterministic force layout (`LayoutPoint.kt`, `GraphScene.kt`)
- [ ] deferred: the 3D scene (Scene3D.tsx, stage3d.ts, three.js/d3-force-3d) and the layout web worker

## Compose UI

The embedded frontend uses Compose Multiplatform. The earlier Kotlin/JS HTML UI remains a build module.

- Target: `wasmJs` only (the target JetBrains recommends for Compose on the web; Canvas rendering via Skiko).
  Kotlin 2.4.21 (`kotlin("plugin.compose")` at the repo's Kotlin version), Compose Multiplatform 1.12.2
  (runtime, foundation, ui). No Material: own widgets and Canvas charts in `rtok.web.compose`.
- Modules:
  - `:rtok-web-model`: pure UI logic moved out of `:rtok-web-ui` (snapshot frames, page models, drill/compare/fix
    state, formatting) with its tests (run on macosArm64 in the gate). Targets js + wasmJs + macosArm64.
  - `:rtok-web-compose`: the Compose app (shell, routing over the History API, `/ws` link, pages). `webDist` syncs the
    production webpack distribution (`index.html`, `app.js`, two `.wasm` files) into `build/web-dist`.
  - `:rtok-web-ui`: the earlier kotlinx.html UI. It is still a module of the build, but `:rtok-web` no longer embeds
    it (see "Serving" below).
- Pages done in Compose: Overview (#199); Calls, Sessions, Logs, Config, Hosts, Services, Plugins, Usage, Stats, Skills
  (#204); Tasks, Worktrees, the Hosts junk card, Doctor with the fix panel (#205); Graph base: alerts, projects with health rings, re-index/remove/unlink, status
  body (#207); Graph drill with breadcrumb, focus depth, node list, compare with change marks, JSON export/import,
  removal dry run (#209); live calls, the command palette (⌘K/Ctrl+K, `g <key>`, `?`) and the WebGL cloud (#211).
- Graph cloud: the Graph page draws every registered project as a cluster in one WebGL2 scene (`GraphCloud.kt`,
  generic renderer from `pyrlyn-webgl`, included via `KOTLIN_WEBGL_DIR`, default `../../packages/pyrlyn-webgl`).
  `cloudClusters` (`:rtok-web-model`) is the rtok mapping: one cluster per `projects` row, radius from indexed files,
  tone from health; the drilled project also carries its drill graph with change marks. Zoomed out a cluster is a
  summary disc, zoomed in (or focused) its nodes and edges. Drag pans, the wheel zooms about the cursor, a click on a
  cluster flies the camera in and opens its drill-down, a click on a node opens it, "← all projects" flies back.
  Cluster titles are not drawn in the scene yet (no text in WebGL); the projects list above names them.
- Symbols the bundled font lacks (⌘, ●, arrows, ≈, −, ×, ✓, ✗, ☐, ☑, Δ, Σ, §) are drawn as inline SVG-path vectors
  (`Glyphs.kt`); `Txt` swaps them in, so page code keeps plain strings.
- Look: the Web Pyrlyn UI kit (Figma `QyTinZvmfi2gNVrBh5V7ru`; every screen and state of this UI is drawn on the
  "Pyrlyn" page of `WksPpeUq2RSovioxThC0jF`). `Palette.kt` holds the kit's dark tokens and a light palette derived
  from them (the kit has no light mode); `Theme.kt` the radii, glass panels (`glass`, `lit` adds the accent glow),
  sunken wells and the accent fill; `Widgets.kt` panels, chips, KPI tiles, tables, meters, buttons, switches and
  notices; `Nav.kt` the sidebar groups (Observe, Code, Setup) with each screen's title, subtitle and line icon.
  Compose has no backdrop blur, so glass is a translucent fill with a top sheen and the backdrop's light pools
  (`App.kt`) show through it instead.
- Font: IBM Plex Mono Regular and SemiBold (SIL OFL 1.1, license next to them in `resources/fonts/plex-mono-OFL.txt`)
  ship as plain dist files that `Fonts` (`Theme.kt`) fetches into `Font(identity, bytes)`; Compose resources would
  need a `Res` class in commonMain, which the build-wide macosArm64 target cannot compile. The kit's Bold styles use
  SemiBold.
  Text falls back to the canvas default until the files load, or if they fail to.
- Serving: `:rtok-web` embeds `:rtok-web-compose`'s `webDist` (source maps excluded). `embedDir` keeps text files as
  is and embeds binary ones (not UTF-8 or with NUL: the `.wasm` modules) as base64 chunks that `EmbeddedAssets`
  decodes once on first request. The CSP adds `'wasm-unsafe-eval'` so the browser may compile the modules. The debug
  `rtok.kexe` grew by ~29 MB (137.9 → 166.9 MB): K/N keeps the base64 string constants as UTF-16.
