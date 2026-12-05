param(
    [string]$Set = '',
    [switch]$Rotate,
    [switch]$List
)

. (Join-Path $PSScriptRoot 'common.ps1')

Show-Heading 'Family photos -> launcher background'

$photos = @(Get-ChildItem -LiteralPath $script:PhotoDir -File |
    Where-Object { $_.Extension -in @('.jpg', '.jpeg', '.png') } |
    Sort-Object Name)

if ($List) {
    if ($photos.Count -eq 0) {
        Write-Host 'No photos found. Copy JPG/PNG files into the photos\ folder.' -ForegroundColor Yellow
    } else {
        Write-Host "Found $($photos.Count) photo(s) in $($script:PhotoDir):"
        for ($i = 0; $i -lt $photos.Count; $i++) { Write-Host ("  [{0}] {1}" -f $i, $photos[$i].Name) }
    }
    return
}

if ($photos.Count -eq 0) {
    throw "No JPG/PNG photos in $($script:PhotoDir). Copy some family photos there first."
}

$indexFile = Join-Path $script:StateDir 'photo-index.txt'
$idx = 0
if (Test-Path -LiteralPath $indexFile) {
    $raw = (Get-Content -LiteralPath $indexFile -Raw).Trim()
    if ($raw -match '^\d+$') { $idx = [int]$raw % $photos.Count }
}

if ($Set) {
    $chosen = if (Test-Path -LiteralPath $Set) { Get-Item -LiteralPath $Set } else { Get-Item -LiteralPath (Join-Path $script:PhotoDir $Set) }
    for ($i = 0; $i -lt $photos.Count; $i++) { if ($photos[$i].FullName -eq $chosen.FullName) { $idx = $i; break } }
} elseif ($Rotate) {
    $idx = ($idx + 1) % $photos.Count
} else {
    $idx = $idx % $photos.Count
}

$photo = $photos[$idx]
$next = ($idx + 1) % $photos.Count
$next | Set-Content -LiteralPath $indexFile -Encoding UTF8

# Copy to an ASCII filename inside state\. Homestead's own on-TV picker is picky
# about filenames; our direct content-provider route is not, but keep it simple.
$ext = $photo.Extension.ToLowerInvariant()
$staged = Join-Path $script:StateDir "family-photo$ext"
Copy-Item -LiteralPath $photo.FullName -Destination $staged -Force
$remote = "/sdcard/Download/family-photo$ext"

Write-Host "Sending: $($photo.FullName)"
$push = Invoke-Adb -Command @('push', $staged, $remote) -Quiet
if ($push.Code -ne 0) { throw "adb push failed: $($push.Text)" }

# The redirection happens on the TV, as Homestead requires (piping from Windows
# damages the file).
$cmd = "content write --uri content://com.homestead.launcher.background/photo < $remote"
$write = Invoke-Adb -Command @('shell', $cmd) -Quiet
if ($write.Code -ne 0 -or $write.Text -match 'Error|Exception|failed') {
    throw "Sending the photo to Homestead failed: $($write.Text)"
}

"$(Get-Date -Format s)  $($photo.Name)" | Set-Content -LiteralPath (Join-Path $script:StateDir 'current-photo.txt') -Encoding UTF8
Add-Log "Sent background photo: $($photo.Name)"
Write-Host "Done. Background photo: $($photo.Name)" -ForegroundColor Green
Write-Host 'On the TV, open Homestead > Settings > Background > Photo once to make it the background.' -ForegroundColor Yellow
