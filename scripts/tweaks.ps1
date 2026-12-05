param(
    [switch]$Apply,
    [ValidateSet('0', '0.5', '1')]
    [string]$AnimationScale = '0.5',
    [switch]$PrivateDns,
    [switch]$Restore
)

. (Join-Path $PSScriptRoot 'common.ps1')

# Latest safe Fire OS 8 setting tweaks for the Xiaomi FX Pro (ginzaeu):
# - Featured-content autoplay off (Amazon home hero video/audio)
# - Animation scales 0.5 (snappier UI on the A55/2 GB hardware)
# - Optional Private DNS to AdGuard (blocks ad/tracker domains system-wide)
# Every previous value is backed up to state\settings-backup.json first.

$backupPath = Join-Path $script:StateDir 'settings-backup.json'
$allKeys = @(
    'featured_content_video_autoplay',
    'featured_content_audio_autoplay',
    'window_animation_scale',
    'transition_animation_scale',
    'animator_duration_scale',
    'private_dns_mode',
    'private_dns_specifier'
)

function Get-Setting {
    param([string]$Key)
    $r = Invoke-Adb -Command @('shell', 'settings', 'get', 'global', $Key) -Quiet
    if ($r.Code -eq 0) { return (($r.Text -split "`r?`n")[0]).Trim() }
    return 'null'
}

function Set-Setting {
    param([string]$Key, [string]$Value)
    if ($Value -eq 'null' -or [string]::IsNullOrEmpty($Value)) {
        Invoke-Adb -Command @('shell', 'settings', 'delete', 'global', $Key) -Quiet | Out-Null
    } else {
        Invoke-Adb -Command @('shell', 'settings', 'put', 'global', $Key, $Value) -Quiet | Out-Null
    }
}

Assert-TvConfigured
if (-not (Connect-Tv)) { throw "Cannot connect to $($script:Target). Run connect.ps1 first." }

if ($Restore) {
    Show-Heading 'Restore previous settings'
    if (-not (Test-Path -LiteralPath $backupPath)) {
        Write-Host 'No settings backup found - nothing to restore.' -ForegroundColor Yellow
        return
    }
    $backup = Get-Content -LiteralPath $backupPath -Raw | ConvertFrom-Json
    foreach ($key in $allKeys) {
        $old = $backup.$key
        if ($null -eq $old) { $old = 'null' }
        Set-Setting $key ([string]$old)
        Write-Host "  restored $key = $old" -ForegroundColor Green
    }
    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    Move-Item -LiteralPath $backupPath -Destination (Join-Path $script:StateDir "settings-backup.restored-$stamp.json") -Force
    Add-Log 'Restored settings from backup'
    Write-Host 'Settings restored.' -ForegroundColor Green
    return
}

$desired = [ordered]@{
    'featured_content_video_autoplay' = '0'
    'featured_content_audio_autoplay' = '0'
    'window_animation_scale'          = $AnimationScale
    'transition_animation_scale'      = $AnimationScale
    'animator_duration_scale'         = $AnimationScale
}
if ($PrivateDns) {
    $desired['private_dns_mode'] = 'hostname'
    $desired['private_dns_specifier'] = 'dns.adguard-dns.com'
}

Show-Heading 'Tweaks plan'
Write-Host ("{0,-40} {1,-14} -> {2}" -f 'SETTING', 'CURRENT', 'DESIRED')
foreach ($key in $desired.Keys) {
    Write-Host ("{0,-40} {1,-14} -> {2}" -f $key, (Get-Setting $key), $desired[$key])
}
if (-not $PrivateDns) {
    Write-Host 'Private DNS: unchanged (add -PrivateDns to also set AdGuard DNS).' -ForegroundColor DarkGray
}

if (-not $Apply) {
    Write-Host "`nDRY RUN only - nothing changed. Re-run with -Apply to apply." -ForegroundColor Yellow
    return
}

$backup = [ordered]@{}
foreach ($key in $allKeys) { $backup[$key] = Get-Setting $key }
$backup | ConvertTo-Json -Depth 2 | Set-Content -LiteralPath $backupPath -Encoding UTF8
Write-Host "Backed up previous values to $backupPath" -ForegroundColor Green

foreach ($key in $desired.Keys) {
    Set-Setting $key ([string]$desired[$key])
    $now = Get-Setting $key
    Write-Host "  set $key = $now" -ForegroundColor Green
}
Add-Log "Applied tweaks (animationScale=$AnimationScale privateDns=$PrivateDns)"
Write-Host "`nDone. Undo anytime with: tweaks.ps1 -Restore" -ForegroundColor Cyan
if ($PrivateDns) {
    Write-Host 'Note: AdGuard Private DNS blocks ad domains system-wide. If any app or casting misbehaves, run tweaks.ps1 -Restore.' -ForegroundColor Yellow
}
