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
        # Not $Args: PowerShell overwrites that automatic variable, so the exe would get no arguments.
        [string[]]$Arguments = @(),
        [string]$StdinText = $null,
        [int]$TimeoutMs = 30000
    )
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $File
    $psi.Arguments = ($Arguments | ForEach-Object {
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

# A host may wait for the process to exit and only then read its stdout. Output that fits the pipe
# buffer must not keep the process alive.
function Assert-ExitsBeforeRead {
    param([string]$File, [string]$ArgumentLine, [string]$Expected)
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $File
    $psi.Arguments = $ArgumentLine
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardOutput = $true
    $p = [System.Diagnostics.Process]::Start($psi)
    try {
        $exited = $p.WaitForExit(30000)
        if (-not $exited) { $p.Kill() }
        Assert-True $exited "rtok.exe $ArgumentLine exits before its stdout is read"
        Assert-True ($p.StandardOutput.ReadToEnd() -match $Expected) "rtok.exe $ArgumentLine left its whole output in the pipe"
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
$ver = Invoke-Exe -File $fullExe -Arguments @('--version')
Assert-True ($ver.ExitCode -eq 0 -and $ver.Stdout.Trim() -match '^rtok [0-9]+\.[0-9]+\.[0-9]+') "rtok.exe --version returned '$($ver.Stdout.Trim())' (stderr: $($ver.Stderr.Trim()))"

$help = Invoke-Exe -File $fullExe -Arguments @('--help')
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

    $cfgInit = Invoke-Exe -File $fullExe -Arguments @('config', 'init')
    Assert-True ($cfgInit.ExitCode -eq 0 -and (Test-Path -LiteralPath (Join-Path $homeDir 'config.toml'))) "rtok.exe config init created config.toml (stderr: $($cfgInit.Stderr.Trim()))"

    $cfgVal = Invoke-Exe -File $fullExe -Arguments @('config', 'validate')
    Assert-True ($cfgVal.ExitCode -eq 0 -and $cfgVal.Stdout -match '^ok ') "rtok.exe config validate succeeded: '$($cfgVal.Stdout.Trim())' (stderr: $($cfgVal.Stderr.Trim()))"

    $runRes = Invoke-Exe -File $fullExe -Arguments @('run', '--', 'echo', 'rtok-win-ok')
    Assert-True ($runRes.ExitCode -eq 0 -and $runRes.Stdout -match 'rtok-win-ok') "rtok.exe run executed child process (exit $($runRes.ExitCode), stdout: $($runRes.Stdout.Trim()), stderr: $($runRes.Stderr.Trim()))"

    Assert-ExitsBeforeRead $fullExe '--version' '^rtok [0-9]'
    Assert-ExitsBeforeRead $fullExe 'run -- echo rtok-win-late' 'rtok-win-late'

    $dbFiles = @(Get-ChildItem -LiteralPath $homeDir -Recurse -Filter '*.db' -File -ErrorAction SilentlyContinue)
    Assert-True ($dbFiles.Count -ge 1) "SQLite DB file created under RTOK_HOME ($($dbFiles.Name -join ', '))"

    $stats = Invoke-Exe -File $fullExe -Arguments @('stats')
    Assert-True ($stats.ExitCode -eq 0) "rtok.exe stats reopened SQLite DB in second process (stderr: $($stats.Stderr.Trim()))"

    $mem = Invoke-Exe -File $fullExe -Arguments @('memory', 'status')
    Assert-True ($mem.ExitCode -eq 0) "rtok.exe memory status reopened SQLite store (stderr: $($mem.Stderr.Trim()))"

    # 4b. Real API proxy: dry-run and live loopback /health check.
    $proxyDry = Invoke-Exe -File $fullExe -Arguments @('proxy', '--dry-run')
    Assert-True ($proxyDry.ExitCode -eq 0 -and $proxyDry.Stdout -match 'bind = ' -and $proxyDry.Stdout -match 'port = ') "rtok.exe proxy --dry-run succeeded (stderr: $($proxyDry.Stderr.Trim()))"

    $listener = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback, 0)
    $listener.Start()
    $freePort = ([System.Net.IPEndPoint]$listener.LocalEndpoint).Port
    $listener.Stop()

    $proxyPsi = New-Object System.Diagnostics.ProcessStartInfo
    $proxyPsi.FileName = $fullExe
    $proxyPsi.Arguments = "proxy --port $freePort"
    $proxyPsi.UseShellExecute = $false
    $proxyPsi.CreateNoWindow = $true
    $proxyPsi.RedirectStandardOutput = $true
    $proxyPsi.RedirectStandardError = $true
    $proxyProc = New-Object System.Diagnostics.Process
    $proxyProc.StartInfo = $proxyPsi
    try {
        if (-not $proxyProc.Start()) { throw "Could not start rtok.exe proxy --port $freePort" }
        $proxyOutTask = $proxyProc.StandardOutput.ReadToEndAsync()
        $proxyErrTask = $proxyProc.StandardError.ReadToEndAsync()
        $healthy = $false
        $deadline = [DateTime]::UtcNow.AddSeconds(15)
        while ([DateTime]::UtcNow -lt $deadline) {
            if ($proxyProc.HasExited) { break }
            try {
                $resp = Invoke-WebRequest -UseBasicParsing -Uri "http://127.0.0.1:$freePort/health" -TimeoutSec 2
                if ($resp.StatusCode -eq 200) {
                    $healthy = $true
                    break
                }
            } catch {
                Start-Sleep -Milliseconds 200
            }
        }
        if (-not $healthy) {
            $errText = if ($proxyProc.HasExited) { $proxyErrTask.GetAwaiter().GetResult().Trim() } else { 'still running' }
            $outText = if ($proxyProc.HasExited) { $proxyOutTask.GetAwaiter().GetResult().Trim() } else { '' }
            Assert-True $false "rtok.exe proxy /health returned 200 on port $freePort (stdout: $outText, stderr: $errText)"
        } else {
            Assert-True $true "rtok.exe proxy /health returned HTTP 200 on loopback port $freePort"
        }
    } finally {
        if (-not $proxyProc.HasExited) {
            try { $proxyProc.Kill() } catch {}
            $null = $proxyProc.WaitForExit(5000)
        }
        $proxyProc.Dispose()
    }

    # 5. Real MCP stdio server (initialize + tools/list).
    $mcpInput = (@(
        '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"win-e2e","version":"1.0"}}}'
        '{"jsonrpc":"2.0","method":"notifications/initialized"}'
        '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
    ) -join "`n") + "`n"
    $mcp = Invoke-Exe -File $fullExe -Arguments @('mcp') -StdinText $mcpInput -TimeoutMs 30000
    Assert-True ($mcp.ExitCode -eq 0) "rtok.exe mcp exited cleanly on EOF (exit $($mcp.ExitCode), stderr: $($mcp.Stderr.Trim()))"
    Assert-True ($mcp.Stdout -match '"id":1' -and $mcp.Stdout -match '"protocolVersion"') "rtok.exe mcp answered initialize (stdout starts: $($mcp.Stdout.Substring(0, [Math]::Min(300, $mcp.Stdout.Length))))"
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
    function Get-RtokExistingCommand { return $null }
    # The CI fixture must never touch the actual user's registry or process PATH.
    function Add-RtokUserPath { param($Directory); Assert-True ($Directory -ceq $script:installBin) "Install requested only fixture user PATH addition"; return $true }
    function Add-RtokProcessPath { param($Directory); Assert-True ($Directory -ceq $script:installBin) "Install requested only fixture process PATH addition" }
    function Remove-RtokUserPath { param($Directory); Assert-True ($Directory -ceq $script:installBin) "Uninstall requested only fixture user PATH removal" }
    function Remove-RtokProcessPath { param($Directory); Assert-True ($Directory -ceq $script:installBin) "Uninstall requested only fixture process PATH removal" }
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
    Install-Rtok -AddToPath
    $installedExe = Join-Path $script:installBin 'rtok.exe'
    Assert-True ([IO.File]::Exists($installedExe)) "Installed real rtok.exe to $installedExe"
    Assert-True ((Get-FileHash -LiteralPath $installedExe -Algorithm SHA256).Hash -ceq (Get-FileHash -LiteralPath $fullExe -Algorithm SHA256).Hash) "Installed rtok.exe matches CI-built binary byte-for-byte"
    Assert-True ((Get-RtokInstalled $script:installBin).Tag -ceq $tag) "Version/hash ownership marker matches CI release fixture"
    Assert-True (@(Get-ChildItem -LiteralPath $script:installBin -Force).Count -eq 2) "No staging leftovers after install"

    $instVer = Invoke-Exe -File $installedExe -Arguments @('--version')
    Assert-True ($instVer.ExitCode -eq 0 -and $instVer.Stdout.Trim() -ceq $ver.Stdout.Trim()) "Installed rtok.exe --version runs and matches direct binary"

    # Same-version install is a no-op, and uninstall removes only the owned fixture.
    Install-Rtok
    Assert-True (@(Get-ChildItem -LiteralPath $script:installBin -Force).Count -eq 2) "Same-version reinstall preserved executable and ownership marker"
    Uninstall-Rtok
    Assert-True (-not (Test-Path -LiteralPath $script:installBin)) "Uninstall removed the owned fixture and empty install directory"
    Uninstall-Rtok
} finally {
    if ($null -eq $prevHome) { Remove-Item Env:RTOK_HOME -ErrorAction SilentlyContinue } else { $env:RTOK_HOME = $prevHome }
    if ($null -eq $prevDb) { Remove-Item Env:RTOK_DB_PATH -ErrorAction SilentlyContinue } else { $env:RTOK_DB_PATH = $prevDb }
    if (Test-Path -LiteralPath $root) { Remove-Item -LiteralPath $root -Recurse -Force }
}

Write-Host "ALL $script:checks native Windows rtok.exe E2E checks passed."
