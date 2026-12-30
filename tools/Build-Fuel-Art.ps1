param([string] $Preview = '')
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$assets = Join-Path $project 'src\main\resources\assets\beyondthecosmos'
$data = Join-Path $project 'src\main\resources\data\beyondthecosmos'
$utf8 = New-Object System.Text.UTF8Encoding($false)
$inv = [Globalization.CultureInfo]::InvariantCulture

function Write-Json([string] $Path, [string] $Text) {
    $dir = Split-Path $Path -Parent
    if (-not (Test-Path -LiteralPath $dir)) { New-Item -ItemType Directory -Force $dir | Out-Null }
    [IO.File]::WriteAllText($Path, $Text.Replace("`r`n", "`n"), $utf8)
}
function Format-Number([double] $Value) { $Value.ToString('0.###', $inv) }
function Format-Numbers([double[]] $Values) { '[' + (($Values | ForEach-Object { Format-Number $_ }) -join ', ') + ']' }
function New-Face([string] $Texture, [double[]] $Uv = $null, [string] $Cull = '', [int] $Tint = -1) {
    [ordered]@{ texture = $Texture; uv = $Uv; cull = $Cull; tint = $Tint }
}
function New-Element([double[]] $From, [double[]] $To, $Sides) { [ordered]@{ from = $From; to = $To; faces = $Sides } }
function Format-Element($Element) {
    $faceText = New-Object System.Collections.Generic.List[string]
    foreach ($key in $Element.faces.Keys) {
        $face = $Element.faces[$key]
        $parts = New-Object System.Collections.Generic.List[string]
        $parts.Add('"texture": "' + $face.texture + '"')
        if ($null -ne $face.uv) { $parts.Add('"uv": ' + (Format-Numbers $face.uv)) }
        if ($face.tint -ge 0) { $parts.Add('"tintindex": ' + $face.tint) }
        if ($face.cull) { $parts.Add('"cullface": "' + $face.cull + '"') }
        $faceText.Add('"' + $key + '": { ' + ($parts -join ', ') + ' }')
    }
    '    { "from": ' + (Format-Numbers $Element.from) + ', "to": ' + (Format-Numbers $Element.to) + ', "faces": { ' + ($faceText -join ', ') + ' } }'
}
$turn = @{ north = 'east'; east = 'south'; south = 'west'; west = 'north'; up = 'up'; down = 'down' }
function Get-TurnedElement($Element, [int] $Quarters) {
    $result = $Element
    for ($k = 0; $k -lt $Quarters; $k++) {
        $turned = [ordered]@{}
        foreach ($key in $result.faces.Keys) {
            $face = $result.faces[$key]
            $cull = if ($face.cull) { $turn[$face.cull] } else { '' }
            $turned[$turn[$key]] = [ordered]@{ texture = $face.texture; uv = $face.uv; cull = $cull; tint = $face.tint }
        }
        $f = $result.from; $t = $result.to
        $result = New-Element @((16 - $t[2]), $f[1], $f[0]) @((16 - $f[2]), $t[1], $t[0]) $turned
    }
    $result
}
function Write-Model([string] $Name, [string] $Head, $Elements) {
    $text = New-Object System.Collections.Generic.List[string]
    foreach ($element in $Elements) { $text.Add((Format-Element $element)) }
    Write-Json (Join-Path $assets "models\block\$Name.json") ("{ " + $Head + "`n  ""elements"": [`n" + ($text -join ",`n") + "`n  ] }`n")
}

$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Eclipse Adoptium\jdk-25.0.4.101-hotspot' }
$painterArgs = @('-Djava.awt.headless=true', (Join-Path $PSScriptRoot 'FuelTexturePainter.java'), (Join-Path $assets 'textures'))
if ($Preview) { $painterArgs += $Preview }
$global:LASTEXITCODE = 0
& (Join-Path $jdk 'bin\java.exe') @painterArgs
if ($LASTEXITCODE -ne 0) { throw 'The fuel painter failed.' }

$body = New-Object System.Collections.Generic.List[object]
for ($q = 0; $q -lt 4; $q++) {
    $body.Add((Get-TurnedElement (New-Element @(0, 0, 0.5) @(16, 16, 0.5) ([ordered]@{ north = New-Face '#side' $null 'north' })) $q))
    $body.Add((Get-TurnedElement (New-Element @(6, 0, 1.5) @(10, 16, 1.5) ([ordered]@{ north = New-Face '#window' $null 'north' })) $q))
    $body.Add((Get-TurnedElement (New-Element @(6, 0, 0.5) @(6, 16, 1.5) ([ordered]@{ east = New-Face '#window' @(0, 0, 1, 16) 'north' })) $q))
    $body.Add((Get-TurnedElement (New-Element @(10, 0, 0.5) @(10, 16, 1.5) ([ordered]@{ west = New-Face '#window' @(1, 0, 2, 16) 'north' })) $q))
}
$body.Add((New-Element @(0, 15.5, 0) @(16, 15.5, 16) ([ordered]@{ up = New-Face '#top' $null 'up' })))
$body.Add((New-Element @(0, 0.5, 0) @(16, 0.5, 16) ([ordered]@{ down = New-Face '#top' $null 'down' })))
$window = '"window": "beyondthecosmos:block/rocket_tank_window"'
$frame = '"frame": "beyondthecosmos:block/rocket_tank_frame"'
Write-Model 'rocket_tank_body' ('"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": { "particle": "#side", ' + $window + ' },') $body

