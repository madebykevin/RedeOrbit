$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$pack = Join-Path $PSScriptRoot 'RedeOrbit-Tags'
$gameJar = Join-Path $env:APPDATA '.minecraft/versions/1.21.10/1.21.10.jar'
$jarTool = 'C:\Program Files\Java\jdk-25\bin\jar.exe'
if (!(Test-Path -LiteralPath $gameJar)) { throw "Minecraft 1.21.10 não encontrado: $gameJar" }

$temp = Join-Path $env:TEMP ('orbit-chest-textures-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $temp -Force | Out-Null
Push-Location $temp
try {
    & $jarTool --extract --file $gameJar 'assets/minecraft/textures/entity/chest/normal.png'
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível extrair textura original do baú.' }
    $source = Join-Path $temp 'assets/minecraft/textures/entity/chest/normal.png'
    $bitmap = [System.Drawing.Bitmap]::new($source)
    if ($bitmap.Width -ne 64 -or $bitmap.Height -ne 64) { throw "Textura original inesperada: $($bitmap.Width)x$($bitmap.Height)." }
    $opaquePixels = 0
    for ($sy=0; $sy -lt 64; $sy++) { for ($sx=0; $sx -lt 64; $sx++) { if ($bitmap.GetPixel($sx,$sy).A -gt 0) { $opaquePixels++ } } }
    Write-Output "Textura base: $($bitmap.Width)x$($bitmap.Height), $opaquePixels pixels opacos"
    foreach ($point in @(@(12,12),@(20,20),@(30,20),@(32,32),@(10,40),@(40,40))) { $sample=$bitmap.GetPixel($point[0],$point[1]); Write-Output "base $($point[0]),$($point[1]) = $($sample.R),$($sample.G),$($sample.B),$($sample.A)" }
    function Convert-HslToColor([double]$Hue, [double]$Saturation, [double]$Lightness, [int]$Alpha) {
        $h = (($Hue % 360) + 360) % 360
        $s = [Math]::Max(0, [Math]::Min(1, $Saturation))
        $l = [Math]::Max(0, [Math]::Min(1, $Lightness))
        $c = (1 - [Math]::Abs(2 * $l - 1)) * $s
        $x = $c * (1 - [Math]::Abs((($h / 60) % 2) - 1))
        $m = $l - $c / 2
        if ($h -lt 60) { $r=$c; $g=$x; $b=0 }
        elseif ($h -lt 120) { $r=$x; $g=$c; $b=0 }
        elseif ($h -lt 180) { $r=0; $g=$c; $b=$x }
        elseif ($h -lt 240) { $r=0; $g=$x; $b=$c }
        elseif ($h -lt 300) { $r=$x; $g=0; $b=$c }
        else { $r=$c; $g=0; $b=$x }
        return [System.Drawing.Color]::FromArgb($Alpha,
            [int][Math]::Round(($r+$m)*255), [int][Math]::Round(($g+$m)*255), [int][Math]::Round(($b+$m)*255))
    }

    $tiers = @(
        @{ File='orbita.png'; Hue=276; Accent=282; Dark=264; Darken=1.00 },
        @{ File='nebulosa.png'; Hue=276; Accent=192; Dark=251; Darken=0.92 },
        @{ File='supernova.png'; Hue=319; Accent=43; Dark=281; Darken=1.00 },
        @{ File='singularidade.png'; Hue=263; Accent=43; Dark=267; Darken=0.68 }
    )
    $outputDir = Join-Path $pack 'assets/orbit/textures/entity/chest'
    New-Item -ItemType Directory -Path $outputDir -Force | Out-Null
    foreach ($tier in $tiers) {
        $result = [System.Drawing.Bitmap]::new(64, 64, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
        for ($y=0; $y -lt 64; $y++) {
            for ($x=0; $x -lt 64; $x++) {
                $pixel = $bitmap.GetPixel($x,$y)
                if ($pixel.A -eq 0) { $result.SetPixel($x,$y,[System.Drawing.Color]::Transparent); continue }
                $hue = $pixel.GetHue(); $sat = $pixel.GetSaturation(); $light = $pixel.GetBrightness()
                if ($light -lt 0.10) {
                    $color = Convert-HslToColor $tier.Dark 0.42 ([Math]::Max(0.015,$light*$tier.Darken)) $pixel.A
                } elseif ($sat -gt 0.16 -and $hue -ge 5 -and $hue -le 55) {
                    $color = Convert-HslToColor $tier.Hue ([Math]::Min(0.95,[Math]::Max(0.48,$sat*1.35))) ([Math]::Max(0.04,[Math]::Min(0.92,$light*$tier.Darken))) $pixel.A
                } elseif ($sat -lt 0.16 -and $light -gt 0.20) {
                    $accentSat = if ($tier.Accent -eq 43) { 0.70 } else { 0.58 }
                    $color = Convert-HslToColor $tier.Accent $accentSat ([Math]::Max(0.20,[Math]::Min(0.82,$light*$tier.Darken))) $pixel.A
                } else {
                    $color = Convert-HslToColor $tier.Hue ([Math]::Max(0.38,$sat)) ([Math]::Max(0.03,[Math]::Min(0.92,$light*$tier.Darken))) $pixel.A
                }
                $result.SetPixel($x,$y,$color)
            }
        }
        $destination = Join-Path $outputDir $tier.File
        $result.Save($destination,[System.Drawing.Imaging.ImageFormat]::Png)
        $alphaCount = 0
        for ($sy=0; $sy -lt 64; $sy++) { for ($sx=0; $sx -lt 64; $sx++) { if ($result.GetPixel($sx,$sy).A -gt 0) { $alphaCount++ } } }
        $sample = $result.GetPixel(20,20)
        Write-Output "$($tier.File): $alphaCount pixels opacos, amostra madeira RGB=$($sample.R),$($sample.G),$($sample.B), A=$($sample.A)"
        $result.Dispose()
    }
    $bitmap.Dispose()
} finally {
    Pop-Location
    $resolvedTemp = [System.IO.Path]::GetFullPath($temp)
    $tempRoot = [System.IO.Path]::GetFullPath($env:TEMP).TrimEnd('\') + '\'
    if (!$resolvedTemp.StartsWith($tempRoot, [System.StringComparison]::OrdinalIgnoreCase) -or !(Split-Path -Leaf $resolvedTemp).StartsWith('orbit-chest-textures-')) {
        throw "Pasta temporária inesperada; não removida: $resolvedTemp"
    }
    Remove-Item -LiteralPath $temp -Recurse -Force
}
Write-Output "Quatro texturas de baú geradas em $outputDir"
