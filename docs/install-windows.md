---
title: "Install RTOK on Windows"
tags:
  - rtok
  - guide
---

# Install RTOK on Windows

These launchers install the latest stable native Windows x64 build from
[GitHub Releases](https://github.com/pyrlyn/rtok/releases). The latest release
does not necessarily include a Windows archive. If it does not, both entry
points exit nonzero without downloading an asset, replacing your binary or
changing PATH. A Windows installer is not evidence that a Windows build has
been released.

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

Installation needs no administrator account. Windows 10 version 1803 or newer
with the built-in tar.exe is required. The installer places rtok.exe under
%LOCALAPPDATA%\Programs\RTOK\bin. Pass -AddToPath to either script to add that
directory to the current user's PATH, then open a fresh terminal. Entries that
use variables such as %USERPROFILE% are kept as written. This is optional:
without the flag, invoke rtok.exe from its install directory or pass its full path.
The CMD launcher uses the same PowerShell script and preserves its exit code.
It does not change PowerShell's execution policy.

The installer accepts the official asset rtok-vX.Y.Z-mingwX64.tar.gz and
checks its size and SHA-256 digest from GitHub's release metadata. It reads only
the rtok-vX.Y.Z-mingwX64/rtok.exe member, checks its Windows x64 header and
replaces an existing installation only after verification. It does not run the
downloaded executable. You can verify the installation yourself with
rtok --version after opening a new terminal with the updated PATH.
