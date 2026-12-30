# Remove only the RTOK native Windows script installation (PowerShell 5.1+).
& (Join-Path $PSScriptRoot 'install-windows.ps1') -Uninstall
