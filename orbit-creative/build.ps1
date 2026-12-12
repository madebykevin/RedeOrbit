$ErrorActionPreference = 'Stop'
$repositoryRoot = $PSScriptRoot
while ($repositoryRoot -and -not (Test-Path -LiteralPath (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1'))) {
    $parent = Split-Path $repositoryRoot -Parent
    if ($parent -eq $repositoryRoot) { $repositoryRoot = $null; break }
    $repositoryRoot = $parent
}
if (-not $repositoryRoot) { throw 'Não encontrei o validador de integridade textual do repositório.' }
& (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1')

$classes = Join-Path $PSScriptRoot 'build/classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$root = Split-Path $PSScriptRoot -Parent
$deps = Join-Path $PSScriptRoot 'builddeps'
$libs = (Get-ChildItem -LiteralPath (Join-Path $root 'network/servers/smp/libraries') -Recurse -Filter '*.jar').FullName
$extra = @('worldedit-bukkit-7.4.6.jar', 'LuckPerms-Bukkit-5.5.71.jar', 'PlaceholderAPI-2.12.3.jar', 'worldguard-bukkit-7.0.21.jar', 'CustomMenus-0.1.0.jar') | ForEach-Object { Join-Path $root "network/dist/$_" } | Where-Object { Test-Path -LiteralPath $_ }
$own = if (Test-Path -LiteralPath $deps) { (Get-ChildItem -LiteralPath $deps -Filter '*.jar').FullName } else { @() }
$classpath = (@($libs) + @($extra) + @($own)) -join ';'
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
& 'C:\Program Files\Java\jdk-25\bin\javac.exe' -encoding UTF-8 -classpath $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilação do OrbitCreative' }
$sqlite = Join-Path $PSScriptRoot 'builddeps/sqlite-jdbc-3.50.3.0.jar'
if (-not (Test-Path -LiteralPath $sqlite)) { $sqlite = (Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter 'sqlite-jdbc-*.jar' | Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName) }
if (Test-Path -LiteralPath $sqlite) {
  $shade = Join-Path $PSScriptRoot 'build/sqlite-shade'
  if (Test-Path -LiteralPath $shade) { Remove-Item -LiteralPath $shade -Recurse -Force }
  New-Item -ItemType Directory -Path $shade -Force | Out-Null
  Push-Location $shade
  try { & 'C:\Program Files\Java\jdk-25\bin\jar.exe' --extract --file $sqlite; if ($LASTEXITCODE -ne 0) { throw 'Falha extraindo SQLite' } }
  finally { Pop-Location }
  Copy-Item (Join-Path $shade 'org') $classes -Recurse -Force
  if (Test-Path -LiteralPath (Join-Path $shade 'META-INF/services')) { Copy-Item (Join-Path $shade 'META-INF/services') (Join-Path $classes 'META-INF') -Recurse -Force }
}
$jar = Join-Path $PSScriptRoot 'build/OrbitCreative-1.0.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar OrbitCreative' }
Write-Output $jar
