$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$backup = Join-Path $root 'backups\dialogengine-wallet-migration-20261123'
$marker = Join-Path $backup 'migration-complete.txt'
if (Test-Path -LiteralPath $marker) { Write-Output 'Migração do Dialog Engine já aplicada.'; exit 0 }
$serverProcesses = Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" | Where-Object { $_.CommandLine -match 'paper\.jar' }
if ($serverProcesses) { throw 'Servidor Paper ainda está aberto. Feche o servidor e execute este script novamente.' }

$newJar = Join-Path $root 'orbit-smp\build\OrbitSMP-0.3.0.jar'
$oldJar = Join-Path $root 'plugins\OrbitSMP-0.2.0.jar'
$oldDisabled = Join-Path $root 'plugins\OrbitSMP-0.2.0.jar.disabled'
$mcguiJar = Join-Path $root 'plugins\MCGUI-0.8.6.jar'
$mcguiDisabled = Join-Path $root 'plugins\MCGUI-0.8.6.jar.disabled'
$mcguiData = Join-Path $root 'plugins\MCGUI'
$dialogSource = Join-Path $root 'orbit-smp\dialog-engine\wallet.yml'
$dialogFolder = Join-Path $root 'plugins\DialogEngine\dialogs\orbit'
$pack = Join-Path $root 'resource-pack\RedeOrbit-Tags'
$packPrefix = [IO.Path]::GetFullPath($pack).TrimEnd('\') + '\'

foreach ($required in @($newJar, $dialogSource, (Join-Path $backup 'MCGUI-0.8.6.jar'), (Join-Path $backup 'resource-pack'))) {
    if (!(Test-Path -LiteralPath $required)) { throw "Arquivo de migração ausente: $required" }
}
if ((Test-Path -LiteralPath $oldJar) -and !(Test-Path -LiteralPath $oldDisabled)) { Rename-Item -LiteralPath $oldJar -NewName 'OrbitSMP-0.2.0.jar.disabled' }
if ((Test-Path -LiteralPath $mcguiJar) -and !(Test-Path -LiteralPath $mcguiDisabled)) { Rename-Item -LiteralPath $mcguiJar -NewName 'MCGUI-0.8.6.jar.disabled' }
Copy-Item -LiteralPath $newJar -Destination (Join-Path $root 'plugins\OrbitSMP-0.3.0.jar') -Force
New-Item -ItemType Directory -Path $dialogFolder -Force | Out-Null
Copy-Item -LiteralPath $dialogSource -Destination (Join-Path $dialogFolder 'wallet.yml') -Force

$manifest = Join-Path $root 'resource-pack\mcgui-merged-files.txt'
if (Test-Path -LiteralPath $manifest) {
    foreach ($relative in Get-Content -LiteralPath $manifest -Encoding UTF8) {
        if ([string]::IsNullOrWhiteSpace($relative)) { continue }
        $target = [IO.Path]::GetFullPath((Join-Path $pack $relative))
        if (!$target.StartsWith($packPrefix, [StringComparison]::OrdinalIgnoreCase)) { throw "Caminho fora do resource pack: $relative" }
        if (Test-Path -LiteralPath $target -PathType Leaf) { Remove-Item -LiteralPath $target -Force }
    }
}
foreach ($dir in Get-ChildItem -LiteralPath $pack -Directory | Where-Object Name -Like 'uiengine_*') {
    $resolved = [IO.Path]::GetFullPath($dir.FullName)
    if (!$resolved.StartsWith($packPrefix, [StringComparison]::OrdinalIgnoreCase)) { throw "Pasta fora do resource pack: $resolved" }
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
$metaPath = Join-Path $pack 'pack.mcmeta'
$meta = Get-Content -Raw -Encoding UTF8 $metaPath | ConvertFrom-Json
if ($meta.overlays -and $meta.overlays.entries) {
    $meta.overlays.entries = @($meta.overlays.entries | Where-Object { $_.directory -notlike 'uiengine_*' })
    [IO.File]::WriteAllText($metaPath, (ConvertTo-Json -InputObject $meta -Depth 32) + "`n", [Text.UTF8Encoding]::new($false))
}
Remove-Item -LiteralPath $manifest -Force -ErrorAction SilentlyContinue
Remove-Item -LiteralPath (Join-Path $root 'resource-pack\mesclar-mcgui.ps1') -Force -ErrorAction SilentlyContinue
Remove-Item -LiteralPath (Join-Path $root 'orbit-smp\wallet') -Recurse -Force -ErrorAction SilentlyContinue
if (Test-Path -LiteralPath $mcguiData) { Remove-Item -LiteralPath $mcguiData -Recurse -Force }

& (Join-Path $root 'resource-pack\compactar.ps1')
Set-Content -LiteralPath $marker -Value (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') -Encoding UTF8
Write-Output 'Migração concluída: Orbit Wallet usa Dialog Engine; MCGUI removido; resource pack atualizado.'
