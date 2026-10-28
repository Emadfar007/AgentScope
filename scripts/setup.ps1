param([switch]$SkipNodePackages)
$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$tools=Join-Path $root '.tools'
New-Item -ItemType Directory -Path $tools -Force | Out-Null
function Get-VerifiedDownload([string]$Url,[string]$Target,[string]$Hash,[string]$Algorithm='SHA256') {
    if(!(Test-Path -LiteralPath $Target)){Invoke-WebRequest -Uri $Url -OutFile $Target}
    if((Get-FileHash -LiteralPath $Target -Algorithm $Algorithm).Hash -ine $Hash){throw "Checksum mismatch for $Target"}
}
if(!(Test-Path -LiteralPath (Join-Path $tools 'jdk\bin\java.exe'))){
    $archive=Join-Path $tools 'jdk21.zip'
    Get-VerifiedDownload 'https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.12.1%2B1/OpenJDK21U-jdk_x64_windows_hotspot_21.0.12.1_1.zip' $archive 'f9d6e191ab098c0d416e7d588a24420a8621cd2f4720dab2459b8b7b2d2d8b4e'
    $extract=Join-Path $tools 'jdk-extract'
    Expand-Archive -LiteralPath $archive -DestinationPath $extract -Force
    $folder=Get-ChildItem -LiteralPath $extract -Directory | Select-Object -First 1
    $destination=[IO.Path]::GetFullPath((Join-Path $tools 'jdk'))
    if(!$folder.FullName.StartsWith($tools+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase) -or !$destination.StartsWith($tools+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)){throw 'Tool path outside project'}
    Move-Item -LiteralPath $folder.FullName -Destination $destination
}
if(!(Test-Path -LiteralPath (Join-Path $tools 'apache-maven-3.10.0\bin\mvn.cmd'))){
    $url='https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.10.0/apache-maven-3.10.0-bin.zip'
    $checksum=[string](Invoke-WebRequest -Uri ($url+'.sha512')).Content
    $archive=Join-Path $tools 'apache-maven-3.10.0-bin.zip'
    Get-VerifiedDownload $url $archive $checksum.Trim() 'SHA512'
    Expand-Archive -LiteralPath $archive -DestinationPath $tools -Force
}
if(!(Test-Path -LiteralPath (Join-Path $tools 'opa.exe'))){
    $release=Invoke-RestMethod 'https://api.github.com/repos/open-policy-agent/opa/releases/tags/v1.21.4'
    $binary=$release.assets | Where-Object name -EQ 'opa_windows_amd64.exe'
    $digest=$release.assets | Where-Object name -EQ 'opa_windows_amd64.exe.sha256'
    $raw=(Invoke-WebRequest -Uri $digest.browser_download_url).Content
    $text=if($raw -is [byte[]]){[Text.Encoding]::UTF8.GetString($raw)}else{[string]$raw}
    Get-VerifiedDownload $binary.browser_download_url (Join-Path $tools 'opa.exe') (($text.Trim() -split '\s+')[0])
}
if(!(Get-Command node -ErrorAction SilentlyContinue)){throw 'Install Node.js 22.12+ or 24+ from nodejs.org, then rerun this script.'}
if(!$SkipNodePackages){Push-Location (Join-Path $root 'web');try{& npm.cmd ci;if($LASTEXITCODE -ne 0){throw 'npm ci failed'}}finally{Pop-Location}}
Write-Host 'Local tools ready. PostgreSQL native binaries are resolved by Maven; no separate database installation is needed.'
& (Join-Path $root 'mvnw.cmd') -version
