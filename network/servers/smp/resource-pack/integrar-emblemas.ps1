$ErrorActionPreference = 'Stop'
$source = Join-Path $PSScriptRoot 'rank-badges'
$target = Join-Path $PSScriptRoot 'RedeOrbit-Tags/assets/minecraft/textures/tags'
$generator = Join-Path $PSScriptRoot 'generate-premium-badges.mjs'
$roles = @('dono','gerente','admin','mod','suporte','parceiro','eclipse','astral','quasar','blazar','hypernova','oblivion')

& node $generator
if ($LASTEXITCODE -ne 0) { throw 'Falha ao gerar as tags pixeladas.' }
New-Item -ItemType Directory -Force -Path $source, $target | Out-Null
foreach ($role in $roles) {
    $image = Join-Path $source "$role.png"
    if (-not (Test-Path -LiteralPath $image)) { throw "Imagem ausente: $image" }
    Copy-Item -LiteralPath $image -Destination (Join-Path $target "$role.png") -Force
}
Write-Output "Tags pixeladas atualizadas no resource pack. Altura da fonte continua 8."
