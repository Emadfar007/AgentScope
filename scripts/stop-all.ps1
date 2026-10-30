$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$pidFile=Join-Path $root '.runtime\processes.json'
if(!(Test-Path -LiteralPath $pidFile)){Write-Host 'No recorded AgentScope processes.';return}
$records=@(Get-Content -LiteralPath $pidFile -Raw | ConvertFrom-Json) | Where-Object { $null -ne $_ }
. (Join-Path $PSScriptRoot 'env.ps1')
$appPort=if($env:AGENTSCOPE_PORT){[int]$env:AGENTSCOPE_PORT}else{8080}
if($records | Where-Object name -EQ 'app'){
    try {
        $auth=Invoke-RestMethod -Uri "http://127.0.0.1:$appPort/api/auth" -SessionVariable shutdownSession
        $headers=@{};$headers[$auth.csrfHeader]=$auth.csrfToken
        Invoke-WebRequest -Uri "http://127.0.0.1:$appPort/api/login" -UseBasicParsing -Method Post -Body @{username='emad';password='agentscope-local'} -Headers $headers -WebSession $shutdownSession | Out-Null
        $auth=Invoke-RestMethod -Uri "http://127.0.0.1:$appPort/api/auth" -WebSession $shutdownSession
        $headers=@{};$headers[$auth.csrfHeader]=$auth.csrfToken
        Invoke-WebRequest -Uri "http://127.0.0.1:$appPort/api/system/shutdown" -UseBasicParsing -Method Post -Headers $headers -WebSession $shutdownSession | Out-Null
        $appRecord=$records | Where-Object name -EQ 'app' | Select-Object -Last 1
        Wait-Process -Id $appRecord.pid -Timeout 55 -ErrorAction SilentlyContinue
    } catch {Write-Warning 'Graceful app shutdown unavailable; checking recorded process identities before stopping.'}
}
foreach($record in ($records | Sort-Object @{Expression={switch($_.name){'web'{0}'app'{1}'opa'{2}}}})){
    $process=Get-Process -Id $record.pid -ErrorAction SilentlyContinue
    if(!$process){continue}
    $recordStart=if($record.started -is [DateTime]){$record.started.ToUniversalTime()}else{[DateTime]::Parse([string]$record.started,[Globalization.CultureInfo]::InvariantCulture,[Globalization.DateTimeStyles]::RoundtripKind).ToUniversalTime()}
    if($process.StartTime.ToUniversalTime().Ticks -ne $recordStart.Ticks){Write-Warning "Skipping reused PID $($record.pid)";continue}
    if($record.name -eq 'web') { & taskkill.exe /PID $process.Id /T /F | Out-Null }
    else {Stop-Process -Id $process.Id}
}
# Keep all database and audit data. No project files are removed.
'[]' | Set-Content -LiteralPath $pidFile
Write-Host 'Stopped recorded AgentScope processes. Local data retained.'
