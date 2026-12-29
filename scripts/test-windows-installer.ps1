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
    if ($Uri -ceq 'https://raw.githubusercontent.com/pyrlyn/rtok/main/scripts/install-windows.ps1') {
        return $script:bootstrapSource
    }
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
Check ((Get-RtokUserPathRemoval 'C:\keep;"%RTOK_PATH_TEST%\bin\";C:\Users\rtok test\bin-other;C:\Users\rtok test\bin;;' 'C:\Users\rtok test\bin') -ceq 'C:\keep;C:\Users\rtok test\bin-other;;') 'PATH removal removes only exact entries and preserves other text'
Check ($null -eq (Get-RtokUserPathRemoval 'C:\foo;C:\x\bin-extra' 'C:\x\bin')) 'PATH removal ignores prefix matches'
Check ((Get-RtokUserPathRemoval 'C:\x\bin' 'C:\x\bin\') -ceq '') 'PATH removal of only entry yields empty string'
Remove-Item Env:RTOK_PATH_TEST
# The real process updater is tested only inside this fixture process, then restored.
$oldPath = $env:Path
try {
    $env:Path = 'C:\keep'
    Add-RtokProcessPath 'C:\test\rtok\bin'
    Add-RtokProcessPath 'C:\test\rtok\bin'
    Check ($env:Path -ceq 'C:\keep;C:\test\rtok\bin') 'Process PATH updates exactly once'
    Remove-RtokProcessPath 'C:\test\rtok\bin'
    Remove-RtokProcessPath 'C:\test\rtok\bin'
    Check ($env:Path -ceq 'C:\keep') 'Process PATH removal is idempotent'
} finally { $env:Path = $oldPath }

# Exercise the actual text served at the one-line URL without network or shell/session mutation.
$script:bootstrapCalls = @()
$script:bootstrapSource = @'
param([switch]$AddToPath, [switch]$Uninstall)
$script:bootstrapCalls += "install=$AddToPath uninstall=$Uninstall"
'@
(Get-Content -LiteralPath (Join-Path $PSScriptRoot 'install.ps1') -Raw) | Invoke-Expression
(Get-Content -LiteralPath (Join-Path $PSScriptRoot 'uninstall.ps1') -Raw) | Invoke-Expression
Check ($script:bootstrapCalls.Count -eq 2 -and $script:bootstrapCalls[0] -ceq 'install=True uninstall=False' -and $script:bootstrapCalls[1] -ceq 'install=False uninstall=True') 'One-line bootstrap sets the correct switches'
$script:bootstrapSource = ''
Refuses 'not received as text' { (Get-Content -LiteralPath (Join-Path $PSScriptRoot 'install.ps1') -Raw) | Invoke-Expression }
$script:bootstrapSource = 'throw "fixture failure"'
Refuses 'fixture failure' { (Get-Content -LiteralPath (Join-Path $PSScriptRoot 'install.ps1') -Raw) | Invoke-Expression }
Check ($script:bootstrapCalls.Count -eq 2) 'Bootstrap failures do not call installer'
if ($env:OS -ne 'Windows_NT') {
    # Actual production script through the bootstrap fails before network/installation and
    # must not exit this test process, even on an unsupported platform.
    $script:bootstrapSource = Get-Content -LiteralPath $installer -Raw
    Refuses 'This installer is for Windows' { (Get-Content -LiteralPath (Join-Path $PSScriptRoot 'install.ps1') -Raw) | Invoke-Expression }
}


function Get-RtokTarget { return 'mingwX64' }
function Get-RtokBinDirectory { return $script:bin }
function Get-RtokWindowsTar { return $script:tarExe }
$script:existingCommand = $null
function Get-RtokExistingCommand { return $script:existingCommand }
$script:approveUpdate = $false
$script:updateQuestions = 0
function Confirm-RtokUpdate { param($Old,$New); $script:updateQuestions++; return $script:approveUpdate }
$script:pathAdds = @()
$script:pathRemoves = @()
$script:preexistingPath = $false
function Add-RtokUserPath { param($Directory); Check ([IO.File]::Exists((Join-Path $Directory 'rtok.exe'))) 'User PATH changed only after install'; $script:pathAdds += "user:$Directory"; return -not $script:preexistingPath }
function Add-RtokProcessPath { param($Directory); $script:pathAdds += "process:$Directory" }
function Remove-RtokUserPath { param($Directory); $script:pathRemoves += "user:$Directory" }
function Remove-RtokProcessPath { param($Directory); $script:pathRemoves += "process:$Directory" }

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
    $script:existingCommand = Join-Path $root 'package-manager/rtok.exe'
    Refuses 'already resolves on PATH' { Install-Rtok -AddToPath }
    Check ($script:downloads -eq 0 -and $script:pathAdds.Count -eq 0 -and -not (Test-Path -LiteralPath $script:bin)) 'Different installation causes no download or mutation'
    $script:existingCommand = $null
    Refuses 'does not ship' { Install-Rtok -AddToPath }
    Check ($script:downloads -eq 0 -and $script:pathAdds.Count -eq 0 -and -not (Test-Path -LiteralPath $script:bin)) 'Missing asset has no side effects'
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

    $script:entryName = 'rtok-v9.8.7-mingwX64'
    $entryDir = Join-Path $root $script:entryName
    $null = [IO.Directory]::CreateDirectory($entryDir)
    $inputExe = Join-Path $entryDir 'rtok.exe'
    function Set-FixtureTag {
        param($Tag)
        $script:release.tag_name = $Tag
        $script:entryName = "rtok-$Tag-mingwX64"
        $script:fixtureAsset.name = "$script:entryName.tar.gz"
        $script:fixtureAsset.browser_download_url = "https://github.com/pyrlyn/rtok/releases/download/$Tag/$($script:fixtureAsset.name)"
        $script:entryDir = Join-Path $root $script:entryName
        $null = [IO.Directory]::CreateDirectory($script:entryDir)
        $script:inputExe = Join-Path $script:entryDir 'rtok.exe'
    }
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
        & $script:tarExe '-czf' $script:archivePath '-C' $root $script:entryName
        if ($LASTEXITCODE -ne 0) { throw 'Growing fixture archive failed.' }
        $script:fixtureAsset.size = (Get-Item -LiteralPath $script:archivePath).Length
        $script:fixtureAsset.digest = 'sha256:' + (Get-FileHash -LiteralPath $script:archivePath -Algorithm SHA256).Hash
    }
    Save-FixtureArchive
    $hash = $script:fixtureAsset.digest
    $script:fixtureAsset.digest = 'sha256:' + ('0' * 64)
    Refuses 'SHA-256 verification failed' { Install-Rtok -AddToPath }
    Check ($script:pathAdds.Count -eq 0 -and -not (Test-Path -LiteralPath $script:bin)) 'Bad checksum leaves install folder and PATH unchanged'
    $script:fixtureAsset.digest = $hash
    Install-Rtok
    $installed = Join-Path $script:bin 'rtok.exe'
    Check ((Get-FileHash -LiteralPath $installed).Hash -ceq (Get-FileHash -LiteralPath $inputExe).Hash) 'Correct binary copied'
    $original = (Get-FileHash -LiteralPath $installed).Hash
    $marker = Join-Path $script:bin '.script-install-v1'
    Check ([IO.File]::Exists($marker) -and (Get-RtokInstalled $script:bin).Tag -ceq 'v9.8.7') 'Installation has a valid version/hash ownership record'
    $priorDownloads = $script:downloads
    Install-Rtok -AddToPath
    Check ($script:downloads -eq $priorDownloads -and $script:pathAdds.Count -eq 0 -and $script:updateQuestions -eq 0) 'Same version is a no-op'
    Set-FixtureTag 'v9.8.8'
    $bytes[69] = 0
    Save-FixtureArchive
    Install-Rtok -AddToPath
    Check ($script:updateQuestions -eq 1 -and $script:downloads -eq $priorDownloads -and $script:pathAdds.Count -eq 0) 'Declined update prompts once with no download or PATH change'
    Refuses 'not Windows x64' { Install-Rtok -AddToPath -Yes }
    Check ((Get-FileHash -LiteralPath $installed).Hash -ceq $original -and $script:pathAdds.Count -eq 0 -and (Get-RtokInstalled $script:bin).Tag -ceq 'v9.8.7') 'Bad architecture preserves original, marker and PATH'
    $bytes[69] = 0x86
    $bytes[75] = 1
    Save-FixtureArchive
    $script:existingCommand = $installed
    $script:approveUpdate = $true
    Install-Rtok -AddToPath
    Check ((Get-FileHash -LiteralPath $installed).Hash -cne $original -and (Get-RtokInstalled $script:bin).Tag -ceq 'v9.8.8' -and $script:updateQuestions -eq 2) 'Confirmed valid update replaces existing installation and marker'
    Check (@(Get-ChildItem -LiteralPath $script:bin -Force).Count -eq 2) 'No staging leftovers'
    Check ($script:pathAdds.Count -eq 2 -and $script:pathAdds[0] -ceq "user:$script:bin" -and $script:pathAdds[1] -ceq "process:$script:bin") 'AddToPath requests user and process PATH changes exactly after verification'
    Check ((Get-RtokInstalled $script:bin).PathOwned) 'Marker records that installer added the user PATH entry'
    # A later update without -AddToPath must retain ownership of the existing managed PATH.
    Set-FixtureTag 'v9.8.9'
    Save-FixtureArchive
    Install-Rtok -Yes
    Check ((Get-RtokInstalled $script:bin).Tag -ceq 'v9.8.9' -and (Get-RtokInstalled $script:bin).PathOwned) 'Update retains persistent PATH ownership'


    $sentinel = Join-Path $script:bin 'unrelated.txt'
    [IO.File]::WriteAllText($sentinel, 'preserve')
    $data = Join-Path $root 'data.txt'
    [IO.File]::WriteAllText($data, 'preserve data')
    Uninstall-Rtok
    Check (-not (Test-Path -LiteralPath $installed) -and -not (Test-Path -LiteralPath $marker) -and [IO.File]::ReadAllText($sentinel) -ceq 'preserve' -and [IO.File]::ReadAllText($data) -ceq 'preserve data') 'Uninstaller deletes executable and marker only, preserves unrelated files/data'
    Check ($script:pathRemoves.Count -eq 2 -and $script:pathRemoves[0] -ceq "user:$script:bin" -and $script:pathRemoves[1] -ceq "process:$script:bin") 'Uninstall requests exact PATH removal'
    Uninstall-Rtok
    Check ([IO.File]::Exists($sentinel) -and $script:pathRemoves.Count -eq 2) 'Missing executable is idempotent, no PATH changes'
    Remove-Item -LiteralPath $sentinel
    # Unknown pre-marker binary is untouched and PATH remains unchanged.
    [IO.File]::WriteAllText($installed, 'unknown')
    $prior = $script:pathRemoves.Count
    Refuses 'Unrecognized or incomplete' { Uninstall-Rtok }
    Refuses 'Unrecognized or incomplete' { Install-Rtok -Yes }
    Check ([IO.File]::ReadAllText($installed) -ceq 'unknown' -and $script:pathRemoves.Count -eq $prior) 'Unmarked binary preserved'
    [IO.File]::Delete($installed)
    $script:existingCommand = $null
    $script:preexistingPath = $true
    Install-Rtok -AddToPath
    Check (-not (Get-RtokInstalled $script:bin).PathOwned) 'Pre-existing user PATH remains unowned'
    Uninstall-Rtok
    Check ($script:pathRemoves.Count -eq $prior -and -not (Test-Path -LiteralPath $script:bin)) 'Pre-existing user/process PATH is preserved on uninstall'
    $script:preexistingPath = $false
    Install-Rtok
    [IO.File]::WriteAllText($installed, 'tampered')
    Refuses 'no longer matches' { Uninstall-Rtok }
    Check ([IO.File]::ReadAllText($installed) -ceq 'tampered' -and $script:pathRemoves.Count -eq $prior) 'Modified binary preserved'
    # Restore the fixture's original verified bytes, then uninstall the empty managed bin.
    [IO.File]::Copy($inputExe, $installed, $true)
    Uninstall-Rtok
    Check (-not (Test-Path -LiteralPath $script:bin) -and [IO.File]::Exists($data)) 'Only empty install directory removed, data preserved'
    # Reject a directory in place of rtok.exe and do not mutate PATH on failure.
    $null = [IO.Directory]::CreateDirectory($installed)
    $prior = $script:pathRemoves.Count
    Refuses 'unexpected RTOK executable or ownership path' { Uninstall-Rtok }
    Check ([IO.Directory]::Exists($installed) -and $script:pathRemoves.Count -eq $prior) 'Unexpected executable path fails without PATH change'

} finally {
    if (Test-Path -LiteralPath $root) { Remove-Item -LiteralPath $root -Recurse -Force }
}
Write-Host "RTOK installer: $script:count checks passed."
