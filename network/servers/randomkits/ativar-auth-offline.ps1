$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

$serverProcess = Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'java.exe' -and $_.CommandLine -match 'paper\.jar' }
if ($serverProcess) { throw 'Feche o servidor Minecraft antes de rodar este script. Nenhum arquivo foi alterado.' }
if (!(Test-Path 'plugins/AuthMe-6.0.1-Paper.jar')) { throw 'AuthMe 6.0.1 Paper não foi encontrado em plugins/.' }
if (!(Test-Path 'plugins/OrbitIdentityMigration-1.0.0.jar')) { throw 'O migrador de UUIDs não foi encontrado em plugins/.' }

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backup = Join-Path 'backups' "auth-offline-$stamp"
New-Item -ItemType Directory -Path $backup -Force | Out-Null
foreach ($file in @('server.properties','whitelist.json','ops.json','usercache.json','banned-players.json','banned-ips.json','plugins/LuckPerms/config.yml','plugins/LuckPerms/luckperms-h2-v2.mv.db','plugins/AuthMe/config.yml')) {
    if (Test-Path $file) { Copy-Item -LiteralPath $file -Destination (Join-Path $backup ($file -replace '[/\\]','_')) }
}
if (Test-Path 'world/players') { Copy-Item -LiteralPath 'world/players' -Destination (Join-Path $backup 'players') -Recurse }

$propsPath = Join-Path $root 'server.properties'
$props = [IO.File]::ReadAllText($propsPath)
foreach ($setting in @(@('online-mode','false'),@('enforce-secure-profile','false'),@('white-list','true'),@('enforce-whitelist','true'))) {
    $pattern = '(?m)^' + [regex]::Escape($setting[0]) + '=.*$'
    $line = $setting[0] + '=' + $setting[1]
    if ([regex]::IsMatch($props,$pattern)) { $props = [regex]::Replace($props,$pattern,[System.Text.RegularExpressions.MatchEvaluator]{ param($m) $line },1) }
    else { $props += "`r`n$line" }
}
[IO.File]::WriteAllText($propsPath,$props,[Text.UTF8Encoding]::new($false))

function Get-OfflineUuid([string]$name) {
    $md5 = [Security.Cryptography.MD5]::Create()
    try { $bytes = $md5.ComputeHash([Text.Encoding]::UTF8.GetBytes('OfflinePlayer:' + $name)) } finally { $md5.Dispose() }
    $bytes[6] = ($bytes[6] -band 0x0f) -bor 0x30
    $bytes[8] = ($bytes[8] -band 0x3f) -bor 0x80
    $hex = ([BitConverter]::ToString($bytes)).Replace('-','').ToLowerInvariant()
    return ($hex.Substring(0,8) + '-' + $hex.Substring(8,4) + '-' + $hex.Substring(12,4) + '-' + $hex.Substring(16,4) + '-' + $hex.Substring(20,12))
}

$allowedNames = @('Crownlez','Drayzxc','tac0p')
$whitelist = foreach ($name in $allowedNames) { [ordered]@{ uuid = (Get-OfflineUuid $name); name = $name } }
$whitelist | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath 'whitelist.json' -Encoding utf8
$ops = @([ordered]@{ uuid = (Get-OfflineUuid 'Crownlez'); name = 'Crownlez'; level = 4; bypassesPlayerLimit = $false })
ConvertTo-Json -InputObject ([object[]]$ops) -Depth 4 | Set-Content -LiteralPath 'ops.json' -Encoding utf8
$cache = foreach ($name in $allowedNames) { [ordered]@{ uuid = (Get-OfflineUuid $name); name = $name; expiresOn = (Get-Date).AddDays(30).ToString('yyyy-MM-dd HH:mm:ss zzz') } }
$cache | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath 'usercache.json' -Encoding utf8

$authFolder = Join-Path $root 'plugins/AuthMe'
New-Item -ItemType Directory -Path $authFolder -Force | Out-Null
$authConfig = @'
DataSource:
  backend: SQLITE
  caching: true
settings:
  sessions:
    enabled: true
    timeout: 10080
  logLevel: INFO
  useAsyncTasks: true
  messagesLanguage: pt
  restrictions:
    maxRegPerIp: 0
    ForceSingleSession: true
    allowChat: false
    hideChat: true
  security:
    minPasswordLength: 10
    passwordMaxLength: 30
    passwordHash: ARGON2ID
  registration:
    enabled: true
    force: true
    type: PASSWORD
    secondArg: CONFIRMATION
    dialog:
      preJoin:
        enable: true
        showCancelButton: false
        allowCloseWithEscape: false
        registerCancelKicks: true
        loginCancelKicks: true
      postJoin:
        enable: true
  enablePremium: true
'@
Set-Content -LiteralPath (Join-Path $authFolder 'config.yml') -Value $authConfig -Encoding utf8
Write-Output "Configuração pronta. Backup: $backup"
Write-Output 'Whitelist ativa para Crownlez, Drayzxc e tac0p. Contas piratas usam senha; contas premium podem ativar verificação Mojang.'
