# Teste de fumaça do SQL do OrbitStats e do OrbitCosmetics contra o PostgreSQL, em schema descartável (não toca nas tabelas reais).
# Defina a senha só na sessão atual, sem gravar em arquivo:
#   $env:PG_PASSWORD = Read-Host 'Senha do usuario orbit'
#   .\tools\testar-postgres.ps1
# Variáveis opcionais: PG_HOST (127.0.0.1), PG_PORT (5432), PG_DB (orbit), PG_USER (orbit).
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$javac = 'C:\Program Files\Java\jdk-25\bin\javac.exe'
$java = 'C:\Program Files\Java\jdk-25\bin\java.exe'
if (-not $env:PG_PASSWORD) { throw 'Defina $env:PG_PASSWORD antes (veja o cabeçalho).' }
$driver = Get-ChildItem (Join-Path $env:USERPROFILE '.m2/repository/org/postgresql/postgresql') -Recurse -Filter 'postgresql-*.jar' -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
if (-not $driver) { $driver = $env:PG_DRIVER_JAR }
if (-not $driver -or -not (Test-Path -LiteralPath $driver)) { throw 'Driver não encontrado. Aponte $env:PG_DRIVER_JAR para postgresql-42.x.jar (Maven Central: org.postgresql:postgresql).' }
$out = Join-Path $env:TEMP 'orbit-pgtest'
if (Test-Path -LiteralPath $out) { Remove-Item -LiteralPath $out -Recurse -Force }
New-Item -ItemType Directory -Path $out | Out-Null
foreach ($m in @(@{ dir = 'orbit-stats'; test = 'net.redeorbit.stats.DatabaseSmokeTest' }, @{ dir = 'orbit-cosmetics'; test = 'net.redeorbit.cosmetics.DbSmokeTest' }, @{ dir = 'orbit-notifications'; test = 'net.redeorbit.notificacoes.DbSmokeTest' })) {
    $classes = Join-Path $root "$($m.dir)/build/classes"
    $tests = (Get-ChildItem (Join-Path $root "$($m.dir)/test/src") -Recurse -Filter '*.java').FullName
    & $javac -encoding UTF-8 -proc:none -nowarn -cp "$classes;$driver" -d $out $tests
    if ($LASTEXITCODE -ne 0) { throw "Falha ao compilar o teste de $($m.dir)" }
    & $java -cp "$out;$classes;$driver" $m.test
    if ($LASTEXITCODE -ne 0) { throw "Teste de $($m.dir) falhou." }
}
Write-Output 'Todos os testes de PostgreSQL passaram.'
