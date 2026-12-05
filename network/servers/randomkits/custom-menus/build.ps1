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
$packetEvents = Join-Path $root 'plugins/packetevents-spigot-2.14.0.jar'
if (Test-Path -LiteralPath $packetEvents) { $classpath += ";$packetEvents" }
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
& javac -encoding UTF-8 -classpath $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilação do CustomMenus' }
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'plugin.yml'),(Join-Path $PSScriptRoot 'config.yml') -Destination $classes -Force
$jar = Join-Path $PSScriptRoot 'build/CustomMenus-0.1.0.jar'
New-Item -ItemType Directory -Path (Split-Path $jar -Parent) -Force | Out-Null
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar CustomMenus' }
$runtimeJar = Join-Path $root 'plugins/CustomMenus-0.1.0.jar'
Copy-Item -LiteralPath $jar -Destination $runtimeJar -Force
Write-Output $jar
