# Offline tests for the real installer functions. No user PATH or install directory is touched.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$installer = Join-Path $PSScriptRoot 'install-windows.ps1'
$tokens = $null
$errors = $null
$source = [System.Management.Automation.Language.Parser]::ParseFile($installer, [ref]$tokens, [ref]$errors)
if ($errors.Count) { throw ($errors -join [Environment]::NewLine) }
foreach ($declaration in $source.EndBlock.Statements) {
    if ($declaration -is [System.Management.Automation.Language.FunctionDefinitionAst]) {
        . ([ScriptBlock]::Create($declaration.Extent.Text))
    }
}
$script:count = 0
function Check {
    param([bool]$Condition, [string]$Message)
    if (-not $Condition) { throw "FAIL: $Message" }
    $script:count++
}
function Refuses {
    param([string]$Message, [scriptblock]$Action)
    try { & $Action } catch {
        Check ($_.Exception.Message -like "*$Message*") "Expected '$Message', got '$($_.Exception.Message)'"
        return
    }
    throw "FAIL: expected failure '$Message'."
}
function Invoke-RestMethod {
    param($Method, $Uri, $Headers, $TimeoutSec)
    if ($Uri -cne 'https://api.github.com/repos/pyrlyn/rtok/releases/latest') { throw "Unexpected API: $Uri" }
    return $script:release
}
function Invoke-WebRequest {
    param([switch]$UseBasicParsing, $Uri, $OutFile, $TimeoutSec)
    if ($Uri -cne $script:fixtureAsset.browser_download_url) { throw "Unexpected download: $Uri" }
    $script:downloads++
    [IO.File]::Copy($script:archivePath, $OutFile)
}
if ($env:OS -eq 'Windows_NT') {
    Check ((Get-RtokTarget) -ceq 'mingwX64') 'Native Windows architecture detection'
    Check ([IO.File]::Exists((Get-RtokWindowsTar))) 'Windows system tar resolves'
}
# The user PATH is edited as stored text, so %VAR% entries keep their variables. Pure: no registry access here.
$env:RTOK_PATH_TEST = 'C:\Users\rtok test'
Check ((Get-RtokUserPathUpdate '%RTOK_PATH_TEST%\WindowsApps;' 'C:\x\bin') -ceq '%RTOK_PATH_TEST%\WindowsApps;C:\x\bin') 'PATH update keeps unexpanded entries'
Check ($null -eq (Get-RtokUserPathUpdate 'C:\a;"%RTOK_PATH_TEST%\bin\"' 'C:\Users\rtok test\bin')) 'PATH entry already present is not added again'
Check ($null -eq (Get-RtokUserPathUpdate 'C:\x\bin' 'C:\x\bin\')) 'PATH entry already present matches trailing slash on target'
Check ((Get-RtokUserPathUpdate '' 'C:\x\bin') -ceq 'C:\x\bin') 'Empty user PATH gets the directory'
Remove-Item Env:RTOK_PATH_TEST
function Get-RtokTarget { return 'mingwX64' }
function Get-RtokBinDirectory { return $script:bin }
function Get-RtokWindowsTar { return $script:tarExe }

$script:fixtureAsset = [pscustomobject]@{
    name = 'rtok-v9.8.7-mingwX64.tar.gz'
    browser_download_url = 'https://github.com/pyrlyn/rtok/releases/download/v9.8.7/rtok-v9.8.7-mingwX64.tar.gz'
    state = 'uploaded'
    size = 123
    digest = 'sha256:' + ('a' * 64)
}
$script:release = [pscustomobject]@{ draft = $false; prerelease = $false; tag_name = 'v9.8.7'; assets = @() }
$script:downloads = 0
$root = Join-Path ([IO.Path]::GetTempPath()) ("rtok installer fixtures " + [Guid]::NewGuid().ToString('N'))
$script:bin = Join-Path $root 'installed'
$tarCommand = Get-Command tar -CommandType Application | Select-Object -First 1
$script:tarExe = $tarCommand.Source

try {
    Refuses 'does not ship' { Install-Rtok }
    Check ($script:downloads -eq 0 -and -not (Test-Path -LiteralPath $script:bin)) 'Missing asset has no side effects'
    $script:release.assets = @($script:fixtureAsset, $script:fixtureAsset)
    Refuses 'ambiguous Windows assets' { Get-RtokAsset mingwX64 }
    $script:release.assets = @($script:fixtureAsset)
    $script:release.prerelease = $true
    Refuses 'supported stable' { Get-RtokAsset mingwX64 }
    $script:release.prerelease = $false
    $script:fixtureAsset.digest = $null
    Refuses 'did not provide a SHA-256 digest' { Get-RtokAsset mingwX64 }
    $script:fixtureAsset.digest = 'sha256:' + ('a' * 64)
    $script:fixtureAsset.browser_download_url += '?bad=1'
    Refuses 'Unexpected GitHub asset URL' { Get-RtokAsset mingwX64 }
    $script:fixtureAsset.browser_download_url = $script:fixtureAsset.browser_download_url.Split('?')[0]
    Check ((Get-RtokAsset mingwX64).Entry -ceq 'rtok-v9.8.7-mingwX64/rtok.exe') 'Only exact executable member selected'

    $entryDir = Join-Path $root 'rtok-v9.8.7-mingwX64'
    $null = [IO.Directory]::CreateDirectory($entryDir)
    $inputExe = Join-Path $entryDir 'rtok.exe'
    # Synthetic, non-runnable header, never executed.
    $bytes = New-Object byte[] 100
    $bytes[0] = 0x4d
    $bytes[1] = 0x5a
    $bytes[60] = 64
    $bytes[64] = 0x50
    $bytes[65] = 0x45
    $bytes[68] = 0x64
    $bytes[69] = 0x86
    $script:archivePath = Join-Path $root 'fixture.tar.gz'
    function Save-FixtureArchive {
        [IO.File]::WriteAllBytes($inputExe, $bytes)
        & $script:tarExe '-czf' $script:archivePath '-C' $root 'rtok-v9.8.7-mingwX64'
        if ($LASTEXITCODE -ne 0) { throw 'Growing fixture archive failed.' }
        $script:fixtureAsset.size = (Get-Item -LiteralPath $script:archivePath).Length
        $script:fixtureAsset.digest = 'sha256:' + (Get-FileHash -LiteralPath $script:archivePath -Algorithm SHA256).Hash
    }
    Save-FixtureArchive
    $hash = $script:fixtureAsset.digest
    $script:fixtureAsset.digest = 'sha256:' + ('0' * 64)
    Refuses 'SHA-256 verification failed' { Install-Rtok }
    Check (-not (Test-Path -LiteralPath $script:bin)) 'Bad checksum leaves install folder absent'
    $script:fixtureAsset.digest = $hash
    Install-Rtok
    $installed = Join-Path $script:bin 'rtok.exe'
    Check ((Get-FileHash -LiteralPath $installed).Hash -ceq (Get-FileHash -LiteralPath $inputExe).Hash) 'Correct binary copied'
    $original = (Get-FileHash -LiteralPath $installed).Hash
    $bytes[69] = 0
    Save-FixtureArchive
    Refuses 'not Windows x64' { Install-Rtok }
    Check ((Get-FileHash -LiteralPath $installed).Hash -ceq $original) 'Bad architecture preserves original'
    $bytes[69] = 0x86
    $bytes[75] = 1
    Save-FixtureArchive
    Install-Rtok
    Check ((Get-FileHash -LiteralPath $installed).Hash -cne $original) 'Valid update replaces existing installation'
    Check (@(Get-ChildItem -LiteralPath $script:bin).Count -eq 1) 'No staging leftovers'
} finally {
    if (Test-Path -LiteralPath $root) { Remove-Item -LiteralPath $root -Recurse -Force }
}
Write-Host "RTOK installer: $script:count checks passed."
