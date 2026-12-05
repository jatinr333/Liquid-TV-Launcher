. (Join-Path $PSScriptRoot 'common.ps1')

Show-Heading 'Connect to the Fire TV'

if (-not (Test-Path -LiteralPath $script:AdbExe)) {
    throw 'Run bootstrap-adb.ps1 first.'
}
Assert-TvConfigured

if (-not (Connect-Tv)) {
    throw @"
Could not connect to $($script:Target).

Check:
  * TV is on and on the same network as this PC.
  * Settings > Device & Software > About > device name pressed 7 times -> Developer options.
  * Developer options > ADB debugging is ON.
  * You accepted the 'Allow USB debugging?' prompt on the TV.
  * On Xiaomi Fire TVs, toggle ADB debugging off/on after every reboot.
"@
}

Write-Host "Connected to $($script:Target)" -ForegroundColor Green
Invoke-AdbRaw -Command @('devices', '-l') | Out-Null

$props = [ordered]@{
    Model       = Get-Prop 'ro.product.model'
    OemModel    = Get-Prop 'ro.product.oemmodel'
    Device      = Get-Prop 'ro.product.device'
    Android     = Get-Prop 'ro.build.version.release'
    FireOs      = Get-Prop 'ro.build.version.name'
    BuildId     = Get-Prop 'ro.build.display.id'
    Serial      = Get-Prop 'ro.serialno'
    Target      = $script:Target
    CheckedAt   = (Get-Date).ToString('s')
}
$device = [pscustomobject]$props
$device | Format-List

$outFile = Join-Path $script:StateDir 'device.json'
$device | ConvertTo-Json -Depth 3 | Set-Content -LiteralPath $outFile -Encoding UTF8
Add-Log "Connected to $($script:Target); model=$($device.Model); android=$($device.Android)"

if ([string]::IsNullOrWhiteSpace($device.Android)) {
    Write-Host 'WARNING: no Android version reported. If this is a Vega OS stick (4K Select/HD 2026), ADB debloat is not possible.' -ForegroundColor Yellow
}
