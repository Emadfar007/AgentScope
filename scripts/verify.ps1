$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
Push-Location $root
try {
    & .\mvnw.cmd verify
    if($LASTEXITCODE -ne 0){throw 'Java verification failed'}
    & .\.tools\opa.exe test policies\ -v
    if($LASTEXITCODE -ne 0){throw 'Policy verification failed'}
    Push-Location web
    try {& npm.cmd run build;if($LASTEXITCODE -ne 0){throw 'Frontend build failed'}}finally{Pop-Location}
} finally {Pop-Location}
