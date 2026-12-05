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
$testClasses = Join-Path $PSScriptRoot 'build/test-classes'
New-Item -ItemType Directory -Path $classes,$testClasses -Force | Out-Null
$api = Join-Path $PSScriptRoot 'builddeps/GrimAPI-1.3.2.1.jar'
if (-not (Test-Path -LiteralPath $api)) {
    New-Item -ItemType Directory -Path (Split-Path $api -Parent) -Force | Out-Null
    Invoke-WebRequest 'https://repo.grim.ac/snapshots/ac/grim/grimac/GrimAPI/1.3.2.1/GrimAPI-1.3.2.1.jar' -OutFile $api
}
$classpath = ((Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';') + ';' + $api
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Recurse -Filter '*.java').FullName
& javac -encoding UTF-8 -classpath $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilação do NetworkGuard' }
Copy-Item (Join-Path $PSScriptRoot 'plugin.yml'),(Join-Path $PSScriptRoot 'config.yml'),(Join-Path $PSScriptRoot 'worlds.yml') $classes
$jar = Join-Path $PSScriptRoot 'build/NetworkGuard-0.1.0.jar'
& 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar NetworkGuard' }
$testSource = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'test') -Recurse -Filter '*.java').FullName
& javac -encoding UTF-8 -classpath ($classpath + ';' + $classes) -d $testClasses $testSource
if ($LASTEXITCODE -ne 0) { throw 'Falha de compilação dos testes' }
& java -classpath ($classpath + ';' + $classes + ';' + $testClasses) net.redeorbit.networkguard.NetworkGuardCoreTest
if ($LASTEXITCODE -ne 0) { throw 'Testes essenciais do NetworkGuard falharam' }
Write-Output $jar
