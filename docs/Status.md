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

Install RTOK from GitHub Releases without building from source. Homebrew and mise
use the current stable release [v0.20.1](https://github.com/pyrlyn/rtok/releases/tag/v0.20.1).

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

See the [mise guide](mise-install.md) for archive selection and lockfiles.

### Windows (x86-64)

Download the [PowerShell installer](https://github.com/pyrlyn/rtok/blob/main/scripts/install-windows.ps1)
and the [Command Prompt launcher](https://github.com/pyrlyn/rtok/blob/main/scripts/install-windows.bat)
from GitHub into the same directory. Open a terminal in that directory.

PowerShell 5.1 or later:

```powershell
.\install-windows.ps1 -AddToPath
```

Command Prompt (CMD):

```bat
install-windows.bat -AddToPath
```

Both launchers select and verify the official native Windows x64 archive from
the latest stable GitHub release before installing it. No administrator account
is required. Open a new terminal and run `rtok --version` after installation.
See the [Windows installation guide](install-windows.md) for prerequisites,
verification and optional PATH settings.

### GitHub Releases

Download the [macOS arm64 archive](https://github.com/pyrlyn/rtok/releases/download/v0.20.1/rtok-v0.20.1-macosArm64.tar.gz)
or [Linux x86-64 archive](https://github.com/pyrlyn/rtok/releases/download/v0.20.1/rtok-v0.20.1-linuxX64.tar.gz),
and verify it against [SHA256SUMS](https://github.com/pyrlyn/rtok/releases/download/v0.20.1/SHA256SUMS).

### Linux packages (x86-64)

If a [GitHub release](https://github.com/pyrlyn/rtok/releases) includes `.deb` and `.rpm` assets,
follow the [Linux package guide](Usage.md#linux-packages) to verify and install one.
Older releases without native packages still support the tarball, Homebrew and mise.
