[CmdletBinding()]
param(
    [switch]$Adopt,
    [switch]$Apply,
    [string[]]$Server,
    [string[]]$Plugin
)
# Publica os JARs de network\dist para os servidores listados em plugins.json.
#   (sem opções)  relatório: compara dist com cada servidor e mostra divergências.
#   -Adopt        copia para dist os JARs que ainda não existem lá, usando a cópia mais recente
#                 encontrada nos servidores. Nunca sobrescreve um JAR já presente em dist.
#   -Apply        envia dist para os servidores. JAR já instalado vai para plugins\update
#                 (o Paper troca no próximo início); JAR ausente vai direto para plugins.
#                 O JAR antigo é guardado antes em backups\jars\<data>\<servidor>.
# -Server e -Plugin filtram o alvo. Nunca use /reload: reinicie o backend.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$dist = Join-Path $root 'dist'
$manifest = Get-Content -LiteralPath (Join-Path $root 'plugins.json') -Raw -Encoding UTF8 | ConvertFrom-Json

$wanted = [ordered]@{}
foreach ($prop in $manifest.servers.PSObject.Properties) {
    if ($Server -and ($Server -notcontains $prop.Name)) { continue }
    $names = @($manifest.common) + @($prop.Value)
    if ($Plugin) { $names = @($names | Where-Object { $name = $_; $Plugin | Where-Object { $name -like "*$_*" } }) }
    $wanted[$prop.Name] = @($names | Select-Object -Unique)
}
if ($wanted.Count -eq 0) { throw 'Nenhum servidor selecionado. Confira -Server e plugins.json.' }

$hashCache = @{}
function Get-Sha([string]$Path) {
    if (-not $hashCache.ContainsKey($Path)) { $hashCache[$Path] = (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash }
    return $hashCache[$Path]
}
function Short([string]$Hash) { return $Hash.Substring(0, 8) }

New-Item -ItemType Directory -Force -Path $dist | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backupRoot = Join-Path $root "backups\jars\$stamp"
$allNames = @($wanted.Values | ForEach-Object { $_ } | Select-Object -Unique | Sort-Object)

if ($Adopt) {
    foreach ($name in $allNames) {
        $target = Join-Path $dist $name
        if (Test-Path -LiteralPath $target) { continue }
        $best = $null
        foreach ($srv in $wanted.Keys) {
            $candidate = Join-Path $root "servers\$srv\plugins\$name"
            if ((Test-Path -LiteralPath $candidate) -and (($null -eq $best) -or ((Get-Item -LiteralPath $candidate).LastWriteTime -gt (Get-Item -LiteralPath $best).LastWriteTime))) { $best = $candidate }
        }
        if ($best) { Copy-Item -LiteralPath $best -Destination $target; Write-Host "ADOTADO  $name  <- $best" }
        else { Write-Host "SEM ORIGEM  $name (nenhum servidor tem este JAR)" }
    }
    return
}

$problems = 0
foreach ($srv in $wanted.Keys) {
    Write-Host ""
    Write-Host "== $srv"
    $plugins = Join-Path $root "servers\$srv\plugins"
    if (-not (Test-Path -LiteralPath $plugins)) { Write-Host "  pasta plugins não encontrada: $plugins"; $problems++; continue }
    foreach ($name in $wanted[$srv]) {
        $source = Join-Path $dist $name
        $installed = Join-Path $plugins $name
        $hasSource = Test-Path -LiteralPath $source
        $hasInstalled = Test-Path -LiteralPath $installed
        if (-not $hasSource) {
            $state = if ($hasInstalled) { "SEM DIST  instalado " + (Short (Get-Sha $installed)) } else { 'SEM DIST  e ausente no servidor' }
            Write-Host ("  {0,-42} {1}" -f $name, $state); $problems++; continue
        }
        if ($hasInstalled -and ((Get-Sha $source) -eq (Get-Sha $installed))) { Write-Host ("  {0,-42} ok" -f $name); continue }
        $pending = Join-Path $plugins "update\$name"
        if ((Test-Path -LiteralPath $pending) -and ((Get-Sha $pending) -eq (Get-Sha $source))) { Write-Host ("  {0,-42} aguardando restart (já está em plugins\update)" -f $name); continue }
        $problems++
        $what = if ($hasInstalled) { 'DIFERENTE  dist ' + (Short (Get-Sha $source)) + ' x servidor ' + (Short (Get-Sha $installed)) } else { 'FALTA no servidor' }
        if (-not $Apply) { Write-Host ("  {0,-42} {1}" -f $name, $what); continue }
        if ($hasInstalled) {
            $bak = Join-Path $backupRoot $srv
            New-Item -ItemType Directory -Force -Path $bak | Out-Null
            Copy-Item -LiteralPath $installed -Destination (Join-Path $bak $name)
            $upd = Join-Path $plugins 'update'
            New-Item -ItemType Directory -Force -Path $upd | Out-Null
            Copy-Item -LiteralPath $source -Destination (Join-Path $upd $name) -Force
            Write-Host ("  {0,-42} enviado para plugins\update (backup em backups\jars\{1})" -f $name, $stamp)
        } else {
            Copy-Item -LiteralPath $source -Destination $installed
            Write-Host ("  {0,-42} copiado para plugins" -f $name)
        }
    }
    $known = @($wanted[$srv]) + @($manifest.common) + @($manifest.servers.$srv)
    $extra = @(Get-ChildItem -LiteralPath $plugins -Filter '*.jar' -File | Where-Object { $known -notcontains $_.Name } | ForEach-Object { $_.Name })
    foreach ($e in $extra) { Write-Host ("  {0,-42} fora do manifesto (separar-plugins.ps1 move para plugins-disabled)" -f $e) }
}
Write-Host ""
if ($Apply) { Write-Host "Concluído. Reinicie cada backend alterado; o Paper aplica plugins\update na inicialização." }
elseif ($problems -gt 0) { Write-Host "$problems divergência(s). Revise antes de usar -Apply. Use -Adopt para preencher dist com os JARs que faltam." }
else { Write-Host 'Tudo sincronizado.' }
