$ErrorActionPreference = 'Stop'

$packRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\resource-pack\RedeOrbit-Tags')).Path
$assetsRoot = Join-Path $packRoot 'assets'
$zipPath = Join-Path (Split-Path $packRoot -Parent) 'RedeOrbit-Tags.zip'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::OpenRead($zipPath)
try {
    $entries = [System.Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
    foreach ($entry in $archive.Entries) { [void]$entries.Add($entry.FullName) }

    $weaponModels = @(
        'orbit:cosmetics/reindeer_axe',
        'orbit:seasonal/candy_sword',
        'orbit:seasonal/midnight_bell',
        'orbit:seasonal/star_bow',
        'orbit:seasonal/falling_star',
        'orbit:seasonal/explosive_present',
        'orbit:seasonal/north_pole_spear',
        'orbit:seasonal/nutcracker_axe',
        'orbit:seasonal/silent_night',
        'orbit:seasonal/elf_hammer',
        'orbit:seasonal/sugar_pickaxe',
        'orbit:seasonal/eternal_snow_shovel',
        'orbit:seasonal/elf_hoe',
        'orbit:seasonal/frozen_lake_rod',
        'orbit:seasonal/gingerbread_shield',
        'orbit:seasonal/sleigh_elytra'
    )

    $checks = 0
    foreach ($itemId in $weaponModels) {
        $parts = $itemId.Split(':', 2)
        $definitionRelative = "$($parts[0])/items/$($parts[1]).json"
        $definitionPath = Join-Path $assetsRoot $definitionRelative
        if (-not (Test-Path -LiteralPath $definitionPath -PathType Leaf)) { throw "Definição ausente: $definitionRelative" }
        $definition = Get-Content -LiteralPath $definitionPath -Raw | ConvertFrom-Json
        if (-not $entries.Contains("assets/$definitionRelative")) { throw "Definição ausente no ZIP: $definitionRelative" }
        $checks += 2

        $modelId = $definition.model.model
        if ([string]::IsNullOrWhiteSpace($modelId)) { throw "Item sem modelo: $itemId" }
        $modelParts = $modelId.Split(':', 2)
        $modelRelative = "$($modelParts[0])/models/$($modelParts[1]).json"
        $modelPath = Join-Path $assetsRoot $modelRelative
        if (-not (Test-Path -LiteralPath $modelPath -PathType Leaf)) { throw "Modelo ausente: $modelRelative" }
        $model = Get-Content -LiteralPath $modelPath -Raw | ConvertFrom-Json
        if (-not $entries.Contains("assets/$modelRelative")) { throw "Modelo ausente no ZIP: $modelRelative" }
        $checks += 2

        $textureId = $model.textures.layer0
        if ([string]::IsNullOrWhiteSpace($textureId)) { throw "Modelo sem textura layer0: $modelRelative" }
        $textureParts = $textureId.Split(':', 2)
        $textureRelative = "$($textureParts[0])/textures/$($textureParts[1]).png"
        if (-not (Test-Path -LiteralPath (Join-Path $assetsRoot $textureRelative) -PathType Leaf)) { throw "Textura ausente: $textureRelative" }
        if (-not $entries.Contains("assets/$textureRelative")) { throw "Textura ausente no ZIP: $textureRelative" }
        $checks += 2
    }

    Write-Output "Armas verificadas: $($weaponModels.Count) modelos, $checks arquivos de definição/modelo/textura conferidos na pasta e no ZIP."
}
finally {
    $archive.Dispose()
}