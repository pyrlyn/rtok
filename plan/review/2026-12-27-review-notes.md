# Review notes (Dec 27)

Third review pass over `main` at `ffcc43f`. Scope: everything merged since Dec 24 (the Windows tar, MSYS
`$SHELL` and installer PATH fixes, the CI moves), then a fresh look at modules the earlier passes touched least:
`rtok-hook`, `rtok-log`, `rtok-shaping`, `rtok-provider-wire`, `rtok-config` (OTLP endpoint), `otel/`,
`trace/`, `tasks/` (GitHub and remote client), `Expand.kt`, `plugins/guard`, `plugins/jsontree`, `modes/Compress.kt`,
`measure/stats/SerdeJson.kt`, `worktree/Claim.kt`, the Windows file I/O in `rtok-sys`, and `rtok-web-model`
formatting. The one bug found is fixed in a separate pull request (OTLP header percent-decoding). These notes are
not bugs: nothing here produces a wrong result in a supported setup today, but each is worth a decision.

The note lives under `plan/` because notes under `docs/` must be linked from `docs/Home.md`
(`scripts/test_docs.py`), and this one is a review record, not documentation.

## 1. The duplicate-read guard never keys a Windows path

`rtok/src/nativeMain/kotlin/rtok/plugins/guard/Guard.kt:161` (`pathIdentity`) accepts only paths that start with `/`
after joining with the hook cwd. On Windows both the file path (`C:\…`) and the cwd are drive paths, so every `Read`
gets a null key and the guard silently does nothing there. That is lossless (no false deny), but the feature is off
on a platform the release now ships. Suggest: accept drive-rooted paths (normalise `\` to `/` and fold the drive
letter) in `pathIdentity`, with a test that a `C:\x\a.txt` read and a `c:/x/a.txt` read share one key.

## 2. `today()` says local date, returns the UTC date

`rtok/src/nativeMain/kotlin/rtok/worktree/Claim.kt:108`: the comment calls it "the local date of `log::stamp`", but
`rtok.log.stamp` formats UTC. Worktree lock reasons and the `add` plan therefore carry the UTC day, which differs
from the user's day for several hours around midnight. Either fix the comment (UTC is a fine, stable choice) or use
the local date; today the doc and the behaviour disagree.

## 3. Self-tracing ignores `OTEL_EXPORTER_OTLP_TRACES_HEADERS`

`rtok/src/nativeMain/kotlin/rtok/trace/Trace.kt:73` honours the signal-specific
`OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` but takes headers only from `OTEL_EXPORTER_OTLP_HEADERS`. A collector set up
per signal (endpoint and key both `TRACES_*`) gets requests without its key. Suggest reading
`OTEL_EXPORTER_OTLP_TRACES_HEADERS` first, the same way the endpoint is read, and documenting it in
`docs/tracing.md`.

## 4. Hook socket I/O gives up on `EINTR`

`rtok-hook/src/posixHookMain/kotlin/rtok/hook/Connect.kt:59` (`writeAll`) and `:74` (`readExact`) treat any
`write`/`read` result `<= 0` as the end. A signal delivered to the thin client mid-exchange (`SIGCHLD`, `SIGWINCH`
from a terminal host) makes the call fail and the hook fall back to the slow path. Suggest retrying when the result
is `-1` and `errno == EINTR`.

## 5. Every stdout write on Windows flushes first

`rtok-sys/src/mingwX64Main/kotlin/rtok/sys/FileIo.windows.kt:102` calls `FlushFileBuffers` on stdout before each
write. On a pipe that call blocks until the reader has read everything written so far, so a host that waits for the
process to exit before it reads stdout (which works without the flush whenever the output fits the pipe buffer)
hangs on our second write. If the flush is there for ordering, limit it to `FILE_TYPE_DISK` handles or drop it; a
pipe or console needs no flush for ordering.

## 6. Compact number formatting has rounding seams

`rtok-web-model/src/commonMain/kotlin/rtok/web/ui/Format.kt:55` (`compact`) picks the unit before rounding:
`999_999` prints `1000k` instead of `1.0M`, and `9_999` prints `10.0k`. `fmt` (`:25`) prints
`9,223,372,036,854,775,807` for an infinite value. These are display-only and mirror the original `format.ts`, so
fix both sides together if at all: round first, then choose the unit; return `-` for non-finite input in `fmt`.

## 7. Small things

- `rtok-log/src/nativeMain/kotlin/rtok/log/Log.kt` `stamp`: a negative time (a clock before 1970, or a corrupt
  row) gives a negative remainder and prints nonsense such as `-1:-59:-59`. `floorDiv`/`mod` for `days`/`rem`
  would make it total.
- `rtok/src/nativeMain/kotlin/rtok/otel/Otlp.kt:144`: `AttrValue.Double` is unused today; if it is ever used with
  `NaN` or an infinity, `kotlinx.serialization` writes `NaN`, which is not JSON and fails the whole OTLP POST. Map
  non-finite values to a string or drop the attribute when it gains a caller.
