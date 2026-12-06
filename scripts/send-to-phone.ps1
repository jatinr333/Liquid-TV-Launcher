param(
    [string]$File = 'C:\Users\Admin\Desktop\TV-Settings.apk',
    [string]$TargetIp = '192.168.1.6',
    [int]$Port = 53317
)
$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $File)) { throw "File not found: $File" }
$fileItem = Get-Item -LiteralPath $File
$senderId = [guid]::NewGuid().ToString()
$fileId = [guid]::NewGuid().ToString()
$fpBytes = [System.Security.Cryptography.SHA256]::Create().ComputeHash(
    [System.Text.Encoding]::UTF8.GetBytes([guid]::NewGuid().ToString()))
$fingerprint = ($fpBytes | ForEach-Object { $_.ToString('x2') }) -join ''

$body = @{
    info = @{
        alias       = 'Windows PC'
        version     = '2.0'
        deviceModel = 'Windows'
        deviceType  = 'desktop'
        fingerprint = $fingerprint
        port        = $Port
        protocol    = 'https'
        download    = $false
    }
    files = @{
        $fileId = @{
            id       = $fileId
            fileName = $fileItem.Name
            size     = $fileItem.Length
            fileType = 'application/vnd.android.package-archive'
            preview  = $null
        }
    }
} | ConvertTo-Json -Depth 6

$bodyFile = Join-Path $env:TEMP 'localsend-body.json'
$body | Set-Content -LiteralPath $bodyFile -Encoding UTF8

Write-Host "Requesting session from $TargetIp (accept on the phone)..."
$prepareUrl = "https://${TargetIp}:$Port/api/localsend/v2/prepare-upload?senderId=$senderId"
$resp = & curl.exe -k -s --max-time 180 -X POST -H 'Content-Type: application/json' --data-binary "@$bodyFile" $prepareUrl
Write-Host "prepare-upload response: $resp"
$session = $resp | ConvertFrom-Json
$token = $session.files.$fileId
if (-not $session.sessionId -or -not $token) { throw "No session/token in response (was it accepted on the phone?)." }

Write-Host 'Uploading file...'
$uploadUrl = "https://${TargetIp}:$Port/api/localsend/v2/upload?sessionId=$($session.sessionId)&fileId=$fileId&token=$token"
$out = & curl.exe -k -s --max-time 180 -X PUT -H 'Content-Type: application/vnd.android.package-archive' --data-binary "@$File" -w "`nHTTP %{http_code}" $uploadUrl
Write-Host "upload result: $out"
Write-Host 'DONE - file sent to phone.'
