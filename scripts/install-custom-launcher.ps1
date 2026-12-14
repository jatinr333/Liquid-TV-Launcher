. (Join-Path $PSScriptRoot 'common.ps1')

# Install the self-built Liquid TV Launcher + FireStick Fixer (Home redirect).
Show-Heading 'Install Liquid TV Launcher'

$apk = Join-Path $script:Root 'custom-launcher\out\liquid-tv.apk'
if (-not (Test-Path -LiteralPath $apk)) {
    throw "Built APK not found at $apk - run custom-launcher\build.ps1 first (after scripts\setup-toolchain.ps1)."
}
$pkg = 'com.xfire.tvhome'

Assert-TvConfigured
if (-not (Connect-Tv)) { throw "Cannot connect to $($script:Target). Run connect.ps1 and check ADB debugging + IP in tv.conf.ps1." }

Write-Host 'Installing Liquid TV Launcher...'
$install = Invoke-Adb -Command @('install', '-r', $apk)
if ($install.Code -ne 0 -or $install.Text -notmatch 'Success') { throw "Liquid TV Launcher install failed: $($install.Text)" }
Add-Log 'Installed Liquid TV Launcher'
Invoke-Adb -Command @('shell', 'pm', 'grant', $pkg, 'android.permission.READ_EXTERNAL_STORAGE') -Quiet | Out-Null
Invoke-Adb -Command @('shell', 'pm', 'grant', $pkg, 'android.permission.WRITE_SECURE_SETTINGS') -Quiet | Out-Null
Write-Host 'Granted photo access and the secure-settings self-heal permission.' -ForegroundColor Green

# Home button, in order of preference:
#  - Android TV / Fire OS 6 honor set-home-activity.
#  - Fire OS 8 ignores it and always runs Amazon's launcher first, so enable
#    the launcher's accessibility redirect, which brings it back on top.
Invoke-Adb -Command @('shell', 'cmd', 'package', 'set-home-activity', '--user', '0', "$pkg/.MainActivity") -Quiet | Out-Null

$svc = "$pkg/.HomeKeyService"
$current = (Invoke-Adb -Command @('shell', 'settings', 'get', 'secure', 'enabled_accessibility_services') -Quiet).Text.Trim()
if ($current -eq 'null' -or [string]::IsNullOrWhiteSpace($current)) {
    $newServices = $svc
} elseif ($current -like "*$svc*") {
    $newServices = $current
} else {
    $newServices = "$current`:$svc"
}
Invoke-Adb -Command @('shell', 'settings', 'put', 'secure', 'enabled_accessibility_services', $newServices) -Quiet | Out-Null
Invoke-Adb -Command @('shell', 'settings', 'put', 'secure', 'accessibility_enabled', '1') -Quiet | Out-Null
Add-Log 'Enabled Liquid TV Launcher Home-button redirect'

# Launch once so the app can re-arm itself after future APK updates.
Invoke-Adb -Command @('shell', 'am', 'start', '-n', "$pkg/.MainActivity") -Quiet | Out-Null

Write-Host @"

Liquid TV Launcher is installed and owns the Home button.

  Home                -> Liquid TV Launcher
  On Fire OS 8, Amazon's launcher may flash for ~0.2s first; that is
  Amazon's own home activity and cannot be replaced without root.
  Hold MENU inside the launcher for Settings.

If the Home redirect ever stops (e.g. after an app update), open Liquid TV Launcher
once: it re-enables the accessibility service itself.

Push family photos with:  scripts\push-photos.ps1
Debloat separately with:  scripts\debloat.ps1 -Apply
"@ -ForegroundColor Cyan
