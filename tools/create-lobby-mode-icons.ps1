$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Join-Path $PSScriptRoot '..\resource-pack\RedeOrbit-Tags\assets\orbit\textures\item'

function New-PixelIcon([string]$file, [scriptblock]$draw) {
    $small = New-Object System.Drawing.Bitmap 16,16
    $small.SetResolution(72,72)
    $g = [System.Drawing.Graphics]::FromImage($small)
    $g.Clear([System.Drawing.Color]::Transparent)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::None
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    & $draw $g
    $g.Dispose()

    $large = New-Object System.Drawing.Bitmap 32,32
    $large.SetResolution(72,72)
    $scale = [System.Drawing.Graphics]::FromImage($large)
    $scale.Clear([System.Drawing.Color]::Transparent)
    $scale.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    $scale.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
    $scale.DrawImage($small, 0, 0, 32, 32)
    $scale.Dispose()
    $large.Save((Join-Path $root $file), [System.Drawing.Imaging.ImageFormat]::Png)
    $large.Dispose()
    $small.Dispose()
}

New-PixelIcon 'minigames_icon.png' {
    param($g)
    $dark = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(35, 10, 65))
    $purple = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(170, 45, 220))
    $cyan = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(50, 205, 245))
    $pink = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(255, 65, 205))
    $gold = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(255, 220, 80))
    $g.FillRectangle($dark, 2, 2, 2, 2); $g.FillRectangle($dark, 12, 12, 2, 2)
    $g.FillPolygon($cyan, @([System.Drawing.Point]::new(3,12),[System.Drawing.Point]::new(11,4),[System.Drawing.Point]::new(12,4),[System.Drawing.Point]::new(12,5),[System.Drawing.Point]::new(4,13)))
    $g.FillPolygon($pink, @([System.Drawing.Point]::new(4,3),[System.Drawing.Point]::new(12,11),[System.Drawing.Point]::new(11,12),[System.Drawing.Point]::new(3,5)))
    $g.FillRectangle($purple, 5, 6, 2, 2); $g.FillRectangle($purple, 8, 8, 2, 2)
    $g.FillRectangle($gold, 7, 7, 2, 2); $g.FillRectangle($gold, 6, 5, 1, 1)
    $dark.Dispose(); $purple.Dispose(); $cyan.Dispose(); $pink.Dispose(); $gold.Dispose()
}

New-PixelIcon 'sandbox_icon.png' {
    param($g)
    $outline = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(45, 18, 55))
    $brown = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(165, 80, 55))
    $brown2 = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(110, 45, 75))
    $green = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(70, 205, 125))
    $pink = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(245, 75, 190))
    $cyan = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(60, 205, 240))
    $gold = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(255, 205, 70))
    $g.FillRectangle($outline, 2, 6, 12, 8)
    $g.FillRectangle($brown, 3, 8, 10, 5); $g.FillRectangle($brown2, 4, 10, 8, 1)
    $g.FillRectangle($gold, 7, 9, 2, 2); $g.FillRectangle($outline, 2, 6, 12, 2)
    $g.FillRectangle($green, 3, 5, 3, 2); $g.FillRectangle($pink, 6, 3, 3, 3)
    $g.FillRectangle($cyan, 9, 4, 3, 3); $g.FillRectangle($gold, 11, 2, 2, 3)
    $g.FillRectangle($green, 4, 3, 2, 2); $g.FillRectangle($pink, 9, 2, 2, 2)
    $outline.Dispose(); $brown.Dispose(); $brown2.Dispose(); $green.Dispose(); $pink.Dispose(); $cyan.Dispose(); $gold.Dispose()
}

Copy-Item (Join-Path $root 'minigames_icon.png') (Join-Path $root 'lobby\minigames_icon.png') -Force
Copy-Item (Join-Path $root 'sandbox_icon.png') (Join-Path $root 'lobby\sandbox_icon.png') -Force
Write-Output 'Lobby mode icons created.'
