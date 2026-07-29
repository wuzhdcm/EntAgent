$ErrorActionPreference = "Stop"

$listenerLines = cmd /c "netstat -ano | findstr LISTENING | findstr :5173"
foreach ($line in $listenerLines) {
    if ($line -match "\s+(\d+)\s*$") {
        Stop-Process -Id ([int]$matches[1]) -Force -ErrorAction SilentlyContinue
    }
}

Write-Host "Ragent frontend stopped."
