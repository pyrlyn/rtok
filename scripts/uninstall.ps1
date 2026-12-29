# RTOK one-line PowerShell uninstaller (Windows x64, PowerShell 5.1+).
# This bootstrap uses the same installer as the downloaded PowerShell and CMD scripts.
& {
    $ErrorActionPreference = 'Stop'
    $url = 'https://raw.githubusercontent.com/pyrlyn/rtok/main/scripts/install-windows.ps1'
    $source = Invoke-RestMethod -Method Get -Uri $url -TimeoutSec 30
    if ($source -isnot [string] -or [string]::IsNullOrWhiteSpace($source)) {
        throw 'RTOK installer source was not received as text. Nothing was removed.'
    }
    & ([ScriptBlock]::Create($source)) -Uninstall
}
