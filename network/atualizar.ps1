[CmdletBinding()]
param(
    [switch]$Forcar,
    [switch]$SemCompilar,
    [string[]]$Plugin
)
# Um comando só: compila os plugins próprios que mudaram, copia os JARs para network\dist
# e envia para os servidores (deploy.ps1 -Apply). Depois, reinicie os backends alterados.
#   -Forcar        recompila todos, mesmo sem mudança nos fontes.
#   -SemCompilar   só envia o que já está em dist.
#   -Plugin        filtra por nome da pasta (ex.: -Plugin cosmetics,notifications).
$ErrorActionPreference = 'Continue'
$repo = Split-Path -Parent $PSScriptRoot
$dist = Join-Path $PSScriptRoot 'dist'
$ok = @(); $falhas = @(); $semMudanca = @(); $foraDist = @(); $pulados = @()

if (-not $SemCompilar) {
    $dirs = Get-ChildItem -LiteralPath $repo -Directory | Where-Object { (Test-Path (Join-Path $_.FullName 'build.ps1')) -or (Test-Path (Join-Path $_.FullName 'compile-now.ps1')) }
    if ($Plugin) { $dirs = $dirs | Where-Object { $n = $_.Name; $Plugin | Where-Object { $n -like "*$_*" } } }
    foreach ($d in $dirs) {
        $script = if (Test-Path (Join-Path $d.FullName 'build.ps1')) { 'build.ps1' } else { 'compile-now.ps1' }
        if (Test-Path (Join-Path $d.FullName 'nao-compilar.txt')) { $pulados += $d.Name; continue }
        $build = Join-Path $d.FullName 'build'
        $jarAntigo = if (Test-Path $build) { Get-ChildItem $build -Filter '*.jar' -File | Sort-Object LastWriteTime -Descending | Select-Object -First 1 } else { $null }
        if (-not $Forcar -and $jarAntigo) {
            $fontes = Get-ChildItem $d.FullName -Recurse -File -Exclude '*.jar','*.class' | Where-Object { $_.FullName -notmatch '[\\/](build|target|test|\.git)[\\/]' } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
            if ($fontes -and $fontes.LastWriteTime -le $jarAntigo.LastWriteTime) { $semMudanca += $d.Name; continue }
        }
        Write-Host "== compilando $($d.Name)"
        $saida = & powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $d.FullName $script) 2>&1 | ForEach-Object { "$_" }
        $jarNovo = if (Test-Path $build) { Get-ChildItem $build -Filter '*.jar' -File | Sort-Object LastWriteTime -Descending | Select-Object -First 1 } else { $null }
        $compilou = $LASTEXITCODE -eq 0 -and $jarNovo -and ((-not $jarAntigo) -or $jarNovo.LastWriteTime -gt $jarAntigo.LastWriteTime)
        if (-not $compilou) { $falhas += $d.Name; $saida | Select-Object -Last 15 | ForEach-Object { Write-Host "   $_" }; continue }
        if (Test-Path (Join-Path $dist $jarNovo.Name)) { Copy-Item $jarNovo.FullName (Join-Path $dist $jarNovo.Name) -Force; $ok += $d.Name }
        else { $foraDist += "$($d.Name) ($($jarNovo.Name))" }
    }
    Write-Host ''
    if ($ok) { Write-Host "Atualizados em dist: $($ok -join ', ')" }
    if ($semMudanca) { Write-Host "Sem mudança: $($semMudanca -join ', ')" }
    if ($pulados) { Write-Host "Pulados (veja nao-compilar.txt na pasta): $($pulados -join ', ')" -ForegroundColor Yellow }
    if ($foraDist) { Write-Host "Compilados, mas sem JAR correspondente em dist (não enviados): $($foraDist -join ', ')" }
    if ($falhas) { Write-Host "FALHARAM: $($falhas -join ', ')" -ForegroundColor Red }
}

Write-Host ''
Write-Host '== enviando para os servidores'
& (Join-Path $PSScriptRoot 'deploy.ps1') -Apply
if ($falhas) { Write-Host "Atenção: $($falhas -join ', ') falhou(aram) ao compilar; o JAR antigo foi enviado." -ForegroundColor Yellow }
