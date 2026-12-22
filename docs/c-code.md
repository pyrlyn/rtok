---
title: "Native C dependencies"
tags:
  - rtok
  - reference
---

# Native C dependencies

All native (non-Kotlin) code compiled into rtok is C. There is no C++, Rust, Objective-C or assembly in the build
(`rtok-store/src/nativeTest/fixtures/schema.rs` is a test fixture, not compiled). Branch `linux-spawn` (`ea65445`)
has the same C sources as `main` since #230.

## Third-party C libraries

Allowed for now, to move faster, when the Kotlin ecosystem has no equivalent.

| Library | Module | Why it is needed | Why it can't be dropped |
|---|---|---|---|
| tree-sitter runtime + vendored grammars | `libs/treesitter-native` (built with CMake; grammars pinned in `grammars.json`, managed by `scripts/grammars.py`) | Parses source into syntax trees for tags/symbols, locals and highlights | tree-sitter and the generated grammar `parser.c` files exist only in C; there is no Kotlin rewrite of those generated C files |
| zstd decoder | `libs/zstd-native` (release tarball pinned with sha256 in `zstd.json`; only `lib/common` + `lib/decompress` compiled, no asm, no threads) | Decompresses zstd data | No zstd library for Kotlin/Native; writing our own decoder is slow and risky |
| SQLite | `pyrlyn.kit:db-room` (pyrlyn-kit) via `androidx.sqlite:sqlite-bundled` (macOS/Linux); `pyrlyn.kit:db-native` via Conan `sqlite3` static build with FTS5 (Windows `mingwX64`) | The whole store, including FTS5 full-text search | SQLite is C; prebuilt on macOS/Linux and built statically via Conan on Windows |
| libcurl (Linux only) | `libs/http-ktor` via `io.ktor:ktor-client-curl` | HTTP client on Linux | Ktor's only Kotlin/Native engine on Linux; macOS uses the Darwin engine (no C) |

Memory HTTP embeddings (`plugins/memory/HttpEmbed.kt`, `provider = "http"`) use this same client. No new C library and no new dependency.

## Our own C code

Policy: we don't write our own C without necessity. **This list must be updated whenever own C code is added or
removed.**

### `rtok-sys/src/nativeInterop/c/rtok_spawn.c` / `.h` (`cinterop/spawn.def`)

Functions (identical on `main` and `linux-spawn`):

- `rtok_spawn` — `posix_spawn(p)` with an ordered list of file actions (dup2/open/close/chdir), optional `setsid` and PATH search.
- `rtok_spawn_addchdir` — `posix_spawn_file_actions_addchdir_np`.
- `rtok_environ` — returns `environ`.
- `rtok_parent_of` — parent pid via `proc_pidinfo` (macOS; returns -1 elsewhere).
- `rtok_current_exe` — `_NSGetExecutablePath` (macOS; returns -1 elsewhere).
- `rtok_clone_or_copy` — copy-on-write clone (`clonefile` on macOS, `FICLONE` on Linux), else full copy.
- `rtok_free_bytes` — `statvfs` free bytes.
- `rtok_set_times` — `utimensat` access/modification time.

Why C: Kotlin/Native shared native code sees only `platform.posix`, while `posix_spawn`, `statvfs` and `utimensat`
on Linux live in `platform.linux`; `clonefile`/`proc_pidinfo` are macOS-only and `FICLONE` is Linux-only.

Replaceable by Kotlin/Native: yes — `expect`/`actual` per OS in `macosMain`/`linuxMain` using platform cinterop
directly. Cost: the spawn code is written twice. Times and free space are trivial.

### `rtok-sys/src/nativeInterop/cinterop/win_fs.def` (Windows `mingwX64` only, header-only)

Inline Win32 filesystem, SDDL/DACL (`advapi32`), POSIX-semantics rename fallback, locking, reparse-point, process, and shell wrappers capturing `GetLastError()` immediately in C (so Kotlin/Native GC safepoints cannot overwrite the thread's last-error slot). Includes `sddl.h`, `aclapi.h`, `shellapi.h`, and `tlhelp32.h`, which are not all exposed by Kotlin/Native's `platform.windows` binding:

- Filesystem/ACL/rename: `rtok_win_CreateFileW`, `CreateDirectoryW`, `DeleteFileW`, `RemoveDirectoryW`, `GetFileAttributesW`, `SetFileAttributesW`, `ReadFile`, `WriteFile`, `FlushFileBuffers`, `MoveFileExW`, `rename_posix`, `CreateHardLinkW`, `CreateSymbolicLinkW`, `FindFirstFileW`, `FindNextFileW`, `GetFileInformationByHandle`, `GetFinalPathNameByHandleW`, `GetFullPathNameW`, `GetEnvironmentVariableW`, `GetTempPathW`, `GetFileType`, `current_user_sid`, `owner_only_sd`, `apply_sddl`, `set_owner_only`, `is_owner_only`.
- Locks/metadata/paths: `rtok_win_LockFileEx`, `UnlockFileEx`, `DeviceIoControl`, `SetFileTime`, `GetDiskFreeSpaceExW`, `GetCurrentDirectoryW`, `SetCurrentDirectoryW`, `GetModuleFileNameW`.
- Processes/trash: `rtok_win_OpenProcess`, `GetExitCodeProcess`, `TerminateProcess`, `move_to_trash` (`SHFileOperationW`), `parent_pid` (`CreateToolhelp32Snapshot`).

### `libs/zstd-native/src/nativeInterop/c/rtok_zstd.c` / `.h`

`rtok_zstd_decode_all` / `rtok_zstd_free`: streaming decode of every frame into one buffer with a size cap.
Why C: the `ZSTD_decompressStream` loop was simpler to write next to the library.
Replaceable: yes, easily — the same loop in Kotlin over the zstd cinterop.

### `libs/treesitter-native/src/nativeInterop/c/rtok_ts.h`

`rtok_ts_grammars` / `rtok_ts_grammar_count`: table of grammars (name, `language()` pointer, tags/locals/highlights
queries). Why C: a bridge to grammars that are themselves C.
Replaceable: yes — list grammars in Kotlin via cinterop and keep queries as Kotlin resources.

## Optional Tessera terminal backend

Builds with `-Prtok.tessera=true` link the C POSIX terminal shim from the pinned Tessera
source checkout. It implements raw mode, terminal I/O, signal handling and window
size. The shim is not vendored here and isn't linked by the default RTOK build.
See [the Tessera build instructions](web.md#tessera-terminal-backend-opt-in-build).
