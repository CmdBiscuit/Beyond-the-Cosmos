param(
    [string] $To = (Join-Path (Split-Path $PSScriptRoot -Parent) "validation\shader-pack"),
    [string] $From = (Join-Path (Split-Path $PSScriptRoot -Parent) "build\shader-pack-tests"),
    [string[]] $Shots = @(
        "sky:07-earth-sky-sun", "sky:07b-earth-sky-sunset", "sky:08-earth-sky-moon-night", "sky:08b-earth-sky-moon-day",
        "worlds:139-earth-light-shafts",
        "sky:46-mars-day-sky", "sky:46b-mars-shade", "sky:47-mars-dusk", "sky:48-mars-night", "sky:65-mars-sun-under-pack",
        "venus:75-venus-plains", "venus:82-venus-day-sky", "venus:86-venus-inside-the-cloud-deck", "venus:87b-venus-sea-of-cloud-tops",
        "sky:66-moon-day-under-pack", "sky:67-moon-night-under-pack", "airless:95c-moon-airless-light", "airless:95e-moon-airless-landscape",
        "moon:110-moon-imbrium-plains", "moon:112-moon-copernicus", "moon:113-moon-tycho", "moon:116-moon-shackleton",
        "airless:96c-mercury-airless-light", "airless:96e-mercury-airless-landscape", "mercury:94-mercury-caloris-plains",
        "mercury:102-mercury-sun-by-day", "mercury:104-mercury-night",
        "sky:68-space-under-pack", "night:night-earth-2-crescent", "night:night-moon-3-half", "night:night-venus-2-crescent",
        "worlds:140-nether-under-pack", "worlds:141-end-under-pack"
    )
)
$ErrorActionPreference = "Stop"
$from = $From
New-Item -ItemType Directory -Force $To | Out-Null
Add-Type -AssemblyName System.Drawing
$copied = New-Object System.Collections.Generic.List[string]
foreach ($shot in $Shots) {
    $mode, $name = $shot.Split(":")
    $file = Join-Path $from "$mode-Beyond_the_Cosmos\$name.png"
    if (-not (Test-Path $file)) { "missing: $mode $name"; continue }
    Copy-Item $file (Join-Path $To "$name.png") -Force
    $copied.Add($name)
}
$across = 4; $w = 400; $h = 225; $label = 22
$rows = [Math]::Ceiling($copied.Count / $across)
$sheet = New-Object System.Drawing.Bitmap ($across * $w), ($rows * ($h + $label))
$g = [System.Drawing.Graphics]::FromImage($sheet)
$g.Clear([System.Drawing.Color]::Black)
$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$font = New-Object System.Drawing.Font "Segoe UI", 10
for ($i = 0; $i -lt $copied.Count; $i++) {
    $image = [System.Drawing.Image]::FromFile((Join-Path $To "$($copied[$i]).png"))
    $x = ($i % $across) * $w; $y = [Math]::Floor($i / $across) * ($h + $label)
    $g.DrawImage($image, $x, $y, $w, $h)
    $g.DrawString($copied[$i], $font, [System.Drawing.Brushes]::White, $x + 4, $y + $h + 2)
    $image.Dispose()
}
$sheet.Save((Join-Path $To "overview.png"), [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $sheet.Dispose()
"$($copied.Count) shots and overview.png in $To"
