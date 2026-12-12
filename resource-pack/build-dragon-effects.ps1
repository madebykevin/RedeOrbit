$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$sourceRoot = Join-Path $PSScriptRoot 'experimentos/vanilla-dragon/assets/minecraft/textures'
$sourceOrb = Join-Path $sourceRoot 'entity/enderdragon/dragon_fireball.png'
$variants = @(
    @{ Name='Igneo'; Eye='#FFB52E'; Palette=@('#35100B','#9D2D12','#FF641B','#FFE08A') },
    @{ Name='Toxico'; Eye='#A9FF42'; Palette=@('#102410','#286C25','#8CFF49','#E5FFC0') },
    @{ Name='Glacial'; Eye='#A8F6FF'; Palette=@('#0A2945','#147CB5','#74E6FF','#E7FBFF') },
    @{ Name='Sombrio'; Eye='#E5C8FF'; Palette=@('#160C24','#4B1C79','#AA51F0','#F0D2FF') },
    @{ Name='Tempestuoso'; Eye='#FFF04A'; Palette=@('#15275A','#1478E8','#42DFFF','#FFF19A') }
)

function Get-Color([string]$Hex) { [System.Drawing.ColorTranslator]::FromHtml($Hex) }
function Blend-Color([System.Drawing.Color]$A, [System.Drawing.Color]$B, [double]$T) {
    $T = [math]::Max(0.0, [math]::Min(1.0, $T))
    [System.Drawing.Color]::FromArgb(
        [int][math]::Round($A.R + ($B.R - $A.R) * $T),
        [int][math]::Round($A.G + ($B.G - $A.G) * $T),
        [int][math]::Round($A.B + ($B.B - $A.B) * $T))
}

foreach ($variant in $variants) {
    $packRoot = Join-Path $PSScriptRoot ('Orbit-Dragon-' + $variant.Name)
    $fireballPath = Join-Path $packRoot 'assets/minecraft/textures/entity/enderdragon/dragon_fireball.png'
    $particleRoot = Join-Path $packRoot 'assets/minecraft/textures/particle'
    $particleJsonPath = Join-Path $packRoot 'assets/minecraft/particles/dragon_breath.json'
    New-Item -ItemType Directory -Path (Split-Path -Parent $fireballPath),$particleRoot,(Split-Path -Parent $particleJsonPath) -Force | Out-Null

    $source = [System.Drawing.Bitmap]::new($sourceOrb)
    $output = [System.Drawing.Bitmap]::new($source.Width, $source.Height, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    try {
        $palette = @($variant.Palette | ForEach-Object { Get-Color $_ })
        for ($y = 0; $y -lt $source.Height; $y++) {
            for ($x = 0; $x -lt $source.Width; $x++) {
                $pixel = $source.GetPixel($x, $y)
                if ($pixel.A -eq 0) { $output.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0,0,0,0)); continue }
                $luma = ($pixel.R * 0.2126 + $pixel.G * 0.7152 + $pixel.B * 0.0722) / 255.0
                $scaled = $luma * ($palette.Count - 1)
                $index = [math]::Min($palette.Count - 2, [int][math]::Floor($scaled))
                $color = Blend-Color $palette[$index] $palette[$index + 1] ($scaled - $index)
                $output.SetPixel($x, $y, [System.Drawing.Color]::FromArgb($pixel.A, $color.R, $color.G, $color.B))
            }
        }
        $output.Save($fireballPath, [System.Drawing.Imaging.ImageFormat]::Png)
    } finally { $source.Dispose(); $output.Dispose() }

    # The vanilla dragon_eyes layer is the purple glow over eyes and mouth. Recolor it with the element tint,
    # keeping the original alpha and brightness pattern.
    $eyesSource = Join-Path $sourceRoot 'entity/enderdragon/dragon_eyes.png'
    $eyesPath = Join-Path $packRoot 'assets/minecraft/textures/entity/enderdragon/dragon_eyes.png'
    $eyeTint = Get-Color $variant.Eye
    $eyesIn = [System.Drawing.Bitmap]::new($eyesSource)
    $eyesOut = [System.Drawing.Bitmap]::new($eyesIn.Width, $eyesIn.Height, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    try {
        $peak = 1.0
        for ($y = 0; $y -lt $eyesIn.Height; $y++) { for ($x = 0; $x -lt $eyesIn.Width; $x++) { $q = $eyesIn.GetPixel($x, $y); if ($q.A -gt 0) { $peak = [math]::Max($peak, [math]::Max($q.R, [math]::Max($q.G, $q.B))) } } }
        for ($y = 0; $y -lt $eyesIn.Height; $y++) {
            for ($x = 0; $x -lt $eyesIn.Width; $x++) {
                $q = $eyesIn.GetPixel($x, $y)
                if ($q.A -eq 0) { $eyesOut.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0,0,0,0)); continue }
                $k = [math]::Max($q.R, [math]::Max($q.G, $q.B)) / $peak
                $eyesOut.SetPixel($x, $y, [System.Drawing.Color]::FromArgb($q.A, [int]($eyeTint.R * $k), [int]($eyeTint.G * $k), [int]($eyeTint.B * $k)))
            }
        }
        $eyesOut.Save($eyesPath, [System.Drawing.Imaging.ImageFormat]::Png)
    } finally { $eyesIn.Dispose(); $eyesOut.Dispose() }
    # DragonBreath is hard-coded purple by the client. Replace only its sprites with transparent
    # files; the plugin supplies visible, element-colored flight trails and breath effects instead.
    $transparent = [System.Drawing.Bitmap]::new(8, 8, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    try {
        $graphics = [System.Drawing.Graphics]::FromImage($transparent)
        try { $graphics.Clear([System.Drawing.Color]::Transparent) } finally { $graphics.Dispose() }
        foreach ($index in 0..2) {
            $transparent.Save((Join-Path $particleRoot ('orbit_dragon_breath_' + $index + '.png')), [System.Drawing.Imaging.ImageFormat]::Png)
        }
    } finally { $transparent.Dispose() }
    $particleJson = '{"textures":["minecraft:orbit_dragon_breath_0","minecraft:orbit_dragon_breath_1","minecraft:orbit_dragon_breath_2"]}'
    [System.IO.File]::WriteAllText($particleJsonPath, $particleJson, [System.Text.UTF8Encoding]::new($false))

    $zipPath = Join-Path $PSScriptRoot ('Orbit-Dragon-' + $variant.Name + '.zip')
    Remove-Item -LiteralPath $zipPath -Force -ErrorAction SilentlyContinue
    $stream = [System.IO.File]::Open($zipPath, [System.IO.FileMode]::CreateNew)
    try {
        $archive = [System.IO.Compression.ZipArchive]::new($stream, [System.IO.Compression.ZipArchiveMode]::Create, $false)
        try {
            $files = @((Get-Item -LiteralPath (Join-Path $packRoot 'pack.mcmeta'))) + @(Get-ChildItem -LiteralPath (Join-Path $packRoot 'assets') -Recurse -File)
            foreach ($file in $files) {
                $entryName = $file.FullName.Substring($packRoot.Length + 1).Replace('\','/')
                [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $file.FullName, $entryName, [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
            }
        } finally { $archive.Dispose() }
    } finally { $stream.Dispose() }
    $hash = (Get-FileHash -LiteralPath $zipPath -Algorithm SHA1).Hash.ToLowerInvariant()
    Write-Output "$($variant.Name): SHA1=$hash"
}
