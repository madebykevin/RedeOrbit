$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$global:LASTEXITCODE = 0
& (Join-Path $root 'tools/validate-text-integrity.ps1')
$classes = Join-Path $PSScriptRoot 'build/classes'
if (Test-Path -LiteralPath $classes) { Remove-Item -LiteralPath $classes -Recurse -Force }
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$paperApi = Get-ChildItem (Join-Path $env:USERPROFILE '.m2/repository/io/papermc/paper/paper-api') -Recurse -Filter 'paper-api-*.jar' | Where-Object Name -NotMatch 'sources' | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName
$libs = (Get-ChildItem (Join-Path $root 'network/servers/smp/libraries') -Recurse -Filter '*.jar').FullName
$dialog = Join-Path $root 'network/dist/DialogEngine-0.8.1.jar'
$authme = Join-Path $root 'network/dist/AuthMe-6.0.1-Paper.jar'
$papi = Join-Path $root 'network/dist/PlaceholderAPI-2.12.3.jar'
$cp = (@($paperApi, $dialog, $authme, $papi) + $libs) -join ';'
$sources = (Get-ChildItem (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
& 'C:\Program Files\Java\jdk-25\bin\javac.exe' -encoding UTF-8 -proc:none -nowarn -cp $cp -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha ao compilar OrbitNotificacoes' }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml') $classes -Force
Copy-Item (Join-Path $PSScriptRoot 'config.yml') $classes -Force
Copy-Item (Join-Path $PSScriptRoot 'resources/*') $classes -Recurse -Force
$jar = Join-Path $PSScriptRoot 'build/OrbitNotificacoes-1.0.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar OrbitNotificacoes' }
Write-Output $jar
