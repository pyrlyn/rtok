# read plugin

Code: `rtok/src/nativeMain/kotlin/rtok/plugins/read/Read.kt`, `Outline.kt`.

## How it works
MCP `read` takes `path`, optional `mode`, and optional `range`. An empty mode uses
`[plugins.read] default_mode`. The built-in default is `auto`.

`auto` asks `signatureView` for a signature (or markdown heading) outline. When that view is
shorter than the file, the tool returns it and records a `signatures` measurement. When the file
has no definitions, or the outline is not shorter, the tool returns the numbered full file.
`full`, `lines`, `map`, `signatures`, `diff`, `stripped`, and `density:X` still do exactly that mode.

## Enable / disable
The plugin stays on. Pin the previous default to always return the file:

```toml
[plugins.read]
enabled = true
default_mode = "full"   # auto | full | lines | map | signatures
```

`default_mode = "map"` forces the map view even when it is longer than the file.

## Test
`./gradlew :rtok:linuxX64Test` (macOS: `macosArm64Test`) runs `ReadTest.autoUsesSignaturesWhenShorterAndFullOtherwise`,
`OutlineTest`, and `ConfigTest.defaultTomlIsTheDefaults`.

The Kotlin class fixture in that test is the measurement: the signature view must be shorter than
the numbered full read, and a three-line `.txt` file must stay `1:alpha` …

## Limitations
- `auto` compares character length, which tracks the code-class estimator because both texts are code.
- A file whose definitions are the whole file stays full, because the outline is not shorter.
- Unknown languages and files with no definitions stay full. The 60-line unknown-language note is not used.
- The caller can still pass `mode = "full"` on one call. That does not change the default.
- `auto` does not predict from later tool use. A caller that needed the body asks for `full`.
