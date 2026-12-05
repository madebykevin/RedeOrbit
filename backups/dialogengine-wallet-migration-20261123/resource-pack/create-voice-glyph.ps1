Add-Type -AssemblyName System.Drawing
$output = Join-Path $PSScriptRoot 'RedeOrbit-Tags/assets/minecraft/textures/icons/voice.png'
New-Item -ItemType Directory -Force -Path (Split-Path $output) | Out-Null
$bitmap = New-Object System.Drawing.Bitmap 12,8
$pixels = @(
    '............',
    '....#...#...',
    '...##..#.#..',
    '..###...#.#.',
    '..###...#.#.',
    '...##..#.#..',
    '....#...#...',
    '............'
)
for ($y = 0; $y -lt 8; $y++) {
    for ($x = 0; $x -lt 12; $x++) {
        if ($pixels[$y][$x] -eq '#') { $bitmap.SetPixel($x, $y, [System.Drawing.Color]::White) }
    }
}
$bitmap.Save($output, [System.Drawing.Imaging.ImageFormat]::Png)
$bitmap.Dispose()
