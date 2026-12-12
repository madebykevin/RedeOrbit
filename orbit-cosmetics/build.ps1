$ErrorActionPreference = 'Continue'
$root = Split-Path $PSScriptRoot -Parent
$global:LASTEXITCODE = 0
& (Join-Path $root 'tools/validate-text-integrity.ps1')
$classes = Join-Path $PSScriptRoot 'build/classes'
if (Test-Path -LiteralPath $classes) { Remove-Item -LiteralPath $classes -Recurse -Force }
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$libs = (Get-ChildItem (Join-Path $root 'network/servers/smp/libraries') -Recurse -Filter '*.jar').FullName
$extra = @(
    (Join-Path $root 'network/servers/lobby/plugins/PlaceholderAPI-2.12.3.jar'),
    (Join-Path $root 'network/servers/lobby/plugins/DialogEngine-0.8.1.jar')
) | Where-Object { Test-Path -LiteralPath $_ }
$cp = ($libs + $extra) -join ';'
$sources = (Get-ChildItem (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
& 'C:\Program Files\Java\jdk-25\bin\javac.exe' -encoding UTF-8 -proc:none -nowarn -cp $cp -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha ao compilar OrbitCosmetics' }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml'), (Join-Path $PSScriptRoot 'config.yml') $classes -Force
$jar = Join-Path $PSScriptRoot 'build/OrbitCosmetics-1.0.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar OrbitCosmetics' }
Write-Output $jar
