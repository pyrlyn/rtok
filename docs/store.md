---
title: "Store (:rtok-store)"
tags:
  - rtok
  - module
---

# Store (`:rtok-store`)

## How it works
One SQLite file (default `~/.rtok/rtok.db`, from `[core] db_path`). On macOS and Linux,
RTOK uses androidx.sqlite's `BundledSQLiteDriver` (SQLite compiled in, FTS5 included).
`Store.open` creates the directory owner-only (0700), sets
`busy_timeout`, `auto_vacuum=INCREMENTAL` (new files only), `journal_mode=WAL`,
`synchronous=NORMAL`, `foreign_keys=ON`, tightens the db/WAL/SHM files to 0600, and retries while
another process holds the lock.

Migrations are the `migrations/<version>/up.sql` files, embedded at
build time (`genMigrations`). They are recorded in table
`__diesel_schema_migrations`, version = the 4-digit directory prefix, and applied inside one
`BEGIN EXCLUSIVE`. A pre-existing `schema_migrations` table (`NNNN.sql`) is bridged once.

JSON written to the store uses sorted keys and compact encoding so rows written by
either build compare byte-for-byte. Stored bodies are cleaned by `Sanitize` (escapes, control
and zero-width characters, CRLF, blank runs, harness wrapper blocks) unless `[core] store_raw`.

Retention (`Store.housekeeping`, run at session start) purges calls older than
`retain_calls_days`, clears hook bodies older than `retain_hook_bodies_days` in batches of 5000,
drops orphan hook-session rows and dead symbol roots, then runs an incremental vacuum; a pre-T352
file is converted to incremental auto-vacuum once.

## Layout
One file per store area, as extension functions on `Store` (`Agents.kt`, `Messages.kt`,
`Symbols.kt`, `Embed.kt`, …); `SqlExt.kt` holds the shared SQL helpers (`inList`, `chunkedIn`).

The SQLite binding is an adapter: the store talks only to `db.Db` / `Row` (`pyrlyn.kit:db` from
pyrlyn-kit). The CLI and test suites call `installStoreDatabaseDriver()` in `:rtok-store`.
The existing macOS/Linux targets keep `pyrlyn.kit:db-room`; the opt-in Windows target
(`-Prtok.storeWindows=true`) selects `pyrlyn.kit:db-native` from the same pinned composite, with
statically linked FTS5-enabled SQLite built via Conan (`conan = "2.33.0"` in `mise.toml`).
The driver selection does not change the files, SQL, PRAGMAs, or migration sequence.
The Room adapter splits scripts into statements while keeping trigger bodies, quotes and comments whole;
the Windows adapter runs SQLite scripts through SQLite's C API. On Windows, private directories,
database/WAL/SHM files, and archived bodies use protected owner-only DACLs (`advapi32` SDDL),
and atomic archive replacement uses `MoveFileExW` with a POSIX-semantics `SetFileInformationByHandle`
fallback. `:rtok-store:mingwX64Test` verifies the Windows store suite directly on CI, and
`-Prtok.windowsExe=true` links the same driver into the native Windows `rtok.exe` binary.

`NoteFiles.kt` uses SQLDelight 2.4.1 generated queries from
`rtok-store/src/commonMain/sqldelight/rtok/store/queries/NoteFiles.sq` through
`pyrlyn.kit:db-sqldelight`'s `KitSqlDriver` over the current `Db`. Parameters, including path lists,
are bound by the generated API; ranking and limits remain in SQLite. Link replacement keeps the
store's existing transaction. The adapter borrows that connection and is not closed separately.
`Schema.sq` describes only the tables these queries need for compilation; migrations still own
the runtime schema, and production never calls `NoteFilesDatabase.Schema.create` or `migrate`.
`NoteFilesSchemaTest` compares the declared columns with the migrated store to detect drift.

Room's entities/DAOs and its KSP code generation are not used: Room owns the schema it creates
(its own DDL plus a `room_master_table`), which would drift from the schema the
tests check. Migrations stay raw SQL and run through the active driver.

Schema compatibility is tested, not assumed: `ArchiveTest` checks the migrated database against
the fixtures in `src/nativeTest/fixtures`.

Note embeddings (`[plugins.memory.embed]`) use deterministic hash vectors
(`hash2` scheme), or a host-supplied `TextEmbedder` for a remote backend.

## Enable / disable
Always on. `retain_calls_days = 0` / `retain_hook_bodies_days = 0` keep everything.

## Test
`./gradlew :rtok-store:macosArm64Test`

## Limitations
- The bundled SQLite defaults to `auto_vacuum = 1`; the store sets `INCREMENTAL` on new files as before, and pre-T352 files are still converted.
- Numbers inside re-encoded JSON keep their parsed literal (serde re-prints floats via ryu).
- `host_usage` reads a host's own database through the same driver.
- In-memory ordering uses `compareUtf8` (code-point order); ordering done in SQL is SQLite's
  `BINARY` collation.
- Hash embeddings split words on `Char.isLetterOrDigit`; a letter outside the Basic Multilingual
  Plane separates words.
