param([switch]$SkipBuild)
$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
. (Join-Path $PSScriptRoot 'env.ps1')
$runtime=Join-Path $root '.runtime'
New-Item -ItemType Directory -Path $runtime -Force | Out-Null
if(!(Test-Path -LiteralPath (Join-Path $root '.tools\jdk\bin\java.exe')) -or !(Test-Path -LiteralPath (Join-Path $root '.tools\opa.exe'))){& (Join-Path $PSScriptRoot 'setup.ps1')}
Push-Location $root
try {
    $appPort=if($env:AGENTSCOPE_PORT){[int]$env:AGENTSCOPE_PORT}else{8080}
    if(!$SkipBuild -and (Get-NetTCPConnection -State Listen -LocalPort $appPort -ErrorAction SilentlyContinue)){
        try {$existing=Invoke-RestMethod -Uri "http://127.0.0.1:$appPort/api/auth" -TimeoutSec 2}catch{throw "Port $appPort is occupied by another process."}
        if(!$existing.csrfToken){throw "Port $appPort is occupied by another application."}
        Write-Host 'AgentScope is already running. Stop it before rebuilding source changes.'
        $SkipBuild=$true
    }
    if(!$SkipBuild){
        & .\mvnw.cmd -q package -DskipTests
        if($LASTEXITCODE -ne 0){throw 'Java build failed'}
        Push-Location web;try{& npm.cmd run build;if($LASTEXITCODE -ne 0){throw 'Frontend build failed'}}finally{Pop-Location}
    }
    $records=@()
    $opaPort=Get-NetTCPConnection -State Listen -LocalPort 8181 -ErrorAction SilentlyContinue
    if(!$opaPort){
        $process=Start-Process -FilePath (Join-Path $root '.tools\opa.exe') -ArgumentList @('run','--server','--addr=127.0.0.1:8181','policies') -WorkingDirectory $root -WindowStyle Hidden -RedirectStandardOutput (Join-Path $runtime 'opa.stdout.log') -RedirectStandardError (Join-Path $runtime 'opa.stderr.log') -PassThru
        $records+=@{name='opa';pid=$process.Id;started=$process.StartTime.ToUniversalTime().ToString('o')}
    }
    if(!(Get-NetTCPConnection -State Listen -LocalPort $appPort -ErrorAction SilentlyContinue)){
        $process=Start-Process -FilePath (Join-Path $root '.tools\jdk\bin\java.exe') -ArgumentList @('-jar','agentscope-app\target\agentscope-app-0.1.0-SNAPSHOT.jar') -WorkingDirectory $root -WindowStyle Hidden -RedirectStandardOutput (Join-Path $runtime 'app.stdout.log') -RedirectStandardError (Join-Path $runtime 'app.stderr.log') -PassThru
        $records+=@{name='app';pid=$process.Id;started=$process.StartTime.ToUniversalTime().ToString('o')}
    }
    $pidFile=Join-Path $runtime 'processes.json'
    $previous=if(Test-Path -LiteralPath $pidFile){@(Get-Content -LiteralPath $pidFile -Raw | ConvertFrom-Json)}else{@()}
    @($previous)+@($records) | Where-Object { $null -ne $_ } | ConvertTo-Json | Set-Content -LiteralPath $pidFile
    $deadline=(Get-Date).AddSeconds(90)
    do {
        try {$response=Invoke-WebRequest -Uri "http://127.0.0.1:$appPort/api/auth" -UseBasicParsing -TimeoutSec 2;if($response.StatusCode -eq 200){break}}catch{Start-Sleep -Milliseconds 400}
        if((Get-Date) -gt $deadline){throw 'Backend did not become ready. Inspect .runtime/app.stdout.log and app.stderr.log.'}
    } while($true)
    if(!(Get-NetTCPConnection -State Listen -LocalPort 5173 -ErrorAction SilentlyContinue)){
        $env:AGENTSCOPE_API_URL="http://127.0.0.1:$appPort"
        $npm=(Get-Command npm.cmd -ErrorAction Stop).Source
        $process=Start-Process -FilePath $env:ComSpec -ArgumentList @('/d','/c',('""'+$npm+'" run dev -- --host 127.0.0.1 --port 5173 --strictPort"')) -WorkingDirectory (Join-Path $root 'web') -WindowStyle Hidden -RedirectStandardOutput (Join-Path $runtime 'web.stdout.log') -RedirectStandardError (Join-Path $runtime 'web.stderr.log') -PassThru
        $records+=@{name='web';pid=$process.Id;started=$process.StartTime.ToUniversalTime().ToString('o')}
    }
    $records=$records | Where-Object name -EQ 'web'
    $previous=if(Test-Path -LiteralPath $pidFile){@(Get-Content -LiteralPath $pidFile -Raw | ConvertFrom-Json)}else{@()}
    @($previous)+@($records) | Where-Object { $null -ne $_ } | ConvertTo-Json | Set-Content -LiteralPath $pidFile
    Write-Host "AgentScope: http://127.0.0.1:5173 | API: http://127.0.0.1:$appPort"
    Write-Host 'Local users: emad or reviewer | password: agentscope-local'
} finally {Pop-Location}
