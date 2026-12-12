$ErrorActionPreference = 'Continue'
$out = Join-Path $PSScriptRoot 'build/classes-next'
Remove-Item $out -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force $out | Out-Null
& javac -encoding UTF-8 -classpath 'E:\RedeOrbit\velocity\velocity-4.3.1-45.jar' -d $out (Get-ChildItem (Join-Path $PSScriptRoot 'src/net/redeorbit/velocity') -Filter '*.java').FullName
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Copy-Item (Join-Path $PSScriptRoot 'src/main/resources/velocity-plugin.json') $out -Force
$jar = Join-Path $PSScriptRoot 'build/OrbitProxyCommands-next.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $out .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Copy-Item $jar 'E:\RedeOrbit\velocity\plugins\OrbitProxyCommands-1.0.0.jar' -Force
Write-Output $jar
