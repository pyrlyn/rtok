---
title: "WASM plugins"
tags:
  - rtok
  - module
---

# WASM plugins

Out-of-tree plugins compiled to WebAssembly are loaded from a directory
and join the plugin registry like built-in ones (MCP, proxy and CLI surfaces; never `hook`).

## How it works
- `pyrlyn.wasm:wasm` is the engine interface (`WasmRuntime`, `WasmInstance`, `WasmMemory`,
  `HostFunction`, fuel), shared with Octo in the pyrlyn-wasm package (an included build at
  `../../packages/pyrlyn-wasm` or `KOTLIN_WASM_DIR`). `pyrlyn.wasm:wasm-chasm` is the only code that sees the third-party engine,
  [Chasm](https://github.com/CharlieTap/chasm) 2.3.0 (pure Kotlin Multiplatform interpreter).
- `:rtok-wasm` is the host: `WasmPlugin.load` instantiates the module with the host imports
  `env.rtok_estimate`, `env.rtok_record_measurement`, `env.rtok_log`, reads the JSON manifest from
  `rtok_manifest`, the tool list from `rtok_mcp_tools`, and runs `rtok_on_mcp_tool`. Guest strings are
  packed `(ptr, len)` i64 values, low half pointer. Existing `.wasm` guests that use this ABI still work.
- Every call (instantiation included) is metered: `FUEL` = 100 000 000 units per call. An endless guest
  traps instead of hanging `rtok mcp`. Chasm counts fuel per instruction-ish step like wasmi.
- `rtok/src/wasmPlugins/kotlin/rtok/plugins/WasmPlugins.kt` wires it into `Registry.fromPlugins`.

## Build flag
WASM plugins are opt-in at build time: `-Prtok.wasm=true` (default `false` in `gradle.properties`) includes
`:rtok-wasm` and the pyrlyn-wasm build and links Chasm into `:rtok`. Kotlin has no conditional compilation, so the
flag picks a source dir: `src/wasmPlugins` or the stub `src/noWasmPlugins`. Without the flag
`[plugins.wasm] enabled = true` warns on stderr and in the log (`warn wasm load ...`) and loads nothing.

## Enable / disable
In a build with the flag:
```toml
[plugins.wasm]
enabled = true            # default false
dir = "~/.rtok/plugins"   # every *.wasm here is loaded
```
Each plugin can then be switched with `[plugins] <id> = false` like any other. A file that fails to
load is reported on stderr and in the log (`error wasm load ...`) and skipped.

## Test
The host tests load the checked-in [wasm-demo.wasm](../rtok-wasm/src/nativeTest/fixtures/wasm-demo.wasm)
fixture. Run them from the repository root on macOS arm64.

```sh
mise exec -- ./gradlew wasmTest -Prtok.wasm=true
```

The adapter has its own tests in pyrlyn-wasm (`./gradlew check` there).
Rebuilding the demo requires the separate Rust source for `rtok-wasm-demo-guest`.

## Limitations
- Chasm is an interpreter, so guest calls are slower than a compiled wasm runtime.
- The tool name and arguments are not passed to the guest yet.
- WAT text modules are not accepted; ship binary `.wasm`.
