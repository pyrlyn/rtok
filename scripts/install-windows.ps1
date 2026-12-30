# RTOK native Windows x64 installer (PowerShell 5.1+).
[CmdletBinding()]
param([switch]$AddToPath, [switch]$Uninstall, [switch]$Yes)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Get-RtokTarget {
    if ($env:OS -ne 'Windows_NT') { throw 'This installer is for Windows.' }
    $architecture = [System.Runtime.InteropServices.RuntimeInformation]::OSArchitecture
    if ($architecture -ne [System.Runtime.InteropServices.Architecture]::X64) {
        throw "RTOK has no supported Windows installer target for $architecture (expected x64)."
    }
    return 'mingwX64'
}

function Get-RtokAsset {
    param([string]$Target)
    $response = Invoke-RestMethod -Method Get -Uri 'https://api.github.com/repos/pyrlyn/rtok/releases/latest' -Headers @{
        Accept = 'application/vnd.github+json'
        'X-GitHub-Api-Version' = '2022-11-28'
        'User-Agent' = 'pyrlyn-rtok-windows-installer'
    } -TimeoutSec 30
    $tag = [string]$response.tag_name
    if ($response.draft -ne $false -or $response.prerelease -ne $false -or $tag -cnotmatch '\Av(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\z') {
        throw 'GitHub did not return a supported stable RTOK release.'
    }
    $name = "rtok-$tag-$Target.tar.gz"
    $assets = @($response.assets | Where-Object { $_.name -ceq $name })
    if ($assets.Count -eq 0) {
        throw "The latest stable RTOK release ($tag) does not ship the native Windows x64 archive ($name). Nothing was installed."
    }
    if ($assets.Count -ne 1) { throw "Release $tag has ambiguous Windows assets." }
    $asset = $assets[0]
    $url = "https://github.com/pyrlyn/rtok/releases/download/$tag/$name"
    if ($asset.browser_download_url -cne $url -or $asset.state -cne 'uploaded') {
        throw "Unexpected GitHub asset URL or state for $name."
    }
    $digest = $asset.PSObject.Properties['digest']
    if ($null -eq $digest -or [string]$digest.Value -cnotmatch '\Asha256:([a-fA-F0-9]{64})\z') {
        throw "GitHub did not provide a SHA-256 digest for $name. Refusing to install."
    }
    if ($asset.size -le 0 -or $asset.size -gt 100MB) { throw "Unexpected archive size for $name." }
    return @{ Tag = $tag; Url = $url; Hash = [string]$digest.Value.Substring(7); Size = [long]$asset.size; Entry = "rtok-$tag-$Target/rtok.exe" }
}

function Read-RtokExecutable {
    param([string]$Tar, [string]$Archive, [string]$Entry, [string]$Output)
    # Stream exactly one named member into our own regular file. Do not extract archive paths or links.
    $entries = @(& $Tar '-tf' $Archive)
    if ($LASTEXITCODE -ne 0 -or @($entries | Where-Object { $_ -ceq $Entry }).Count -ne 1) {
        throw "The archive does not contain exactly one $Entry."
    }
    $process = New-Object System.Diagnostics.Process
    $process.StartInfo.FileName = $Tar
    # Windows filenames cannot contain a quotation mark; Entry was constructed from a validated tag.
    $process.StartInfo.Arguments = '-xOf "' + $Archive + '" "' + $Entry + '"'
    $process.StartInfo.UseShellExecute = $false
    $process.StartInfo.CreateNoWindow = $true
    $process.StartInfo.RedirectStandardOutput = $true
    $process.StartInfo.RedirectStandardError = $true
    $started = $false
    try {
        $started = $process.Start()
        if (-not $started) { throw 'Could not start Windows tar.exe.' }
        $stderr = $process.StandardError.ReadToEndAsync()
        $out = [System.IO.File]::Open($Output, [System.IO.FileMode]::CreateNew)
        try {
            $buffer = New-Object byte[] 65536
            $source = $process.StandardOutput.BaseStream
            $written = 0L
            while (($count = $source.Read($buffer, 0, $buffer.Length)) -gt 0) {
                $written += $count
                if ($written -gt 200MB) { throw 'The executable exceeds the expected maximum size.' }
                $out.Write($buffer, 0, $count)
            }
        } finally {
            $out.Dispose()
        }
        $process.WaitForExit()
        if ($process.ExitCode -ne 0) { throw "Cannot read rtok.exe from archive: $($stderr.GetAwaiter().GetResult())" }
    } finally {
        if ($started -and -not $process.HasExited) { $process.Kill(); $process.WaitForExit() }
        $process.Dispose()
    }
}

