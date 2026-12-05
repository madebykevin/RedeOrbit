$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.IO.Compression
$variants = @(
    @{ Name='Igneo'; Title='Dragao Igneo'; Source='dragon-igneo-source.png'; Palette=@('#171217','#9C211D','#FF6500','#FFCC45'); Eye='#FFB52E' },
    @{ Name='Toxico'; Title='Dragao Toxico'; Source='dragon-toxico-source.png'; Palette=@('#121C14','#193B21','#1FA34A','#8CFF32'); Eye='#A9FF42' },
    @{ Name='Sombrio'; Title='Dragao Sombrio'; Source='dragon-sombrio-source.png'; Palette=@('#100D19','#38115D','#7925C7','#B85CFF'); Eye='#E5C8FF' },
    @{ Name='Tempestuoso'; Title='Dragao Tempestuoso'; Source='dragon-tempestuoso-source.png'; Palette=@('#10245A','#176BFF','#37E5FF','#FFD94D'); Eye='#FFF04A' }
)
$sourceRoot = Join-Path $PSScriptRoot 'experimentos/dragon-variants'
$vanillaPath = Join-Path $PSScriptRoot 'experimentos/vanilla-dragon/assets/minecraft/textures/entity/enderdragon/dragon.png'
function Parse-Hex([string]$hex) { return [System.Drawing.ColorTranslator]::FromHtml($hex) }
function Blend([System.Drawing.Color]$a, [System.Drawing.Color]$b, [double]$t) {
    $t = [math]::Max(0.0, [math]::Min(1.0, $t))
    return [System.Drawing.Color]::FromArgb([int][math]::Round($a.R + ($b.R - $a.R) * $t), [int][math]::Round($a.G + ($b.G - $a.G) * $t), [int][math]::Round($a.B + ($b.B - $a.B) * $t))
}
$vanillaImage = [System.Drawing.Image]::FromFile($vanillaPath)
try {
    $mask = [System.Drawing.Bitmap]::new(256, 256, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($mask)
    try { $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor; $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half; $g.DrawImage($vanillaImage, 0, 0, 256, 256) } finally { $g.Dispose() }
    foreach ($variant in $variants) {
        $sourcePath = Join-Path $sourceRoot $variant.Source
        $packRoot = Join-Path $PSScriptRoot ('Orbit-Dragon-' + $variant.Name)
        $texturePath = Join-Path $packRoot 'assets/minecraft/textures/entity/enderdragon/dragon.png'
        $tempPath = Join-Path $env:TEMP ('orbit-dragon-' + $variant.Name.ToLowerInvariant() + '-256.png')
        New-Item -ItemType Directory -Path (Split-Path -Parent $texturePath) -Force | Out-Null
        $srcImage = [System.Drawing.Image]::FromFile($sourcePath)
        try {
            $bmp = [System.Drawing.Bitmap]::new(256, 256, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
            $g = [System.Drawing.Graphics]::FromImage($bmp)
            try { $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor; $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half; $g.DrawImage($srcImage, 0, 0, 256, 256) } finally { $g.Dispose() }
            $palette = @($variant.Palette | ForEach-Object { Parse-Hex $_ })
            $eye = Parse-Hex $variant.Eye
            for ($y = 0; $y -lt 256; $y++) {
                for ($x = 0; $x -lt 256; $x++) {
                    $maskPixel = $mask.GetPixel($x, $y)
                    if ($maskPixel.A -eq 0) { $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0)); continue }
                    $color = $bmp.GetPixel($x, $y)
                    if ($color.A -lt 100) {
                        $luma = [math]::Max(0.0, [math]::Min(1.0, (($maskPixel.R * 0.2126 + $maskPixel.G * 0.7152 + $maskPixel.B * 0.0722) / 255.0)))
                        $scaled = $luma * ($palette.Count - 1)
                        $index = [math]::Min($palette.Count - 2, [int][math]::Floor($scaled))
                        $color = Blend $palette[$index] $palette[$index + 1] ($scaled - $index)
                    }
                    if ($maskPixel.R -eq 204 -and $maskPixel.G -eq 0 -and $maskPixel.B -eq 250) { $color = $eye }
                    $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb($maskPixel.A, $color.R, $color.G, $color.B))
                }
            }
            $bmp.Save($tempPath, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
        } finally { $srcImage.Dispose() }
        Copy-Item -LiteralPath $tempPath -Destination $texturePath -Force
        $description = 'Orbit SMP - ' + $variant.Title + ' (visual opcional da raid)'
        $meta = @"
{
  "pack": {
    "description": "$description",
    "min_format": [69, 0],
    "max_format": [97, 1]
  }
}
"@
        Set-Content -LiteralPath (Join-Path $packRoot 'pack.mcmeta') -Value $meta -Encoding utf8
        $zipPath = Join-Path $PSScriptRoot ('Orbit-Dragon-' + $variant.Name + '.zip')
        if (Test-Path -LiteralPath $zipPath) { Remove-Item -LiteralPath $zipPath -Force }
        $stream = [System.IO.File]::Open($zipPath, [System.IO.FileMode]::CreateNew)
        try {
            $archive = [System.IO.Compression.ZipArchive]::new($stream, [System.IO.Compression.ZipArchiveMode]::Create, $false)
            try {
                foreach ($item in @(@{ Disk=$texturePath; Name='assets/minecraft/textures/entity/enderdragon/dragon.png' }, @{ Disk=(Join-Path $packRoot 'pack.mcmeta'); Name='pack.mcmeta' })) {
                    $entry = $archive.CreateEntry($item.Name, [System.IO.Compression.CompressionLevel]::Optimal)
                    $input = [System.IO.File]::OpenRead($item.Disk)
                    try { $output = $entry.Open(); try { $input.CopyTo($output) } finally { $output.Dispose() } } finally { $input.Dispose() }
                }
            } finally { $archive.Dispose() }
        } finally { $stream.Dispose() }
        $hash = (Get-FileHash -LiteralPath $zipPath -Algorithm SHA1).Hash.ToLowerInvariant()
        Write-Output "$($variant.Name): $zipPath SHA1=$hash"
    }
    $mask.Dispose()
} finally { $vanillaImage.Dispose() }
& (Join-Path $PSScriptRoot 'build-dragon-effects.ps1')
