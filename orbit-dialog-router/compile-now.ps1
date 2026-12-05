$ErrorActionPreference = 'Stop'
$libraries = Get-ChildItem 'E:\RedeOrbit\network\servers\lobby\libraries' -Recurse -Filter '*.jar' | Select-Object -ExpandProperty FullName
$paper = 'E:\RedeOrbit\network\servers\lobby\paper.jar'
$cp = (($libraries + $paper) -join ';')
$out = Join-Path $PSScriptRoot 'build/classes'
Remove-Item $out -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force $out | Out-Null
& javac -encoding UTF-8 -classpath $cp -d $out (Join-Path $PSScriptRoot 'src/net/redeorbit/dialogrouter/OrbitDialogRouter.java')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml') $out -Force
$jar = Join-Path $PSScriptRoot 'build/OrbitDialogRouter-1.0.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $out .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
foreach ($server in 'lobby','smp','creative','randomkits','bridge') {
    Copy-Item $jar ("E:\RedeOrbit\network\servers\$server\plugins\OrbitDialogRouter-1.0.0.jar") -Force
}
Write-Output $jar
