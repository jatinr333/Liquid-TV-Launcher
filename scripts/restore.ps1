param(
    [switch]$UninstallLauncher,
    [switch]$RemoveSchedule
)

. (Join-Path $PSScriptRoot 'common.ps1')

Show-Heading 'Restore stock Fire TV'

# 1. Re-enable packages disabled by debloat.ps1.
& (Join-Path $PSScriptRoot 'debloat.ps1') -Restore

# 2. Put the Home button back to Amazon's launcher.
$origPath = Join-Path $script:StateDir 'accessibility-original.txt'
if (Test-Path -LiteralPath $origPath) {
    $original = (Get-Content -LiteralPath $origPath -Raw).Trim()
    Invoke-Adb -Command @('shell', 'settings', 'put', 'secure', 'enabled_accessibility_services', $original) -Quiet | Out-Null
    $enabled = if ($original -eq 'null' -or [string]::IsNullOrWhiteSpace($original)) { '0' } else { '1' }
    Invoke-Adb -Command @('shell', 'settings', 'put', 'secure', 'accessibility_enabled', $enabled) -Quiet | Out-Null
    Remove-Item -LiteralPath $origPath -Force
    Write-Host 'Restored the original accessibility services.' -ForegroundColor Green
    Add-Log 'Restored original accessibility services'
} else {
    Write-Host 'No saved accessibility state; nothing to restore there.' -ForegroundColor Yellow
}

# 3. Remove the family photo from Homestead's private storage (if installed).
$photoRemove = Invoke-Adb -Command @('shell', 'content', 'delete', '--uri', 'content://com.homestead.launcher.background/photo') -Quiet
if ($photoRemove.Code -eq 0) { Write-Host 'Removed the launcher background photo.' -ForegroundColor Green }

# 4. Optional extras.
if ($RemoveSchedule) { & (Join-Path $PSScriptRoot 'schedule.ps1') -Uninstall }
if ($UninstallLauncher) {
    $r = Invoke-Adb -Command @('uninstall', $LauncherPackage)
    if ($r.Code -eq 0) {
        Write-Host 'Uninstalled Homestead.' -ForegroundColor Green
        Add-Log 'Uninstalled Homestead'
    } else {
        Write-Host "Uninstall failed: $($r.Text)" -ForegroundColor Red
    }
}

Write-Host "`nDone. If ADB debugging is no longer needed, turn it off under Developer options on the TV." -ForegroundColor Cyan
