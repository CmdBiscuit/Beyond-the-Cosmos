param([string]$Sheets)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:USERPROFILE '.mcreator\gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
if (-not (Test-Path (Join-Path $jdk 'bin\javac.exe'))) { $jdk = Join-Path $env:USERPROFILE '.gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
$classes = Join-Path $project 'build\gargantua-art'
New-Item -ItemType Directory -Force $classes | Out-Null
$world = Join-Path $project 'src\main\java\com\beyondthecosmos\world'
$global:LASTEXITCODE = 0
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $world 'GargantuaLandforms.java') (Join-Path $PSScriptRoot 'GargantuaPlanetsPainter.java')
if ($LASTEXITCODE -ne 0) { throw 'The Gargantua painter did not compile.' }
if (-not $Sheets) { $Sheets = Join-Path $project 'art' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' '-Xmx4g' -cp $classes GargantuaPlanetsPainter $project $Sheets
if ($LASTEXITCODE -ne 0) { throw 'The Gargantua painter failed.' }
exit 0
