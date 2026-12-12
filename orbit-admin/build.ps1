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
$classpath = ((Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';')
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'network/dist') -Filter 'LuckPerms-Bukkit-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'network/dist') -Filter 'TAB*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'network/dist') -Filter 'packetevents-spigot-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'network/dist') -Filter 'voicechat-bukkit-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
$classpath += ';' + (Get-ChildItem -LiteralPath (Join-Path $root 'network/dist') -Filter 'PlaceholderAPI-*.jar' | Select-Object -First 1 -ExpandProperty FullName)
# OrbitChat.java é fonte decompilado e não compila. As classes dele vêm do JAR publicado em network/dist.
$baseJar = Join-Path $root 'network/dist/OrbitAdmin-1.0.0.jar'
$baseDir = Join-Path $PSScriptRoot 'build/base'
if (Test-Path -LiteralPath $baseDir) { Remove-Item -LiteralPath $baseDir -Recurse -Force }
New-Item -ItemType Directory -Path $baseDir -Force | Out-Null
Push-Location $baseDir
try { & 'C:\Program Files\Java\jdk-25\bin\jar.exe' --extract --file $baseJar; if ($LASTEXITCODE -ne 0) { throw 'Falha ao extrair o JAR base' } } finally { Pop-Location }
$chatClasses = Get-ChildItem -LiteralPath (Join-Path $baseDir 'net/redeorbit/admin') -Filter 'OrbitChat*.class'
if (-not $chatClasses) { throw 'OrbitChat*.class não encontrado no JAR base' }
$chatTarget = Join-Path $classes 'net/redeorbit/admin'
New-Item -ItemType Directory -Path $chatTarget -Force | Out-Null
$chatClasses | Copy-Item -Destination $chatTarget -Force
$classpath += ';' + $classes
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java' | Where-Object Name -ne 'OrbitChat.java').FullName
$ErrorActionPreference = 'Continue'
& javac -Xlint:-removal -encoding UTF-8 -classpath $classpath -d $classes $sources
$ErrorActionPreference = 'Stop'
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilacao' }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml'),(Join-Path $PSScriptRoot 'config.yml'),(Join-Path $PSScriptRoot 'chat.yml'),(Join-Path $PSScriptRoot 'entradas.yml'),(Join-Path $PSScriptRoot 'promocoes.yml'),(Join-Path $PSScriptRoot 'server-list.yml'),(Join-Path $PSScriptRoot 'traducoes-ptbr.properties') $classes
$jar = Join-Path $PSScriptRoot 'build/OrbitAdmin-1.0.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar' }
Write-Output $jar