$lip = @(0, 1, 16, 1.5)
$strips = [ordered]@{
    'rocket_tank_frame_side_top' = New-Element @(0, 14, 0) @(16, 16, 0.5) ([ordered]@{ north = New-Face '#frame' $null 'north'; down = New-Face '#frame' $lip 'north' })
    'rocket_tank_frame_side_bottom' = New-Element @(0, 0, 0) @(16, 2, 0.5) ([ordered]@{ north = New-Face '#frame' $null 'north'; up = New-Face '#frame' $lip 'north' })
    'rocket_tank_frame_side_left' = New-Element @(14, 0, 0.25) @(16, 16, 0.5) ([ordered]@{ north = New-Face '#upright' $null 'north'; west = New-Face '#frame' $lip 'north' })
    'rocket_tank_frame_side_right' = New-Element @(0, 0, 0.25) @(2, 16, 0.5) ([ordered]@{ north = New-Face '#upright' $null 'north'; east = New-Face '#frame' $lip 'north' })
    'rocket_tank_frame_top_edge' = New-Element @(0, 15.5, 0) @(16, 16, 2) ([ordered]@{ up = New-Face '#frame' $null 'up'; south = New-Face '#frame' $lip 'up' })
    'rocket_tank_frame_top_edge_side' = New-Element @(14, 15.5, 0) @(16, 15.75, 16) ([ordered]@{ up = New-Face '#upright' $null 'up'; west = New-Face '#frame' $lip 'up' })
    'rocket_tank_frame_bottom_edge' = New-Element @(0, 0, 0) @(16, 0.5, 2) ([ordered]@{ down = New-Face '#frame' $null 'down'; south = New-Face '#frame' $lip 'down' })
    'rocket_tank_frame_bottom_edge_side' = New-Element @(14, 0.25, 0) @(16, 0.5, 16) ([ordered]@{ down = New-Face '#upright' $null 'down'; west = New-Face '#frame' $lip 'down' })
}
$upright = '"upright": "beyondthecosmos:block/rocket_tank_frame_upright"'
foreach ($name in $strips.Keys) {
    $one = New-Object System.Collections.Generic.List[object]
    $one.Add($strips[$name])
    Write-Model $name ('"render_type": "minecraft:cutout", "textures": { "particle": "beyondthecosmos:block/rocket_tank_frame", ' + $frame + ', ' + $upright + ' },') $one
}
$stripTurns = @{ 'rocket_tank_frame_side_top' = @(0, 1, 2, 3); 'rocket_tank_frame_side_bottom' = @(0, 1, 2, 3); 'rocket_tank_frame_side_left' = @(0, 1, 2, 3)
    'rocket_tank_frame_side_right' = @(0, 1, 2, 3); 'rocket_tank_frame_top_edge' = @(0, 2); 'rocket_tank_frame_top_edge_side' = @(0, 2)
    'rocket_tank_frame_bottom_edge' = @(0, 2); 'rocket_tank_frame_bottom_edge_side' = @(0, 2) }

for ($n = 1; $n -le 8; $n++) {
    $h = 2 * $n
    $uv = if ($n -lt 8) { @(6, 0, 10, $h) } else { @(6, 1, 10, 16) }
    $level = New-Object System.Collections.Generic.List[object]
    for ($q = 0; $q -lt 4; $q++) { $level.Add((Get-TurnedElement (New-Element @(6, 0, 1) @(10, $h, 1) ([ordered]@{ north = New-Face '#fluid' $uv 'north' 0 })) $q)) }
    Write-Model "rocket_tank_fill_$n" '"render_type": "minecraft:cutout", "textures": { "particle": "beyondthecosmos:block/rocket_tank_fluid", "fluid": "beyondthecosmos:block/rocket_tank_fluid" },' $level
}

$single = New-Object System.Collections.Generic.List[object]
foreach ($element in $body) { $single.Add($element) }
foreach ($name in $strips.Keys) { foreach ($q in $stripTurns[$name]) { $single.Add((Get-TurnedElement $strips[$name] $q)) } }
Write-Model 'rocket_tank_single' ('"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": { "particle": "#side", ' + $window + ', ' + $frame + ', ' + $upright + ' },') $single

