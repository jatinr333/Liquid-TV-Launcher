# Boot the Android TV emulator, install FamilyHub, drive it with D-pad
# keyevents and capture screenshots into custom-launcher\screenshots\.
param(
    [switch]$KeepRunning,
    [string]$AvdName = 'familyhub_tv35'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$sdkRoot = Join-Path $root 'tools\android-sdk'
$env:JAVA_HOME = Join-Path $root 'tools\jdk21'
$env:ANDROID_SDK_ROOT = $sdkRoot
$env:ANDROID_AVD_HOME = Join-Path $sdkRoot '.avd'
$adb = Join-Path $root 'tools\platform-tools\adb.exe'
$emulatorExe = Join-Path $sdkRoot 'emulator\emulator.exe'
$avdmanager = Join-Path $sdkRoot 'cmdline-tools\latest\bin\avdmanager.bat'
$apk = Join-Path $root 'custom-launcher\out\familyhub.apk'
$shots = Join-Path $root 'custom-launcher\screenshots'
$testPhotos = Join-Path $root 'custom-launcher\test-photos'
$image = 'system-images;android-35;google_apis;x86_64'
$serial = 'emulator-5556'

New-Item -ItemType Directory -Path $shots, $env:ANDROID_AVD_HOME -Force | Out-Null
if (-not (Test-Path -LiteralPath $emulatorExe)) { throw "Emulator not installed. Run the sdkmanager install first (see README)." }
if (-not (Test-Path -LiteralPath $apk)) { throw "APK not found: $apk - run custom-launcher\build.ps1 first." }

function Invoke-AdbEmu {
    param([string[]]$CmdArgs)
    $oldPref = $ErrorActionPreference
    $ErrorActionPreference = 'Continue' # adb writes progress to stderr; not an error
    try {
        $out = & $adb -s $serial @CmdArgs 2>&1
    } finally {
        $ErrorActionPreference = $oldPref
    }
    return (@($out) -join "`n")
}

function Save-Shot {
    param([string]$Name)
    $path = Join-Path $shots $Name
    & cmd.exe /c "`"$adb`" -s $serial exec-out screencap -p > `"$path`""
    Write-Host "  shot -> $path"
}

function Send-Key {
    param([string]$KeyCode, [int]$WaitMs = 900)
    Invoke-AdbEmu @('shell', 'input', 'keyevent', $KeyCode) | Out-Null
    Start-Sleep -Milliseconds $WaitMs
}

# --- AVD -------------------------------------------------------------------
$avdList = & $avdmanager list avd 2>$null | Out-String
if ($avdList -notmatch [regex]::Escape($AvdName)) {
    Write-Host "Creating AVD $AvdName ($image, tv_1080p)..."
    'n' | & $avdmanager create avd -n $AvdName -k $image -d 'tv_1080p' --force | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'avdmanager create failed (is the system image installed?)' }
}

