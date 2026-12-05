$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$resourcePackRoot = 'E:\RedeOrbit\resource-pack'
$pack = Join-Path $resourcePackRoot 'RedeOrbit-Tags'
$sourceRoot = Join-Path $pack 'assets\orbit\textures\item'
$backupRoot = Join-Path $resourcePackRoot 'source-originals\weapon-textures'
$seasonal = @(
    'seasonal\candy_sword.png',
    'seasonal\midnight_bell.png',
    'seasonal\star_bow.png',
    'seasonal\falling_star.png',
    'seasonal\explosive_present.png',
    'seasonal\north_pole_spear.png',
    'seasonal\nutcracker_axe.png',
    'seasonal\silent_night.png',
    'seasonal\elf_hammer.png',
    'seasonal\sugar_pickaxe.png',
    'seasonal\eternal_snow_shovel.png',
    'seasonal\elf_hoe.png',
    'seasonal\frozen_lake_rod.png',
    'cosmetics\reindeer_axe.png'
)

function Get-Pixel([System.Drawing.Bitmap]$Bitmap, [int]$X, [int]$Y) {
    if ($X -lt 0 -or $Y -lt 0 -or $X -ge $Bitmap.Width -or $Y -ge $Bitmap.Height) { return [System.Drawing.Color]::Transparent }
    return $Bitmap.GetPixel($X, $Y)
}

