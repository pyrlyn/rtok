---
title: npm packages
tags:
  - rtok
  - guide
---

# npm packages

rtok releases are published to npm, so the native binary can be installed with:

`sh
npm i -g rtok
rtok --version
`

## How it works

The packages follow the pattern used by esbuild and Biome.

- `rtok` is the main package. It contains a small launcher written in plain Node.js
  (`npm/rtok/bin/rtok.js`). The launcher finds the platform package for the current
  operating system and CPU, runs the native binary with the same arguments and standard
  streams, and exits with the same status. It has no install scripts and downloads nothing.
- Each platform package contains only the native binary for one release target and declares
  `os` and `cpu` (plus `libc` for Linux). npm installs only the package that matches the
  machine, because the main package lists them as `optionalDependencies` pinned to the
  exact same version.

| Release target | npm package | Platform |
| --- | --- | --- |
| `macosArm64` | `rtok-darwin-arm64` | macOS Apple Silicon |
| `linuxX64` | `rtok-linux-x64` | Linux x86-64 (glibc) |
| `mingwX64` | `rtok-win32-x64` | Windows x86-64 |

The package templates are kept in `npm/`. Their `version` is the placeholder `0.0.0`.
The Python script `scripts/ci/npm-packages.py` copies the templates, writes the release
version into every `package.json` (and into the `optionalDependencies` of `rtok`) and
copies each binary out of the release archive `rtok-v<version>-<target>.tar.gz`.

In the `release` workflow, the `npm` job runs after the `build` jobs produced the
archives and the `release` job staged the draft GitHub release. It checks that the draft
release exists, stages the packages, checks on Linux that the installed launcher prints
`rtok <version>`, and publishes the platform packages first and `rtok` last, each with
`npm publish --provenance --access public` and the `NPM_TOKEN` secret. A release
workflow dry run (`dry-run: true`, the default) or a failed release publishes nothing.

A package whose version is already on npm is skipped, so re-running the job is safe.
Stable versions are published under the `latest` dist-tag; prereleases such as
`0.21.0-alpha.1` go under `next`, so `npm i -g rtok` keeps installing the latest stable
release.

Note that the release workflow stages a draft GitHub release, which is published by hand
after review. The npm packages are published when the draft is staged.

## Enable and disable

Publishing is enabled when this change is merged; there is no flag to set. It needs the
organization secret `NPM_TOKEN`, which is visible to this repository, with publish rights
for `rtok` and the platform packages.

To disable it, remove the `npm` job from `ci/cue/release.cue` and regenerate the
workflows with `mise run ci:gen`. A release whose `npm` job is skipped or fails still
keeps its draft GitHub release; fix the cause and publish the packages by re-running the
failed job, which skips versions that are already on npm.

## Test

Unit tests of the staging and publishing logic:

`sh
python3 -m unittest scripts/test_npm_packages.py
`

Local dry run with the archives of a release (no publishing, no token needed):

`sh
gh release download v0.20.1 --pattern 'rtok-*.tar.gz' --dir /tmp/rtok-dist
python3 scripts/ci/npm-packages.py stage --dist /tmp/rtok-dist --version v0.20.1 --out /tmp/rtok-npm --stub-missing
python3 scripts/ci/npm-packages.py smoke --packages /tmp/rtok-npm
python3 scripts/ci/npm-packages.py publish --packages /tmp/rtok-npm --dry-run
`

`--stub-missing` is only for dry runs: v0.20.1 has no Windows archive, so the dry run
uses a placeholder `rtok.exe`. The release job never uses it and fails if an archive is
missing.

On every pull request and on manual dispatch, the `npm dry run` workflow
(`.github/workflows/npm-dry-run.yml`) runs the unit tests, stages the packages from the
latest GitHub release, runs the launcher check and runs `npm publish --dry-run` for all
four packages.

## Limitations

- Only the targets built by the release workflow are covered: macOS Apple Silicon, Linux
  x86-64 (glibc) and Windows x86-64. Intel macOS, Linux arm64 and musl Linux are not built,
  so the launcher stops with an error on those platforms.
- The npm packages contain only the binary. The plugins and skills bundled in the release
  archives are not included; install them with the archive, Homebrew or mise if needed.
- Installing with `--omit=optional` or `--no-optional` skips the platform package, and
  the launcher then reports that the binary is missing.
- npm provenance requires the workflow to run in GitHub Actions with `id-token: write`.
- The packages are published when the draft GitHub release is staged, before it is
  published by hand.
