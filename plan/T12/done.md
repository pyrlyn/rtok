# T12. Repository correctness sweep

The branch `sweep-20261203-correctness` fixes BUG-001 through BUG-012.
The implementation starts with afee52cb (Markdown) and bc99859a (archive
windows), followed by TOON, duration parsing, smart task selection and
documentation fixes. Each commit includes regression coverage.

Compared with b8d9bd65 on macOS arm64, native unit tests increased from
3,018 to 3,025 and script tests from 7 to 14. All 81 CLI, 72 end-to-end,
6 WASM and 6 chart tests passed in both runs. The full build, ktlint,
detekt and workflow consistency checks passed. Debug and release CLI
probes confirmed the archive behavior at the maximum unsigned limits.
