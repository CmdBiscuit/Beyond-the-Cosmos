param([string] $Pack = (Join-Path (Split-Path $PSScriptRoot -Parent) "shaderpacks\Beyond the Cosmos"))
$ErrorActionPreference = "Stop"
$worlds = [ordered]@{
    "world0" = "WORLD_EARTH"; "world-1" = "WORLD_NETHER"; "world1" = "WORLD_END"
    "world_btc_mars" = "WORLD_MARS"; "world_btc_moon" = "WORLD_MOON"; "world_btc_space" = "WORLD_SPACE"
    "world_btc_venus" = "WORLD_VENUS"; "world_btc_mercury" = "WORLD_MERCURY"; "world_btc_jupiter" = "WORLD_JUPITER"
}
$programs = [ordered]@{
    "shadow" = "shadow", ""; "prepare" = "prepare", ""
    "gbuffers_basic" = "gbuffers_solid", "GB_UNLIT"; "gbuffers_line" = "gbuffers_solid", "GB_UNLIT"
    "gbuffers_textured" = "gbuffers_forward", "GB_PARTICLES"; "gbuffers_textured_lit" = "gbuffers_forward", "GB_PARTICLES"
    "gbuffers_skybasic" = "gbuffers_sky", ""; "gbuffers_skytextured" = "gbuffers_sky", ""
    "gbuffers_clouds" = "gbuffers_forward", "GB_CLOUDS"
    "gbuffers_terrain" = "gbuffers_solid", "GB_TERRAIN"; "gbuffers_damagedblock" = "gbuffers_solid", "GB_DAMAGED"
    "gbuffers_block" = "gbuffers_solid", "GB_BLOCK"; "gbuffers_beaconbeam" = "gbuffers_solid", "GB_UNLIT"
    "gbuffers_entities" = "gbuffers_solid", "GB_ENTITIES"; "gbuffers_entities_glowing" = "gbuffers_solid", "GB_ENTITIES"
    "gbuffers_entities_translucent" = "gbuffers_forward", "GB_TRANSLUCENT"
    "gbuffers_armor_glint" = "gbuffers_solid", "GB_GLINT"; "gbuffers_spidereyes" = "gbuffers_solid", "GB_GLOWING"
    "gbuffers_hand" = "gbuffers_solid", "GB_HAND"; "gbuffers_hand_water" = "gbuffers_forward", "GB_HAND_WATER"
    "gbuffers_weather" = "gbuffers_forward", "GB_WEATHER"; "gbuffers_water" = "gbuffers_forward", "GB_WATER"
    "deferred" = "deferred", ""; "composite" = "composite", ""; "composite1" = "composite1", ""
    "composite2" = "composite2", ""; "final" = "final", ""
}
$utf8 = New-Object Text.UTF8Encoding $false
$count = 0
foreach ($world in $worlds.Keys) {
    $folder = Join-Path $Pack "shaders\$world"
    New-Item -ItemType Directory -Force $folder | Out-Null
    foreach ($program in $programs.Keys) {
        $shared, $variant = $programs[$program]
        foreach ($stage in "vsh", "fsh") {
            $lines = @("#version 330 compatibility", "", "#define $($worlds[$world])", "#define $($stage.ToUpper())")
            if ($variant) { $lines += "#define $variant" }
            $lines += "#include `"/program/$shared.glsl`"", ""
            [IO.File]::WriteAllText((Join-Path $folder "$program.$stage"), ($lines -join "`n"), $utf8)
            $count++
        }
    }
}
"$count program files in $($worlds.Count) world folders"
