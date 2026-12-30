param([Parameter(Mandatory = $true)][string]$Vanilla)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root 'src\main\resources\assets\minecraft\shaders\core'
New-Item -ItemType Directory -Force $out | Out-Null
$core = Join-Path $Vanilla 'core'
if (-not (Test-Path $core)) { $core = $Vanilla }

$terrain = 'rendertype_solid', 'rendertype_cutout', 'rendertype_cutout_mipped', 'rendertype_translucent'
$entity = 'rendertype_armor_cutout_no_cull', 'rendertype_entity_cutout', 'rendertype_entity_cutout_no_cull',
    'rendertype_entity_cutout_no_cull_z_offset', 'rendertype_entity_decal', 'rendertype_entity_no_outline',
    'rendertype_entity_smooth_cutout', 'rendertype_entity_solid', 'rendertype_entity_translucent',
    'rendertype_entity_translucent_cull', 'rendertype_item_entity_translucent_cull'

$header = "// (Beyond the Cosmos: Minecraft's shader with the light in space put in; see beyondthecosmos_space.glsl.)"
$import = '#moj_import <beyondthecosmos_space.glsl>'
$uniforms = @(
    '{ "name": "BtcSpace", "type": "float", "count": 4, "values": [ 0.0, 0.0, 0.0, 0.0 ] }',
    '{ "name": "BtcViewRot", "type": "matrix4x4", "count": 16, "values": [ 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0 ] }',
    '{ "name": "BtcSun", "type": "float", "count": 3, "values": [ 0.0, 1.0, 0.0 ] }',
    '{ "name": "BtcSunColor", "type": "float", "count": 3, "values": [ 1.0, 1.0, 1.0 ] }',
    '{ "name": "BtcShine", "type": "float", "count": 3, "values": [ 0.0, -1.0, 0.0 ] }',
    '{ "name": "BtcShineColor", "type": "float", "count": 3, "values": [ 0.0, 0.0, 0.0 ] }',
    '{ "name": "BtcShadowMat", "type": "matrix4x4", "count": 16, "values": [ 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0 ] }'
)

function Read-Source([string]$name) {
    $path = Join-Path $core $name
    if (-not (Test-Path $path)) { throw "Missing $path" }
    return ([IO.File]::ReadAllText($path)) -replace "`r`n", "`n"
}
function Write-Source([string]$name, [string]$text) {
    [IO.File]::WriteAllText((Join-Path $out $name), $text, (New-Object Text.UTF8Encoding($false)))
}
function Add-Import([string]$text) {
    if ($text -notmatch '#moj_import <fog.glsl>') { throw 'no fog import' }
    return $text.Replace("#version 150`n", "#version 150`n`n$header`n").Replace('#moj_import <fog.glsl>', "#moj_import <fog.glsl>`n$import")
}
function Add-BeforeMainEnd([string]$text, [string]$lines) {
    $end = $text.LastIndexOf('}')
    if ($end -lt 0) { throw 'no closing brace' }
    return $text.Substring(0, $end) + $lines + $text.Substring($end)
}
function Add-After([string]$text, [string]$anchor, [string]$lines) {
    if (-not $text.Contains($anchor)) { throw "anchor '$anchor' not found" }
    return $text.Replace($anchor, "$anchor`n$lines")
}
function Write-Json([string]$name) {
    $json = Read-Source "$name.json"
    if ($json -notmatch '"uniforms": \[') { throw "$name.json: no uniforms" }
    $json = $json -replace '("samplers": \[[^\]]*?)(\s*\])', ('$1,' + "`n" + '        { "name": "BtcShadow" }$2')
    $json = $json -replace '("uniforms": \[[\s\S]*?\})(\s*\]\s*\}\s*)$', ('$1,' + "`n        " + ($uniforms -join (",`n        ")) + '$2')
    Write-Source "$name.json" $json
}

$varyings = "out vec4 btcColor;`nout vec3 btcBlock;`nout vec3 btcNormal;`nout vec3 btcPos;"
$inputs = "in vec4 btcColor;`nin vec3 btcBlock;`nin vec3 btcNormal;`nin vec3 btcPos;"

