param([switch]$MaterialsOnly)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot

if (-not $MaterialsOnly) {
    $jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Join-Path $env:USERPROFILE '.mcreator\gradle\jdks\eclipse_adoptium-21-amd64-windows.2' }
    $classes = Join-Path $project 'build\mars-art'
    New-Item -ItemType Directory -Force $classes | Out-Null
    & (Join-Path $jdk 'bin\javac.exe') -d $classes (Join-Path $PSScriptRoot 'MarsTexturePainter.java')
    if ($LASTEXITCODE -ne 0) { throw 'The Mars painter did not compile.' }
    & (Join-Path $jdk 'bin\java.exe') '-Djava.awt.headless=true' -cp $classes MarsTexturePainter $project
    if ($LASTEXITCODE -ne 0) { throw 'The Mars painter failed.' }
    return
}

Add-Type -AssemblyName System.Drawing
$textures = Join-Path $project 'src/main/resources/assets/beyondthecosmos/textures'
$art = Join-Path $project 'art'
New-Item -ItemType Directory -Path (Join-Path $art 'blockbench') -Force | Out-Null
if (-not ('Cosmos.Art.MarsTexturePainter' -as [type])) {
    Add-Type -Path (Join-Path $PSScriptRoot 'MarsTexturePainter.cs') -ReferencedAssemblies @(
        [Drawing.Bitmap].Assembly.Location, [Drawing.Color].Assembly.Location,
        (Join-Path $PSHOME 'System.Private.Windows.GdiPlus.dll'),
        (Join-Path $PSHOME 'System.Private.Windows.Core.dll'), 'System.Runtime', 'System.Collections'
    )
}
[Cosmos.Art.MarsTexturePainter]::BuildMaterials($textures)
function Stable-Id([string]$name) {
    $hash = [Security.Cryptography.MD5]::HashData([Text.Encoding]::UTF8.GetBytes("beyondthecosmos:$name"))
    return [guid]::new($hash).ToString()
}
foreach ($name in @('martian_sand','martian_stone')) {
    $folder = 'block'
    $size = 16
    $fileName = "$name.png"
    $texturePath = Join-Path $textures "$folder\$fileName"
    $textureList = @(@{
        name=$fileName; id='0'; uuid=(Stable-Id $fileName)
        namespace='beyondthecosmos'; folder=$folder; particle=$true
        width=$size; height=$size; render_mode='default'
        source='data:image/png;base64,'+[Convert]::ToBase64String([IO.File]::ReadAllBytes($texturePath))
    })
    $faces=@{}
    foreach ($face in @('up','east','down','west','south','north')) { $faces[$face]=@{uv=@(0,0,$size,$size);texture=0} }
    $elementId=Stable-Id "$name-cube"
    $model=@{
        meta=@{format_version='4.10';model_format='java_block';box_uv=$false}
        name=$name;model_identifier="beyondthecosmos:$name";visible_box=@(1,1,0)
        resolution=@{width=$size;height=$size}
        elements=@(@{name=$name;from=@(0,0,0);to=@(16,16,16);autouv=0;color=0;origin=@(8,8,8);faces=$faces;uuid=$elementId})
        outliner=@($elementId);textures=$textureList
    }
    $model | ConvertTo-Json -Depth 18 | Set-Content -LiteralPath (Join-Path $art "blockbench\$name.bbmodel") -Encoding utf8NoBOM
}
Write-Output 'Built two seamless 16px Martian materials and matching editable models.'

$assets=Join-Path $project 'src/main/resources/assets/beyondthecosmos'
New-Item -ItemType Directory -Path (Join-Path $assets 'models/block'),(Join-Path $assets 'blockstates') -Force | Out-Null
foreach($material in @('martian_sand','martian_stone')) {
    $choices=[Collections.Generic.List[object]]::new()
    for($variant=0;$variant -lt 4;$variant++) {
        $name=if($variant -eq 0){$material}else{"${material}_$($variant+1)"}
        @{parent='minecraft:block/cube_all';textures=@{all="beyondthecosmos:block/$name"}} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $assets "models/block/$name.json") -Encoding utf8NoBOM
        foreach($angle in @(0,90,180,270)){$choices.Add(@{model="beyondthecosmos:block/$name";y=$angle;weight=1})}
    }
    @{variants=@{''=$choices.ToArray()}} | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $assets "blockstates/$material.json") -Encoding utf8NoBOM
}
