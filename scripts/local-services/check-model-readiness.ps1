param(
    [string]$OllamaUrl = "http://127.0.0.1:11434",
    [switch]$Strict
)

$ErrorActionPreference = "Stop"

function Test-EnvironmentVariable {
    param([Parameter(Mandatory = $true)][string]$Name)

    foreach ($scope in @("Process", "User", "Machine")) {
        $value = [Environment]::GetEnvironmentVariable($Name, $scope)
        if (-not [string]::IsNullOrWhiteSpace($value)) {
            return $true
        }
    }
    return $false
}

$keyStatus = [ordered]@{
    BAILIAN_API_KEY    = Test-EnvironmentVariable "BAILIAN_API_KEY"
    SILICONFLOW_API_KEY = Test-EnvironmentVariable "SILICONFLOW_API_KEY"
    AIHUBMIX_API_KEY    = Test-EnvironmentVariable "AIHUBMIX_API_KEY"
}

$ollamaReachable = $false
$ollamaModels = @()
try {
    $tags = Invoke-RestMethod -Uri "$OllamaUrl/api/tags" -TimeoutSec 5
    $ollamaReachable = $true
    $ollamaModels = @($tags.models | ForEach-Object { $_.name })
} catch {
    $ollamaReachable = $false
}

$localChatModel = "qwen3:8b-fp16"
$localEmbeddingModel = "qwen3-embedding:8b-fp16"
$localChatReady = $ollamaModels -contains $localChatModel
$localEmbeddingReady = $ollamaModels -contains $localEmbeddingModel
$remoteChatReady = $keyStatus.BAILIAN_API_KEY -or $keyStatus.SILICONFLOW_API_KEY -or $keyStatus.AIHUBMIX_API_KEY
$remoteEmbeddingReady = $keyStatus.SILICONFLOW_API_KEY -or $keyStatus.AIHUBMIX_API_KEY
$chatReady = $remoteChatReady -or $localChatReady
$embeddingReady = $remoteEmbeddingReady -or $localEmbeddingReady
$rerankMode = if ($keyStatus.BAILIAN_API_KEY) { "Bailian" } else { "Noop fallback" }
$overallReady = $chatReady -and $embeddingReady

Write-Output "Ragent model readiness"
foreach ($entry in $keyStatus.GetEnumerator()) {
    Write-Output ("{0}: configured={1}" -f $entry.Key, $entry.Value)
}
Write-Output "Ollama: reachable=$ollamaReachable"
Write-Output "Ollama chat model ($localChatModel): installed=$localChatReady"
Write-Output "Ollama embedding model ($localEmbeddingModel): installed=$localEmbeddingReady"
Write-Output "Chat: ready=$chatReady"
Write-Output "Embedding: ready=$embeddingReady"
Write-Output "Rerank: mode=$rerankMode"
Write-Output "Overall: ready=$overallReady"

if ($Strict -and -not $overallReady) {
    exit 1
}
