$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$built = 'E:\RedeOrbit\orbit-smp\build\OrbitSMP-0.2.0.jar'
$installed = 'E:\RedeOrbit\plugins\OrbitSMP-0.1.0.jar'
$disabled = 'E:\RedeOrbit\plugins\OrbitSMP-0.1.0.jar.disabled'
$target = 'E:\RedeOrbit\plugins\OrbitSMP-0.2.0.jar'
$backupDir = 'E:\RedeOrbit\backups\carteira-fix-20261123'
$archive = [IO.Compression.ZipFile]::OpenRead($built)
try {
    foreach ($entry in @('net/redeorbit/smp/economy/WalletModule.class','wallet/orbit-wallet.css','plugin.yml')) {
        if ($null -eq $archive.GetEntry($entry)) { throw "Artifact missing required entry: $entry" }
    }
    $descriptor = [IO.StreamReader]::new($archive.GetEntry('plugin.yml').Open())
    try { $yaml = $descriptor.ReadToEnd() } finally { $descriptor.Dispose() }
    if ($yaml -notmatch '(?m)^  carteira:' -or $yaml -notmatch 'aliases: \[wallet\]') { throw 'wallet command missing from plugin.yml' }
} finally { $archive.Dispose() }
New-Item -ItemType Directory -Path $backupDir -Force | Out-Null
if (Test-Path -LiteralPath $installed -PathType Leaf) {
    Copy-Item -LiteralPath $installed -Destination (Join-Path $backupDir 'OrbitSMP-before-fix.jar') -Force
    if (Test-Path -LiteralPath $disabled) { throw "Disabled plugin backup already exists: $disabled" }
    Move-Item -LiteralPath $installed -Destination $disabled
}
try {
    Copy-Item -LiteralPath $built -Destination $target -Force
} catch {
    if ((Test-Path -LiteralPath $disabled) -and -not (Test-Path -LiteralPath $installed)) { Move-Item -LiteralPath $disabled -Destination $installed }
    throw
}
Write-Output "Plugin corrigido preparado em $target. O servidor precisa reiniciar para registrar /carteira e /wallet."
Write-Output "Plugin anterior salvo em $backupDir e retirado do caminho de carregamento."
