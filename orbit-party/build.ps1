param([switch]$SkipValidator, [switch]$SkipTests)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$javac = 'C:\Program Files\Java\jdk-25\bin\javac.exe'
$java = 'C:\Program Files\Java\jdk-25\bin\java.exe'
$jarTool = 'C:\Program Files\Java\jdk-25\bin\jar.exe'

if (-not $SkipValidator) { $global:LASTEXITCODE = 0; & (Join-Path $root 'tools/validate-text-integrity.ps1'); if ($LASTEXITCODE -ne 0) { throw 'Validador de texto reprovou.' } }

$build = Join-Path $PSScriptRoot 'build'
if (Test-Path -LiteralPath $build) { Remove-Item -LiteralPath $build -Recurse -Force }
$common = Join-Path $build 'common'; $vel = Join-Path $build 'vel'; $paper = Join-Path $build 'paper'; $tests = Join-Path $build 'test'
foreach ($d in $common, $vel, $paper, $tests) { New-Item -ItemType Directory -Path $d -Force | Out-Null }
function Sources([string]$dir) { ,@((Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot $dir) -Recurse -Filter '*.java').FullName) }
function Invoke-Javac([string]$cp, [string]$out, [string[]]$files) {
    & $javac -encoding UTF-8 -proc:none -cp $cp -d $out $files
    if ($LASTEXITCODE -ne 0) { throw "Falha ao compilar em $out" }
}

# Velocity + comum
$velocityApi = Join-Path $root 'velocity/velocity-4.3.1-45.jar'
Invoke-Javac $velocityApi $vel ((Sources 'common/src') + (Sources 'velocity/src'))
Copy-Item (Join-Path $PSScriptRoot 'velocity/src/main/resources/velocity-plugin.json') $vel -Force
$velJar = Join-Path $build 'OrbitParty-Velocity-1.0.0.jar'
& $jarTool --create --file $velJar -C $vel .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar o módulo do Velocity' }

# Testes do núcleo
if (-not $SkipTests) {
    Invoke-Javac "$vel;$velocityApi" $tests (Sources 'test/src')
    $out = & $java -cp "$tests;$vel;$velocityApi" net.redeorbit.party.test.PartyServiceTest
    $out | ForEach-Object { Write-Output $_ }
    if ($LASTEXITCODE -ne 0) { throw 'Testes do núcleo falharam.' }
}

# Paper + comum
$paperApi = Get-ChildItem (Join-Path $env:USERPROFILE '.m2/repository/io/papermc/paper/paper-api') -Recurse -Filter 'paper-api-*.jar' | Where-Object Name -NotMatch 'sources' | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName
$dist = Join-Path $root 'network/dist'
$extra = @('DialogEngine-*.jar', 'PlaceholderAPI-*.jar', 'worldguard-bukkit-*.jar', 'worldedit-bukkit-*.jar') | ForEach-Object { (Get-ChildItem $dist -Filter $_ | Select-Object -First 1).FullName }
$libs = (Get-ChildItem (Join-Path $root 'network/servers/smp/libraries') -Recurse -Filter '*.jar').FullName
$cp = (@($paperApi) + $extra + $libs) -join ';'
Invoke-Javac $cp $paper ((Sources 'common/src') + (Sources 'paper/src'))
Copy-Item (Join-Path $PSScriptRoot 'paper/resources/*') $paper -Recurse -Force
$paperJar = Join-Path $build 'OrbitParty-1.0.0.jar'
& $jarTool --create --file $paperJar -C $paper .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar o módulo Paper' }

Write-Output $velJar
Write-Output $paperJar
