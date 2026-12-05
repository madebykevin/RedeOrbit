$ErrorActionPreference = 'Stop'
$cp = (Get-ChildItem 'E:\RedeOrbit\network\servers\smp\libraries' -Recurse -Filter '*.jar').FullName -join ';'
$out = Join-Path $PSScriptRoot 'build/classes'
New-Item -ItemType Directory -Force $out | Out-Null
& javac -encoding UTF-8 -classpath $cp -d $out (Get-ChildItem (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml'),(Join-Path $PSScriptRoot 'config.yml') $out -Force
$jar = Join-Path $PSScriptRoot 'build/OrbitMatchmaking-0.1.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $out .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Copy-Item $jar 'E:\RedeOrbit\network\servers\bridge\plugins\OrbitMatchmaking-0.1.0.jar' -Force
Write-Output $jar
