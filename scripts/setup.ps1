# Guided run: bootstrap, connect, inventory, debloat (with confirmation),
# install the launcher and send the first family photo.
. (Join-Path $PSScriptRoot 'common.ps1')

Show-Heading 'Guided setup'

& (Join-Path $PSScriptRoot 'bootstrap-adb.ps1')
& (Join-Path $PSScriptRoot 'connect.ps1')
& (Join-Path $PSScriptRoot 'inventory.ps1')

& (Join-Path $PSScriptRoot 'debloat.ps1') -DryRun
$answer = Read-Host "`nApply the debloat list now? Type YES (or anything else to skip)"
if ($answer -eq 'YES') {
    & (Join-Path $PSScriptRoot 'debloat.ps1') -Apply -Yes
} else {
    Write-Host 'Skipped debloat. You can run debloat.ps1 -Apply later.' -ForegroundColor Yellow
}

& (Join-Path $PSScriptRoot 'install-launcher.ps1')

$photos = @(Get-ChildItem -LiteralPath $script:PhotoDir -File | Where-Object { $_.Extension -in @('.jpg', '.jpeg', '.png') })
if ($photos.Count -eq 0) {
    Write-Host "`nNo photos in photos\ yet. Copy some family photos there and run photos.ps1." -ForegroundColor Yellow
} else {
    & (Join-Path $PSScriptRoot 'photos.ps1')
}

Show-Heading 'Setup finished'
Write-Host 'Press Home on the TV remote. See README.md for the one-time Background > Photo selection.'
