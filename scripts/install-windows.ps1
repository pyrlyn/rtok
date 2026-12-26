# RTOK native Windows x64 installer (PowerShell 5.1+).
[CmdletBinding()]
param([switch]$AddToPath)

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
    if ($response.draft -ne $false -or $response.prerelease -ne $false -or $tag -cnotmatch '\Av[0-9]+\.[0-9]+\.[0-9]+\z') {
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

function Add-RtokUserPath {
    param([string]$Directory)
    # Read and write the raw registry value. [Environment]::GetEnvironmentVariable returns the user PATH with every
    # %VAR% expanded (the default %USERPROFILE%\AppData\Local\Microsoft\WindowsApps among them), and writing that
    # back would store the expanded text for good.
    $key = [Microsoft.Win32.Registry]::CurrentUser.CreateSubKey('Environment')
    try {
        $raw = [string]$key.GetValue('Path', '', [Microsoft.Win32.RegistryValueOptions]::DoNotExpandEnvironmentNames)
        $updated = Get-RtokUserPathUpdate $raw $Directory
        if ($null -eq $updated) { return }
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
}

function Install-Rtok {
    param([switch]$AddToPath)
    $target = Get-RtokTarget
    $asset = Get-RtokAsset $target
    $bin = Get-RtokBinDirectory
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

        $null = [System.IO.Directory]::CreateDirectory($bin)
        $destination = Join-Path $bin 'rtok.exe'
        $staged = Join-Path $bin "rtok-$nonce.tmp"
        try {
            [System.IO.File]::Copy($output, $staged, $false)
            if ([System.IO.File]::Exists($destination)) {
                [System.IO.File]::Replace($staged, $destination, [NullString]::Value)
            } else {
                [System.IO.File]::Move($staged, $destination)
            }
        } finally {
            if ([System.IO.File]::Exists($staged)) { [System.IO.File]::Delete($staged) }
        }
    } finally {
        Remove-Item -LiteralPath $temp -Recurse -Force
    }
    Write-Host "Installed RTOK $($asset.Tag): $destination"
    if ($AddToPath) {
        try {
            Add-RtokUserPath $bin
            Write-Host 'Open a new terminal to use rtok on PATH.'
        } catch {
            Write-Warning "RTOK was installed, but the user PATH could not be updated. Run '$destination' directly: $($_.Exception.Message)"
        }
    } else {
        Write-Host 'To add RTOK to your user PATH, rerun this installer with -AddToPath.'
    }
}

try {
    Install-Rtok -AddToPath:$AddToPath
} catch {
    [Console]::Error.WriteLine("RTOK install failed: $($_.Exception.Message)")
    exit 1
}
