# Build the TV-Settings companion APK with raw SDK tools (no Gradle).
# Requires scripts\setup-toolchain.ps1 to have run once.
$ErrorActionPreference = 'Stop'

$proj = $PSScriptRoot
$root = Split-Path -Parent $proj
$sdkRoot = Join-Path $root 'tools\android-sdk'
$jdkDir = Join-Path $root 'tools\jdk21'
$bt = Join-Path $sdkRoot 'build-tools\35.0.0'
$androidJar = Join-Path $sdkRoot 'platforms\android-35\android.jar'
$build = Join-Path $proj 'build'
$out = Join-Path $proj 'out'
$keystore = Join-Path $root 'tools\xfire-debug.keystore'
$apk = Join-Path $out 'TV-Settings.apk'

foreach ($needed in @((Join-Path $jdkDir 'bin\javac.exe'), (Join-Path $bt 'aapt2.exe'), $androidJar)) {
    if (-not (Test-Path -LiteralPath $needed)) {
        throw "Missing $needed - run scripts\setup-toolchain.ps1 first."
    }
}
$env:JAVA_HOME = $jdkDir
$env:PATH = "$jdkDir\bin;$env:PATH"

function Invoke-Step {
    param([string]$Name, [string]$Exe, [string[]]$StepArgs)
    Write-Host "== $Name" -ForegroundColor Cyan
    & $Exe @StepArgs
    if ($LASTEXITCODE -ne 0) { throw "$Name failed with exit code $LASTEXITCODE" }
}

if (Test-Path -LiteralPath $build) { Remove-Item -LiteralPath $build -Recurse -Force }
New-Item -ItemType Directory -Path $build, $out -Force | Out-Null

Invoke-Step 'aapt2 compile resources' (Join-Path $bt 'aapt2.exe') @(
    'compile', '--dir', (Join-Path $proj 'res'), '-o', (Join-Path $build 'res.zip'))

Invoke-Step 'aapt2 link APK' (Join-Path $bt 'aapt2.exe') @(
    'link', '-o', (Join-Path $build 'app-unsigned.apk'),
    '-I', $androidJar,
    '--manifest', (Join-Path $proj 'AndroidManifest.xml'),
    (Join-Path $build 'res.zip'),
    '--min-sdk-version', '26', '--target-sdk-version', '30',
    '--java', (Join-Path $build 'gen'), '--auto-add-overlay')

$sources = @(Get-ChildItem -LiteralPath (Join-Path $proj 'src') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
$sources += @(Get-ChildItem -LiteralPath (Join-Path $build 'gen') -Recurse -Filter '*.java' -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })
if ($sources.Count -eq 0) { throw 'No Java sources found under src\' }
$javacArgs = @(
    '-encoding', 'UTF-8', '-source', '8', '-target', '8',
    '-classpath', $androidJar,
    '-d', (Join-Path $build 'classes'))
$javacArgs += $sources
Invoke-Step 'javac' (Join-Path $jdkDir 'bin\javac.exe') $javacArgs

$dexDir = Join-Path $build 'dex'
New-Item -ItemType Directory -Path $dexDir -Force | Out-Null
$classFiles = @(Get-ChildItem -LiteralPath (Join-Path $build 'classes') -Recurse -Filter '*.class' | ForEach-Object { $_.FullName })
if ($classFiles.Count -eq 0) { throw 'No .class files produced by javac.' }
# Pack classes into a jar first: d8.bat runs through cmd.exe (8191-char command
# line limit) and does not accept directories, so one jar is the safe input.
$classesJar = Join-Path $build 'classes.jar'
Invoke-Step 'jar classes' (Join-Path $jdkDir 'bin\jar.exe') @(
    'cf', $classesJar, '-C', (Join-Path $build 'classes'), '.')
$d8Args = @('--min-api', '26', '--lib', $androidJar, '--output', $dexDir, $classesJar)
Invoke-Step 'd8 dex' (Join-Path $bt 'd8.bat') $d8Args

$withDex = Join-Path $build 'app-with-dex.apk'
Copy-Item -LiteralPath (Join-Path $build 'app-unsigned.apk') -Destination $withDex -Force
Invoke-Step 'jar classes.dex into APK' (Join-Path $jdkDir 'bin\jar.exe') @(
    'uf', $withDex, '-C', (Join-Path $build 'dex'), 'classes.dex')

$aligned = Join-Path $build 'app-aligned.apk'
Invoke-Step 'zipalign' (Join-Path $bt 'zipalign.exe') @('-p', '-f', '4', $withDex, $aligned)

if (-not (Test-Path -LiteralPath $keystore)) {
    Write-Host '== generating local debug keystore' -ForegroundColor Cyan
    & (Join-Path $jdkDir 'bin\keytool.exe') -genkeypair `
        -keystore $keystore -storepass 'android' -alias 'androiddebugkey' -keypass 'android' `
        -dname 'CN=Xfire Debug,O=Xfire,C=US' -keyalg RSA -keysize 2048 -validity 10000
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
}

if (Test-Path -LiteralPath $apk) { Remove-Item -LiteralPath $apk -Force }
Invoke-Step 'apksigner sign' (Join-Path $bt 'apksigner.bat') @(
    'sign', '--ks', $keystore, '--ks-pass', 'pass:android', '--key-pass', 'pass:android',
    '--out', $apk, $aligned)

Invoke-Step 'apksigner verify' (Join-Path $bt 'apksigner.bat') @('verify', '--print-certs', $apk)

$item = Get-Item -LiteralPath $apk
$hash = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash
Write-Host "`nBuilt: $apk" -ForegroundColor Green
Write-Host "Size: $($item.Length) bytes"
Write-Host "SHA256: $hash"