$kinds = @(
    @{ Name = 'fuel_tank'; Full = 0.25 },
    @{ Name = 'oxidizer_tank'; Full = 3.5 },
    @{ Name = 'monopropellant_tank'; Full = 3.2 }
)
$rotations = @(0, 90, 180, 270)
$leftWhen = @{ 0 = 'east'; 90 = 'south'; 180 = 'west'; 270 = 'north' }
$rightWhen = @{ 0 = 'west'; 90 = 'north'; 180 = 'east'; 270 = 'south' }
$edgeWhen = @{ 0 = 'north'; 180 = 'south' }
$sideEdgeWhen = @{ 0 = 'east'; 180 = 'west' }
foreach ($kind in $kinds) {
    $name = $kind.Name
    $side = "beyondthecosmos:block/${name}_side"
    $top = "beyondthecosmos:block/${name}_top"
    Write-Json (Join-Path $assets "models\block\$name.json") ('{ "parent": "beyondthecosmos:block/rocket_tank_body", "render_type": "minecraft:cutout", "textures": { "side": "' + $side + '", "top": "' + $top + '" } }' + "`n")
    Write-Json (Join-Path $assets "models\block\${name}_single.json") ('{ "parent": "beyondthecosmos:block/rocket_tank_single", "render_type": "minecraft:cutout", "textures": { "side": "' + $side + '", "top": "' + $top + '" } }' + "`n")
    Write-Json (Join-Path $assets "models\item\$name.json") ('{ "parent": "beyondthecosmos:block/' + $name + '_single" }' + "`n")
    $parts = New-Object System.Collections.Generic.List[string]
    $parts.Add('    { "apply": { "model": "beyondthecosmos:block/' + $name + '" } }')
    for ($n = 1; $n -le 8; $n++) { $parts.Add('    { "when": { "fill": "' + $n + '" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_fill_' + $n + '" } }') }
    foreach ($y in $rotations) {
        $parts.Add('    { "when": { "up": "false" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_frame_side_top", "y": ' + $y + ' } }')
        $parts.Add('    { "when": { "down": "false" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_frame_side_bottom", "y": ' + $y + ' } }')
        $parts.Add('    { "when": { "' + $leftWhen[$y] + '": "false" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_frame_side_left", "y": ' + $y + ' } }')
        $parts.Add('    { "when": { "' + $rightWhen[$y] + '": "false" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_frame_side_right", "y": ' + $y + ' } }')
    }
    foreach ($y in @(0, 180)) {
        $parts.Add('    { "when": { "' + $edgeWhen[$y] + '": "false" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_frame_top_edge", "y": ' + $y + ' } }')
        $parts.Add('    { "when": { "' + $edgeWhen[$y] + '": "false" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_frame_bottom_edge", "y": ' + $y + ' } }')
        $parts.Add('    { "when": { "' + $sideEdgeWhen[$y] + '": "false" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_frame_top_edge_side", "y": ' + $y + ' } }')
        $parts.Add('    { "when": { "' + $sideEdgeWhen[$y] + '": "false" }, "apply": { "model": "beyondthecosmos:block/rocket_tank_frame_bottom_edge_side", "y": ' + $y + ' } }')
    }
    Write-Json (Join-Path $assets "blockstates\$name.json") ("{`n  ""multipart"": [`n" + ($parts -join ",`n") + "`n  ]`n}`n")
    Write-Json (Join-Path $data "loot_table\blocks\$name.json") ('{
  "type": "minecraft:block",
  "pools": [{
    "rolls": 1,
    "entries": [{ "type": "minecraft:item", "name": "beyondthecosmos:' + $name + '" }],
    "conditions": [{ "condition": "minecraft:survives_explosion" }]
  }]
}
')
    $overrides = New-Object System.Collections.Generic.List[string]
    for ($n = 1; $n -le 8; $n++) {
        $mass = [Math]::Round(0.25 + $kind.Full * $n / 8.0, 5)
        $overrides.Add('    "fill=' + $n + '": { "sable:mass": ' + $mass.ToString($inv) + ' }')
    }
    Write-Json (Join-Path $data "physics_block_properties\$name.json") ('{
  "selector": "beyondthecosmos:' + $name + '",
  "properties": { "sable:mass": 0.25 },
  "overrides": {
' + ($overrides -join ",`n") + '
  }
}
')
}
Write-Json (Join-Path $assets 'models\item\propellant_canister.json') ('{ "parent": "minecraft:item/generated", "textures": { "layer0": "beyondthecosmos:item/propellant_canister", "layer1": "beyondthecosmos:item/propellant_canister_band" } }' + "`n")
"Fuel art written."
exit 0
