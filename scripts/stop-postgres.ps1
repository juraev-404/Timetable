param([string]$PostgresBin = '')
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$dataDirectory = Join-Path $projectRoot '.local\postgres'
if (-not (Test-Path -LiteralPath (Join-Path $dataDirectory 'PG_VERSION'))) { throw 'Coursework cluster not found.' }
if (-not $PostgresBin) {
    $pgInstall = Get-ChildItem -LiteralPath "$env:ProgramFiles\PostgreSQL" -Directory | Sort-Object Name -Descending | Select-Object -First 1
    $PostgresBin = Join-Path $pgInstall.FullName 'bin'
}
& (Join-Path $PostgresBin 'pg_ctl.exe') -D $dataDirectory -m fast -w stop
if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL stop failed.' }
