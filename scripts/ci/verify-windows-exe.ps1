# End-to-end native Windows verification for a real CI-built rtok.exe (PowerShell 5.1+ and pwsh).
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$ExePath
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$script:checks = 0
function Assert-True {
    param([bool]$Condition, [string]$Message)
    if (-not $Condition) { throw "FAIL: $Message" }
    Write-Host "PASS: $Message"
    $script:checks++
}

function Invoke-Exe {
    param(
        [string]$File,
        [string[]]$Args = @(),
        [string]$StdinText = $null,
        [int]$TimeoutMs = 30000
    )
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $File
    $psi.Arguments = ($Args | ForEach-Object {
        if ($_ -match '[\s"]') { '"' + ($_ -replace '"', '\"') + '"' } else { $_ }
    }) -join ' '
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    if ($null -ne $StdinText) { $psi.RedirectStandardInput = $true }
    $p = New-Object System.Diagnostics.Process
    $p.StartInfo = $psi
    try {
        if (-not $p.Start()) { throw "Could not start $File" }
        $stdoutTask = $p.StandardOutput.ReadToEndAsync()
        $stderrTask = $p.StandardError.ReadToEndAsync()
        if ($null -ne $StdinText) {
            $p.StandardInput.Write($StdinText)
            $p.StandardInput.Close()
        }
        if (-not $p.WaitForExit($TimeoutMs)) {
            $p.Kill()
            throw "Timed out running $File $($psi.Arguments)"
        }
        return [pscustomobject]@{
            ExitCode = $p.ExitCode
            Stdout = $stdoutTask.GetAwaiter().GetResult()
            Stderr = $stderrTask.GetAwaiter().GetResult()
        }
    } finally {
        $p.Dispose()
    }
}

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$fullExe = (Resolve-Path -LiteralPath $ExePath).Path

# 1. Load installer functions directly from scripts/install-windows.ps1.
$installer = Join-Path $repoRoot 'scripts\install-windows.ps1'
$tokens = $null
$errors = $null
$source = [System.Management.Automation.Language.Parser]::ParseFile($installer, [ref]$tokens, [ref]$errors)
if ($errors.Count) { throw ($errors -join [Environment]::NewLine) }
foreach ($decl in $source.EndBlock.Statements) {
    if ($decl -is [System.Management.Automation.Language.FunctionDefinitionAst]) {
        . ([ScriptBlock]::Create($decl.Extent.Text))
    }
}

# 2. PE32+ x86-64 verification using the installer's own validator.
Assert-RtokWindowsExecutable $fullExe
Assert-True $true "PE32+ x86-64 header valid: $fullExe"

# 3. CLI version and help.
$ver = Invoke-Exe -File $fullExe -Args @('--version')
Assert-True ($ver.ExitCode -eq 0 -and $ver.Stdout.Trim() -match '^rtok [0-9]+\.[0-9]+\.[0-9]+') "rtok.exe --version returned '$($ver.Stdout.Trim())' (stderr: $($ver.Stderr.Trim()))"

$help = Invoke-Exe -File $fullExe -Args @('--help')
Assert-True ($help.ExitCode -eq 0 -and $help.Stdout -match 'mcp' -and $help.Stdout -match 'stats') "rtok.exe --help succeeded and lists subcommands"

