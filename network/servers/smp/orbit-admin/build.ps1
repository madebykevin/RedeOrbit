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
$classpath = ((Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';')
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'plugins') -Filter 'LuckPerms-Bukkit-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'plugins') -Filter 'TAB*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'plugins') -Filter 'packetevents-spigot-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'plugins') -Filter 'voicechat-bukkit-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'plugins') -Filter 'PlaceholderAPI-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
$ErrorActionPreference = 'Continue'
& javac -Xlint:-removal -encoding UTF-8 -classpath $classpath -d $classes $sources
$ErrorActionPreference = 'Stop'
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilacao' }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml'),(Join-Path $PSScriptRoot 'config.yml'),(Join-Path $PSScriptRoot 'chat.yml'),(Join-Path $PSScriptRoot 'entradas.yml'),(Join-Path $PSScriptRoot 'promocoes.yml'),(Join-Path $PSScriptRoot 'server-list.yml') $classes
$jar = Join-Path $PSScriptRoot 'build/OrbitAdmin-1.0.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar' }
Write-Output $jar