function New-DepthTexture([string]$InputPath, [string]$OutputPath) {
    $src = [System.Drawing.Bitmap]::FromFile($InputPath)
    $dst = New-Object System.Drawing.Bitmap($src.Width, $src.Height, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    try {
        for ($y = 0; $y -lt $src.Height; $y++) {
            for ($x = 0; $x -lt $src.Width; $x++) {
                $c = $src.GetPixel($x, $y)
                if ($c.A -eq 0) { continue }
                foreach ($offset in @(2, 1)) {
                    $sx = $x + $offset
                    $sy = $y + $offset
                    if ($sx -ge $dst.Width -or $sy -ge $dst.Height) { continue }
                    $factor = if ($offset -eq 2) { 0.20 } else { 0.38 }
                    $shadow = [System.Drawing.Color]::FromArgb([Math]::Min(245, $c.A), [int]($c.R * $factor), [int]($c.G * $factor), [int]($c.B * $factor))
                    $existing = $dst.GetPixel($sx, $sy)
                    if ($existing.A -lt $shadow.A) { $dst.SetPixel($sx, $sy, $shadow) }
                }
            }
        }
        for ($y = 0; $y -lt $src.Height; $y++) {
            for ($x = 0; $x -lt $src.Width; $x++) {
                $c = $src.GetPixel($x, $y)
                if ($c.A -eq 0) { continue }
                $right = (Get-Pixel $src ($x + 1) $y).A -gt 0
                $below = (Get-Pixel $src $x ($y + 1)).A -gt 0
                $left = (Get-Pixel $src ($x - 1) $y).A -gt 0
                $above = (Get-Pixel $src $x ($y - 1)).A -gt 0
                if (-not $right -or -not $below) { $factor = 0.58 }
                elseif (-not $left -or -not $above) { $factor = 1.20 }
                else { $factor = 1.0 }
                $r = [Math]::Max(0, [Math]::Min(255, [int]($c.R * $factor)))
                $g = [Math]::Max(0, [Math]::Min(255, [int]($c.G * $factor)))
                $b = [Math]::Max(0, [Math]::Min(255, [int]($c.B * $factor)))
                $dst.SetPixel($x, $y, [System.Drawing.Color]::FromArgb($c.A, $r, $g, $b))
            }
        }
        $dst.Save($OutputPath, [System.Drawing.Imaging.ImageFormat]::Png)
    } finally {
        $dst.Dispose()
        $src.Dispose()
    }
}

foreach ($relative in $seasonal) {
    $source = Join-Path $sourceRoot $relative
    $backup = Join-Path $backupRoot $relative
    New-Item -ItemType Directory -Path (Split-Path $backup -Parent) -Force | Out-Null
    if (-not (Test-Path -LiteralPath $backup)) { Copy-Item -LiteralPath $source -Destination $backup }
    New-DepthTexture $backup $source
}

$vanillaRoot = Join-Path $env:APPDATA '.minecraft\versions\1.21.10\1.21.10.jar'
$tempDir = Join-Path $env:TEMP 'orbit-weapon-anim'
New-Item -ItemType Directory -Path $tempDir -Force | Out-Null
Push-Location $tempDir
try {
    & 'C:\Program Files\Java\jdk-25\bin\jar.exe' xf $vanillaRoot 'assets/minecraft/textures/item/bow_pulling_0.png' 'assets/minecraft/textures/item/bow_pulling_1.png' 'assets/minecraft/textures/item/bow_pulling_2.png' 'assets/minecraft/textures/item/fishing_rod_cast.png'
} finally { Pop-Location }
$extracted = Join-Path $tempDir 'assets\minecraft\textures\item'

function New-TintedTexture([string]$InputPath, [string]$OutputPath, [string]$Theme) {
    $src = [System.Drawing.Bitmap]::FromFile($InputPath)
    $dst = New-Object System.Drawing.Bitmap($src.Width, $src.Height, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    try {
        for ($y = 0; $y -lt $src.Height; $y++) {
            for ($x = 0; $x -lt $src.Width; $x++) {
                $c = $src.GetPixel($x, $y)
                if ($c.A -eq 0) { continue }
                $luma = (0.2126 * $c.R) + (0.7152 * $c.G) + (0.0722 * $c.B)
                if ($Theme -eq 'starbow') {
                    if ($luma -lt 70) { $t = @(13, 19, 49) }
                    elseif ($luma -lt 115) { $t = @(28, 45, 105) }
                    elseif ($luma -lt 160) { $t = @(42, 104, 190) }
                    elseif ($luma -lt 205) { $t = @(88, 190, 236) }
                    else { $t = @(235, 211, 139) }
                } else {
                    if ($luma -lt 70) { $t = @(10, 23, 58) }
                    elseif ($luma -lt 115) { $t = @(24, 65, 133) }
                    elseif ($luma -lt 160) { $t = @(39, 135, 187) }
                    elseif ($luma -lt 205) { $t = @(105, 213, 238) }
                    else { $t = @(239, 252, 255) }
                }
                $dst.SetPixel($x, $y, [System.Drawing.Color]::FromArgb($c.A, $t[0], $t[1], $t[2]))
            }
        }
        $dst.Save($OutputPath, [System.Drawing.Imaging.ImageFormat]::Png)
    } finally {
        $dst.Dispose()
        $src.Dispose()
    }
}

$itemTextureRoot = Join-Path $pack 'assets\orbit\textures\item\seasonal'
foreach ($index in 0..2) {
    $source = Join-Path $extracted ("bow_pulling_{0}.png" -f $index)
    $texture = Join-Path $itemTextureRoot ("star_bow_pulling_{0}.png" -f $index)
    New-TintedTexture $source $texture 'starbow'
}
New-TintedTexture (Join-Path $extracted 'fishing_rod_cast.png') (Join-Path $itemTextureRoot 'frozen_lake_rod_cast.png') 'rod'

function Write-Json([string]$Path, [string]$Content) {
    New-Item -ItemType Directory -Path (Split-Path $Path -Parent) -Force | Out-Null
    [System.IO.File]::WriteAllText($Path, $Content.Trim() + "`n", [System.Text.UTF8Encoding]::new($false))
}

$itemDefinitions = Join-Path $pack 'assets\orbit\items\seasonal'
$itemModels = Join-Path $pack 'assets\orbit\models\item\seasonal'
Write-Json (Join-Path $itemDefinitions 'star_bow.json') @'
{"model":{"type":"minecraft:condition","property":"minecraft:using_item","on_false":{"type":"minecraft:model","model":"orbit:item/seasonal/star_bow"},"on_true":{"type":"minecraft:range_dispatch","property":"minecraft:use_duration","scale":0.05,"fallback":{"type":"minecraft:model","model":"orbit:item/seasonal/star_bow_pulling_0"},"entries":[{"threshold":0.65,"model":{"type":"minecraft:model","model":"orbit:item/seasonal/star_bow_pulling_1"}},{"threshold":0.9,"model":{"type":"minecraft:model","model":"orbit:item/seasonal/star_bow_pulling_2"}}]}}}
'@
Write-Json (Join-Path $itemDefinitions 'frozen_lake_rod.json') @'
{"model":{"type":"minecraft:condition","property":"minecraft:fishing_rod/cast","on_false":{"type":"minecraft:model","model":"orbit:item/seasonal/frozen_lake_rod"},"on_true":{"type":"minecraft:model","model":"orbit:item/seasonal/frozen_lake_rod_cast"}}}
'@
foreach ($index in 0..2) {
    $textureName = "star_bow_pulling_{0}" -f $index
    $modelJson = '{"parent":"minecraft:item/bow_pulling_INDEX","textures":{"layer0":"orbit:item/seasonal/TEXTURE"}}'.Replace('INDEX', [string]$index).Replace('TEXTURE', $textureName)
    Write-Json (Join-Path $itemModels ($textureName + '.json')) $modelJson
}
Write-Json (Join-Path $itemModels 'frozen_lake_rod_cast.json') @'
{"parent":"minecraft:item/fishing_rod_cast","textures":{"layer0":"orbit:item/seasonal/frozen_lake_rod_cast"}}
'@

Write-Output 'Profundidade aplicada a 14 armas; estados de puxada do arco e de arremesso da vara gerados.'
