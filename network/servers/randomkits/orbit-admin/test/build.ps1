$ErrorActionPreference = 'Stop'
$repositoryRoot = $PSScriptRoot
while ($repositoryRoot -and -not (Test-Path -LiteralPath (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1'))) {
    $parent = Split-Path $repositoryRoot -Parent
    if ($parent -eq $repositoryRoot) { $repositoryRoot = $null; break }
    $repositoryRoot = $parent
}
if (-not $repositoryRoot) { throw 'Não encontrei o validador de integridade textual do repositório.' }
& (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1')

$root = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$classes = Join-Path $PSScriptRoot 'classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$classpath = ((Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';')
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'plugins') -Filter 'LuckPerms-Bukkit-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
& javac -encoding UTF-8 -classpath $classpath -d $classes (Join-Path $PSScriptRoot 'OrbitAdminProbe.java')
if ($LASTEXITCODE -ne 0) { throw 'Falha compilando testes' }
@'
name: OrbitAdminProbe
version: 1.0.0
main: OrbitAdminProbe
api-version: '26.3'
depend: [OrbitAdmin, LuckPerms]
'@ | Set-Content -Encoding ASCII (Join-Path $classes 'plugin.yml')
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file (Join-Path $root '.orbit-test/plugins/OrbitAdminProbe.jar') -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha empacotando testes' }
