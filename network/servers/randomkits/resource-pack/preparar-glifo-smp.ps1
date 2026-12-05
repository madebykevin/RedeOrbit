$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$source = Join-Path $PSScriptRoot 'branding/smp-banner-source.png'
$target = Join-Path $PSScriptRoot 'RedeOrbit-Tags/assets/minecraft/textures/logo/smp-banner-bitmap.png'
New-Item -ItemType Directory -Force -Path (Split-Path $target) | Out-Null
$inputImage = [System.Drawing.Bitmap]::FromFile($source)
$outputImage = [System.Drawing.Bitmap]::new(256, 131, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$graphics = [System.Drawing.Graphics]::FromImage($outputImage)

try {
    $graphics.Clear([System.Drawing.Color]::Transparent)
    $graphics.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
    $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $graphics.DrawImage($inputImage, 0, 0, 256, 131)
    $outputImage.Save($target, [System.Drawing.Imaging.ImageFormat]::Png)
} finally {
    $graphics.Dispose()
    $outputImage.Dispose()
    $inputImage.Dispose()
}

Write-Output "Bitmap SMP pronto: $target (256x131)"
