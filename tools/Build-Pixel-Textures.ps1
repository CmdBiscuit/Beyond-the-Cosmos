$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$project = Split-Path -Parent $PSScriptRoot
$textures = Join-Path $project 'src\main\resources\assets\beyondthecosmos\textures'
$art = Join-Path $project 'art'
New-Item -ItemType Directory -Path (Join-Path $art 'blockbench') -Force | Out-Null
if (-not ('Cosmos.Art.PixelTexturePainter' -as [type])) {
    Add-Type -Path (Join-Path $PSScriptRoot 'PixelTexturePainter.cs') -ReferencedAssemblies @(
        [Drawing.Bitmap].Assembly.Location, [Drawing.Color].Assembly.Location,
        (Join-Path $PSHOME 'System.Private.Windows.GdiPlus.dll'),
        (Join-Path $PSHOME 'System.Private.Windows.Core.dll'), 'System.Runtime', 'System.Collections'
    )
}
[Cosmos.Art.PixelTexturePainter]::Build($textures)

function Stable-Id([string]$name) {
    $hash = [Security.Cryptography.MD5]::HashData([Text.Encoding]::UTF8.GetBytes("beyondthecosmos:$name"))
    return [guid]::new($hash).ToString()
}
foreach ($name in @('earth','sun')) {
    $planet = $name -eq 'earth'
    $folder = 'environment'
    $size = if ($planet) { 256 } else { 32 }
    $textureList = [Collections.Generic.List[object]]::new()
    $faceTextures = if ($planet) { @('top','east','bottom','west','south','north') } else { @('all') }
    foreach ($face in $faceTextures) {
        $fileName = if ($planet) { "${name}_$face.png" } else { "$name.png" }
        $texturePath = Join-Path $textures "$folder\$fileName"
        $textureList.Add(@{
            name=$fileName; id=[string]$textureList.Count; uuid=(Stable-Id $fileName)
            namespace='beyondthecosmos'; folder=$folder; particle=($textureList.Count -eq 0)
            width=$size; height=$size; render_mode='default'
            source='data:image/png;base64,'+[Convert]::ToBase64String([IO.File]::ReadAllBytes($texturePath))
        })
    }
    $faces=@{}
    $order=@('up','east','down','west','south','north')
    for ($i=0;$i -lt 6;$i++) { $faces[$order[$i]]=@{uv=@(0,0,$size,$size);texture=$(if($planet){$i}else{0})} }
    $elementId=Stable-Id "$name-cube"
    $model=@{
        meta=@{format_version='4.10';model_format='java_block';box_uv=$false}
        name=$name;model_identifier="beyondthecosmos:$name";visible_box=@(1,1,0)
        resolution=@{width=$size;height=$size}
        elements=@(@{name=$name;from=@(0,0,0);to=@(16,16,16);autouv=0;color=0;origin=@(8,8,8);faces=$faces;uuid=$elementId})
        outliner=@($elementId);textures=$textureList.ToArray()
    }
    $model | ConvertTo-Json -Depth 18 | Set-Content -LiteralPath (Join-Path $art "blockbench\$name.bbmodel") -Encoding utf8NoBOM
}

$sheet=[Drawing.Bitmap]::new(660,1070)
$g=[Drawing.Graphics]::FromImage($sheet)
try {
    $g.Clear([Drawing.ColorTranslator]::FromHtml('#101824'))
    $g.InterpolationMode=[Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    $g.PixelOffsetMode=[Drawing.Drawing2D.PixelOffsetMode]::Half
    $font=[Drawing.Font]::new('Segoe UI',15)
    $small=[Drawing.Font]::new('Segoe UI',11)
    $brush=[Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#E1EAF2'))
    $g.DrawString('BEYOND THE COSMOS / ORIGINAL PIXEL MATERIALS', $font,$brush,20,14)
    $g.DrawString('Earth: grass, canopy, sand, rock, snow and water', $small,$brush,20,49)
    $image=[Drawing.Image]::FromFile((Join-Path $textures "environment\earth_top.png"))
    try{$g.DrawImage($image,20,78,600,600)}finally{$image.Dispose()}
    $i=0
    foreach($face in @('top','east','bottom','west','south','north')) {
        $image=[Drawing.Image]::FromFile((Join-Path $textures "environment\earth_$face.png"))
        try{$g.DrawImage($image,(20+$i*100),700,96,96)}finally{$image.Dispose()}
        $g.DrawString($face,$small,$brush,(20+$i*100),801)
        $i++
    }
    $image=[Drawing.Image]::FromFile((Join-Path $textures 'environment\sun.png'))
    try{$g.DrawImage($image,20,850,160,160)}finally{$image.Dispose()}
    $g.DrawString('Sun base texture',$small,$brush,20,1020)
    $sheet.Save((Join-Path $art 'pixel-texture-sheet.png'),[Drawing.Imaging.ImageFormat]::Png)
    $font.Dispose();$small.Dispose();$brush.Dispose()
} finally {$g.Dispose();$sheet.Dispose()}
Write-Output 'Built 6 distinct 256px Earth faces, the Sun base texture, and two editable Blockbench projects. (The Moon: tools\Build-Moon-Art.ps1.)'