function Assert-RtokWindowsExecutable {
    param([string]$File)
    $reader = New-Object System.IO.BinaryReader([System.IO.File]::OpenRead($File))
    try {
        if ($reader.BaseStream.Length -lt 70 -or $reader.ReadUInt16() -ne 0x5a4d) {
            throw 'The release did not contain a Windows executable.'
        }
        $reader.BaseStream.Position = 0x3c
        $offset = [long]$reader.ReadUInt32()
        if ($offset -lt 64 -or $offset -gt ($reader.BaseStream.Length - 6)) {
            throw 'Invalid Windows executable header offset.'
        }
        $reader.BaseStream.Position = $offset
        if ($reader.ReadUInt32() -ne 0x4550 -or $reader.ReadUInt16() -ne 0x8664) {
            throw 'The release executable is not Windows x64.'
        }
    } finally {
        $reader.Dispose()
    }
}

function Get-RtokBinDirectory {
    $localAppData = [Environment]::GetFolderPath([Environment+SpecialFolder]::LocalApplicationData)
    if ([string]::IsNullOrWhiteSpace($localAppData)) { throw 'Windows Local AppData directory is unavailable.' }
    return Join-Path $localAppData 'Programs\RTOK\bin'
}

function Get-RtokWindowsTar {
    # Do not run a tar executable found in PATH or copied into the release archive.
    $systemDirectory = [Environment]::SystemDirectory
    if (-not [Environment]::Is64BitProcess) {
        $systemDirectory = Join-Path $env:windir 'Sysnative'
    }
    $tar = Join-Path $systemDirectory 'tar.exe'
    if (-not [System.IO.File]::Exists($tar)) { throw 'Windows tar.exe is required (included with Windows 10 1803 or later).' }
    return $tar
}

