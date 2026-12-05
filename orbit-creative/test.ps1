$ErrorActionPreference = 'Stop'
$repositoryRoot = $PSScriptRoot
while ($repositoryRoot -and -not (Test-Path -LiteralPath (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1'))) {
    $parent = Split-Path $repositoryRoot -Parent
    if ($parent -eq $repositoryRoot) { $repositoryRoot = $null; break }
    $repositoryRoot = $parent
}
if (-not $repositoryRoot) { throw 'Não encontrei o validador de integridade textual do repositório.' }
& (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1')

$PSNativeCommandUseErrorActionPreference = $false
$root = Split-Path $PSScriptRoot -Parent
& (Join-Path $PSScriptRoot 'build.ps1') | Out-Null
$testClasses = Join-Path $PSScriptRoot 'build/test-classes'
if (Test-Path -LiteralPath $testClasses) { Remove-Item -LiteralPath $testClasses -Recurse -Force }
New-Item -ItemType Directory -Path $testClasses -Force | Out-Null
$classpath = (Join-Path $PSScriptRoot 'build/classes') + ';' + ((Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';')
$test = Join-Path $PSScriptRoot 'test/OrbitCreativeCoreProbe.java'
$ErrorActionPreference = 'Continue'
& javac -encoding UTF-8 -classpath $classpath -d $testClasses $test
$ErrorActionPreference = 'Stop'
if ($LASTEXITCODE -ne 0) { throw 'Falha compilando teste do OrbitCreative' }
$ErrorActionPreference = 'Continue'
& java -classpath ($testClasses + ';' + $classpath) net.redeorbit.creative.OrbitCreativeCoreProbe
$ErrorActionPreference = 'Stop'
if ($LASTEXITCODE -ne 0) { throw 'Falha nos testes do OrbitCreative' }
