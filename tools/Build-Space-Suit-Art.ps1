param([string] $Look = 'a', [switch] $PreviewOnly, [switch] $Float)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:USERPROFILE '.gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
$classes = Join-Path $project 'build\space-suit-art'
New-Item -ItemType Directory -Force $classes | Out-Null
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $PSScriptRoot 'SpaceSuitTexturePainter.java') (Join-Path $project 'src\main\java\com\beyondthecosmos\suit\SuitShape.java') (Join-Path $project 'src\main\java\com\beyondthecosmos\suit\FloatPose.java')
if ($LASTEXITCODE -ne 0) { throw 'The space suit painter did not compile.' }
$mode = if ($Float) { 'float' } elseif ($PreviewOnly) { 'preview' } else { 'write' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes SpaceSuitTexturePainter $project $Look $mode
if ($LASTEXITCODE -ne 0) { throw 'The space suit painter failed.' }
exit 0
