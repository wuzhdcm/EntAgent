$ErrorActionPreference = "Stop"

$scriptRoot = "C:\Users\13605\Desktop\ragent\scripts\local-services"
$wslScriptRoot = "/mnt/c/Users/13605/Desktop/ragent/scripts/local-services"

function Wait-WslHttp {
    param(
        [Parameter(Mandatory = $true)][string]$Url,
        [Parameter(Mandatory = $true)][int]$TimeoutSeconds,
        [Parameter(Mandatory = $true)][string]$ServiceName
    )

    for ($attempt = 1; $attempt -le $TimeoutSeconds; $attempt++) {
        $probe = & wsl -d Ubuntu -u root -- bash -lc `
            "if curl -sS -o /dev/null '$Url' 2>/dev/null; then echo READY; else echo WAIT; fi"
        if (($probe -join "") -match "READY") {
            Write-Host "$ServiceName is ready."
            return
        }
        Start-Sleep -Seconds 1
    }

    throw "$ServiceName did not become ready within $TimeoutSeconds seconds."
}

& wsl -d Ubuntu -u root -- bash "$wslScriptRoot/start-wsl-services.sh"
& wsl -d Ubuntu -u root -- bash "$wslScriptRoot/start-ragent-mcp.sh"
Wait-WslHttp -Url "http://127.0.0.1:9099/mcp" -TimeoutSeconds 30 -ServiceName "Ragent MCP Server"

& wsl -d Ubuntu -u root -- bash "$wslScriptRoot/start-ragent-backend.sh"
Wait-WslHttp -Url "http://127.0.0.1:9090/api/ragent/" -TimeoutSeconds 60 -ServiceName "Ragent backend"

& "$scriptRoot\stop-frontend.ps1"
Start-Process "C:\WINDOWS\System32\WindowsPowerShell\v1.0\powershell.exe" `
    -ArgumentList "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "$scriptRoot\start-frontend.ps1" `
    -WindowStyle Hidden

Write-Host "Ragent is starting at http://127.0.0.1:5173"
