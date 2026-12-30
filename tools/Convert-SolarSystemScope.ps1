param(
    [string]$Source = (Join-Path $PSScriptRoot "..\art\solarsystemscope"),
    [string]$Resources = (Join-Path $PSScriptRoot "..\src\main\resources\assets\beyondthecosmos\textures")
)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

$out = Join-Path $Resources "environment\realistic"
New-Item -ItemType Directory -Force -Path $out | Out-Null
$copies = @{
    "8k_earth_daymap.jpg" = "earth.jpg"; "8k_earth_clouds.jpg" = "earth_clouds.jpg"; "8k_moon.jpg" = "moon.jpg";
    "8k_mars.jpg" = "mars.jpg"; "8k_mercury.jpg" = "mercury.jpg"; "4k_venus_atmosphere.jpg" = "venus.jpg"; "8k_sun.jpg" = "sun.jpg"
    "8k_jupiter.jpg" = "jupiter.jpg"
    "8k_saturn.jpg" = "saturn.jpg"
}
foreach ($name in $copies.Keys) {
    Copy-Item (Join-Path $Source $name) (Join-Path $out $copies[$name]) -Force
    "{0} -> {1}" -f $name, $copies[$name]
}

$rings = New-Object System.Drawing.Bitmap (Resolve-Path (Join-Path $Source "8k_saturn_ring_alpha.png")).Path
$strip = $rings.Clone((New-Object System.Drawing.Rectangle 0, 248, $rings.Width, 4), [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$strip.Save((Join-Path $out "saturn_ring.png"), [System.Drawing.Imaging.ImageFormat]::Png); $strip.Dispose(); $rings.Dispose()
"8k_saturn_ring_alpha.png -> saturn_ring.png (8192 x 4)"

$specular = [System.Drawing.Image]::FromFile((Resolve-Path (Join-Path $Source "8k_earth_specular_map.tif")))
$mask = New-Object System.Drawing.Bitmap 4096, 2048
$g = [System.Drawing.Graphics]::FromImage($mask); $g.InterpolationMode = 'HighQualityBicubic'
$g.DrawImage($specular, 0, 0, 4096, 2048); $g.Dispose(); $specular.Dispose()
$mask.Save((Join-Path $out "earth_ocean.png"), [System.Drawing.Imaging.ImageFormat]::Png); $mask.Dispose()
"8k_earth_specular_map.tif -> earth_ocean.png (4096 x 2048)"
