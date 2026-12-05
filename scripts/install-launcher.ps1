. (Join-Path $PSScriptRoot 'common.ps1')

Show-Heading 'Install Homestead custom launcher'

if (-not (Test-Path -LiteralPath $script:AdbExe)) { throw 'Run bootstrap-adb.ps1 first.' }
Assert-TvConfigured

Write-Host 'Fetching the latest signed Homestead release...'
$headers = @{ 'User-Agent' = 'FireTV-FamilyLauncher/1.0' }
$release = Invoke-RestMethod -Uri 'https://api.github.com/repos/Sarg338/Homestead/releases/latest' -Headers $headers
$asset = $release.assets | Where-Object { $_.name -eq 'homestead.apk' } | Select-Object -First 1
if (-not $asset) { throw 'The latest Homestead release has no homestead.apk asset.' }

$expected = ($asset.digest -replace '^sha256:', '').ToLowerInvariant()
$apk = Join-Path $script:DownloadDir 'homestead.apk'
$needDownload = $true
if (Test-Path -LiteralPath $apk) {
    $actual = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($actual -eq $expected) { $needDownload = $false }
}
if ($needDownload) {
    Write-Host "Downloading $($asset.name) from $($release.tag_name)..."
    Invoke-WebRequest -Uri $asset.browser_download_url -OutFile $apk -UseBasicParsing -Headers $headers
}
$actual = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actual -ne $expected) {
    throw "APK SHA256 mismatch. Expected $expected, got $actual. Refusing to install."
}
Write-Host "APK verified (SHA256 $($actual.Substring(0, 12))...)" -ForegroundColor Green

if (-not (Connect-Tv)) { throw "Cannot connect to $($script:Target). Run connect.ps1 and check ADB debugging on the TV." }

Write-Host 'Installing on the TV...'
$install = Invoke-Adb -Command @('install', '-r', $apk)
if ($install.Code -ne 0 -or $install.Text -notmatch 'Success') {
    throw "Install failed: $($install.Text)"
}
Add-Log "Installed Homestead $($release.tag_name)"

# The Home redirect is an accessibility service. Fire OS does not list it in
# Settings, so it has to be enabled over ADB. Preserve any existing service.
$origPath = Join-Path $script:StateDir 'accessibility-original.txt'
if (-not (Test-Path -LiteralPath $origPath)) {
    $current = (Invoke-Adb -Command @('shell', 'settings', 'get', 'secure', 'enabled_accessibility_services') -Quiet).Text.Trim()
    if (-not $current) { $current = 'null' }
    $current | Set-Content -LiteralPath $origPath -Encoding UTF8
} else {
    $current = (Get-Content -LiteralPath $origPath -Raw).Trim()
}

$service = $LauncherHomeActivity
if ($current -eq 'null' -or [string]::IsNullOrWhiteSpace($current)) {
    $newValue = $service
} elseif ($current -like "*$service*") {
    $newValue = $current
} else {
    $newValue = "$current`:$service"
}
Invoke-Adb -Command @('shell', 'settings', 'put', 'secure', 'enabled_accessibility_services', $newValue) -Quiet
Invoke-Adb -Command @('shell', 'settings', 'put', 'secure', 'accessibility_enabled', '1') -Quiet
Add-Log 'Enabled Homestead HomeRedirectService'

foreach ($perm in @('android.permission.WRITE_SECURE_SETTINGS', 'android.permission.READ_LOGS')) {
    $r = Invoke-Adb -Command @('shell', 'pm', 'grant', $LauncherPackage, $perm) -Quiet
    if ($r.Code -eq 0) {
        Write-Host "  granted $perm" -ForegroundColor Green
    } else {
        Write-Host "  could not grant $perm (Homestead setup on the TV may still do it): $($r.Text)" -ForegroundColor Yellow
    }
}
Invoke-Adb -Command @('shell', 'appops', 'set', $LauncherPackage, 'SYSTEM_ALERT_WINDOW', 'allow') -Quiet | Out-Null

$check = (Invoke-Adb -Command @('shell', 'settings', 'get', 'secure', 'enabled_accessibility_services') -Quiet).Text
$dumpsys = (Invoke-Adb -Command @('shell', 'dumpsys', 'accessibility') -Quiet).Text
if ($check -like "*$LauncherPackage*" -and $dumpsys -match 'Homestead') {
    Write-Host 'Home-button redirect is active.' -ForegroundColor Green
} else {
    Write-Host 'Accessibility was set, but the service has not registered yet. Press Home once on the TV, or reboot and re-run this script.' -ForegroundColor Yellow
}

Write-Host @"

Next:
  1. Copy family photos into the photos\ folder.
  2. Run: powershell -ExecutionPolicy Bypass -File .\scripts\photos.ps1
  3. On the TV, open Homestead > Settings > Background > Photo once.
  4. Press Home - your photo should be behind the app grid.
  5. Optional: .\scripts\schedule.ps1 -Minutes 10  for a photo slideshow.
"@ -ForegroundColor Cyan
