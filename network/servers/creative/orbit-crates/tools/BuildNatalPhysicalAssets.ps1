param(
  [string]$PackRoot = 'E:\RedeOrbit\resource-pack\RedeOrbit-Tags',
  [string]$AtlasPath = 'C:\Users\ionbr\.codex\generated_images\01a1e507-7185-74a0-8968-33bec1581aea\exec-df3115cf-fb9d-4719-8f9b-5665e705eb87.png'
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$entries = @(
  @{id='candy_sword'; parent='minecraft:item/handheld'; cell=0},
  @{id='midnight_bell'; parent='minecraft:item/handheld'; cell=1},
  @{id='star_bow'; parent='minecraft:item/bow'; cell=2},
  @{id='falling_star'; parent='minecraft:item/handheld'; cell=3},
  @{id='explosive_present'; parent='minecraft:item/crossbow'; cell=4},
  @{id='north_pole_spear'; parent='minecraft:item/handheld'; cell=5},
  @{id='nutcracker_axe'; parent='minecraft:item/handheld'; cell=6},
  @{id='silent_night'; parent='minecraft:item/handheld'; cell=7},
  @{id='elf_hammer'; parent='minecraft:item/handheld'; cell=8},
  @{id='sugar_pickaxe'; parent='minecraft:item/handheld'; cell=9},
  @{id='eternal_snow_shovel'; parent='minecraft:item/handheld'; cell=10},
  @{id='elf_hoe'; parent='minecraft:item/handheld'; cell=11},
  @{id='frozen_lake_rod'; parent='minecraft:item/handheld'; cell=12},
  @{id='gingerbread_shield'; parent='minecraft:item/shield'; cell=13},
  @{id='sleigh_elytra'; parent='minecraft:item/elytra'; cell=14},
  @{id='holiday_chestplate_icon'; parent='minecraft:item/generated'; cell=15}
)
$bitmap = [System.Drawing.Bitmap]::FromFile($AtlasPath)
try {
  $cellW = $bitmap.Width / 4.0
  $cellH = $bitmap.Height / 4.0
  foreach ($entry in $entries) {
    $col = $entry.cell % 4
    $row = [math]::Floor($entry.cell / 4)
    $left = [int][math]::Floor($col * $cellW)
    $top = [int][math]::Floor($row * $cellH)
    $right = [int][math]::Floor(($col + 1) * $cellW)
    $bottom = [int][math]::Floor(($row + 1) * $cellH)
    $bounds = $null
    for ($y = $top; $y -lt $bottom; $y++) {
      for ($x = $left; $x -lt $right; $x++) {
        if ($bitmap.GetPixel($x,$y).A -gt 8) {
          if ($null -eq $bounds) { $bounds = [int[]]@($x,$y,$x,$y) }
          else { $bounds[0]=[math]::Min($bounds[0],$x); $bounds[1]=[math]::Min($bounds[1],$y); $bounds[2]=[math]::Max($bounds[2],$x); $bounds[3]=[math]::Max($bounds[3],$y) }
        }
      }
    }
    if ($null -eq $bounds) { throw "Atlas cell $($entry.cell) is empty" }
    $srcW = $bounds[2]-$bounds[0]+1; $srcH = $bounds[3]-$bounds[1]+1
    $scale = [math]::Min(28.0/$srcW,28.0/$srcH)
    $dstW = [math]::Max(1,[int][math]::Round($srcW*$scale))
    $dstH = [math]::Max(1,[int][math]::Round($srcH*$scale))
    $image = [System.Drawing.Bitmap]::new(32,32,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $graphics = [System.Drawing.Graphics]::FromImage($image)
    try {
      $graphics.Clear([System.Drawing.Color]::Transparent)
      $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
      $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
      $graphics.DrawImage($bitmap,[System.Drawing.Rectangle]::new([int](16-$dstW/2),[int](16-$dstH/2),$dstW,$dstH),[System.Drawing.Rectangle]::new($bounds[0],$bounds[1],$srcW,$srcH),[System.Drawing.GraphicsUnit]::Pixel)
    } finally { $graphics.Dispose() }
    $textureDir = Join-Path $PackRoot 'assets/orbit/textures/item/seasonal'
    $modelDir = Join-Path $PackRoot 'assets/orbit/models/item/seasonal'
    $definitionDir = Join-Path $PackRoot 'assets/orbit/items/seasonal'
    New-Item -ItemType Directory -Path $textureDir,$modelDir,$definitionDir -Force | Out-Null
    $image.Save((Join-Path $textureDir ($entry.id + '.png')),[System.Drawing.Imaging.ImageFormat]::Png)
    $image.Dispose()
    $model = @{ parent=$entry.parent; textures=@{layer0="orbit:item/seasonal/$($entry.id)"} } | ConvertTo-Json -Depth 8 -Compress
    $definition = @{ model=@{type='minecraft:model'; model="orbit:item/seasonal/$($entry.id)"} } | ConvertTo-Json -Depth 8 -Compress
    $utf8 = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText((Join-Path $modelDir ($entry.id + '.json')),$model,$utf8)
    [System.IO.File]::WriteAllText((Join-Path $definitionDir ($entry.id + '.json')),$definition,$utf8)
  }
} finally { $bitmap.Dispose() }

# Recolor the real vanilla equipment UV templates and add restrained pixel ornaments.
Add-Type -AssemblyName System.IO.Compression.FileSystem
$clientJar = 'C:\Users\ionbr\AppData\Roaming\.minecraft\versions\1.21.10\1.21.10.jar'
$zip = [System.IO.Compression.ZipFile]::OpenRead($clientJar)
try {
  $equipmentDir = Join-Path $PackRoot 'assets/orbit/equipment'
  $equipmentTextureDir = Join-Path $PackRoot 'assets/orbit/textures/entity/equipment/humanoid/seasonal'
  New-Item -ItemType Directory -Path $equipmentDir,$equipmentTextureDir -Force | Out-Null
  $sets = @(
    @{id='guardian_nevasca'; source='diamond'; palette=@(@(16,41,74),@(31,115,183),@(83,190,222),@(229,250,255)); motif=@(99,232,255); accent=@(213,237,255)},
    @{id='soberano_solsticio'; source='netherite'; palette=@(@(42,18,26),@(117,30,42),@(198,40,40),@(229,183,81)); motif=@(245,209,123); accent=@(36,116,71)}
  )
  foreach ($set in $sets) {
    $sourceEntry = $zip.GetEntry("assets/minecraft/textures/entity/equipment/humanoid/$($set.source).png")
    if ($null -eq $sourceEntry) { throw "Textura vanilla ausente: $($set.source)" }
    $stream = $sourceEntry.Open(); $memory = New-Object System.IO.MemoryStream
    try { $stream.CopyTo($memory); $memory.Position = 0; $template = [System.Drawing.Bitmap]::new($memory) }
    finally { $stream.Dispose(); $memory.Dispose() }
    try {
      foreach ($variant in @(@{suffix=''; leggings=$false},@{suffix='_leggings'; leggings=$true})) {
        $result = [System.Drawing.Bitmap]::new($template.Width,$template.Height,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
        for ($y=0; $y -lt $template.Height; $y++) { for ($x=0; $x -lt $template.Width; $x++) {
          $pixel = $template.GetPixel($x,$y)
          if ($pixel.A -eq 0) { continue }
          $level = ($pixel.R + $pixel.G + $pixel.B) / 765.0
          $scaled = $level * 3.0; $idx = [math]::Min(2,[int][math]::Floor($scaled)); $mix = $scaled - $idx
          $a = $set.palette[$idx]; $b = $set.palette[$idx + 1]
          $red=[int]($a[0]+($b[0]-$a[0])*$mix); $green=[int]($a[1]+($b[1]-$a[1])*$mix); $blue=[int]($a[2]+($b[2]-$a[2])*$mix)
          # Snow crystal / polar-star embroidery on the chest and front waist UVs.
          if (!$variant.leggings -and $x -ge 20 -and $x -le 39 -and $y -ge 16 -and $y -le 28 -and (($x -eq 29 -and $y -ge 19 -and $y -le 23) -or ($y -eq 21 -and $x -ge 27 -and $x -le 31))) { $red=$set.motif[0];$green=$set.motif[1];$blue=$set.motif[2] }
          if ($variant.leggings -and $x -ge 20 -and $x -le 39 -and $y -ge 16 -and $y -le 31 -and (($x -eq 27 -and $y -ge 20 -and $y -le 23) -or ($y -eq 22 -and $x -ge 25 -and $x -le 29))) { $red=$set.motif[0];$green=$set.motif[1];$blue=$set.motif[2] }
          if ($set.id -eq 'soberano_solsticio' -and $x -ge 18 -and $x -le 40 -and $y -eq 16 -and ($x % 3 -eq 0)) { $red=$set.accent[0];$green=$set.accent[1];$blue=$set.accent[2] }
          $result.SetPixel($x,$y,[System.Drawing.Color]::FromArgb($pixel.A,$red,$green,$blue))
        }}
        $name = $set.id + $variant.suffix + '.png'
        $result.Save((Join-Path $equipmentTextureDir $name),[System.Drawing.Imaging.ImageFormat]::Png)
        $result.Dispose()
      }
    } finally { $template.Dispose() }
    $textureBase = if ($set.id -eq 'guardian_nevasca') {'guardian'} else {'solstice'}
    $equipment = @{layers=@{humanoid=@(@{texture="orbit:seasonal/$textureBase"});humanoid_leggings=@(@{texture="orbit:seasonal/${textureBase}_leggings"})}} | ConvertTo-Json -Depth 8 -Compress
    [System.IO.File]::WriteAllText((Join-Path $equipmentDir ($set.id + '.json')),$equipment,(New-Object System.Text.UTF8Encoding($false)))
  }
} finally { $zip.Dispose() } Write-Output "Criados $($entries.Count) ícones PNG, modelos e definições de itens sazonais."
Write-Output "Criados $($entries.Count) ícones PNG, modelos e definições de itens sazonais."
