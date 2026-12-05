$ErrorActionPreference = 'Stop'

$packRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\resource-pack\RedeOrbit-Tags')).Path
$assetsRoot = Join-Path $packRoot 'assets'
$zipPath = Join-Path (Split-Path $packRoot -Parent) 'RedeOrbit-Tags.zip'
$checks = 0
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::OpenRead($zipPath)
$archiveEntries = [System.Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
foreach ($entry in $archive.Entries) { [void]$archiveEntries.Add($entry.FullName) }

function Assert-File($Path) {
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) { throw "Arquivo ausente no pacote: $Path" }
    $script:checks++
}

function Read-Json($Path) {
    Assert-File $Path
    Get-Content -LiteralPath $Path -Raw | ConvertFrom-Json
}

function Assert-ZipEntry($Path) {
    if (-not $archiveEntries.Contains($Path)) { throw "Arquivo ausente no ZIP: $Path" }
    $script:checks++
}

foreach ($key in @('natalina', 'supernova', 'antimateria', 'singularidade', 'nebulosa')) {
    $definitionPath = Join-Path $assetsRoot "orbit/items/crates/keys/$key.json"
    $definition = Read-Json $definitionPath
    Assert-ZipEntry "assets/orbit/items/crates/keys/$key.json"
    $modelId = $definition.model.model
    $modelParts = $modelId.Split(':', 2)
    $modelPath = Join-Path $assetsRoot "$($modelParts[0])/models/$($modelParts[1]).json"
    $model = Read-Json $modelPath
    Assert-ZipEntry "assets/$($modelParts[0])/models/$($modelParts[1]).json"
    $textureId = $model.textures.layer0
    $textureParts = $textureId.Split(':', 2)
    $texturePath = "$($textureParts[0])/textures/$($textureParts[1]).png"
    Assert-File (Join-Path $assetsRoot $texturePath)
    Assert-ZipEntry "assets/$texturePath"
}

foreach ($equipment in @('guardian_nevasca', 'soberano_solsticio')) {
    $definition = Read-Json (Join-Path $assetsRoot "orbit/equipment/$equipment.json")
    Assert-ZipEntry "assets/orbit/equipment/$equipment.json"
    foreach ($layerType in @('humanoid', 'humanoid_leggings')) {
        foreach ($layer in $definition.layers.$layerType) {
            $textureParts = $layer.texture.Split(':', 2)
            $texturePath = "$($textureParts[0])/textures/entity/equipment/humanoid/$($textureParts[1]).png"
            Assert-File (Join-Path $assetsRoot $texturePath)
            Assert-ZipEntry "assets/$texturePath"
        }
    }
}

Write-Output "Pacote validado: $checks arquivos de definição/modelo/textura encontrados; JSONs carregados sem erro."
$cosmetics = @(
    'gorro_bom_velhinho','chifres_rudolph','aurora_natal','pegadas_polo_norte',
    'estrela_vespera','mini_boneco_neve','duende_bolso','treno_bolso',
    'explosao_natalina','nevasca_festiva','espirito_natalino','guardiao_noite_feliz',
    'sino_desejos','presente_misterioso','cachecol_solsticio','tiara_flocos',
    'coroa_vespera','lanterna_polo','rastro_estrelas','teleporte_aurora',
    'raposinha_artica','pinguim_neves'
)
foreach ($cosmetic in $cosmetics) {
    $definitionRelative = "orbit/items/seasonal/cosmetics/$cosmetic.json"
    $definition = Read-Json (Join-Path $assetsRoot $definitionRelative)
    Assert-ZipEntry "assets/$definitionRelative"
    $modelId = $definition.model.model
    $modelParts = $modelId.Split(':', 2)
    $modelRelative = "$($modelParts[0])/models/$($modelParts[1]).json"
    $model = Read-Json (Join-Path $assetsRoot $modelRelative)
    Assert-ZipEntry "assets/$modelRelative"
    $textureId = $model.textures.layer0
    $textureParts = $textureId.Split(':', 2)
    $textureRelative = "$($textureParts[0])/textures/$($textureParts[1]).png"
    Assert-File (Join-Path $assetsRoot $textureRelative)
    Assert-ZipEntry "assets/$textureRelative"
}
Write-Output "Cosméticos verificados: $($cosmetics.Count) modelos com textura presentes na fonte e no ZIP."
$archive.Dispose()
