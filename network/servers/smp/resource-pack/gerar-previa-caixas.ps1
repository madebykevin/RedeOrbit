$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$source = Join-Path $PSScriptRoot 'RedeOrbit-Tags/assets/orbit/textures/entity/chest'
$names = @('orbita.png','nebulosa.png','supernova.png','singularidade.png')
$preview = [System.Drawing.Bitmap]::new(512,512,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$graphics = [System.Drawing.Graphics]::FromImage($preview)
$graphics.Clear([System.Drawing.Color]::FromArgb(255,32,25,45))
$graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
$graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
for ($i=0; $i -lt $names.Count; $i++) {
    $image = [System.Drawing.Bitmap]::new((Join-Path $source $names[$i]))
    $x = ($i % 2) * 256; $y = [Math]::Floor($i / 2) * 256
    $graphics.DrawImage($image,$x,$y,256,256)
    $image.Dispose()
}
$destination = Join-Path $PSScriptRoot 'previa-caixas.png'
$preview.Save($destination,[System.Drawing.Imaging.ImageFormat]::Png)
$graphics.Dispose(); $preview.Dispose()
Write-Output $destination
