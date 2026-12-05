$ErrorActionPreference = 'Stop'
$repositoryRoot = $PSScriptRoot
while ($repositoryRoot -and -not (Test-Path -LiteralPath (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1'))) {
    $parent = Split-Path $repositoryRoot -Parent
    if ($parent -eq $repositoryRoot) { $repositoryRoot = $null; break }
    $repositoryRoot = $parent
}
if (-not $repositoryRoot) { throw 'Não encontrei o validador de integridade textual do repositório.' }
& (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1')

$root = Split-Path $PSScriptRoot -Parent
$classes = Join-Path $PSScriptRoot 'build/classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null

$classpath = (Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';'
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'plugins') -Filter 'LuckPerms-Bukkit-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src/main/java') -Recurse -Filter '*.java').FullName
& javac --release 21 -encoding UTF-8 -classpath $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha ao compilar BetterNametags' }

Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'src/main/resources/plugin.yml') -Destination $classes -Force
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'src/main/resources/config.yml') -Destination $classes -Force
$jar = Join-Path $PSScriptRoot 'build/BetterNametags-1.0.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar BetterNametags' }
Write-Output $jar
