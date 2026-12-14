param([string]$Folder = '')

. (Join-Path $PSScriptRoot 'common.ps1')

if (-not $Folder) { $Folder = $script:PhotoDir }
if (-not (Test-Path -LiteralPath $Folder)) { throw "Photo folder not found: $Folder" }

$photos = @(Get-ChildItem -LiteralPath $Folder -File | Where-Object { $_.Extension -in @('.jpg', '.jpeg', '.png', '.webp') } | Sort-Object Name)
Show-Heading 'Push family photos to Liquid TV Launcher'

if ($photos.Count -eq 0) {
    throw "No JPG/PNG/WEBP photos in $Folder. Copy some in first."
}
Write-Host "Found $($photos.Count) photo(s) in $Folder"

Assert-TvConfigured
if (-not (Connect-Tv)) { throw "Cannot connect to $($script:Target). Run connect.ps1 first." }

Invoke-Adb -Command @('shell', 'mkdir -p /sdcard/Pictures/LiquidTV') -Quiet | Out-Null
Invoke-Adb -Command @('shell', 'pm', 'grant', 'com.xfire.tvhome', 'android.permission.READ_EXTERNAL_STORAGE') -Quiet | Out-Null

$sent = 0
foreach ($photo in $photos) {
    $remote = "/sdcard/Pictures/LiquidTV/$($photo.Name)"
    $r = Invoke-Adb -Command @('push', $photo.FullName, $remote) -Quiet
    if ($r.Code -eq 0) {
        $sent++
        Write-Host "  sent $($photo.Name)" -ForegroundColor Green
    } else {
        Write-Host "  FAILED $($photo.Name): $($r.Text)" -ForegroundColor Red
    }
}
Add-Log "Pushed $sent family photo(s) to /sdcard/Pictures/LiquidTV"
Write-Host "`nDone: $sent photo(s). Press Home on the TV - Liquid TV Launcher picks them up within a minute." -ForegroundColor Cyan
