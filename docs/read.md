---
title: "read plugin"
tags:
  - rtok
  - module
---

# read plugin

Code: `rtok/src/nativeMain/kotlin/rtok/plugins/read/Read.kt`, `Outline.kt`.

## How it works
MCP `read` takes `path`, optional `mode`, and optional `range`. An empty mode uses
`[plugins.read] default_mode`. The built-in default is `auto`.

`auto` asks `signatureView` for a signature (or markdown heading) outline. When that view is
shorter than the file, the tool returns it and records a `signatures` measurement. When the file
has no definitions, or the outline is not shorter, the tool returns the numbered full file.
`full`, `lines`, `map`, `signatures`, `diff`, `stripped`, and `density:X` still do exactly that mode.
A call with a `range` is never swapped for an outline: auto returns those numbered lines.

## Enable / disable
The plugin stays on. Pin the previous default to always return the file:

```toml
[plugins.read]
enabled = true
default_mode = "full"   # auto | full | lines | map | signatures
```

`default_mode = "map"` forces the map view even when it is longer than the file.

## Measurement
First read of every tracked source and doc file in this repository (1390 files at `b8d9bd6`:
`.kt`, `.kts`, `.md`, `.py`, `.toml`, `.json`, `.yml`, `.c`, `.h`, `.sh`; fixtures and build output
excluded), estimated with the code-class estimator, `full` against `auto`:

| Files | Count | Outlined | `full` tokens | `auto` tokens |
| --- | --- | --- | --- | --- |
| all | 1390 | 1279 | 2,203,479 | 236,427 (-89%) |
| `.kt` | 1157 | 1137 | 1,963,786 | 175,013 |
| `.md` | 119 | 119 | 144,648 | 5,462 |
| `.py` | 13 | 13 | 29,083 | 3,001 |
| `.kts` | 34 | 5 | 18,162 | 8,390 |
| `.json`, `.toml`, `.yml`, `.sh` | 62 | 0 | 43,932 | 43,932 |

This counts the first read only. When the caller needs the body it pays the outline plus a
`range` or `full` read, so `auto` saves tokens only while fewer than about 89% of outlined reads
are followed by a body read. That follow-up rate was not measured.

## Test
`./gradlew :rtok:macosArm64Test` (Linux: `linuxX64Test` with `-Prtok.allTargets=true`) runs `ReadTest.autoUsesSignaturesWhenShorterAndFullOtherwise`,
`OutlineTest`, and `ConfigTest.defaultTomlIsTheDefaults`.

The Kotlin class fixture in that test is the measurement: the signature view must be shorter than
the numbered full read, and a three-line `.txt` file must stay `1:alpha` …

## Limitations
- `auto` compares character length, which tracks the code-class estimator because both texts are code.
- A file whose definitions are the whole file stays full, because the outline is not shorter.
- Unknown languages and files with no definitions stay full. The 60-line unknown-language note is not used.
- The caller can still pass `mode = "full"` on one call. That does not change the default.
- `auto` does not predict from later tool use. A caller that needed the body asks for `full` or a `range`.
- A markdown file becomes its heading list, so prose docs need a second read for their text.
