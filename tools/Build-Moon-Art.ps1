$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:USERPROFILE '.mcreator\gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
$classes = Join-Path $project 'build\moon-art'
New-Item -ItemType Directory -Force $classes | Out-Null
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $project 'src\main\java\com\beyondthecosmos\world\MoonLandforms.java') (Join-Path $PSScriptRoot 'MoonTexturePainter.java')
if ($LASTEXITCODE -ne 0) { throw 'The Moon painter did not compile.' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes MoonTexturePainter $project
if ($LASTEXITCODE -ne 0) { throw 'The Moon painter failed.' }
