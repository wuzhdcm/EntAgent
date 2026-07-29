$ErrorActionPreference = "Stop"

$wslAddress = $null
for ($attempt = 1; $attempt -le 10; $attempt++) {
    $wslAddressOutput = (& wsl -d Ubuntu -- hostname -I 2>$null) -join " "
    $match = [regex]::Match($wslAddressOutput, "(?<!\d)(?:\d{1,3}\.){3}\d{1,3}(?!\d)")
    if ($match.Success) {
        $wslAddress = $match.Value
        break
    }
    Start-Sleep -Seconds 1
}

if (-not $wslAddress) {
    throw "Unable to determine the Ubuntu WSL address."
}

$backendPort = if ($env:RAGENT_BACKEND_PORT) { $env:RAGENT_BACKEND_PORT } else { "9090" }
$env:RAGENT_BACKEND_URL = "http://${wslAddress}:$backendPort"
Write-Host "Ragent backend proxy: $env:RAGENT_BACKEND_URL"

Set-Location "C:\Users\13605\Desktop\ragent\frontend"
cmd /c npm run dev -- --host 127.0.0.1
