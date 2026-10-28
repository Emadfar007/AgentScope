# Parse values as literal data; never execute a .env file.
$environmentRoot=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$environmentPath=Join-Path $environmentRoot '.env'
if(Test-Path -LiteralPath $environmentPath){
    foreach($line in Get-Content -LiteralPath $environmentPath){
        if($line -match '^\s*([A-Z][A-Z0-9_]*)\s*=\s*(.*?)\s*$'){
            $name=$Matches[1];$value=$Matches[2]
            if($name -notin @('OPENROUTER_API_KEY','OPENROUTER_MODEL','OPENROUTER_BASE_URL','AGENTSCOPE_PORT','OPA_URL')){continue}
            if($value.Length -ge 2 -and (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'")))){$value=$value.Substring(1,$value.Length-2)}
            [Environment]::SetEnvironmentVariable($name,$value,'Process')
        }
    }
}
