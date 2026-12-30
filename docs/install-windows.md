---
title: "Install RTOK on Windows"
tags:
  - rtok
  - guide
---

# Install RTOK on Windows

Open PowerShell 5.1 or later and run:

```powershell
irm https://rtok.dev/install.ps1 | iex
rtok --version
```

This is the shortest installation path. It installs without administrator rights and makes RTOK
available on the current user's PATH, including this PowerShell session. Only run this command
if you trust the RTOK repository and its installer. The same bootstrap is available directly
from GitHub if the website is unavailable:

```powershell
irm https://raw.githubusercontent.com/pyrlyn/rtok/main/scripts/install.ps1 | iex
```

The bootstrap loads the PowerShell installer from the RTOK repository and enables its `-AddToPath`
option. It does not execute the downloaded binary. You can inspect [the installer source](../scripts/install-windows.ps1)
and use the downloaded scripts below instead of executing remote source.

These launchers install the latest stable native Windows x64 build from
[GitHub Releases](https://github.com/pyrlyn/rtok/releases). If the latest release has no matching native archive, both entry
points report a terminating error (downloaded scripts exit nonzero) without downloading an asset, replacing your binary or
changing PATH. The one-line command does not close your PowerShell session.

Keep the two files together when using the Command Prompt launcher.
Run from the repository root or adapt the script path to the download location:

```powershell
# PowerShell 5.1 or later
.\scripts\install-windows.ps1
```

```bat
rem Command Prompt
scripts\install-windows.bat
```

Installation needs no administrator account. If `Get-Command rtok` already resolves to another
installation, the script refuses to replace or shadow it; use that installer or package manager instead. Windows 10 version 1803 or newer
with the built-in tar.exe is required. The installer places rtok.exe under
%LOCALAPPDATA%\Programs\RTOK\bin. Pass -AddToPath to either script to add that
directory to the current user's PATH. The PowerShell process PATH is updated as well;
open a fresh terminal after invoking the CMD launcher. Entries that
use variables such as %USERPROFILE% are kept as written. This is optional:
without the flag, invoke rtok.exe from its install directory or pass its full path.
The CMD launcher uses the same PowerShell script and preserves its exit code.
It does not change PowerShell's execution policy. A version/hash ownership marker is
stored as `.script-install-v1` beside the executable. The installer refuses to modify an
unmarked or changed binary. If an earlier manual install occupies this path, inspect and
back up the executable, then move it out of the dedicated bin before installing again.
Do not move or delete your data/config. An equal or older available release is a no-op.

For an owned installation, re-run the one-line command to check for a newer stable
release; confirmation is requested before replacing it. Declining changes nothing. For
a deliberate noninteractive update, download and inspect the installer, then run
`.\install-windows.ps1 -AddToPath -Yes`.

The installer accepts the official asset rtok-vX.Y.Z-mingwX64.tar.gz and
checks its size and SHA-256 digest from GitHub's release metadata. It reads only
the rtok-vX.Y.Z-mingwX64/rtok.exe member, checks its Windows x64 header and
replaces an existing installation only after verification. It does not run the
downloaded executable. You can verify the installation yourself with
`Get-Command rtok` and `rtok --version` after the PATH update, or invoke
`& "$env:LOCALAPPDATA\Programs\RTOK\bin\rtok.exe" --version` directly.


## Uninstall

Remove only the native script installation, without administrator rights:

```powershell
irm https://rtok.dev/uninstall.ps1 | iex
Get-Command rtok -All -ErrorAction SilentlyContinue
```

The direct GitHub bootstrap is `irm https://raw.githubusercontent.com/pyrlyn/rtok/main/scripts/uninstall.ps1 | iex`.
For downloaded launchers, keep `uninstall-windows.ps1` (or the matching `.bat`), and
`install-windows.ps1` in the same directory. Run the uninstaller or pass `-Uninstall`
to the original installer. The uninstaller removes only `rtok.exe` and its ownership marker from
`%LOCALAPPDATA%\Programs\RTOK\bin`, and removes the directory only if empty.
It removes that exact PATH entry only if the installer added it. Any pre-existing user
PATH entry is preserved; process PATH is left unchanged when its ownership is uncertain.
It preserves other files, personal data, config, and package-manager installs. A repeated uninstall
prints `program not found` with no changes. A remaining `Get-Command rtok` result may be another installation: uninstall
that via its package manager (npm, mise, etc.) if desired.
