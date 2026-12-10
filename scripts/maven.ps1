# Project-local Maven launcher. The first run downloads a pinned official distribution.
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
$projectRoot = Split-Path -Parent $PSScriptRoot
$mavenVersion = '3.9.15'
$mavenHome = Join-Path $projectRoot ".tools\apache-maven-$mavenVersion"
$expectedHash = '251C676EB88684D6DD86C666817979D256A335C31AD34AB0E1DF17EECA1CD504A6C890E906A46D04E51CC7A4FB02F33A75971EF750558034E0A81C257BE02267'
if (-not (Test-Path -LiteralPath (Join-Path $mavenHome 'bin\mvn.cmd'))) {
    $toolsDirectory = Join-Path $projectRoot '.tools'
    New-Item -ItemType Directory -Force -Path $toolsDirectory | Out-Null
    $archive = Join-Path $toolsDirectory 'maven.zip'
    Invoke-WebRequest -UseBasicParsing -Uri "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/$mavenVersion/apache-maven-$mavenVersion-bin.zip" -OutFile $archive
    if ((Get-FileHash -LiteralPath $archive -Algorithm SHA512).Hash -ne $expectedHash) { throw 'Maven archive checksum mismatch.' }
    Expand-Archive -LiteralPath $archive -DestinationPath $toolsDirectory -Force
}
Push-Location $projectRoot
try {
    & (Join-Path $mavenHome 'bin\mvn.cmd') "-Dmaven.repo.local=$env:USERPROFILE\.m2\repository" @args
    $mavenExitCode = $LASTEXITCODE
} finally { Pop-Location }
exit $mavenExitCode
