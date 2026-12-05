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
$tests = Join-Path $PSScriptRoot 'build/test-classes'
New-Item -ItemType Directory -Path $tests -Force | Out-Null
$sources = (Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'test') -Recurse -Filter '*.java').FullName
$sqlite = Join-Path $root 'libraries/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar'
$snakeYaml = Join-Path $root 'libraries/org/yaml/snakeyaml/2.2/snakeyaml-2.2.jar'
$paperApi = Join-Path $root 'libraries/io/papermc/paper/paper-api/26.3.build.253-stable/paper-api-26.3.build.253-stable.jar'
$runtimeLibraries = (Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';'
& javac -encoding UTF-8 -classpath "$classes;$snakeYaml;$paperApi" -d $tests $sources
if ($LASTEXITCODE -ne 0) { throw 'Falha ao compilar probes do OrbitSMP' }
$classpath = "$classes;$tests;$sqlite;$snakeYaml;$paperApi;$runtimeLibraries"
& java -classpath $classpath net.redeorbit.smp.OrbitSMPProbe
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe de identidade' }
& java -classpath $classpath net.redeorbit.smp.events.OrbitBoostsProbe (Join-Path $PSScriptRoot 'src/net/redeorbit/smp/events/OrbitBoosts.java') (Join-Path $PSScriptRoot 'src/net/redeorbit/smp/market/AuctionModule.java') (Join-Path $PSScriptRoot 'config.yml') (Join-Path $PSScriptRoot 'plugin.yml')
if ($LASTEXITCODE -ne 0) { throw 'Falha nas políticas ou na verificação UTF-8 do OrbitBoosts' }
& java -classpath $classpath net.redeorbit.smp.economy.KitCooldownProbe
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe dos cooldowns de kits' }
& java -classpath $classpath net.redeorbit.smp.economy.BountyEscrowProbe
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe de custódia do Bounty Hunt' }
& java -classpath $classpath net.redeorbit.smp.bounty.BountyConfigProbe (Join-Path $PSScriptRoot 'bounty/config.yml')
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe de configuracao do Bounty Hunt' }
& java -classpath $classpath net.redeorbit.smp.bounty.WantedLevelsProbe (Join-Path $PSScriptRoot 'bounty/config.yml')
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe dos niveis de procurado' }
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe de configuração do Bounty Hunt' }
& java -classpath $classpath net.redeorbit.smp.economy.EconomyStoreProbe
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe de economia' }
& java -classpath $classpath net.redeorbit.smp.teleport.TeleportStoreProbe
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe de teletransportes' }
& java -classpath $classpath net.redeorbit.smp.ClanMenuYamlProbe (Join-Path $root 'plugins/CustomMenus/menus')
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe dos menus de cla' }
& java -classpath $classpath net.redeorbit.smp.quest.QuestSystemProbe
if ($LASTEXITCODE -ne 0) { throw 'Falha no probe do sistema de missoes' }
