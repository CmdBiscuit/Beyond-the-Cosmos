$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$gradleJdk = Join-Path $env:USERPROFILE '.gradle\jdks\eclipse_adoptium-21-amd64-windows.2'
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } elseif (Test-Path (Join-Path $gradleJdk 'bin\java.exe')) { Join-Path $gradleJdk 'bin\java.exe' } else { 'java' }
& $java '-Djava.awt.headless=true' (Join-Path $PSScriptRoot 'JupiterTexturePainter.java') $project
if ($LASTEXITCODE -ne 0) { throw 'The Jupiter painter failed.' }
