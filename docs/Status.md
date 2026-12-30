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

Install RTOK from [GitHub Releases](https://github.com/pyrlyn/rtok/releases) without building from source.

### Native installers (no administrator required)

Only run these commands if you trust the RTOK repository and its installers. They select the
latest stable GitHub release for your platform and verify its archive before installing.
If a matching binary is unavailable, nothing is installed. If another package-manager installation is already on PATH, update
that installation instead.

**macOS (Apple Silicon) and Linux (x86-64)**

```sh
curl -fsSL https://rtok.dev/install.sh | bash
```

Open a new terminal, then run `command -v rtok` and `rtok --version`. The script installs
under `$HOME/.local/share/rtok/bin`; a child shell cannot change your existing terminal's PATH.
To uninstall this script installation:

```sh
curl -fsSL https://rtok.dev/uninstall.sh | bash
```

**Windows (x86-64), PowerShell 5.1+**

```powershell
irm https://rtok.dev/install.ps1 | iex
Get-Command rtok
rtok --version
```

The script installs to `%LOCALAPPDATA%\Programs\RTOK\bin`, adds that directory to your user
PATH and makes it available in the current PowerShell session. To uninstall:

```powershell
irm https://rtok.dev/uninstall.ps1 | iex
```

Uninstallers remove only their own script installation and managed PATH entries, not personal
data/config or Homebrew, mise, npm, or other package-manager installations.
See the [macOS/Linux guide](install-posix.md) and [Windows guide](install-windows.md)
for direct GitHub URLs, prerequisites and manual options.

### Homebrew (Apple Silicon macOS and Linux x86-64)

```sh
brew tap pyrlyn/tap
brew install pyrlyn/tap/rtok
rtok --version
```

### mise (Apple Silicon macOS and Linux x86-64)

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