function Get-RtokUserPathUpdate {
    param([string]$Raw, [string]$Directory)
    # $Raw is the stored text: %VAR% entries are kept as written. $null when an entry already names $Directory.
    $target = $Directory.Trim().Trim('"').TrimEnd('\', '/')
    $parts = @($Raw -split ';' | Where-Object { -not [string]::IsNullOrWhiteSpace($_) })
    $same = @($parts | Where-Object { [Environment]::ExpandEnvironmentVariables($_.Trim().Trim('"')).TrimEnd('\', '/') -ieq $target })
    if ($same.Count -gt 0) { return $null }
    return (($parts + $target) -join ';')
}

function Get-RtokUserPathRemoval {
    param([string]$Raw, [string]$Directory)
    $target = $Directory.Trim().Trim('"').TrimEnd('\', '/')
    $parts = @($Raw -split ';')
    $kept = @($parts | Where-Object {
        [Environment]::ExpandEnvironmentVariables($_.Trim().Trim('"')).TrimEnd('\', '/') -ine $target
    })
    if ($kept.Count -eq $parts.Count) { return $null }
    return ($kept -join ';')
}

function Update-RtokUserPath {
    param([string]$Directory, [switch]$Remove)
    # Read and write the raw registry value. [Environment]::GetEnvironmentVariable returns the user PATH with every
    # %VAR% expanded (the default %USERPROFILE%\AppData\Local\Microsoft\WindowsApps among them), and writing that
    # back would store the expanded text for good.
    $key = if ($Remove) {
        [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment', $true)
    } else {
        [Microsoft.Win32.Registry]::CurrentUser.CreateSubKey('Environment')
    }
    if ($null -eq $key) { return $false }
    try {
        $raw = [string]$key.GetValue('Path', '', [Microsoft.Win32.RegistryValueOptions]::DoNotExpandEnvironmentNames)
        $updated = if ($Remove) { Get-RtokUserPathRemoval $raw $Directory } else { Get-RtokUserPathUpdate $raw $Directory }
        if ($null -eq $updated) { return $false }
        $kind = [Microsoft.Win32.RegistryValueKind]::ExpandString
        if ($key.GetValueNames() -contains 'Path' -and $key.GetValueKind('Path') -eq [Microsoft.Win32.RegistryValueKind]::String) {
            $kind = [Microsoft.Win32.RegistryValueKind]::String
        }
        $key.SetValue('Path', $updated, $kind)
    } finally {
        $key.Dispose()
    }
    # A direct registry write is not announced: tell Explorer, as SetEnvironmentVariable would, so new terminals see it.
    try {
        if (-not ('RtokInstaller.NativeMethods' -as [type])) {
            Add-Type -Namespace RtokInstaller -Name NativeMethods -MemberDefinition @'
[DllImport("user32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
public static extern IntPtr SendMessageTimeout(IntPtr hWnd, uint Msg, UIntPtr wParam, string lParam, uint fuFlags, uint uTimeout, out UIntPtr lpdwResult);
'@
        }
        $result = [UIntPtr]::Zero
        # HWND_BROADCAST, WM_SETTINGCHANGE, SMTO_ABORTIFHUNG.
        $null = ('RtokInstaller.NativeMethods' -as [type])::SendMessageTimeout([IntPtr]0xffff, 0x1a, [UIntPtr]::Zero, 'Environment', 2, 5000, [ref]$result)
    } catch {
        Write-Warning "The user PATH was updated, but running programs were not notified; sign out and in if a new terminal does not find rtok."
    }
    return $true
}

function Add-RtokUserPath {
    param([string]$Directory)
    Update-RtokUserPath $Directory
}

function Remove-RtokUserPath {
    param([string]$Directory)
    Update-RtokUserPath $Directory -Remove
}

function Update-RtokProcessPath {
    param([string]$Directory, [switch]$Remove)
    # The registry is for future terminals; the process PATH makes rtok immediately discoverable.
    $updated = if ($Remove) { Get-RtokUserPathRemoval $env:Path $Directory } else { Get-RtokUserPathUpdate $env:Path $Directory }
    if ($null -ne $updated) { $env:Path = $updated }
}

function Add-RtokProcessPath {
    param([string]$Directory)
    Update-RtokProcessPath $Directory
}

function Remove-RtokProcessPath {
    param([string]$Directory)
    Update-RtokProcessPath $Directory -Remove
}

function Assert-RtokInstallDirectory {
    param([string]$Bin)
    # Never traverse a reparse point in the dedicated install subtree. The known LocalAppData
    # root remains managed by Windows; only the Programs/RTOK/bin subtree is inspected.
    foreach ($directory in @((Split-Path (Split-Path $bin -Parent) -Parent), (Split-Path $bin -Parent), $bin)) {
        if (Test-Path -LiteralPath $directory) {
            $item = Get-Item -LiteralPath $directory -Force
            if (-not $item.PSIsContainer -or ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
                throw "Refusing to uninstall from an unexpected or redirected directory: $directory"
            }
        }
    }
}

function Get-RtokInstalled {
    param([string]$Bin)
    Assert-RtokInstallDirectory $Bin
    $destination = Join-Path $Bin 'rtok.exe'
    $marker = Join-Path $Bin '.script-install-v1'
    $present = @()
    foreach ($file in @($destination, $marker)) {
        if (Test-Path -LiteralPath $file) {
            $item = Get-Item -LiteralPath $file -Force
            if ($item.PSIsContainer -or ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
                throw "Refusing an unexpected RTOK executable or ownership path: $file"
            }
            $present += $file
        }
    }
    if ($present.Count -eq 0) { return $null }
    if ($present.Count -ne 2) { throw 'Unrecognized or incomplete RTOK installation; no files changed.' }
    $record = [IO.File]::ReadAllText($marker)
    if ($record -cnotmatch '\A(v(?:0|[1-9][0-9]{0,8})\.(?:0|[1-9][0-9]{0,8})\.(?:0|[1-9][0-9]{0,8})) ([0-9a-fA-F]{64}) ([01])\r?\n?\z') {
        throw 'Invalid installer ownership marker.'
    }
    $tag = $Matches[1]
    $hash = $Matches[2]
    $pathOwned = $Matches[3] -ceq '1'
    if ((Get-FileHash -LiteralPath $destination -Algorithm SHA256).Hash -ine $hash) {
        throw 'Installed executable no longer matches the ownership marker; no files changed.'
    }
    return @{ Tag = $tag; Hash = $hash; PathOwned = $pathOwned; Record = $record }
}

function Set-RtokPathOwnership {
    param([string]$Bin)
    $installed = Get-RtokInstalled $Bin
    if ($null -eq $installed) { throw 'Cannot record PATH ownership without a valid installation.' }
    if ($installed.PathOwned) { return }
    $marker = Join-Path $Bin '.script-install-v1'
    $stage = Join-Path $Bin ('rtok-' + [Guid]::NewGuid().ToString('N') + '.marker.tmp')
    try {
        [IO.File]::WriteAllText($stage, "$($installed.Tag) $($installed.Hash) 1`n", (New-Object System.Text.UTF8Encoding($false)))
        [IO.File]::Replace($stage, $marker, [NullString]::Value)
    } finally {
        if ([IO.File]::Exists($stage)) { [IO.File]::Delete($stage) }
    }
}

function Confirm-RtokUpdate {
    param([string]$Old, [string]$New)
    if ([Console]::IsInputRedirected) { throw 'Update requires confirmation; run the downloaded installer with -Yes for a deliberate noninteractive update.' }
    try { $answer = Read-Host "Update RTOK $Old to $New? [y/N]" }
    catch { throw 'Update requires confirmation; run the downloaded installer with -Yes for a deliberate noninteractive update.' }
    return $answer -in @('y', 'yes')
}

function Uninstall-Rtok {
    $null = Get-RtokTarget
    $bin = Get-RtokBinDirectory
    $installed = Get-RtokInstalled $bin
    if ($null -eq $installed) { Write-Host 'program not found'; return }
    $destination = Join-Path $bin 'rtok.exe'
    $marker = Join-Path $bin '.script-install-v1'
    [IO.File]::Delete($destination)
    [IO.File]::Delete($marker)
    Write-Host "Removed RTOK: $destination"
    # Nonrecursive deletion: preserve other files, parent directories and all RTOK data/config.
    if ([IO.Directory]::Exists($bin) -and @(Get-ChildItem -LiteralPath $bin -Force).Count -eq 0) {
        [IO.Directory]::Delete($bin, $false)
    }
    if ($installed.PathOwned) {
        $null = Remove-RtokUserPath $bin
        Remove-RtokProcessPath $bin
        Write-Host 'Removed the script-owned directory from the current user and process PATH, if present.'
    } else {
        Write-Host 'Preserved any pre-existing PATH entry for the installation directory.'
    }
}

function Get-RtokExistingCommand {
    $command = Get-Command rtok -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -ne $command) { return $command.Source }
    return $null
}

function Install-Rtok {
    param([switch]$AddToPath, [switch]$Yes)
    $target = Get-RtokTarget
    $bin = Get-RtokBinDirectory
    $destination = Join-Path $bin 'rtok.exe'
    $marker = Join-Path $bin '.script-install-v1'
    $installed = Get-RtokInstalled $bin
    $existing = Get-RtokExistingCommand
    if ($null -ne $existing -and [IO.Path]::GetFullPath($existing) -ine [IO.Path]::GetFullPath($destination)) {
        throw "RTOK already resolves on PATH at '$existing'. Update or remove that installation first. Nothing was installed."
    }
    $asset = Get-RtokAsset $target
    if ($null -ne $installed) {
        if ([version]$asset.Tag.Substring(1) -le [version]$installed.Tag.Substring(1)) {
            Write-Host "RTOK $($installed.Tag) is already installed; no newer release found."
            return
        }
        if (-not $Yes -and -not (Confirm-RtokUpdate $installed.Tag $asset.Tag)) {
            Write-Host 'Update cancelled.'
            return
        }
    }
    $tar = Get-RtokWindowsTar

    $nonce = [Guid]::NewGuid().ToString('N')
    $temp = Join-Path ([System.IO.Path]::GetTempPath()) "rtok-$nonce"
    $null = [System.IO.Directory]::CreateDirectory($temp)
    try {
        $archive = Join-Path $temp 'rtok.tar.gz'
        Invoke-WebRequest -UseBasicParsing -Uri $asset.Url -OutFile $archive -TimeoutSec 120
        if ((Get-Item -LiteralPath $archive).Length -ne $asset.Size -or (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ine $asset.Hash) {
            throw 'RTOK archive size or SHA-256 verification failed. Nothing was installed.'
        }
        $output = Join-Path $temp 'rtok.exe'
        Read-RtokExecutable $tar $archive $asset.Entry $output
        Assert-RtokWindowsExecutable $output

        # Recheck ownership after downloading; don't replace a binary changed during the transfer.
        $current = Get-RtokInstalled $bin
        if (($null -eq $installed) -ne ($null -eq $current) -or ($null -ne $installed -and $installed.Record -cne $current.Record)) {
            throw 'Installation changed while downloading; retry.'
        }
        $binaryHash = (Get-FileHash -LiteralPath $output -Algorithm SHA256).Hash
        $pathOwned = if ($null -ne $installed -and $installed.PathOwned) { 1 } else { 0 }
        $null = [System.IO.Directory]::CreateDirectory($bin)
        $staged = Join-Path $bin "rtok-$nonce.tmp"
        $stagedMarker = Join-Path $bin "rtok-$nonce.marker.tmp"
        $previous = Join-Path $bin "rtok-$nonce.previous"
        $retainPrevious = $false
        try {
            [System.IO.File]::Copy($output, $staged, $false)
            [System.IO.File]::WriteAllText($stagedMarker, "$($asset.Tag) $binaryHash $pathOwned`n", (New-Object System.Text.UTF8Encoding($false)))
            if ($null -ne $installed) {
                [System.IO.File]::Replace($staged, $destination, $previous)
            } else {
                [System.IO.File]::Move($staged, $destination)
            }
            try {
                if ($null -ne $installed) {
                    [System.IO.File]::Replace($stagedMarker, $marker, [NullString]::Value)
                } else {
                    [System.IO.File]::Move($stagedMarker, $marker)
                }
            } catch {
                if ($null -ne $installed) {
                    # Keep a recovery copy if the rollback itself fails.
                    $retainPrevious = $true
                    [System.IO.File]::Replace($previous, $destination, [NullString]::Value)
                    $retainPrevious = $false
                } else {
                    [System.IO.File]::Delete($destination)
                }
                throw 'Could not record ownership; executable installation rolled back.'
            }
        } finally {
            foreach ($file in @($staged, $stagedMarker)) {
                if ([System.IO.File]::Exists($file)) { [System.IO.File]::Delete($file) }
            }
            if (-not $retainPrevious -and [System.IO.File]::Exists($previous)) { [System.IO.File]::Delete($previous) }
        }
    } finally {
        Remove-Item -LiteralPath $temp -Recurse -Force
    }
    Write-Host "Installed RTOK $($asset.Tag): $destination"
    if ($AddToPath) {
        try {
            $added = Add-RtokUserPath $bin
            if ($added) {
                try { Set-RtokPathOwnership $bin }
                catch {
                    # Roll back only the entry we just added if durable ownership could not be recorded.
                    $null = Remove-RtokUserPath $bin
                    throw 'Could not record PATH ownership; the new user PATH entry was rolled back.'
                }
            }
            Add-RtokProcessPath $bin
            Write-Host 'RTOK is available on PATH in this terminal and new terminals.'
        } catch {
            Write-Warning "RTOK was installed, but the user PATH could not be updated. Run '$destination' directly: $($_.Exception.Message)"
        }
    } else {
        Write-Host "RTOK was installed without PATH changes. Run '$destination' directly or add '$bin' to the user PATH."
    }
}

try {
    if ($Uninstall) {
        if ($AddToPath -or $Yes) { throw '-Uninstall cannot be combined with -AddToPath or -Yes.' }
        Uninstall-Rtok
    } else {
        Install-Rtok -AddToPath:$AddToPath -Yes:$Yes
    }
} catch {
    # A terminating error preserves nonzero -File/CMD status without closing a caller's shell
    # when this script is invoked by the one-line bootstrap as a scoped script block.
    throw "RTOK operation failed: $($_.Exception.Message)"
}
