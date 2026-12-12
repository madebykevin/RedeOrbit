# Backup da Rede Orbit com rotação automática (nada acumula para sempre).
#
#   .\network\backup.ps1 -Tipo auto|diario|semanal|mensal   cria o backup e depois poda os antigos
#                       (auto: dia 1 = mensal, domingo = semanal, outros dias = diario)
#   .\network\backup.ps1 -Status                       lista backups, tamanhos e espaço livre
#   .\network\backup.ps1 -LimparJars                   relatório de JARs de backup antigos (não apaga)
#   .\network\backup.ps1 -LimparJars -Apply            apaga os JARs de backup antigos do relatório
#
# O que entra: mundos, arenas, plugins (dados e configs, sem JAR), configs e listas de cada backend;
# velocity.toml, forwarding.secret e dados dos plugins do Velocity; dump do PostgreSQL (pg_dump, formato custom) dos bancos de backup.json.
# Fica de fora: libraries, cache, versions, logs, crash-reports, JARs e as cópias-fonte de plugins dentro de network\servers.
# Segurança da rotação: só apaga pastas com nome de data dentro do destino configurado, e só depois que o backup novo foi verificado.
# Observação: a cópia é feita com o servidor ligado (sem save-off). Prefira horários de pouco movimento; arquivos
# session.lock ficam de fora. Para uma cópia 100% consistente de um mundo, pare o backend antes.
param(
    [ValidateSet('auto', 'diario', 'semanal', 'mensal')][string]$Tipo,
    [switch]$Status,
    [switch]$LimparJars,
    [switch]$Apply,
    [string]$Config = (Join-Path $PSScriptRoot 'backup.json')
)
$ErrorActionPreference = 'Stop'
$network = $PSScriptRoot
$root = Split-Path $network -Parent
$cfg = Get-Content -LiteralPath $Config -Raw -Encoding UTF8 | ConvertFrom-Json
$destino = [Environment]::ExpandEnvironmentVariables($cfg.destino)
$tipos = @('diario', 'semanal', 'mensal')
$tarExe = Join-Path $env:SystemRoot 'System32\tar.exe'
$padraoPasta = '^\d{8}-\d{6}$'

function Write-Log([string]$msg) {
    $linha = '{0:yyyy-MM-dd HH:mm:ss} {1}' -f (Get-Date), $msg
    Write-Host $linha
    if (-not (Test-Path -LiteralPath $destino)) { return }
    $log = Join-Path $destino 'backup.log'
    Add-Content -LiteralPath $log -Value $linha -Encoding UTF8
    $todas = @(Get-Content -LiteralPath $log -Encoding UTF8)
    if ($todas.Count -gt 2000) { $todas | Select-Object -Last 1000 | Set-Content -LiteralPath $log -Encoding UTF8 }
}

function Get-Tamanho([string]$pasta) {
    if (-not (Test-Path -LiteralPath $pasta)) { return 0 }
    $s = (Get-ChildItem -LiteralPath $pasta -Recurse -Force -File -ErrorAction SilentlyContinue | Measure-Object Length -Sum).Sum
    if ($null -eq $s) { return 0 }
    return [int64]$s
}

function Get-Backups([string]$t) {
    $pasta = Join-Path $destino $t
    if (-not (Test-Path -LiteralPath $pasta)) { return @() }
    @(Get-ChildItem -LiteralPath $pasta -Directory | Where-Object { $_.Name -match $padraoPasta } | Sort-Object Name)
}

