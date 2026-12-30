$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Eclipse Adoptium\jdk-25.0.4.101-hotspot' }
$classes = Join-Path $project 'build\ores-art'
New-Item -ItemType Directory -Force $classes | Out-Null
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $PSScriptRoot 'OresTexturePainter.java') (Join-Path $PSScriptRoot 'EngineModelMaker.java')
if ($LASTEXITCODE -ne 0) { throw 'The ores painter did not compile.' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes OresTexturePainter $project
if ($LASTEXITCODE -ne 0) { throw 'The ores painter failed.' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes EngineModelMaker $project
if ($LASTEXITCODE -ne 0) { throw 'The engine model maker failed.' }
& (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $PSScriptRoot 'LandingStrutArt.java')
if ($LASTEXITCODE -ne 0) { throw 'The landing legs art did not compile.' }
& (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes LandingStrutArt $project
if ($LASTEXITCODE -ne 0) { throw 'The landing legs art failed.' }
$client = Join-Path $env:USERPROFILE '.gradle\caches\neoformruntime\artifacts\minecraft_1.21.1_client.jar'
if (Test-Path $client) {
    & (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $project 'src\main\java\com\beyondthecosmos\ores\Missions.java') (Join-Path $PSScriptRoot 'MissionPreview.java')
    if ($LASTEXITCODE -ne 0) { throw 'The mission preview did not compile.' }
    & (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes MissionPreview $project $client
    if ($LASTEXITCODE -ne 0) { throw 'The mission preview failed.' }
} else { 'No Minecraft client jar in the Gradle cache: the missions sheet was not drawn.' }
