---
title: "Install RTOK on macOS and Linux"
tags:
  - rtok
  - guide
---

# Install RTOK on macOS and Linux

The shell installer supports Apple Silicon macOS and x86-64 Linux. No administrator
account is required. It selects the matching archive from the latest stable [GitHub release](https://github.com/pyrlyn/rtok/releases),
limits the download size, verifies the SHA-256 checksum, and installs only the executable.
Only run the command if you trust the RTOK repository and its installer.

```sh
curl -fsSL https://rtok.dev/install.sh | bash
```

Use the direct GitHub source if the website is unavailable:

```sh
curl -fsSL https://raw.githubusercontent.com/pyrlyn/rtok/main/scripts/install.sh | bash
```

The installer places the binary at `$HOME/.local/share/rtok/bin/rtok`. It records
the script-owned installation and updates the relevant supported shell startup files
with an idempotent PATH entry. The piped child process cannot change its parent shell;
open a new terminal, or set PATH for this terminal manually:

```sh
export PATH="${PATH:+$PATH:}$HOME/.local/share/rtok/bin"
command -v rtok
rtok --version
```

For fish, open a new terminal or run `fish_add_path $HOME/.local/share/rtok/bin`.
A custom Zsh `ZDOTDIR` may require adding the directory manually. You can always
invoke `"$HOME/.local/share/rtok/bin/rtok" --version` directly.
If another `rtok` installation is already found on PATH, this installer refuses to
replace or shadow it; use that package manager or installer to upgrade it.

The normal installer prompts before replacing an existing owned installation with
a newer release; for a deliberate noninteractive update use:

```sh
curl -fsSL https://rtok.dev/install.sh | bash -s -- --yes
```

## Uninstall

```sh
curl -fsSL https://rtok.dev/uninstall.sh | bash
```

Direct source: `curl -fsSL https://raw.githubusercontent.com/pyrlyn/rtok/main/scripts/uninstall.sh | bash`.
The uninstaller verifies the ownership record, removes only the matching script-installed binary
and managed PATH entries, and preserves other files and personal data/config (including `~/.rtok`).
Open a new terminal and run `command -v rtok` to detect any remaining installations. An existing
Homebrew, mise, npm, or native package installation must be removed separately through its own manager.
Repeated uninstall is safe; an unexpected or changed binary is not removed.
