param(
    [switch]$Apply,
    [switch]$Restore,
    [switch]$DryRun,
    [switch]$Yes,
    [string]$ListFile = ''
)

. (Join-Path $PSScriptRoot 'common.ps1')

if (-not $ListFile) { $ListFile = Join-Path $script:ListsDir 'xiaomi-fx-pro-debloat.txt' }
if (-not (Test-Path -LiteralPath $ListFile)) { throw "List not found: $ListFile" }

$disabledPath = Join-Path $script:StateDir 'disabled.txt'
$protectedPath = Join-Path $script:StateDir 'protected.txt'
$neverPath = Join-Path $script:ListsDir 'never-touch.txt'

# --- helpers -------------------------------------------------------------
function Read-PackageList {
    param([Parameter(Mandatory = $true)][string]$Path)
    $result = @()
    foreach ($line in (Get-Content -LiteralPath $Path)) {
        $t = $line.Trim()
        if (-not $t -or $t.StartsWith('#')) { continue }
        $pkg = ($t -split '\s+')[0]
        if ($pkg -notmatch '^[A-Za-z0-9_.$]+$') {
            Write-Host "Skipping malformed line: $t" -ForegroundColor Yellow
            continue
        }
        $result += $pkg
    }
    return @($result | Select-Object -Unique)
}

function Test-Guarded {
    param([Parameter(Mandatory = $true)][string]$Package, [string[]]$Patterns)
    foreach ($p in $Patterns) { if ($Package -like $p) { return $true } }
    return $false
}

# --- restore -------------------------------------------------------------
if ($Restore) {
    Show-Heading 'Restore: re-enable previously disabled packages'
    $current = Read-Lines $disabledPath
    if ($current.Count -eq 0) {
        Write-Host 'Nothing recorded in state\disabled.txt - nothing to restore.' -ForegroundColor Yellow
        return
    }
    $ok = 0
    $bad = @()
    foreach ($p in $current) {
        $r = Invoke-Adb -Command @('shell', 'pm', 'enable', '--user', '0', $p) -Quiet
        if ($r.Code -eq 0 -and $r.Text -notmatch 'Error|Failure') {
            $ok++
            Write-Host "  enabled   $p" -ForegroundColor Green
            Add-Log "enabled $p"
        } else {
            $bad += $p
            Write-Host "  FAILED    $p -> $($r.Text)" -ForegroundColor Red
        }
    }
    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    Move-Item -LiteralPath $disabledPath -Destination (Join-Path $script:StateDir "disabled.restored-$stamp.txt") -Force
    Write-Host "`nRe-enabled $ok package(s). $($bad.Count) failure(s)." -ForegroundColor Green
    return
}

# --- plan ----------------------------------------------------------------
Show-Heading 'Debloat plan (Xiaomi Fire TV FX Pro / AFTNE4E43F)'

$packages = @(Read-PackageList $ListFile)
$guards = @(Read-PackageList $neverPath)
$blocked = @($packages | Where-Object { Test-Guarded -Package $_ -Patterns $guards })
if ($blocked.Count -gt 0) {
    throw "Refusing to disable guarded package(s): $($blocked -join ', '). Edit the list, not never-touch.txt."
}

$all = (Invoke-Adb -Command @('shell', 'pm', 'list', 'packages', '-u') -Quiet).Text
$disabledNow = (Invoke-Adb -Command @('shell', 'pm', 'list', 'packages', '-d') -Quiet).Text
$installed = @{}
foreach ($line in ($all -split "`r?`n")) {
    if ($line -match '^package:(\S+)') { $installed[$Matches[1]] = $true }
}
$off = @{}
foreach ($line in ($disabledNow -split "`r?`n")) {
    if ($line -match '^package:(\S+)') { $off[$Matches[1]] = $true }
}

$pending = @()
foreach ($p in $packages) {
    if (-not $installed.ContainsKey($p)) { continue }
    if ($off.ContainsKey($p)) { continue }
    $pending += $p
}

Write-Host "List entries: $($packages.Count)   Already disabled: $($packages.Count - $pending.Count)   To disable: $($pending.Count)"
foreach ($p in $pending) { Write-Host "  - $p" }
Write-Host "`nKept on purpose: Amazon launcher, Settings, keyboard, Appstore, Live TV / HDMI inputs, Alexa, OTA, WebView and Amazon Photos." -ForegroundColor DarkGray

if (-not $Apply) {
    Write-Host "`nDRY RUN only - nothing changed. Re-run with -Apply to disable these packages." -ForegroundColor Yellow
    return
}

if (-not $Yes) {
    $answer = Read-Host "`nType YES to disable the $($pending.Count) packages listed above"
    if ($answer -ne 'YES') { Write-Host 'Cancelled.' -ForegroundColor Yellow; return }
}

Show-Heading 'Disabling packages'
$done = 0
$protected = @()
$failed = @()
foreach ($p in $pending) {
    $done++
    $r = Invoke-Adb -Command @('shell', 'pm', 'disable-user', '--user', '0', $p) -Quiet
    $t = $r.Text
    if ($t -match 'Cannot disable a protected package|protected package') {
        $protected += $p
        Write-Host ("  [{0}/{1}] PROTECTED  {2}" -f $done, $pending.Count, $p) -ForegroundColor Yellow
    } elseif ($r.Code -eq 0 -and $t -notmatch 'Error|Failure|Exception') {
        Add-Content -LiteralPath $disabledPath -Value $p -Encoding UTF8
        Write-Host ("  [{0}/{1}] disabled   {2}" -f $done, $pending.Count, $p) -ForegroundColor Green
        Add-Log "disabled $p"
    } else {
        $failed += $p
        Write-Host ("  [{0}/{1}] FAILED     {2} -> {3}" -f $done, $pending.Count, $p, $t) -ForegroundColor Red
    }
}

Set-Content -LiteralPath $protectedPath -Value $protected -Encoding UTF8
$summary = "Applied $(Get-Date -Format s): disabled=$($pending.Count - $protected.Count - $failed.Count) protected=$($protected.Count) failed=$($failed.Count)"
$summary | Set-Content -LiteralPath (Join-Path $script:StateDir 'debloat-last.txt') -Encoding UTF8
Write-Host "`n$summary" -ForegroundColor Green
Write-Host 'Press Home on the remote and check the TV still works. Re-run this script after a Fire OS update.' -ForegroundColor Yellow
