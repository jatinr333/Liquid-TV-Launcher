. (Join-Path $PSScriptRoot 'common.ps1')

# Install the self-built FamilyHub launcher + FireStick Fixer (Home redirect).
Show-Heading 'Install FamilyHub launcher'

$apk = Join-Path $script:Root 'custom-launcher\out\familyhub.apk'
if (-not (Test-Path -LiteralPath $apk)) {
    throw "Built APK not found at $apk - run custom-launcher\build.ps1 first (after scripts\setup-toolchain.ps1)."
}
$pkg = 'com.familyhub.tvhome'

Assert-TvConfigured
if (-not (Connect-Tv)) { throw "Cannot connect to $($script:Target). Run connect.ps1 and check ADB debugging + IP in tv.conf.ps1." }

Write-Host 'Installing FamilyHub...'
$install = Invoke-Adb -Command @('install', '-r', $apk)
if ($install.Code -ne 0 -or $install.Text -notmatch 'Success') { throw "FamilyHub install failed: $($install.Text)" }
Add-Log 'Installed FamilyHub custom launcher'
Invoke-Adb -Command @('shell', 'pm', 'grant', $pkg, 'android.permission.READ_EXTERNAL_STORAGE') -Quiet | Out-Null
Write-Host 'Granted photo-folder read access.' -ForegroundColor Green

Show-Heading 'Install FireStick Fixer (Home-button redirect)'
$fixerApk = Join-Path $script:DownloadDir 'firestick-fixer.apk'
if (-not (Test-Path -LiteralPath $fixerApk)) {
    Write-Host 'Downloading FireStick Fixer...'
    Invoke-WebRequest -Uri 'https://github.com/Hornet34/firestick-fixer/releases/latest/download/firestick-fixer.apk' -OutFile $fixerApk -UseBasicParsing
}
$expected = 'f94d14b14d1eac0f7c75f6fcb108438a855749fdb503c99bfe1078521db9d9b6'
$actual = (Get-FileHash -LiteralPath $fixerApk -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actual -ne $expected) { throw "FireStick Fixer SHA256 mismatch (got $actual). Refusing to install." }
Write-Host 'FireStick Fixer SHA256 verified.' -ForegroundColor Green

$fixerInstall = Invoke-Adb -Command @('install', '-r', $fixerApk)
if ($fixerInstall.Code -ne 0 -or $fixerInstall.Text -notmatch 'Success') { throw "FireStick Fixer install failed: $($fixerInstall.Text)" }
$fixerPkg = 'io.github.hatim.firestickfixer'
Invoke-Adb -Command @('shell', 'pm', 'grant', $fixerPkg, 'android.permission.WRITE_SECURE_SETTINGS') -Quiet | Out-Null
Invoke-Adb -Command @('shell', 'pm', 'grant', $fixerPkg, 'android.permission.READ_LOGS') -Quiet | Out-Null
Add-Log 'Installed FireStick Fixer and granted setup permissions'

# Open FireStick Fixer so its target can be picked on the TV.
$resolved = Invoke-Adb -Command @('shell', 'cmd', 'package', 'resolve-activity', '--brief', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.LAUNCHER', $fixerPkg) -Quiet
$component = (($resolved.Text -split "`r?`n") | ForEach-Object { $_.Trim() } | Where-Object { $_ -match '/' } | Select-Object -Last 1)
if ($component) {
    Invoke-Adb -Command @('shell', 'am', 'start', '-n', $component) -Quiet | Out-Null
}

Write-Host @"

On the TV, in FireStick Fixer:
  1. Turn ON  Accessibility service
  2. Your launcher  ->  pick  FamilyHub
  3. Turn ON  Launch on boot  (and wake, if offered)
Then press Home. Long-press Home escapes back to Amazon home.

Push family photos with:  scripts\push-photos.ps1
Debloat separately with:  scripts\debloat.ps1 -Apply
"@ -ForegroundColor Cyan
