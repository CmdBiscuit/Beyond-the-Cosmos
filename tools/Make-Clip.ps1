param([Parameter(Mandatory = $true)][string] $Frames, [Parameter(Mandatory = $true)][string] $Out, [double] $From = 0, [double] $To = 1e9)
$ErrorActionPreference = 'Stop'
$ffmpeg = Join-Path $env:LOCALAPPDATA 'Programs\Stremio\ffmpeg.exe'
$lines = Get-Content (Join-Path $Frames 'times.txt') | Where-Object { $_ -match '^\d+ \d+( \d+)?$' }
$entries = foreach ($line in $lines) { $parts = $line -split ' '; [pscustomobject]@{ Index = [int]$parts[0]; Ms = [long]$parts[1] } }
$entries = @($entries | Sort-Object Index | Where-Object { $_.Ms / 1000.0 -ge $From -and $_.Ms / 1000.0 -le $To -and (Test-Path (Join-Path $Frames ('frame-{0:D5}.png' -f $_.Index))) })
if ($entries.Count -lt 2) { "Too few frames: $($entries.Count)"; exit 2 }
$list = New-Object System.Text.StringBuilder
[void]$list.AppendLine('ffconcat version 1.0')
for ($i = 0; $i -lt $entries.Count; $i++) {
    $file = (Join-Path $Frames ('frame-{0:D5}.png' -f $entries[$i].Index)) -replace '\\', '/'
    [void]$list.AppendLine("file '$file'")
    $next = if ($i + 1 -lt $entries.Count) { $entries[$i + 1].Ms } else { $entries[$i].Ms + 33 }
    [void]$list.AppendLine(('duration {0:0.000}' -f (($next - $entries[$i].Ms) / 1000.0)).Replace(',', '.'))
}
[void]$list.AppendLine("file '$((Join-Path $Frames ('frame-{0:D5}.png' -f $entries[-1].Index)) -replace '\\', '/')'")
$listFile = Join-Path $Frames 'concat.txt'
[IO.File]::WriteAllText($listFile, $list.ToString())
$span = ($entries[-1].Ms - $entries[0].Ms) / 1000.0
"$($entries.Count) frames over $([math]::Round($span, 1)) s ($([math]::Round($entries.Count / [math]::Max($span, 0.001), 1)) a second drawn)"
& $ffmpeg -hide_banner -loglevel error -y -f concat -safe 0 -i $listFile -vf 'fps=30,format=yuv420p' -c:v libx264 -crf 18 -preset slow -movflags +faststart $Out
if ($LASTEXITCODE -ne 0) { "ffmpeg failed: $LASTEXITCODE"; exit 3 }
Get-Item $Out | Select-Object Name, Length
exit 0
