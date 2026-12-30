$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:USERPROFILE '.mcreator\gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
if (-not (Test-Path (Join-Path $jdk 'bin\javac.exe'))) { $jdk = Join-Path $env:USERPROFILE '.gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
$classes = Join-Path $project 'build\jupiter-moons-art'
New-Item -ItemType Directory -Force $classes | Out-Null
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $project 'src\main\java\com\beyondthecosmos\world\JupiterMoonLandforms.java') (Join-Path $PSScriptRoot 'JupiterMoonsTexturePainter.java')
if ($LASTEXITCODE -ne 0) { throw 'The moons painter did not compile.' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' '-Xmx4g' -cp $classes JupiterMoonsTexturePainter $project
if ($LASTEXITCODE -ne 0) { throw 'The moons painter failed.' }
exit 0
