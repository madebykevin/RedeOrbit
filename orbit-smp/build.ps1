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
if (Test-Path -LiteralPath $classes) { Remove-Item -LiteralPath $classes -Recurse -Force }
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$classpath = (Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';'
$paperApi = Get-ChildItem -LiteralPath (Join-Path $env:USERPROFILE '.m2/repository/io/papermc/paper/paper-api') -Recurse -Filter 'paper-api-*.jar' | Where-Object Name -NotMatch 'sources' | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName
$classpath += ';' + $paperApi
# Dependências de compilação: procura em plugins/ e, se não achar, em network/dist.
function Find-DependencyJar([string]$filter) {
    foreach ($folder in @((Join-Path $root 'plugins'), (Join-Path $root 'network/dist'))) {
        if (-not (Test-Path -LiteralPath $folder)) { continue }
        $found = Get-ChildItem -LiteralPath $folder -Filter $filter -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
        if ($found) { return $found }
    }
    return $null
}
foreach ($filter in @('AuthMe-*.jar', 'LuckPerms-Bukkit-*.jar', 'SkinsRestorer-*.jar', 'PlaceholderAPI-*.jar', 'worldguard-bukkit-*.jar', 'worldedit-bukkit-*.jar')) {
    $jarPath = Find-DependencyJar $filter
    if ($jarPath) { $classpath += ';' + $jarPath } elseif ($filter -ne 'PlaceholderAPI-*.jar') { throw "Dependência não encontrada: $filter" }
}
$orbitAdminApi = Join-Path $root 'orbit-admin/build/OrbitAdmin-1.0.0.jar'
if (Test-Path -LiteralPath $orbitAdminApi) { $classpath += ';' + $orbitAdminApi }$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
& javac -encoding UTF-8 -classpath $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilacao do OrbitSMP' }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml'),(Join-Path $PSScriptRoot 'config.yml'),(Join-Path $PSScriptRoot 'teleport.yml'),(Join-Path $PSScriptRoot 'kits.yml'),(Join-Path $PSScriptRoot 'daily.yml'),(Join-Path $PSScriptRoot 'spawners.yml') $classes
Copy-Item (Join-Path $PSScriptRoot 'bounty') $classes -Recurse -Force
$sqlite = Join-Path $root 'libraries/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar'
$shade = Join-Path $PSScriptRoot 'build/sqlite-shade'
if (Test-Path -LiteralPath $shade) { Remove-Item -LiteralPath $shade -Recurse -Force }
New-Item -ItemType Directory -Path $shade -Force | Out-Null
Push-Location $shade
try { & 'C:\Program Files\Java\jdk-25\bin\jar.exe' --extract --file $sqlite; if ($LASTEXITCODE -ne 0) { throw 'Falha ao extrair SQLite JDBC' } }
finally { Pop-Location }
Copy-Item (Join-Path $shade 'org') $classes -Recurse -Force
if (Test-Path -LiteralPath (Join-Path $shade 'META-INF/services')) { Copy-Item (Join-Path $shade 'META-INF/services') (Join-Path $classes 'META-INF') -Recurse -Force }
$jar = Join-Path $PSScriptRoot 'build/OrbitSMP-0.3.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar OrbitSMP' }
Write-Output $jar
