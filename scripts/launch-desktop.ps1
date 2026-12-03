$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))

try {
    $existingBuild = Test-Path -LiteralPath (Join-Path $projectRoot 'agentscope-app\target\agentscope-app-0.1.0-SNAPSHOT.jar')
    & (Join-Path $PSScriptRoot 'run-all.ps1') -SkipBuild:$existingBuild

    $dashboardUrl = 'http://127.0.0.1:5173/'
    $deadline = (Get-Date).AddSeconds(90)
    do {
        try {
            $response = Invoke-WebRequest -Uri $dashboardUrl -UseBasicParsing -TimeoutSec 2
            if ($response.StatusCode -eq 200) { break }
        } catch { }
        if ((Get-Date) -gt $deadline) {
            throw 'Dashboard did not become ready. Check .runtime\web.stderr.log.'
        }
        Start-Sleep -Milliseconds 500
    } while ($true)

    Start-Process $dashboardUrl
} catch {
    Write-Host "AgentScope could not start: $($_.Exception.Message)" -ForegroundColor Red
    Read-Host 'Press Enter to close'
    exit 1
}
