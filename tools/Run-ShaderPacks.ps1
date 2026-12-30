param(
    [ValidateSet("sky", "full", "aurora", "spacecraft", "venus", "night", "mercury", "airless", "moon", "worlds", "map", "hyperdrive", "arrival", "engine", "launchsmoke", "launchsmoke-round", "crossing", "crossing-round", "homecoming-round", "quitaboard-round", "cabineyes-round", "walls-round", "hull-round", "lookdown-round", "realistic", "showcase", "showcase-realistic", "reentry-round", "jupiter", "jupiter-round", "belt", "belt-round", "saturn", "saturn-round", "moons", "moons-round", "icymoons", "icymoons-round", "suit", "suit-round", "jmoons", "jmoons-round", "jmoonworlds", "jmoonworlds-round", "titan", "titan-round", "spacelight", "spacelight-round", "farground", "farground-round", "gargantua", "gargantua-round", "gargantuafall", "gargantuafall-round", "floatland", "floatland-round", "wormholering", "wormholering-round", "pacewatch", "pacewatch-round")] [string[]] $Mode = @("sky"),
    [string[]] $Packs = @(),
    [switch] $NoPack,
    [switch] $IncludeStock,
    [ValidateRange(1, 4)] [int] $Parallel = 3
)
$ErrorActionPreference = "Continue"
$project = Split-Path $PSScriptRoot -Parent
Set-Location $project
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "$env:USERPROFILE\.mcreator\gradle\jdks\eclipse_adoptium-21-amd64-windows.2" }
if (-not $env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME = "$env:USERPROFILE\.mcreator\gradle" }
$home0 = Join-Path $project "run-shaders"
$out = Join-Path $project "build\shader-pack-tests"
New-Item -ItemType Directory -Force $out | Out-Null

cmd /c ".\gradlew.bat -q -PcosmosSmoke shaderPackEditions classes > `"$out\editions.log`" 2>&1"
$zipped = @(Get-ChildItem "build\libs\Beyond the Cosmos*.zip" -ErrorAction SilentlyContinue)
if ($zipped.Count -eq 0) { throw "No Beyond the Cosmos packs zipped into build\libs: see $out\editions.log" }
Copy-Item $zipped.FullName (Join-Path $home0 "shaderpacks") -Force

function Slot-Folder([int] $slot) { if ($slot -eq 0) { $home0 } else { Join-Path $project ("run-shaders-" + ($slot + 1)) } }

function Prepare-Slot([int] $slot) {
    $folder = Slot-Folder $slot
    if ($slot -eq 0) { return $folder }
    New-Item -ItemType Directory -Force $folder | Out-Null
    foreach ($part in "config", "mods", "shaderpacks", "resourcepacks", "defaultconfigs") {
        $from = Join-Path $home0 $part
        if (Test-Path $from) { robocopy $from (Join-Path $folder $part) /MIR /NFL /NDL /NJH /NJS /NP | Out-Null }
    }
    foreach ($file in "options.txt") { Copy-Item (Join-Path $home0 $file) $folder -Force -ErrorAction SilentlyContinue }
    return $folder
}

function Set-Iris([string] $folder, [string] $pack, [bool] $enabled) {
    $props = Join-Path $folder "config\iris.properties"
    $text = [IO.File]::ReadAllText($props)
    $text = $text -replace "(?m)^enableShaders=.*$", ("enableShaders=" + $enabled.ToString().ToLower())
    if ($pack) { $text = $text -replace "(?m)^shaderPack=.*$", ("shaderPack=" + $pack) }
    [IO.File]::WriteAllText($props, $text, (New-Object Text.UTF8Encoding $false))
    Remove-Item (Join-Path $folder "config\beyondthecosmos-shaders-paused") -ErrorAction SilentlyContinue
}

function Start-Smoke([string] $mode, [string] $name, [int] $slot) {
    $folder = Slot-Folder $slot
    $shots = Join-Path $folder "screenshots"
    if (Test-Path $shots) { Remove-Item -Recurse -Force $shots }
    $dir = Join-Path $out "$mode-$name"
    if (Test-Path $dir) { Remove-Item -Recurse -Force $dir }
    New-Item -ItemType Directory -Force $dir | Out-Null
    $only = if ($mode -eq "full") { "" } else { "-PsmokeOnly=$mode" }
    $gameDir = Split-Path $folder -Leaf
    $command = "/c .\gradlew.bat -PcosmosSmoke -PsmokeGameDir=$gameDir $only runSmokeClient > `"$dir\smoke.log`" 2>&1"
    $process = Start-Process cmd -ArgumentList $command -WorkingDirectory $project -WindowStyle Hidden -PassThru
    $null = $process.Handle
    return [pscustomobject]@{ Name = $name; Mode = $mode; Dir = $dir; Shots = $shots; Process = $process; Start = Get-Date }
}

function Finish-Smoke($run) {
    $run.Process.WaitForExit()
    if (Test-Path $run.Shots) { Copy-Item (Join-Path $run.Shots "*") $run.Dir }
    $result = (Select-String -Path (Join-Path $run.Dir "smoke.log") -Pattern "COSMOS_SMOKE: PASS|AssertionError|COSMOS_SMOKE timeout|BUILD FAILED" | Select-Object -First 1).Line
    "{0} {1}: exit {2} in {3:N1} min: {4}" -f $run.Mode, $run.Name, $run.Process.ExitCode, ((Get-Date) - $run.Start).TotalMinutes, $result
}

$props0 = Join-Path $home0 "config\iris.properties"
$previous = (Select-String -Path $props0 -Pattern "^shaderPack=(.*)$").Matches.Groups[1].Value
if ($NoPack) {
    foreach ($mode in $Mode) {
        Set-Iris $home0 $null $false
        Finish-Smoke (Start-Smoke $mode "no-pack" 0)
    }
} else {
    $zips = Get-ChildItem (Join-Path $home0 "shaderpacks\*.zip") | Sort-Object Name
    if (-not $IncludeStock) { $zips = @($zips | Where-Object { $_.Name -like "Beyond the Cosmos*" }) }
    if ($Packs.Count -gt 0) { $zips = @($zips | Where-Object { $n = $_.Name; @($Packs | Where-Object { $n -like "*$_*" }).Count -gt 0 }) }
    $slots = [Math]::Min($Parallel, [Math]::Max(1, $zips.Count))
    for ($slot = 1; $slot -lt $slots; $slot++) { Prepare-Slot $slot | Out-Null }
    foreach ($mode in $Mode) {
        $queue = [System.Collections.Generic.Queue[object]]::new()
        foreach ($zip in $zips) { $queue.Enqueue($zip) }
        $running = @{}
        while ($queue.Count -gt 0 -or $running.Count -gt 0) {
            for ($slot = 0; $slot -lt $slots -and $queue.Count -gt 0; $slot++) {
                if ($running.ContainsKey($slot)) { continue }
                $zip = $queue.Dequeue()
                Set-Iris (Slot-Folder $slot) $zip.Name $true
                $name = [IO.Path]::GetFileNameWithoutExtension($zip.Name) -replace "[^A-Za-z0-9._-]", "_"
                $running[$slot] = Start-Smoke $mode $name $slot
                if ($queue.Count -gt 0) { Start-Sleep -Seconds 20 }
            }
            Start-Sleep -Seconds 5
            foreach ($slot in @($running.Keys)) {
                if ($running[$slot].Process.HasExited) { Finish-Smoke $running[$slot]; $running.Remove($slot) }
            }
        }
    }
}
Set-Iris $home0 $previous $true
