. (Join-Path $PSScriptRoot 'common.ps1')

Show-Heading 'ADB bootstrap (Google platform-tools)'

if (Test-Path -LiteralPath $script:AdbExe) {
    Write-Host "ADB already present: $($script:AdbExe)" -ForegroundColor Green
    Invoke-AdbRaw -Command @('version') | Out-Null
    return
}

$url = 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip'
$zip = Join-Path $script:DownloadDir 'platform-tools-latest-windows.zip'

Write-Host "Downloading $url" -ForegroundColor Yellow
Invoke-WebRequest -Uri $url -OutFile $zip -UseBasicParsing

Write-Host 'Extracting...'
if (-not (Test-Path -LiteralPath $script:ToolsDir)) {
    New-Item -ItemType Directory -Path $script:ToolsDir -Force | Out-Null
}
Expand-Archive -LiteralPath $zip -DestinationPath $script:ToolsDir -Force
Remove-Item -LiteralPath $zip -Force

if (-not (Test-Path -LiteralPath $script:AdbExe)) {
    throw "Extraction finished but $($script:AdbExe) is missing."
}

Add-Log 'Downloaded ADB platform-tools from Google'
Write-Host 'ADB ready:' -ForegroundColor Green
Invoke-AdbRaw -Command @('version') | Out-Null
