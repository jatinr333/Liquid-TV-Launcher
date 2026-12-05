. (Join-Path $PSScriptRoot 'common.ps1')

# One-time portable toolchain: Temurin JDK 21 + Android SDK (platform 35,
# build-tools 35) under tools\. Nothing is installed system-wide.
$root = $script:Root
$sdkRoot = Join-Path $root 'tools\android-sdk'
$jdkDir = Join-Path $root 'tools\jdk21'
$sdkmanager = Join-Path $sdkRoot 'cmdline-tools\latest\bin\sdkmanager.bat'
$aapt2 = Join-Path $sdkRoot 'build-tools\35.0.0\aapt2.exe'
$androidJar = Join-Path $sdkRoot 'platforms\android-35\android.jar'

Show-Heading 'Portable build toolchain (JDK 21 + Android SDK)'

if ((Test-Path -LiteralPath $aapt2) -and (Test-Path -LiteralPath $androidJar) -and (Test-Path -LiteralPath (Join-Path $jdkDir 'bin\javac.exe'))) {
    Write-Host 'Toolchain already installed.' -ForegroundColor Green
    & $sdkmanager --sdk_root=$sdkRoot --list_installed 2>$null | Select-Object -First 12
    return
}
$ProgressPreference = 'SilentlyContinue'

# --- JDK 21 ---------------------------------------------------------------
if (-not (Test-Path -LiteralPath (Join-Path $jdkDir 'bin\javac.exe'))) {
    $jdkZip = Join-Path $script:DownloadDir 'temurin-jdk21.zip'
    if (-not (Test-Path -LiteralPath $jdkZip)) {
        Write-Host 'Downloading Temurin JDK 21 (~205 MB)...' -ForegroundColor Yellow
        Invoke-WebRequest -Uri 'https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse' -OutFile $jdkZip -UseBasicParsing
    }
    $extract = Join-Path $root 'tools\jdk-extract'
    if (Test-Path -LiteralPath $extract) { Remove-Item -LiteralPath $extract -Recurse -Force }
    Write-Host 'Extracting JDK...'
    Expand-Archive -LiteralPath $jdkZip -DestinationPath $extract -Force
    $javaExe = Get-ChildItem -LiteralPath $extract -Recurse -Filter 'java.exe' | Where-Object { $_.FullName -like '*\bin\java.exe' } | Select-Object -First 1
    if (-not $javaExe) { throw 'java.exe not found after extracting the JDK zip.' }
    $extractedRoot = Split-Path -Parent (Split-Path -Parent $javaExe.FullName)
    if (Test-Path -LiteralPath $jdkDir) { Remove-Item -LiteralPath $jdkDir -Recurse -Force }
    Move-Item -LiteralPath $extractedRoot -Destination $jdkDir
    Remove-Item -LiteralPath $extract -Recurse -Force
    Write-Host "JDK ready at $jdkDir" -ForegroundColor Green
}
$env:JAVA_HOME = $jdkDir
$env:PATH = "$jdkDir\bin;$env:PATH"

# --- Android command-line tools -------------------------------------------
if (-not (Test-Path -LiteralPath $sdkmanager)) {
    $cmdZip = Join-Path $script:DownloadDir 'android-cmdtools.zip'
    if (-not (Test-Path -LiteralPath $cmdZip)) {
        Write-Host 'Downloading Android command-line tools (~150 MB)...' -ForegroundColor Yellow
        Invoke-WebRequest -Uri 'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip' -OutFile $cmdZip -UseBasicParsing
    }
    $extract = Join-Path $root 'tools\cmdtools-extract'
    if (Test-Path -LiteralPath $extract) { Remove-Item -LiteralPath $extract -Recurse -Force }
    Write-Host 'Extracting command-line tools...'
    Expand-Archive -LiteralPath $cmdZip -DestinationPath $extract -Force
    $latestDir = Join-Path $sdkRoot 'cmdline-tools\latest'
    New-Item -ItemType Directory -Path (Split-Path -Parent $latestDir) -Force | Out-Null
    if (Test-Path -LiteralPath $latestDir) { Remove-Item -LiteralPath $latestDir -Recurse -Force }
    Move-Item -LiteralPath (Join-Path $extract 'cmdline-tools') -Destination $latestDir
    Remove-Item -LiteralPath $extract -Recurse -Force
    Write-Host "sdkmanager ready at $sdkmanager" -ForegroundColor Green
}

# --- SDK packages + licences ----------------------------------------------
Write-Host 'Accepting SDK licences...'
$yesFile = Join-Path $script:DownloadDir 'licenses-yes.txt'
1..300 | ForEach-Object { 'y' } | Set-Content -LiteralPath $yesFile -Encoding ASCII
$cmdLine = '"' + $sdkmanager + '" --sdk_root="' + $sdkRoot + '" --licenses < "' + $yesFile + '"'
& cmd.exe /c $cmdLine | Out-Null

Write-Host 'Installing platforms;android-35 and build-tools;35.0.0...'
& $sdkmanager --sdk_root=$sdkRoot 'platforms;android-35' 'build-tools;35.0.0'
if ($LASTEXITCODE -ne 0) { throw "sdkmanager failed with exit code $LASTEXITCODE" }

if (-not (Test-Path -LiteralPath $aapt2) -or -not (Test-Path -LiteralPath $androidJar)) {
    throw 'SDK packages are still missing after sdkmanager ran. Check the output above.'
}

Add-Log 'Installed portable JDK 21 + Android SDK (platform 35, build-tools 35)'
Write-Host "`nToolchain ready:" -ForegroundColor Green
& cmd.exe /c "`"$(Join-Path $jdkDir 'bin\java.exe')`" -version 2>&1" | ForEach-Object { Write-Host $_ }
Write-Host "aapt2: $aapt2"
Write-Host "android.jar: $androidJar"
