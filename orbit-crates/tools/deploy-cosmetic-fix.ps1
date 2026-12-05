$ErrorActionPreference = 'Stop'
$sourcePath = 'E:\RedeOrbit\plugins\OrbitCrates-1.0.0.jar'
$backupPath = 'E:\RedeOrbit\backups\OrbitCrates-1.0.0-before-cosmetic-fix-20261124.jar'
$builtPath = Join-Path $PSScriptRoot '..\build\OrbitCrates-1.0.0.jar'

if (-not (Test-Path -LiteralPath $sourcePath -PathType Leaf)) { throw "JAR ativo não encontrado: $sourcePath" }
if (-not (Test-Path -LiteralPath $builtPath -PathType Leaf)) { throw "JAR compilado não encontrado: $builtPath" }
if (-not (Test-Path -LiteralPath (Split-Path $backupPath -Parent) -PathType Container)) {
    New-Item -ItemType Directory -Path (Split-Path $backupPath -Parent) -Force | Out-Null
}
Copy-Item -LiteralPath $sourcePath -Destination $backupPath -Force
Copy-Item -LiteralPath $builtPath -Destination $sourcePath -Force
Get-Item -LiteralPath $sourcePath, $backupPath | Select-Object FullName, Length, LastWriteTime
