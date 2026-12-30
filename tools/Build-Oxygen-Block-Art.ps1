param([string] $Look = 'a', [switch] $PreviewOnly)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:USERPROFILE '.gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
$classes = Join-Path $project 'build\oxygen-block-art'
New-Item -ItemType Directory -Force $classes | Out-Null
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $PSScriptRoot 'OxygenBlockTexturePainter.java')
if ($LASTEXITCODE -ne 0) { throw 'The oxygen block painter did not compile.' }
$mode = if ($PreviewOnly) { 'preview' } else { 'write' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes OxygenBlockTexturePainter $project $Look $mode
if ($LASTEXITCODE -ne 0) { throw 'The oxygen block painter failed.' }
exit 0
