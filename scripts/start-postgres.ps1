param([int]$Port = 55439, [string]$PostgresBin = '')
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if (-not $PostgresBin) {
    $pgInstall = Get-ChildItem -LiteralPath "$env:ProgramFiles\PostgreSQL" -Directory | Sort-Object Name -Descending | Select-Object -First 1
    if (-not $pgInstall) { throw 'PostgreSQL is not installed. Use the demo profile or install PostgreSQL.' }
    $PostgresBin = Join-Path $pgInstall.FullName 'bin'
}
$localDirectory = Join-Path $projectRoot '.local'
$dataDirectory = Join-Path $localDirectory 'postgres'
New-Item -ItemType Directory -Force -Path $localDirectory | Out-Null
if (-not (Test-Path -LiteralPath (Join-Path $dataDirectory 'PG_VERSION'))) {
    & (Join-Path $PostgresBin 'initdb.exe') -D $dataDirectory -U school -A trust --encoding=UTF8 --locale=C
    if ($LASTEXITCODE -ne 0) { throw 'initdb failed.' }
}
& (Join-Path $PostgresBin 'pg_ctl.exe') -D $dataDirectory status *> $null
if ($LASTEXITCODE -ne 0) {
    # A separate, local-only coursework cluster. Does not modify installed PostgreSQL services.
    $pgArguments = @('-D', ('"' + $dataDirectory + '"'), '-l', ('"' + (Join-Path $localDirectory 'postgres.log') + '"'), '-o', ('"-h 127.0.0.1 -p ' + $Port + '"'), '-w', 'start')
    $pgProcess = Start-Process -FilePath (Join-Path $PostgresBin 'pg_ctl.exe') -ArgumentList $pgArguments -WindowStyle Hidden -PassThru
    # Wait for pg_ctl itself, not the long-running server it has started.
    $pgProcess.WaitForExit()
    if ($pgProcess.ExitCode -ne 0) { throw 'PostgreSQL startup failed. See .local/postgres.log.' }
}
foreach ($database in @('school_schedule', 'school_schedule_test')) {
    $exists = & (Join-Path $PostgresBin 'psql.exe') -h 127.0.0.1 -p $Port -U school -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname='$database'"
    if ($LASTEXITCODE -ne 0) { throw 'Could not connect to coursework PostgreSQL.' }
    if ($exists -ne '1') {
        & (Join-Path $PostgresBin 'createdb.exe') -h 127.0.0.1 -p $Port -U school $database
        if ($LASTEXITCODE -ne 0) { throw 'Database creation failed.' }
    }
}
Write-Host "Coursework PostgreSQL: 127.0.0.1:$Port (user: school)"
