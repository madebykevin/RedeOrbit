$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.IO.Compression
$packRoot = Join-Path $PSScriptRoot 'Orbit-Dragon-Glacial'
$sourcePath = Join-Path $PSScriptRoot 'experimentos/dragon-glacial-orbit-source.png'
$vanillaPath = Join-Path $PSScriptRoot 'experimentos/vanilla-dragon/assets/minecraft/textures/entity/enderdragon/dragon.png'
$texturePath = Join-Path $packRoot 'assets/minecraft/textures/entity/enderdragon/dragon.png'
$tempTexture = Join-Path $env:TEMP 'orbit-dragon-glacial-256.png'
$eye = [System.Drawing.Color]::FromArgb(168, 246, 255)
$src = [System.Drawing.Image]::FromFile($sourcePath)
$baseSrc = [System.Drawing.Image]::FromFile($vanillaPath)
try {
    $bmp = [System.Drawing.Bitmap]::new(256, 256, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $base = [System.Drawing.Bitmap]::new(256, 256, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    try {
        foreach ($target in @($bmp, $base)) {
            $gfx = [System.Drawing.Graphics]::FromImage($target)
            try {
                $gfx.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
                $gfx.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
                if ([object]::ReferenceEquals($target, $bmp)) { $gfx.DrawImage($src, 0, 0, 256, 256) }
                else { $gfx.DrawImage($baseSrc, 0, 0, 256, 256) }
            } finally { $gfx.Dispose() }
        }
        for ($y = 0; $y -lt 256; $y++) {
            for ($x = 0; $x -lt 256; $x++) {
                $original = $base.GetPixel($x, $y)
                if ($original.A -eq 0) { $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0)); continue }
                $generated = $bmp.GetPixel($x, $y)
                if ($original.R -eq 204 -and $original.G -eq 0 -and $original.B -eq 250) {
                    $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(255, $eye.R, $eye.G, $eye.B))
                } elseif ($generated.A -lt 100) {
                    $l = [int][math]::Round($original.R * 0.2126 + $original.G * 0.7152 + $original.B * 0.0722)
                    $r = [math]::Min(245, 24 + [int]($l * 0.72))
                    $g = [math]::Min(150, 12 + [int]($l * 0.38))
                    $b = [math]::Min(255, 55 + [int]($l * 0.78))
                    $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(255, $r, $g, $b))
                } else {
                    $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(255, $generated.R, $generated.G, $generated.B))
                }
            }
        }
        $bmp.Save($tempTexture, [System.Drawing.Imaging.ImageFormat]::Png)
    } finally { $bmp.Dispose(); $base.Dispose() }
} finally { $src.Dispose(); $baseSrc.Dispose() }
Copy-Item -LiteralPath $tempTexture -Destination $texturePath -Force
$zipPath = Join-Path $PSScriptRoot 'Orbit-Dragon-Glacial.zip'
if (Test-Path -LiteralPath $zipPath) { Remove-Item -LiteralPath $zipPath -Force }
$fileStream = [System.IO.File]::Open($zipPath, [System.IO.FileMode]::CreateNew)
try {
    $archive = [System.IO.Compression.ZipArchive]::new($fileStream, [System.IO.Compression.ZipArchiveMode]::Create, $false)
    try {
        foreach ($item in @(
            @{ Disk = $texturePath; Name = 'assets/minecraft/textures/entity/enderdragon/dragon.png' },
            @{ Disk = (Join-Path $packRoot 'pack.mcmeta'); Name = 'pack.mcmeta' }
        )) {
            $entry = $archive.CreateEntry($item.Name, [System.IO.Compression.CompressionLevel]::Optimal)
            $inStream = [System.IO.File]::OpenRead($item.Disk)
            try {
                $outStream = $entry.Open()
                try { $inStream.CopyTo($outStream) } finally { $outStream.Dispose() }
            } finally { $inStream.Dispose() }
        }
    } finally { $archive.Dispose() }
} finally { $fileStream.Dispose() }
Copy-Item -LiteralPath $zipPath -Destination (Join-Path $PSScriptRoot 'Orbit-Dragon-Glacial-pending.zip') -Force
Copy-Item -LiteralPath $zipPath -Destination (Join-Path $PSScriptRoot 'Orbit-Dragon-Glacial-v2.zip') -Force
$sha = (Get-FileHash -LiteralPath $zipPath -Algorithm SHA1).Hash.ToLowerInvariant()
$check = [System.Drawing.Image]::FromFile($texturePath)
try { $dims = "$($check.Width)x$($check.Height)" } finally { $check.Dispose() }
Write-Output "Created $zipPath"
Write-Output "Texture: $dims; vanilla UV transparency preserved"
Write-Output "SHA-1: $sha"
& (Join-Path $PSScriptRoot 'build-dragon-effects.ps1')

