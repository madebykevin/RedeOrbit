$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$out = Join-Path $PSScriptRoot 'RedeOrbit-Tags/assets/orbit/textures/item/lobby'
New-Item -ItemType Directory -Path $out -Force | Out-Null

function New-PixelIcon([string]$name, [string[]]$rows, [hashtable]$colors) {
    $bitmap = New-Object System.Drawing.Bitmap 16, 16, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    foreach ($y in 0..15) { foreach ($x in 0..15) { $bitmap.SetPixel($x, $y, [System.Drawing.Color]::Transparent) } }
    foreach ($y in 0..([Math]::Min(15, $rows.Count - 1))) {
        $row = $rows[$y]
        foreach ($x in 0..([Math]::Min(15, $row.Length - 1))) {
            $key = [string]$row[$x]
            if ($colors.ContainsKey($key)) { $bitmap.SetPixel($x, $y, $colors[$key]) }
        }
    }
    $bitmap.Save((Join-Path $out $name), [System.Drawing.Imaging.ImageFormat]::Png)
    $bitmap.Dispose()
}

$dark = [System.Drawing.Color]::FromArgb(255, 38, 44, 56)
$gray = [System.Drawing.Color]::FromArgb(255, 170, 184, 201)
$blue = [System.Drawing.Color]::FromArgb(255, 88, 126, 255)
$purple = [System.Drawing.Color]::FromArgb(255, 130, 92, 230)
$white = [System.Drawing.Color]::FromArgb(255, 245, 248, 255)
$gold = [System.Drawing.Color]::FromArgb(255, 255, 196, 55)
$goldDark = [System.Drawing.Color]::FromArgb(255, 155, 89, 20)

New-PixelIcon 'arrow_left.png' @(
    '                ','                ','                ','       ##       ','      ####      ','     ######     ','    ########    ','################','################','    ########    ','     ######     ','      ####      ','       ##       ','                ','                ','                '
) @{ '#'= $gray }

New-PixelIcon 'coin.png' @(
    '      ####      ','    ##$$$$##    ','   #$$$$$$$$#   ','  #$$$$$$$$$$#  ',' #$$$$$$$$$$$$# ',' #$$$$$$$$$$$$# ',' #$$$$$$$$$$$$# ',' #$$$$$$$$$$$$# ',' #$$$$$$$$$$$$# ',' #$$$$$$$$$$$$# ',' #$$$$$$$$$$$$# ','  #$$$$$$$$$$#  ','   #$$$$$$$$#   ','    ##$$$$##    ','      ####      ','                '
) @{ '#'= $goldDark; '$'= $gold }

New-PixelIcon 'discord.png' @(
    '                ','     ######     ','   ##bbbbbb##   ','  #bbbbbbbbbb#  ',' #bbbbbbbbbbbb# ',' #bbbbbwwbbbbb# ',' #bbbbbbbbbbbb# ',' #bbbbbbbbbbbb# ',' #bbbbbbbbbbbb# ',' #bbbbbbbbbbbb# ','  #bbbbbbbbbb#  ','   ##bbbbbb##   ','     ######     ','                ','                ','                '
) @{ '#'= $purple; 'b'= $blue; 'w'= $white }
