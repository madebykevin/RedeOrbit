$ErrorActionPreference = 'Stop'
$repositoryRoot = $PSScriptRoot
while ($repositoryRoot -and -not (Test-Path -LiteralPath (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1'))) {
    $parent = Split-Path $repositoryRoot -Parent
    if ($parent -eq $repositoryRoot) { $repositoryRoot = $null; break }
    $repositoryRoot = $parent
}
if (-not $repositoryRoot) { throw 'Não encontrei o validador de integridade textual do repositório.' }
& (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1')
$root = 'E:\RedeOrbit\network\servers\smp'
$classes = Join-Path $PSScriptRoot 'build/classes'
if (Test-Path -LiteralPath $classes) { Remove-Item -LiteralPath $classes -Recurse -Force }
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$paperApi = Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter 'paper-api-*.jar' | Where-Object Name -NotMatch 'sources' | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName
$classpath = ((Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';')
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
& javac -encoding UTF-8 -classpath $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilação do OrbitTheBridge' }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml'),(Join-Path $PSScriptRoot 'config.yml') $classes -Force
$jar = Join-Path $PSScriptRoot 'build/OrbitTheBridge-0.1.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar OrbitTheBridge' }
Copy-Item -LiteralPath $jar -Destination 'E:\RedeOrbit\network\servers\bridge\plugins\OrbitTheBridge-0.1.0.jar' -Force
Write-Output $jar
