param(
    [int]$Minutes = 10,
    [switch]$Uninstall,
    [switch]$Status
)

. (Join-Path $PSScriptRoot 'common.ps1')

Show-Heading 'Photo rotation schedule'

$name = 'FireTV Family Photo Rotation'
$existing = Get-ScheduledTask -TaskName $name -ErrorAction SilentlyContinue

if ($Status) {
    if ($existing) { $existing | Format-List TaskName, State, LastRunTime, NextRunTime }
    else { Write-Host 'No rotation task is registered.' -ForegroundColor Yellow }
    return
}

if ($Uninstall) {
    if ($existing) {
        Unregister-ScheduledTask -TaskName $name -Confirm:$false
        Add-Log 'Removed photo rotation scheduled task'
        Write-Host 'Rotation task removed.' -ForegroundColor Green
    } else {
        Write-Host 'No rotation task to remove.' -ForegroundColor Yellow
    }
    return
}

if ($Minutes -lt 1) { throw 'Minutes must be at least 1.' }

$scriptPath = Join-Path $PSScriptRoot 'photos.ps1'
$actionArgs = '-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "' + $scriptPath + '" -Rotate'
$action = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument $actionArgs
$trigger = New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) -RepetitionInterval (New-TimeSpan -Minutes $Minutes)
$settings = New-ScheduledTaskSettingsSet -ExecutionTimeLimit (New-TimeSpan -Minutes 5) -StartWhenAvailable -MultipleInstances IgnoreNew

try {
    Register-ScheduledTask -TaskName $name -Action $action -Trigger $trigger -Settings $settings -Force | Out-Null
    Write-Host "Registered '$name' to change the photo every $Minutes minutes." -ForegroundColor Green
    Add-Log "Registered photo rotation task every $Minutes minutes"
} catch {
    Write-Host "Could not register the task: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host 'Run this manually instead, or use Task Scheduler with this command:' -ForegroundColor Yellow
    Write-Host "powershell.exe $actionArgs"
    throw
}
Write-Host 'The task needs ADB debugging to be on when it runs (after a Xiaomi reboot, toggle ADB debugging off/on).' -ForegroundColor Yellow