# --- Boot ------------------------------------------------------------------
Write-Host 'Starting emulator (headless)...'
$sysdir = Join-Path $sdkRoot (($image -split ';') -join '\')
$emuArgs = @('-avd', $AvdName, '-sysdir', $sysdir, '-ports', '5556,5557', '-no-window', '-no-audio', '-no-boot-anim', '-gpu', 'swiftshader_indirect', '-no-metrics')
$proc = Start-Process -FilePath $emulatorExe -ArgumentList $emuArgs -WorkingDirectory $sdkRoot -PassThru -WindowStyle Hidden

try {
    $deadline = (Get-Date).AddMinutes(12)
    $booted = $false
    $tick = 0
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Seconds 5
        $tick++
        $boot = ''
        try { $boot = (Invoke-AdbEmu @('shell', 'getprop', 'sys.boot_completed')).Trim() } catch { }
        if ($boot -eq '1') { $booted = $true; break }
        if ($proc.HasExited) { throw "Emulator exited early with code $($proc.ExitCode). If it asked for hardware acceleration, enable VirtualMachinePlatform/Hyper-V or see README." }
        if (($tick % 6) -eq 0) {
            $devState = (& $adb devices 2>$null | Out-String).Trim()
            Write-Host ("  still booting... ({0}s) [{1}]" -f ($tick * 5), (($devState -split "`n") -join ' | '))
        }
    }
    if (-not $booted) { throw 'Emulator did not finish booting within 12 minutes.' }
    Write-Host 'Emulator booted.' -ForegroundColor Green
    Start-Sleep -Seconds 3

    # --- Install + photos --------------------------------------------------
    $install = Invoke-AdbEmu @('install', '-r', $apk)
    Write-Host "install: $install"
    if ($install -notmatch 'Success') { throw 'APK install failed.' }
    Invoke-AdbEmu @('shell', 'pm', 'grant', 'com.familyhub.tvhome', 'android.permission.READ_EXTERNAL_STORAGE') | Out-Null
    Invoke-AdbEmu @('shell', 'mkdir -p /sdcard/Pictures/FamilyHub') | Out-Null
    if (Test-Path -LiteralPath $testPhotos) {
        foreach ($photo in (Get-ChildItem -LiteralPath $testPhotos -File | Where-Object { $_.Extension -in @('.jpg', '.png') })) {
            Invoke-AdbEmu @('push', $photo.FullName, "/sdcard/Pictures/FamilyHub/$($photo.Name)") | Out-Null
            Write-Host "  pushed $($photo.Name)"
        }
    }

    # --- Drive the UI --------------------------------------------------------
    Invoke-AdbEmu @('shell', 'am', 'start', '-n', 'com.familyhub.tvhome/.MainActivity') | Out-Null
    Start-Sleep -Seconds 4
    Save-Shot '01-home.png'

    Send-Key 'KEYCODE_DPAD_RIGHT'
    Send-Key 'KEYCODE_DPAD_RIGHT'
    Save-Shot '02-focus-glow.png'

    Send-Key 'KEYCODE_MENU'
    Save-Shot '03-settings.png'

    Send-Key 'KEYCODE_DPAD_DOWN'
    Send-Key 'KEYCODE_DPAD_CENTER'
    Save-Shot '04-settings-cycle.png'

    Send-Key 'KEYCODE_BACK'
    Send-Key 'KEYCODE_DPAD_UP'
    Save-Shot '05-focus-up.png'

    Send-Key 'KEYCODE_DPAD_CENTER'
    Save-Shot '06-after-center.png'

    # Slideshow: next-photo pill is top-right; try tapping it (works on most images)
    $sizeOut = Invoke-AdbEmu @('shell', 'wm', 'size')
    if ($sizeOut -match '(\d+)x(\d+)') {
        $w = [int]$Matches[1]; $h = [int]$Matches[2]
        $tapX = [int]($w * 0.895); $tapY = [int]($h * 0.075)
        Invoke-AdbEmu @('shell', 'input', 'tap', "$tapX", "$tapY") | Out-Null
        Start-Sleep -Seconds 3
        Save-Shot '07-photo-next.png'
    }

    # --- Health checks --------------------------------------------------------
    $resumed = Invoke-AdbEmu @('shell', 'dumpsys', 'activity', 'activities')
    $resumedLine = (($resumed -split "`n") | Where-Object { $_ -match 'mResumedActivity' } | Select-Object -First 1)
    Write-Host "Resumed: $resumedLine"
    $fatal = Invoke-AdbEmu @('logcat', '-d', '-t', '400')
    $crashes = (($fatal -split "`n") | Where-Object { $_ -match 'FATAL EXCEPTION|AndroidRuntime.*familyhub|Process: com.familyhub' })
    if ($crashes) {
        Write-Host 'CRASH LINES FOUND:' -ForegroundColor Red
        $crashes | ForEach-Object { Write-Host $_ }
    } else {
        Write-Host 'No crashes in recent logcat.' -ForegroundColor Green
    }
    Invoke-AdbEmu @('shell', 'dumpsys', 'meminfo', 'com.familyhub.tvhome') | Select-Object -First 30 | ForEach-Object { Write-Host $_ }
}
finally {
    if (-not $KeepRunning) {
        Write-Host 'Shutting emulator down...'
        try { Invoke-AdbEmu @('emu', 'kill') | Out-Null } catch { }
        Start-Sleep -Seconds 3
        if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue }
    }
}
Write-Host "Screenshots in $shots" -ForegroundColor Cyan