foreach ($name in $terrain) {
    $json = Read-Source "$name.json" | ConvertFrom-Json
    $v = Add-Import (Read-Source "$($json.vertex).vsh")
    $v = Add-After $v 'out vec2 texCoord0;' $varyings
    $v = Add-BeforeMainEnd $v ("`n    // Light in space (beyondthecosmos_space.glsl): the block's colour without light, its lamp light, its face and place.`n" +
        "    btcColor = Color;`n    btcBlock = btc_block(Sampler2, UV2);`n    btcNormal = btc_world_dir(ModelViewMat, Normal);`n    btcPos = btc_world_pos(ModelViewMat, pos);`n")
    $f = Add-Import (Read-Source "$($json.fragment).fsh")
    $f = Add-After $f 'in vec2 texCoord0;' $inputs
    $anchor = 'texture(Sampler0, texCoord0) * vertexColor * ColorModulator'
    if (-not $f.Contains($anchor)) { throw "$name.fsh: no colour line" }
    $f = $f.Replace($anchor, 'texture(Sampler0, texCoord0) * btc_tint(vertexColor, btcColor, btcBlock, btcNormal, btcPos) * ColorModulator')
    if ($json.vertex -ne $name -or $json.fragment -ne $name) { throw "$name shares programs" }
    Write-Source "$name.vsh" $v
    Write-Source "$name.fsh" $f
    Write-Json $name
}

foreach ($name in $entity) {
    $json = Read-Source "$name.json" | ConvertFrom-Json
    if ($json.vertex -ne $name -or $json.fragment -ne $name) { throw "$name shares programs" }
    $v = Add-Import (Read-Source "$name.vsh")
    if ($v -notmatch 'uniform sampler2D Sampler2;') { throw "$name.vsh: no lightmap" }
    $v = Add-After $v 'out vec2 texCoord0;' $varyings
    $lm = ''
    if ($v.Contains('out vec4 lightMapColor;')) { $lm = "        lightMapColor = vec4(1.0);`n" }
    $v = Add-BeforeMainEnd $v ("`n    // Light in space (beyondthecosmos_space.glsl): unlit here, lit per pixel.`n" +
        "    btcColor = Color;`n    btcBlock = btc_block(Sampler2, UV2);`n    btcNormal = btc_world_dir(ModelViewMat, Normal);`n    btcPos = btc_world_pos(ModelViewMat, Position);`n" +
        "    if (btc_space()) {`n        vertexColor = Color;`n$lm    }`n")
    $f = Add-Import (Read-Source "$name.fsh")
    $f = Add-After $f 'in vec2 texCoord0;' $inputs
    $at = $f.LastIndexOf('    fragColor = ')
    if ($at -lt 0) { throw "$name.fsh: no fragColor line" }
    $f = $f.Substring(0, $at) + "    if (btc_space()) {`n        color.rgb *= btc_space_light(btcBlock, btcNormal, btcPos);`n    }`n" + $f.Substring($at)
    Write-Source "$name.vsh" $v
    Write-Source "$name.fsh" $f
    Write-Json $name
}
$particle = 'particle'
foreach ($name in $particle) {
    $json = Read-Source "$name.json" | ConvertFrom-Json
    if ($json.vertex -ne $name -or $json.fragment -ne $name) { throw "$name shares programs" }
    $v = Add-Import (Read-Source "$name.vsh")
    if ($v -notmatch 'uniform sampler2D Sampler2;') { throw "$name.vsh: no lightmap" }
    $v = Add-After $v 'out vec4 vertexColor;' "out vec3 btcBlock;`nout vec3 btcPos;"
    $v = Add-BeforeMainEnd $v ("`n    // Light in space (beyondthecosmos_space.glsl): unlit here, lit per pixel as a small ball.`n" +
        "    btcBlock = btc_block(Sampler2, UV2);`n    btcPos = btc_world_pos(ModelViewMat, Position);`n" +
        "    if (btc_space()) {`n        vertexColor = Color;`n    }`n")
    $f = Add-Import (Read-Source "$name.fsh")
    $f = Add-After $f 'in vec4 vertexColor;' "in vec3 btcBlock;`nin vec3 btcPos;"
    $at = $f.LastIndexOf('    fragColor = ')
    if ($at -lt 0) { throw "$name.fsh: no fragColor line" }
    $f = $f.Substring(0, $at) + "    if (btc_space()) {`n        color.rgb *= btc_particle_light(btcBlock, btcPos);`n    }`n" + $f.Substring($at)
    Write-Source "$name.vsh" $v
    Write-Source "$name.fsh" $f
    Write-Json $name
}
"Wrote $(($terrain + $entity + $particle).Count) shaders to $out"
