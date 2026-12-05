$ErrorActionPreference = "Stop"

$credentialsPathFile = Join-Path $env:LOCALAPPDATA "SmartLib\credentials-path.txt"
$credentialsPath = $env:GOOGLE_APPLICATION_CREDENTIALS
if (-not $credentialsPath -and (Test-Path -LiteralPath $credentialsPathFile -PathType Leaf)) {
    $credentialsPath = Get-Content -LiteralPath $credentialsPathFile -First 1
}

while (-not $credentialsPath -or -not (Test-Path -LiteralPath $credentialsPath -PathType Leaf)) {
    $credentialsPath = (Read-Host "Nhap duong dan file service account JSON").Trim().Trim('"')
}

New-Item -ItemType Directory -Path (Split-Path -Parent $credentialsPathFile) -Force | Out-Null
Set-Content -LiteralPath $credentialsPathFile -Value $credentialsPath
$env:GOOGLE_APPLICATION_CREDENTIALS = $credentialsPath
$env:GOOGLE_CLOUD_PROJECT = "smartlib-bookhub"

if (-not (Get-Command npm.cmd -ErrorAction SilentlyContinue)) {
    throw "Khong tim thay npm. Cai Node.js 22 va chay lai."
}
if (-not (Test-Path -LiteralPath (Join-Path $PSScriptRoot "firebase\functions\node_modules") -PathType Container) -or
    -not (Test-Path -LiteralPath (Join-Path $PSScriptRoot "web-admin\SmartLib\node_modules") -PathType Container)) {
    throw "Thieu dependencies. Chay npm.cmd run setup truoc."
}

if (Get-Command adb -ErrorAction SilentlyContinue) {
    $devices = @(adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '^\S+\s+device\s*$' })
    foreach ($device in $devices) {
        $serial = ($device -split '\s+')[0]
        & adb -s $serial reverse tcp:4174 tcp:4174
        if ($LASTEXITCODE -ne 0) {
            Write-Warning "Khong the cau hinh ADB cho $serial."
        }
    }
    if ($devices.Count -eq 0) {
        Write-Warning "Khong co thiet bi ADB. Ket noi thiet bi va chay lai script."
    }
} else {
    Write-Warning "Khong tim thay adb. Them platform-tools vao PATH va chay lai script."
}

if (Get-NetTCPConnection -LocalPort 4174 -State Listen -ErrorAction SilentlyContinue) {
    Write-Warning "Cong 4174 da duoc su dung. Kiem tra do la backend SmartLib."
} else {
    Start-Process powershell.exe -WorkingDirectory $PSScriptRoot -ArgumentList '-NoExit', '-Command', 'npm.cmd run backend'
    Write-Host "Da mo cua so backend."
}

if (Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue) {
    Write-Warning "Cong 5173 da duoc su dung. Kiem tra do la web SmartLib."
} else {
    Start-Process powershell.exe -WorkingDirectory $PSScriptRoot -ArgumentList '-NoExit', '-Command', 'npm.cmd run web'
    Write-Host "Da mo cua so web."
}

$ready = $false
for ($attempt = 0; $attempt -lt 20; $attempt++) {
    if (Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue) {
        $ready = $true
        break
    }
    Start-Sleep -Milliseconds 500
}
if ($ready) {
    Start-Process "http://127.0.0.1:5173/"
    Write-Host "Web: http://127.0.0.1:5173/"
} else {
    Write-Warning "Web chua san sang. Kiem tra cua so web."
}
Write-Host "Dong cac cua so backend va web de dung cac tien trinh vua mo."
