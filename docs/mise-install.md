---
title: Install RTOK with mise
tags:
  - rtok
  - guide
---

# Install RTOK with mise

Use a recent [mise](https://mise.jdx.dev/) and the public GitHub release backend. The
published archives support Apple Silicon macOS, x86-64 Linux and, after 0.20.1, x86-64 Windows. No central mise
registry entry or GitHub token is needed.

## Add RTOK to a project

Copy the table from [mise-install.toml](mise-install.toml) into the target project's
`mise.toml` (not the RTOK source tree's development config), then run:

```sh
mise install
mise exec -- rtok --version
```

The per-platform patterns select the correct archive for each supported OS and
architecture. Do not omit them: automatic selection may pick a different platform's
archive. Use `version = "0.21.0"` to pin this release. With `version = "latest"`,
mise discovers future stable GitHub releases without a separate registry update,
subject to mise's minimum release-age policy. If the project commits a mise lockfile,
use `mise lock --bump --platform linux-x64,macos-arm64` to refresh it deliberately.

## Install the pinned release from the command line

Run only the line for your platform in the target project:

```sh
# macOS / Apple Silicon
mise use 'github:pyrlyn/rtok[asset_pattern=rtok-v0.21.0-macosArm64.tar.gz]@0.21.0'
# Linux / x86-64
mise use 'github:pyrlyn/rtok[asset_pattern=rtok-v0.21.0-linuxX64.tar.gz]@0.21.0'
mise exec -- rtok --version
```

See [published releases](https://github.com/pyrlyn/rtok/releases) and the
[mise GitHub backend](https://mise.jdx.dev/dev-tools/backends/github.html).
