$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:USERPROFILE '.mcreator\gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
if (-not (Test-Path (Join-Path $jdk 'bin\javac.exe'))) { $jdk = Join-Path $env:USERPROFILE '.gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
$classes = Join-Path $project 'build\icy-moons-art'
New-Item -ItemType Directory -Force $classes | Out-Null
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $project 'src\main\java\com\beyondthecosmos\world\IcyMoonLandforms.java') (Join-Path $PSScriptRoot 'IcyMoonsTexturePainter.java')
if ($LASTEXITCODE -ne 0) { throw 'The icy moons painter did not compile.' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes IcyMoonsTexturePainter $project
if ($LASTEXITCODE -ne 0) { throw 'The icy moons painter failed.' }
