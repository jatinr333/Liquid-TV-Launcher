# Generates PNG launcher icons (all densities + adaptive foreground) and a
# 320x180 (2x) Leanback banner for Liquid TV Launcher. Run before custom-launcher\build.ps1.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$res = Join-Path $root 'custom-launcher\res'

function RoundedRectPath([float]$x, [float]$y, [float]$w, [float]$h, [float]$r) {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = 2 * $r
    $p.AddArc($x, $y, $d, $d, 180, 90)
    $p.AddArc($x + $w - $d, $y, $d, $d, 270, 90)
    $p.AddArc($x + $w - $d, $y + $h - $d, $d, $d, 0, 90)
    $p.AddArc($x, $y + $h - $d, $d, $d, 90, 90)
    $p.CloseFigure()
    return $p
}

function Save-Icon([int]$Size, [string]$Path, [bool]$Adaptive) {
    $bmp = New-Object System.Drawing.Bitmap $Size, $Size
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    if (-not $Adaptive) {
        $rect = New-Object System.Drawing.Rectangle 0, 0, $Size, $Size
        $brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush `
            ([System.Drawing.Point]::new(0, 0)), ([System.Drawing.Point]::new($Size, $Size)), `
            ([System.Drawing.ColorTranslator]::FromHtml('#123A6B')), `
            ([System.Drawing.ColorTranslator]::FromHtml('#04070F'))
        $g.FillRectangle($brush, $rect)
        $brush.Dispose()
    }
    $tw = $Size * 0.62
    $th = $Size * 0.42
    $tx = ($Size - $tw) / 2
    $ty = ($Size - $th) / 2
    $tvPath = RoundedRectPath $tx $ty $tw $th ($Size * 0.07)
    $white = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::White)
    $g.FillPath($white, $tvPath)
    $tvPath.Dispose()
    $cx = $Size / 2
    $cy = $Size / 2
    $pts = @(
        [System.Drawing.PointF]::new($cx - $Size * 0.10, $cy - $Size * 0.10),
        [System.Drawing.PointF]::new($cx + $Size * 0.14, $cy),
        [System.Drawing.PointF]::new($cx - $Size * 0.10, $cy + $Size * 0.10)
    )
    $dark = New-Object System.Drawing.SolidBrush ([System.Drawing.ColorTranslator]::FromHtml('#0A1A33'))
    $g.FillPolygon($dark, $pts)
    $white.Dispose()
    $dark.Dispose()
    $g.Dispose()
    $dir = Split-Path -Parent $Path
    if (-not (Test-Path -LiteralPath $dir)) { New-Item -ItemType Directory -Path $dir -Force | Out-Null }
    $bmp.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Host "  $Path"
}

Write-Host 'Legacy/launcher icons (all densities):'
foreach ($pair in @(@('mdpi', 48), @('hdpi', 72), @('xhdpi', 96), @('xxhdpi', 144), @('xxxhdpi', 192))) {
    $name = $pair[0]
    $size = [int]$pair[1]
    Save-Icon $size (Join-Path $res "mipmap-$name\ic_launcher.png") $false
    Save-Icon $size (Join-Path $res "mipmap-$name\ic_launcher_round.png") $false
}

Write-Host 'Adaptive foreground (432px, transparent):'
Save-Icon 432 (Join-Path $res 'drawable-nodpi\ic_launcher_foreground.png') $true

Write-Host 'Leanback banner (640x360):'
$bmp = New-Object System.Drawing.Bitmap 640, 360
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$rect = New-Object System.Drawing.Rectangle 0, 0, 640, 360
$brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush `
    ([System.Drawing.Point]::new(0, 0)), ([System.Drawing.Point]::new(640, 360)), `
    ([System.Drawing.ColorTranslator]::FromHtml('#123A6B')), `
    ([System.Drawing.ColorTranslator]::FromHtml('#04070F'))
$g.FillRectangle($brush, $rect)
$brush.Dispose()
$tvPath = RoundedRectPath 56 100 180 122 20
$white = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::White)
$g.FillPath($white, $tvPath)
$tvPath.Dispose()
$dark = New-Object System.Drawing.SolidBrush ([System.Drawing.ColorTranslator]::FromHtml('#0A1A33'))
$tri = @(
    [System.Drawing.PointF]::new(128, 128),
    [System.Drawing.PointF]::new(178, 161),
    [System.Drawing.PointF]::new(128, 194)
)
$g.FillPolygon($dark, $tri)
$dark.Dispose()
$titleFont = New-Object System.Drawing.Font 'Segoe UI', 88, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
$g.DrawString('Liquid TV', $titleFont, $white, 262, 88)
$subFont = New-Object System.Drawing.Font 'Segoe UI', 30, ([System.Drawing.FontStyle]::Regular), ([System.Drawing.GraphicsUnit]::Pixel)
$subBrush = New-Object System.Drawing.SolidBrush ([System.Drawing.ColorTranslator]::FromHtml('#8FC1FF'))
$g.DrawString('FAMILY PHOTO LAUNCHER', $subFont, $subBrush, 268, 208)
$subBrush.Dispose()
$white.Dispose()
$titleFont.Dispose()
$subFont.Dispose()
$g.Dispose()
$bannerPath = Join-Path $res 'drawable-nodpi\banner.png'
$bmp.Save($bannerPath, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Host "  $bannerPath"
Write-Host 'Icons generated.'