# Apaga somente dentro de $destino, com nome de data. Qualquer outra coisa é recusada.
function Remove-Backup([System.IO.DirectoryInfo]$dir, [string]$motivo) {
    $base = [System.IO.Path]::GetFullPath($destino).TrimEnd('\') + '\'
    $alvo = [System.IO.Path]::GetFullPath($dir.FullName)
    if (-not $alvo.StartsWith($base, [StringComparison]::OrdinalIgnoreCase) -or $dir.Name -notmatch $padraoPasta) { throw "Recusado apagar fora do padrão: $alvo" }
    $mb = [math]::Round((Get-Tamanho $alvo) / 1MB)
    Remove-Item -LiteralPath $alvo -Recurse -Force
    Write-Log ("Removido {0}\{1} ({2} MB) - {3}" -f $dir.Parent.Name, $dir.Name, $mb, $motivo)
}

function Invoke-Rotacao {
    foreach ($t in $tipos) {
        $manter = [int]$cfg.retencao.$t
        $lista = @(Get-Backups $t)
        for ($i = 0; $i -lt $lista.Count - $manter; $i++) { Remove-Backup $lista[$i] "retenção de $manter $t(s)" }
    }
    # Pastas .parcial (backup interrompido) com mais de 1 dia.
    foreach ($t in $tipos) {
        $pasta = Join-Path $destino $t
        if (-not (Test-Path -LiteralPath $pasta)) { continue }
        Get-ChildItem -LiteralPath $pasta -Directory | Where-Object { $_.Name -like '*.parcial' -and $_.LastWriteTime -lt (Get-Date).AddDays(-1) } | ForEach-Object {
            Remove-Item -LiteralPath $_.FullName -Recurse -Force
            Write-Log "Removido backup incompleto $($t)\$($_.Name)"
        }
    }
    # Teto de espaço: remove o mais antigo, diário primeiro, nunca o mais novo de cada tipo.
    $limite = [int64]$cfg.limiteGB * 1GB
    while ($true) {
        $total = Get-Tamanho $destino
        if ($total -le $limite) { break }
        $removido = $false
        foreach ($t in $tipos) {
            $lista = @(Get-Backups $t)
            if ($lista.Count -gt 1) { Remove-Backup $lista[0] ("teto de {0} GB" -f $cfg.limiteGB); $removido = $true; break }
        }
        if (-not $removido) { Write-Log ("AVISO: {0} GB usados, acima do teto de {1} GB, e só resta o backup mais novo de cada tipo." -f [math]::Round($total / 1GB, 1), $cfg.limiteGB); break }
    }
}

function Show-Status {
    Write-Host "Destino: $destino"
    $disco = Get-PSDrive -Name ([System.IO.Path]::GetPathRoot($destino).Substring(0, 1)) -ErrorAction SilentlyContinue
    if ($disco) { Write-Host ("Espaço livre no disco: {0} GB" -f [math]::Round($disco.Free / 1GB, 1)) }
    foreach ($t in $tipos) {
        $lista = @(Get-Backups $t)
        Write-Host ("[{0}] {1} de no máximo {2}" -f $t, $lista.Count, $cfg.retencao.$t)
        foreach ($b in $lista) { Write-Host ("   {0}  {1} MB" -f $b.Name, [math]::Round((Get-Tamanho $b.FullName) / 1MB)) }
    }
    Write-Host ("Total: {0} GB (teto {1} GB)" -f [math]::Round((Get-Tamanho $destino) / 1GB, 2), $cfg.limiteGB)
}

function Invoke-Tar([string]$arquivo, [string]$base, [string[]]$itens, [string[]]$excluir) {
    $args2 = @('-czf', $arquivo)
    foreach ($e in $excluir) { $args2 += @('--exclude', $e) }
    $args2 += @('-C', $base) + $itens
    & $tarExe @args2 2>&1 | ForEach-Object { if ("$_".Trim()) { Write-Log "tar: $_" } }
    $codigo = $LASTEXITCODE
    if (-not (Test-Path -LiteralPath $arquivo) -or (Get-Item -LiteralPath $arquivo).Length -lt 100) { throw "Arquivo $arquivo não foi gerado." }
    & $tarExe -tzf $arquivo *> $null
    if ($LASTEXITCODE -ne 0) { throw "Arquivo $arquivo falhou na verificação (gzip/tar corrompido)." }
    if ($codigo -ne 0) { Write-Log "AVISO: tar saiu com código $codigo em $(Split-Path $arquivo -Leaf), mas o arquivo foi verificado." }
}

function New-Backup([string]$t) {
    if (-not (Test-Path -LiteralPath $destino)) { New-Item -ItemType Directory -Path $destino -Force | Out-Null }
    $destFull = [System.IO.Path]::GetFullPath($destino)
    if ($destFull.StartsWith([System.IO.Path]::GetFullPath($root), [StringComparison]::OrdinalIgnoreCase)) { throw "O destino não pode ficar dentro do repositório: $destFull" }
    $disco = Get-PSDrive -Name $destFull.Substring(0, 1)
    if ($disco.Free -lt ([int64]$cfg.espacoLivreMinimoGB * 1GB)) { throw ("Espaço livre insuficiente ({0} GB, mínimo {1} GB). Backup cancelado e nada foi apagado." -f [math]::Round($disco.Free / 1GB, 1), $cfg.espacoLivreMinimoGB) }
    $nome = Get-Date -Format 'yyyyMMdd-HHmmss'
    $parcial = Join-Path (Join-Path $destino $t) "$nome.parcial"
    New-Item -ItemType Directory -Path $parcial -Force | Out-Null
    Write-Log "Backup $t iniciado ($nome)"
    $inicio = Get-Date
    try {
        $servers = (Get-Content -LiteralPath (Join-Path $network 'servers.json') -Raw -Encoding UTF8 | ConvertFrom-Json).servers
        foreach ($s in $servers) {
            $dir = [System.IO.Path]::GetFullPath((Join-Path $network $s.dir))
            if (-not (Test-Path -LiteralPath $dir)) { Write-Log "AVISO: pasta de $($s.key) não existe, ignorada."; continue }
            if ($s.key -eq 'velocity') {
                $itens = @(Get-ChildItem -LiteralPath $dir -Force | Where-Object { $_.Name -in @('velocity.toml', 'forwarding.secret', 'plugins', 'lang') -or $_.Name -like 'velocity.toml.*' } | ForEach-Object Name)
            } else {
                $itens = @(Get-ChildItem -LiteralPath $dir -Force | Where-Object {
                    ($_.PSIsContainer -and ($_.Name -like 'world*' -or $_.Name -like '*arena*' -or $_.Name -in @('plugins', 'config'))) -or
                    (-not $_.PSIsContainer -and $_.Extension -notin @('.jar', '.bat', '.log', '.ps1', '.mjs', '.md'))
                } | ForEach-Object Name)
            }
            if ($itens.Count -eq 0) { continue }
            $excluir = @('session.lock', '*.jar', '*.jar.*', '*.bak', '*.tmp', 'plugins/update', 'plugins\update', 'logs', 'cache')
            Invoke-Tar (Join-Path $parcial "$($s.key).tar.gz") $dir $itens $excluir
            Write-Log ("  {0}: {1} MB" -f $s.key, [math]::Round((Get-Item (Join-Path $parcial "$($s.key).tar.gz")).Length / 1MB))
        }
        Backup-Postgres $parcial
        Copy-Item -LiteralPath (Join-Path $network 'servers.json'), (Join-Path $network 'plugins.json'), (Join-Path $network 'backup.json') -Destination $parcial -Force
        $final = Join-Path (Join-Path $destino $t) $nome
        Rename-Item -LiteralPath $parcial -NewName $nome
        $dur = [math]::Round(((Get-Date) - $inicio).TotalSeconds)
        Write-Log ("Backup {0} concluído: {1} MB em {2}s" -f $t, [math]::Round((Get-Tamanho $final) / 1MB), $dur)
    } catch {
        Write-Log "ERRO: $($_.Exception.Message). O backup incompleto foi descartado e NENHUM backup antigo foi apagado."
        if (Test-Path -LiteralPath $parcial) { Remove-Item -LiteralPath $parcial -Recurse -Force }
        throw
    }
}

function Backup-Postgres([string]$pasta) {
    $bin = $cfg.postgres.bin
    $dump = Join-Path $bin 'pg_dump.exe'
    $restore = Join-Path $bin 'pg_restore.exe'
    if (-not (Test-Path -LiteralPath $dump)) { throw "pg_dump.exe não encontrado em $bin" }
    # A senha vem do pgpass.conf (%APPDATA%\postgresql\pgpass.conf) ou do PGPASSFILE: nunca fica neste script nem no backup.json.
    $env:PGCONNECT_TIMEOUT = '10'
    foreach ($banco in @($cfg.postgres.bancos)) {
        $arq = Join-Path $pasta ("postgres-{0}.dump" -f $banco)
        & $dump -h $cfg.postgres.host -p $cfg.postgres.porta -U $cfg.postgres.usuario -w -Fc -Z 6 -f $arq $banco 2>&1 | ForEach-Object { if ("$_".Trim()) { Write-Log "pg_dump: $_" } }
        if ($LASTEXITCODE -ne 0) { throw "pg_dump falhou no banco '$banco' (código $LASTEXITCODE). Confira o pgpass.conf e o usuário de backup (Ajuda-Orbit\BACKUP.md)." }
        if (-not (Test-Path -LiteralPath $arq) -or (Get-Item -LiteralPath $arq).Length -lt 100) { throw "Dump de '$banco' vazio." }
        & $restore -l $arq *> $null
        if ($LASTEXITCODE -ne 0) { throw "Dump de '$banco' falhou na verificação do pg_restore." }
        Write-Log ("  postgres {0}: {1} MB" -f $banco, [math]::Round((Get-Item -LiteralPath $arq).Length / 1MB, 1))
    }
}

# JARs de backup: guarda os N mais novos por plugin e pasta, e tudo que for mais novo que 'diasMinimos'.
function Invoke-LimparJars {
    $manter = [int]$cfg.jars.manterPorPlugin
    $dias = [int]$cfg.jars.diasMinimos
    $corte = (Get-Date).AddDays(-$dias)
    $pastas = @((Join-Path $root 'backups'), (Join-Path $network 'backups\jars')) + @(Get-ChildItem -LiteralPath (Join-Path $network 'servers') -Directory | ForEach-Object { Join-Path $_.FullName 'plugins' })
    $ehBackup = { param($f) $f.Name -match '\.jar\.(bak|pre|tmp)' -or $f.Name -match '\.(bak)$' -or $f.Name -match '-(before|pre)-' }
    $remover = New-Object System.Collections.Generic.List[System.IO.FileInfo]
    foreach ($p in $pastas) {
        if (-not (Test-Path -LiteralPath $p)) { continue }
        $arquivos = @(Get-ChildItem -LiteralPath $p -File -ErrorAction SilentlyContinue | Where-Object { & $ehBackup $_ })
        foreach ($g in ($arquivos | Group-Object { if ($_.Name -match '^[A-Za-z]+') { $Matches[0] } else { $_.Name } })) {
            $ordenados = @($g.Group | Sort-Object LastWriteTime -Descending)
            for ($i = $manter; $i -lt $ordenados.Count; $i++) { if ($ordenados[$i].LastWriteTime -lt $corte) { $remover.Add($ordenados[$i]) } }
        }
    }
    # Pastas de backup do deploy.ps1 (backups\jars\<data>): guarda as mais novas.
    $pastasDeploy = @()
    $deployRoot = Join-Path $root 'backups\jars'
    if (Test-Path -LiteralPath $deployRoot) {
        $pastasDeploy = @(Get-ChildItem -LiteralPath $deployRoot -Directory | Sort-Object Name -Descending | Select-Object -Skip ([int]$cfg.jars.manterPastasDeploy))
    }
    $bytes = ($remover | Measure-Object Length -Sum).Sum
    foreach ($f in $remover) { Write-Host ("  {0}  ({1:N1} MB)" -f $f.FullName.Substring($root.Length + 1), ($f.Length / 1MB)) }
    foreach ($d in $pastasDeploy) { Write-Host ("  [pasta] {0}" -f $d.FullName.Substring($root.Length + 1)); $bytes += Get-Tamanho $d.FullName }
    Write-Host ("{0} arquivo(s) e {1} pasta(s), cerca de {2:N0} MB." -f $remover.Count, $pastasDeploy.Count, ($bytes / 1MB))
    if (-not $Apply) { Write-Host 'Nada foi apagado. Confira a lista e rode de novo com -Apply.'; return }
    foreach ($f in $remover) { Remove-Item -LiteralPath $f.FullName -Force }
    foreach ($d in $pastasDeploy) { Remove-Item -LiteralPath $d.FullName -Recurse -Force }
    Write-Host 'Apagado.'
}

if ($Status) { Show-Status; return }
if ($LimparJars) { Invoke-LimparJars; return }
if (-not $Tipo) { Write-Host 'Use -Tipo diario|semanal|mensal, -Status ou -LimparJars. Veja o cabeçalho do script.'; return }
if ($Tipo -eq 'auto') { $d = Get-Date; $Tipo = if ($d.Day -eq 1) { 'mensal' } elseif ($d.DayOfWeek -eq 'Sunday') { 'semanal' } else { 'diario' } }
New-Backup $Tipo
Invoke-Rotacao
Show-Status
