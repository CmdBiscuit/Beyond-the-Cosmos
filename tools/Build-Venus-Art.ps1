$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:USERPROFILE '.mcreator\gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
$classes = Join-Path $project 'build\venus-art'
New-Item -ItemType Directory -Force $classes | Out-Null
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $project 'src\main\java\com\beyondthecosmos\world\VenusLandforms.java') (Join-Path $PSScriptRoot 'VenusTexturePainter.java')
if ($LASTEXITCODE -ne 0) { throw 'The Venus painter did not compile.' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes VenusTexturePainter $project
if ($LASTEXITCODE -ne 0) { throw 'The Venus painter failed.' }
