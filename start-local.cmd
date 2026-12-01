@echo off
setlocal
powershell.exe -NoLogo -NoProfile -Command "$shell=(Get-Command pwsh.exe -ErrorAction SilentlyContinue).Source; if(!$shell){$runtime=Get-AppxPackage -Name '*CodexPrimaryRuntime*' | Sort-Object Version -Descending | Select-Object -First 1; if($runtime){$shell=Join-Path $runtime.InstallLocation 'dependencies\native\powershell\pwsh.exe'}}; if(!$shell -or !(Test-Path -LiteralPath $shell)){Write-Host 'PowerShell 7 was not found.'; exit 1}; & $shell -NoProfile -File '%~dp0deployment\local\start-market.ps1' %*; exit $LASTEXITCODE"
if errorlevel 1 pause
endlocal
