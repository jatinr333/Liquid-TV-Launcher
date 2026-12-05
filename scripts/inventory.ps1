. (Join-Path $PSScriptRoot 'common.ps1')

Show-Heading 'Package inventory'

$commands = [ordered]@{
    'packages-system.txt'   = 'pm list packages -s'
    'packages-user.txt'     = 'pm list packages -3'
    'packages-disabled.txt' = 'pm list packages -d'
    'packages-all.txt'      = 'pm list packages -u'
}

foreach ($name in $commands.Keys) {
    $parts = $commands[$name] -split ' '
    $r = Invoke-Adb -Command (@('shell') + $parts) -Quiet
    $path = Join-Path $script:StateDir $name
    $r.Text | Set-Content -LiteralPath $path -Encoding UTF8
    $count = @($r.Text -split "`r?`n" | Where-Object { $_ -match '^package:' }).Count
    Write-Host ("{0,-26} {1,4} packages" -f $name, $count)
}

$third = Read-Lines (Join-Path $script:StateDir 'packages-user.txt')
if ($third -match [regex]::Escape($LauncherPackage)) {
    Write-Host "`nHomestead is installed." -ForegroundColor Green
} else {
    Write-Host "`nHomestead is not installed yet (run install-launcher.ps1)." -ForegroundColor Yellow
}
Add-Log 'Saved package inventory to state\'
