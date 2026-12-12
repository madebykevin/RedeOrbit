$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
$source = Join-Path $PSScriptRoot 'RedeOrbit-Tags'
$destination = Join-Path $PSScriptRoot 'RedeOrbit-Tags.zip'
# Menus do CustomMenus (capas que escondem as molduras dos slots vazios): junta a saída de todos os servidores que
# recebem este pack. Cada menu tem um código fixo pelo nome, igual em todos os servidores, então não há troca de fundo.
$packModes = @('lobby','smp','creative','randomkits')
$networkServers = Join-Path (Split-Path $PSScriptRoot -Parent) 'network/servers'
$orbitAssets = Join-Path $source 'assets/orbit'
$targetFont = Join-Path $orbitAssets 'font/custommenus.json'
$targetTextures = Join-Path $orbitAssets 'textures/gui/custommenus'
$menuOverrides = Join-Path $PSScriptRoot 'menu-overrides/custommenus'
function Get-OrbitCodepoint([string]$text) { [char]::ConvertToUtf32($text, 0) }
function Get-OrbitJsonChar([int]$codepoint) { (([char]::ConvertFromUtf32($codepoint)).ToCharArray() | ForEach-Object { '\u{0:x4}' -f [int]$_ }) -join '' }
New-Item -ItemType Directory -Path (Split-Path $targetFont -Parent) -Force | Out-Null
if (Test-Path -LiteralPath $targetTextures) { Remove-Item -LiteralPath $targetTextures -Recurse -Force }
New-Item -ItemType Directory -Path $targetTextures -Force | Out-Null
$advances = @{}
$bitmaps = [ordered]@{}
$glyphOwner = @{}
$textureHash = @{}
foreach ($mode in $packModes) {
    $generatedOrbit = Join-Path $networkServers "$mode/plugins/CustomMenus/pack-output/assets/orbit"
    $generatedFont = Join-Path $generatedOrbit 'font/custommenus.json'
    if (-not (Test-Path -LiteralPath $generatedFont)) { continue }
    $font = [System.IO.File]::ReadAllText($generatedFont, [System.Text.Encoding]::UTF8) | ConvertFrom-Json
    foreach ($provider in $font.providers) {
        if ($provider.type -eq 'space') {
            foreach ($property in $provider.advances.PSObject.Properties) {
                $code = Get-OrbitCodepoint $property.Name
                if ($advances.ContainsKey($code) -and $advances[$code] -ne $property.Value) { throw "Espaçador U+$('{0:X}' -f $code) com valores diferentes entre servidores ($mode). Reinicie todos com o CustomMenus novo." }
                $advances[$code] = $property.Value
            }
            continue
        }
        if ($provider.type -ne 'bitmap') { continue }
        $name = Split-Path $provider.file -Leaf
        $code = Get-OrbitCodepoint ($provider.chars -join '')
        $png = Join-Path $generatedOrbit "textures/gui/custommenus/$name"
        $hash = (Get-FileHash -LiteralPath $png -Algorithm SHA1).Hash
        if ($glyphOwner.ContainsKey($code) -and $glyphOwner[$code] -ne $name) { throw "Os menus $($glyphOwner[$code]) e $name ($mode) usam o mesmo código. Renomeie um deles." }
        if ($textureHash.ContainsKey($name) -and $textureHash[$name] -ne $hash) { Write-Warning "Menu $name gera fundos diferentes entre servidores; usando o do primeiro servidor da lista ($($bitmaps[$name].mode)). Deixe o menu igual em todos." ; continue }
        if ($bitmaps.Contains($name)) { continue }
        $glyphOwner[$code] = $name
        $textureHash[$name] = $hash
        $bitmaps[$name] = @{ file = $provider.file; ascent = $provider.ascent; height = $provider.height; code = $code; mode = $mode }
        Copy-Item -LiteralPath $png -Destination (Join-Path $targetTextures $name) -Force
    }
}
if ($bitmaps.Count -eq 0) {
    Remove-Item -LiteralPath $targetFont -Force -ErrorAction SilentlyContinue
} else {
    $spaceJson = ($advances.Keys | Sort-Object | ForEach-Object { '"' + (Get-OrbitJsonChar $_) + '":' + $advances[$_] }) -join ','
    $bitmapJson = ($bitmaps.Values | ForEach-Object { '{"type":"bitmap","file":"' + $_.file + '","ascent":' + $_.ascent + ',"height":' + $_.height + ',"chars":["' + (Get-OrbitJsonChar $_.code) + '"]}' }) -join ','
    [System.IO.File]::WriteAllText($targetFont, '{"providers":[{"type":"space","advances":{' + $spaceJson + '}},' + $bitmapJson + ']}', [System.Text.UTF8Encoding]::new($false))
}
# Texturas feitas à mão substituem a gerada de mesmo nome (<id do menu>.png), de qualquer servidor.
if (Test-Path -LiteralPath $menuOverrides) {
    Get-ChildItem -LiteralPath $menuOverrides -File -Filter '*.png' | ForEach-Object {
        if (-not $bitmaps.Contains($_.Name)) { Write-Warning "Override $($_.Name) sem menu gerado com esse nome; ignorado." ; return }
        Copy-Item -LiteralPath $_.FullName -Destination (Join-Path $targetTextures $_.Name) -Force
    }
}
Write-Output "Menus no pack: $($bitmaps.Count) ($((($bitmaps.Keys | ForEach-Object { $_ -replace '\.png$','' }) -join ', ')))"
$stream = [System.IO.File]::Open($destination, [System.IO.FileMode]::Create)
$archive = New-Object System.IO.Compression.ZipArchive($stream, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($file in Get-ChildItem -LiteralPath $source -Recurse -File) {
        $entry = $file.FullName.Substring($source.Length + 1).Replace('\', '/')
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $file.FullName, $entry) | Out-Null
    }
} finally {
    $archive.Dispose()
    $stream.Dispose()
}
Copy-Item -LiteralPath $destination -Destination (Join-Path $env:APPDATA '.minecraft/resourcepacks/RedeOrbit-Tags.zip')
$hash = (Get-FileHash -LiteralPath $destination -Algorithm SHA1).Hash
$serverProperties = Join-Path (Split-Path $PSScriptRoot -Parent) 'server.properties'
if (Test-Path -LiteralPath $serverProperties) {
    $properties = [System.IO.File]::ReadAllText($serverProperties)
    if ($properties -match '(?m)^resource-pack-sha1=') {
        $properties = [System.Text.RegularExpressions.Regex]::Replace($properties, '(?m)^resource-pack-sha1=.*$', "resource-pack-sha1=$hash")
    } else {
        $properties = $properties.TrimEnd("`r", "`n") + "`r`nresource-pack-sha1=$hash`r`n"
    }
    [System.IO.File]::WriteAllText($serverProperties, $properties, [System.Text.UTF8Encoding]::new($false))
}
foreach ($mode in $packModes) {
    $modeRoot = Join-Path $networkServers $mode
    $modePack = Join-Path $modeRoot 'resource-pack/RedeOrbit-Tags.zip'
    $modeProperties = Join-Path $modeRoot 'server.properties'
    New-Item -ItemType Directory -Path (Split-Path $modePack -Parent) -Force | Out-Null
    Copy-Item -LiteralPath $destination -Destination $modePack -Force
    if (Test-Path -LiteralPath $modeProperties) {
        $modeText = [System.IO.File]::ReadAllText($modeProperties)
        if ($modeText -match '(?m)^resource-pack-sha1=') {
            $modeText = [System.Text.RegularExpressions.Regex]::Replace($modeText, '(?m)^resource-pack-sha1=.*$', "resource-pack-sha1=$hash")
        } else {
            $modeText = $modeText.TrimEnd("`r", "`n") + "`r`nresource-pack-sha1=$hash`r`n"
        }
        [System.IO.File]::WriteAllText($modeProperties, $modeText, [System.Text.UTF8Encoding]::new($false))
    }
}
# Avisa cada CustomMenus que o pack já tem os menus dele (sem isso ele não liga as capas e as molduras aparecem).
foreach ($mode in $packModes) {
    $packOutput = Join-Path $networkServers "$mode/plugins/CustomMenus/pack-output"
    $generatedRevision = Join-Path $packOutput 'revision.txt'
    if (Test-Path -LiteralPath $generatedRevision) { Copy-Item -LiteralPath $generatedRevision -Destination (Join-Path $packOutput 'pack-built-revision.txt') -Force }
}
Write-Output "SHA-1: $hash"
