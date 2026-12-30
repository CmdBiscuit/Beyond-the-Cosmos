param(
    [string[]] $Profiles = @("OFF", "LIGHT", "BALANCED", "QUALITY", "REALISTIC"),
    [int] $Width = 2560,
    [int] $Height = 1440
)
$ErrorActionPreference = "Continue"
$project = Split-Path $PSScriptRoot -Parent
Set-Location $project
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "$env:USERPROFILE\.mcreator\gradle\jdks\eclipse_adoptium-21-amd64-windows.2" }
if (-not $env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME = "$env:USERPROFILE\.mcreator\gradle" }
$source = Join-Path $project "run-shaders"
$bench = Join-Path $project "run-bench"
$out = Join-Path $project "build\shader-pack-bench"
New-Item -ItemType Directory -Force $out | Out-Null
$pack = "Beyond the Cosmos.zip"

cmd /c ".\gradlew.bat -q -PcosmosSmoke shaderPackEditions classes > `"$out\build.log`" 2>&1"
New-Item -ItemType Directory -Force $bench | Out-Null
foreach ($part in "config", "mods", "resourcepacks", "defaultconfigs") {
    $from = Join-Path $source $part
    if (Test-Path $from) { robocopy $from (Join-Path $bench $part) /MIR /NFL /NDL /NJH /NJS /NP | Out-Null }
}
New-Item -ItemType Directory -Force (Join-Path $bench "shaderpacks") | Out-Null
Copy-Item "build\libs\$pack" (Join-Path $bench "shaderpacks") -Force
$options = [IO.File]::ReadAllText((Join-Path $source "options.txt"))
$options = $options -replace "(?m)^enableVsync:.*$", "enableVsync:false" -replace "(?m)^maxFps:.*$", "maxFps:260"
[IO.File]::WriteAllText((Join-Path $bench "options.txt"), $options, (New-Object Text.UTF8Encoding $false))

$settings = @{
    "LIGHT" = "shadowMapResolution=1024", "shadowDistance=64.0", "SHADOW_FILTER=0", "WATER_REFLECTIONS=0", "WATER_WAVES=1", "LIGHT_SHAFTS=1", "SKY_QUALITY=0", "BLOOM_QUALITY=1"
    "BALANCED" = @()
    "QUALITY" = "shadowMapResolution=3072", "shadowDistance=160.0", "SHADOW_FILTER=2", "WATER_REFLECTIONS=2", "LIGHT_SHAFTS=3", "BLOOM_QUALITY=3"
    "REALISTIC" = "shadowMapResolution=4096", "shadowDistance=256.0", "SHADOW_FILTER=3", "WATER_REFLECTIONS=3", "WATER_WAVES=3", "LIGHT_SHAFTS=4", "SKY_QUALITY=2", "BLOOM_QUALITY=3"
}
function Other-Games {
    @(Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'" | Where-Object {
        $_.CommandLine -match 'RunVmArgs|net\.caffeinemc|minecraft\.client\.main' -and $_.CommandLine -notmatch [regex]::Escape("run-bench")
    } | ForEach-Object { "{0} {1}" -f $_.ProcessId, [regex]::Match($_.CommandLine, 'Documents\\+([^\\"]+)').Groups[1].Value })
}
$summary = @("{0,-10} {1,-10} {2,8} {3,8}" -f "profile", "world", "mean fps", "slowest")
foreach ($name in $Profiles) {
    $props = Join-Path $bench "config\iris.properties"
    $text = [IO.File]::ReadAllText($props)
    $text = $text -replace "(?m)^enableShaders=.*$", ("enableShaders=" + ($name -ne "OFF").ToString().ToLower())
    $text = $text -replace "(?m)^shaderPack=.*$", ("shaderPack=" + $pack)
    [IO.File]::WriteAllText($props, $text, (New-Object Text.UTF8Encoding $false))
    Remove-Item (Join-Path $bench "config\beyondthecosmos-shaders-paused") -ErrorAction SilentlyContinue
    if ($name -ne "OFF") {
        [IO.File]::WriteAllText((Join-Path $bench "shaderpacks\$pack.txt"), (@($settings[$name]) -join "`n") + "`n", (New-Object Text.UTF8Encoding $false))
    }
    $shots = Join-Path $bench "screenshots"
    if (Test-Path $shots) { Remove-Item -Recurse -Force $shots }
    $log = Join-Path $out "$name.log"
    $start = Get-Date
    $others = Other-Games
    cmd /c ".\gradlew.bat -PcosmosSmoke -PsmokeGameDir=run-bench -PsmokeOnly=bench -PfpsProbe=true -PsmokeWidth=$Width -PsmokeHeight=$Height runSmokeClient > `"$log`" 2>&1"
    $result = (Select-String -Path $log -Pattern "COSMOS_SMOKE: PASS|AssertionError|BUILD FAILED" | Select-Object -First 1).Line
    "{0}: {1:N1} min, {2}" -f $name, ((Get-Date) - $start).TotalMinutes, $result
    if ($others.Count -gt 0) { $summary += "  (${name}: other games were running: $($others -join ', '))" }
    if (Test-Path $shots) { Get-ChildItem $shots -Filter "bench-*.png" | ForEach-Object { Copy-Item $_.FullName (Join-Path $out "$name-$($_.Name)") -Force } }
    $world = $null; $values = $null
    foreach ($line in Get-Content $log) {
        if ($line -match "BENCH_BEGIN (\S+)") { $world = $Matches[1]; $values = New-Object System.Collections.Generic.List[double]; continue }
        if ($line -match "BENCH_END (\S+)" -and $world) {
            if ($values.Count -gt 0) {
                $row = "{0,-10} {1,-10} {2,8:N0} {3,8:N0}" -f $name, $world, ($values | Measure-Object -Average).Average, ($values | Measure-Object -Minimum).Minimum
                $row; $summary += $row
            }
            $world = $null; continue
        }
        if ($world -and $line -match "FPS_PROBE: \S+ ([0-9.]+) fps") { $values.Add([double]$Matches[1]) }
    }
}
$summary | Set-Content (Join-Path $out "summary.txt")
