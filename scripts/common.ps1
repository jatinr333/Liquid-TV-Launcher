# Shared helpers for the Fire TV toolkit. Dot-source from every script.
$ErrorActionPreference = 'Stop'

$script:Root = Split-Path -Parent $PSScriptRoot
$ConfigPath = Join-Path $script:Root 'tv.conf.ps1'
if (-not (Test-Path -LiteralPath $ConfigPath)) { throw "Missing $ConfigPath" }
. $ConfigPath

$script:StateDir = Join-Path $script:Root 'state'
$script:DownloadDir = Join-Path $script:Root 'downloads'
$script:ToolsDir = Join-Path $script:Root 'tools'
$script:ListsDir = Join-Path $script:Root 'lists'
$script:AdbExe = Join-Path $script:ToolsDir 'platform-tools\adb.exe'
$script:Target = "$($TV_HOST):$($TV_PORT)"
$script:LogPath = Join-Path $script:StateDir 'actions.log'
$script:PhotoDir = $PhotosDir

foreach ($d in @($script:StateDir, $script:DownloadDir, $script:PhotoDir)) {
    if (-not (Test-Path -LiteralPath $d)) { New-Item -ItemType Directory -Path $d -Force | Out-Null }
}

function Add-Log {
    param([string]$Message)
    $line = "$(Get-Date -Format s)  $Message"
    Add-Content -LiteralPath $script:LogPath -Value $line -Encoding UTF8
}

function Show-Heading {
    param([string]$Text)
    Write-Host "`n=== $Text ===" -ForegroundColor Cyan
}

function Assert-TvConfigured {
    if ([string]::IsNullOrWhiteSpace($TV_HOST) -or $TV_HOST -eq '192.168.1.50') {
        throw "Edit tv.conf.ps1: set TV_HOST to your TV's real IP address (currently the placeholder $TV_HOST)."
    }
}

function Invoke-AdbRaw {
    param(
        [Parameter(Mandatory = $true)][string[]]$Command,
        [switch]$Quiet
    )
    if (-not (Test-Path -LiteralPath $script:AdbExe)) {
        throw "ADB is not installed yet. Run: powershell -ExecutionPolicy Bypass -File .\scripts\bootstrap-adb.ps1"
    }
    $output = & $script:AdbExe @Command 2>&1
    $code = $LASTEXITCODE
    $text = ($output | Out-String).Trim()
    if (-not $Quiet -and $text) { Write-Host $text }
    return [pscustomobject]@{ Code = $code; Text = $text }
}

function Connect-Tv {
    $r = Invoke-AdbRaw -Command @('connect', $script:Target) -Quiet
    if ($r.Text -match 'connected to|already connected') { return $true }
    return $false
}

function Invoke-Adb {
    param(
        [Parameter(Mandatory = $true)][string[]]$Command,
        [switch]$Quiet
    )
    Assert-TvConfigured
    $full = @('-s', $script:Target) + $Command
    $r = Invoke-AdbRaw -Command $full -Quiet
    if ($r.Code -ne 0 -or $r.Text -match 'device offline|device not found|no devices|connection refused|unable to connect|failed to connect') {
        # Fire OS Wi-Fi ADB drops often; one reconnect usually fixes it.
        Connect-Tv | Out-Null
        $r = Invoke-AdbRaw -Command $full -Quiet
    }
    if (-not $Quiet -and $r.Text) { Write-Host $r.Text }
    return $r
}

function Get-Prop {
    param([Parameter(Mandatory = $true)][string]$Name)
    $r = Invoke-Adb -Command @('shell', 'getprop', $Name) -Quiet
    if ($r.Code -eq 0) { return (($r.Text -split "`r?`n")[0]).Trim() }
    return ''
}

function Read-Lines {
    param([Parameter(Mandatory = $true)][string]$Path)
    if (-not (Test-Path -LiteralPath $Path)) { return @() }
    return @(Get-Content -LiteralPath $Path | Where-Object { $_.Trim() -ne '' })
}

function Set-Lines {
    param([Parameter(Mandatory = $true)][string]$Path, [string[]]$Lines)
    Set-Content -LiteralPath $Path -Value $Lines -Encoding UTF8
}

function Test-TvOnline {
    # True only when ADB reports our target serial in state "device".
    if (-not (Test-Path -LiteralPath $script:AdbExe)) { return $false }
    $devices = (& $script:AdbExe devices 2>$null | Out-String)
    return ($devices -match [regex]::Escape($script:Target) + '\s+device(\s|$)')
}