# 4. Isolated RTOK_HOME: CLI + SQLite DB creation + cross-process reopen/read.
$root = Join-Path ([IO.Path]::GetTempPath()) ("rtok-win-e2e-" + [Guid]::NewGuid().ToString('N'))
$homeDir = Join-Path $root 'rtok-home'
$null = [IO.Directory]::CreateDirectory($homeDir)
$prevHome = $env:RTOK_HOME
$prevDb = $env:RTOK_DB_PATH
try {
    $env:RTOK_HOME = $homeDir
    Remove-Item Env:RTOK_DB_PATH -ErrorAction SilentlyContinue

    $cfg = Invoke-Exe -File $fullExe -Args @('config', 'show')
    Assert-True ($cfg.ExitCode -eq 0 -and $cfg.Stdout.Length -gt 20) "rtok.exe config show succeeded"

    $runRes = Invoke-Exe -File $fullExe -Args @('run', '--', 'cmd.exe', '/c', 'echo rtok-win-ok')
    Assert-True ($runRes.ExitCode -eq 0 -and $runRes.Stdout -match 'rtok-win-ok') "rtok.exe run executed child process (exit $($runRes.ExitCode), stderr: $($runRes.Stderr.Trim()))"

    $dbFiles = @(Get-ChildItem -LiteralPath $homeDir -Recurse -Filter '*.db' -File -ErrorAction SilentlyContinue)
    Assert-True ($dbFiles.Count -ge 1) "SQLite DB file created under RTOK_HOME ($($dbFiles.Name -join ', '))"

    $stats = Invoke-Exe -File $fullExe -Args @('stats')
    Assert-True ($stats.ExitCode -eq 0) "rtok.exe stats reopened SQLite DB in second process (stderr: $($stats.Stderr.Trim()))"

    # 5. Real MCP stdio server (initialize + tools/list).
    $mcpInput = (@(
        '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"win-e2e","version":"1.0"}}}'
        '{"jsonrpc":"2.0","method":"notifications/initialized"}'
        '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
    ) -join "`n") + "`n"
    $mcp = Invoke-Exe -File $fullExe -Args @('mcp') -StdinText $mcpInput -TimeoutMs 30000
    Assert-True ($mcp.ExitCode -eq 0) "rtok.exe mcp exited cleanly on EOF (exit $($mcp.ExitCode), stderr: $($mcp.Stderr.Trim()))"
    Assert-True ($mcp.Stdout -match '"id":1' -and $mcp.Stdout -match '"protocolVersion"') "rtok.exe mcp answered initialize"
    Assert-True ($mcp.Stdout -match '"id":2' -and $mcp.Stdout -match '"tools"') "rtok.exe mcp answered tools/list"

    # 6. E2E installer test using a real archive packed from the CI-built rtok.exe.
    $tag = 'v0.0.0'
    $target = Get-RtokTarget
    Assert-True ($target -ceq 'mingwX64') "Native Windows target detected as mingwX64"
    $tar = Get-RtokWindowsTar
    Assert-True ([IO.File]::Exists($tar)) "Windows system tar.exe resolved: $tar"

    $stageParent = Join-Path $root 'stage'
    $pkgName = "rtok-$tag-$target"
    $stageDir = Join-Path $stageParent $pkgName
    $null = [IO.Directory]::CreateDirectory($stageDir)
    [IO.File]::Copy($fullExe, (Join-Path $stageDir 'rtok.exe'), $true)
    [IO.File]::Copy((Join-Path $repoRoot 'README.md'), (Join-Path $stageDir 'README.md'), $true)
    if (Test-Path -LiteralPath (Join-Path $repoRoot 'CHANGELOG.md')) {
        [IO.File]::Copy((Join-Path $repoRoot 'CHANGELOG.md'), (Join-Path $stageDir 'CHANGELOG.md'), $true)
    }
    $archive = Join-Path $root "$pkgName.tar.gz"
    & $tar '-czf' $archive '-C' $stageParent $pkgName
    Assert-True ($LASTEXITCODE -eq 0 -and (Test-Path -LiteralPath $archive)) "Packed real release-layout archive $pkgName.tar.gz"

    $realSize = (Get-Item -LiteralPath $archive).Length
    $realHash = (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash.ToLowerInvariant()
    $script:installBin = Join-Path $root 'installed-bin'
    $script:archivePath = $archive
    $script:fixtureAsset = [pscustomobject]@{
        name = "$pkgName.tar.gz"
        browser_download_url = "https://github.com/pyrlyn/rtok/releases/download/$tag/$pkgName.tar.gz"
        state = 'uploaded'
        size = $realSize
        digest = "sha256:$realHash"
    }
    $script:release = [pscustomobject]@{
        draft = $false
        prerelease = $false
        tag_name = $tag
        assets = @($script:fixtureAsset)
    }

    function Get-RtokBinDirectory { return $script:installBin }
    function Invoke-RestMethod {
        param($Method, $Uri, $Headers, $TimeoutSec)
        return $script:release
    }
    function Invoke-WebRequest {
        param([switch]$UseBasicParsing, $Uri, $OutFile, $TimeoutSec)
        if ($Uri -cne $script:fixtureAsset.browser_download_url) { throw "Unexpected download URL: $Uri" }
        [IO.File]::Copy($script:archivePath, $OutFile, $true)
    }

    # Verify bad checksum rejects and cleans up.
    $script:fixtureAsset.digest = 'sha256:' + ('0' * 64)
    $rejected = $false
    try { Install-Rtok } catch { $rejected = $_.Exception.Message -like '*SHA-256*' }
    Assert-True ($rejected -and -not (Test-Path -LiteralPath $script:installBin)) "Installer rejected bad SHA-256 with no side effects"

    # Verify real install and execution of installed rtok.exe.
    $script:fixtureAsset.digest = "sha256:$realHash"
    Install-Rtok
    $installedExe = Join-Path $script:installBin 'rtok.exe'
    Assert-True ([IO.File]::Exists($installedExe)) "Installed real rtok.exe to $installedExe"
    Assert-True ((Get-FileHash -LiteralPath $installedExe -Algorithm SHA256).Hash -ceq (Get-FileHash -LiteralPath $fullExe -Algorithm SHA256).Hash) "Installed rtok.exe matches CI-built binary byte-for-byte"
    Assert-True (@(Get-ChildItem -LiteralPath $script:installBin).Count -eq 1) "No staging leftovers after install"

    $instVer = Invoke-Exe -File $installedExe -Args @('--version')
    Assert-True ($instVer.ExitCode -eq 0 -and $instVer.Stdout.Trim() -ceq $ver.Stdout.Trim()) "Installed rtok.exe --version runs and matches direct binary"

    # Verify reinstall/update path succeeds cleanly with zero leftovers.
    Install-Rtok
    Assert-True (@(Get-ChildItem -LiteralPath $script:installBin).Count -eq 1) "Reinstall/update replaced binary cleanly with no leftovers"
} finally {
    if ($null -eq $prevHome) { Remove-Item Env:RTOK_HOME -ErrorAction SilentlyContinue } else { $env:RTOK_HOME = $prevHome }
    if ($null -eq $prevDb) { Remove-Item Env:RTOK_DB_PATH -ErrorAction SilentlyContinue } else { $env:RTOK_DB_PATH = $prevDb }
    if (Test-Path -LiteralPath $root) { Remove-Item -LiteralPath $root -Recurse -Force }
}

Write-Host "ALL $script:checks native Windows rtok.exe E2E checks passed."
