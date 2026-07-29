$ErrorActionPreference = "Stop"

$scriptRoot = "C:\Users\13605\Desktop\ragent\scripts\local-services"
$wslScriptRoot = "/mnt/c/Users/13605/Desktop/ragent/scripts/local-services"

& "$scriptRoot\stop-frontend.ps1"
& wsl -d Ubuntu -u root -- bash "$wslScriptRoot/stop-ragent-backend.sh"
& wsl -d Ubuntu -u root -- bash "$wslScriptRoot/stop-ragent-mcp.sh"
& wsl -d Ubuntu -u root -- bash "$wslScriptRoot/stop-wsl-services.sh"

Write-Host "All Ragent services stopped."
