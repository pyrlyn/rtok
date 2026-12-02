#!/usr/bin/env bash
# Regenerates .github/workflows/release.yml from release.main.kts and annotates
# digest pins with `# vX.Y.Z` comments so Renovate can update them.
# The Kotlin DSL emits quoted `uses: 'repo@sha'` lines and does not attach
# version comments. Run through the same Kotlin as CI (`mise exec` / the
# pinned kotlin CLI).
set -euo pipefail

readonly root="$(cd "$(dirname "$0")/../.." && pwd)"
readonly yml="$root/.github/workflows/release.yml"
readonly kts="$root/.github/workflows/release.main.kts"
rm -f "$yml"
"$kts"
python3 "$root/scripts/ci/annotate-action-pins.py" "$root/scripts/ci/release-action-pins.json" "$yml"
