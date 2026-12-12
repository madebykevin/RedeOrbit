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
$menuApi = Join-Path $root 'custom-menus/build/CustomMenus-0.1.0.jar'
if (Test-Path -LiteralPath $menuApi) { $classpath += ';' + $menuApi }
$luckPermsApi = Get-ChildItem -LiteralPath (Join-Path $root 'plugins'), (Join-Path $root 'network/dist') -Filter 'LuckPerms-Bukkit-*.jar' -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
if ($luckPermsApi) { $classpath += ';' + $luckPermsApi }
$orbitAdminApi = Join-Path $root 'orbit-admin/build/OrbitAdmin-1.0.0.jar'
if (Test-Path -LiteralPath $orbitAdminApi) { $classpath += ';' + $orbitAdminApi }
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
& javac -encoding UTF-8 -classpath $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilação do RandomKits' }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml') $classes
$jar = Join-Path $PSScriptRoot 'build/RandomKits-1.0.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar RandomKits' }
Write-Output $jar
