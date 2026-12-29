---
title: Status
release_status: stable
release_tag: v0.20.1
tags:
  - rtok
  - status
---

# Status

Latest stable release: [rtok 0.20.1](https://github.com/pyrlyn/rtok/releases/tag/v0.20.1) (December 20, 2026).

## Installation

Install a prebuilt release without cloning this repository or building from source.

### Homebrew (Apple Silicon macOS and Linux x86-64)

```sh
brew tap pyrlyn/tap
brew install pyrlyn/tap/rtok
rtok --version
```

### mise (Apple Silicon macOS, Linux x86-64 and Windows x86-64)

Copy [this starter configuration](mise-install.toml) into your project's `mise.toml`
to follow stable releases. Or run the line for your platform to pin version 0.20.1:

```sh
# macOS / Apple Silicon
mise use 'github:pyrlyn/rtok[asset_pattern=rtok-v0.20.1-macosArm64.tar.gz]@0.20.1'
# Linux / x86-64
mise use 'github:pyrlyn/rtok[asset_pattern=rtok-v0.20.1-linuxX64.tar.gz]@0.20.1'
mise exec -- rtok --version
```

See the [mise guide](mise-install.md) for archive selection and lockfiles, or
download an archive from [GitHub Releases](https://github.com/pyrlyn/rtok/releases).

### Linux packages (x86-64)

If a [GitHub release](https://github.com/pyrlyn/rtok/releases) includes `.deb` and `.rpm` assets,
follow the [Linux package guide](Usage.md#linux-packages) to verify and install one.
Older releases without native packages still support the tarball, Homebrew, and mise.

### Windows (x86-64)

Releases after 0.20.1 include a native `rtok.exe`; see [Install RTOK on Windows](install-windows.md).
