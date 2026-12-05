$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot

$paperProcesses = Get-CimInstance Win32_Process | Where-Object {
    $_.Name -eq 'java.exe' -and $_.CommandLine -match '(?i)paper\.jar'
}
if ($paperProcesses) {
    throw 'Pare todas as instâncias do servidor Paper antes de instalar os plugins atualizados.'
}

$artifacts = @(
    @{ Source = Join-Path $root 'orbit-admin/build/OrbitAdmin-1.0.0.jar'; Target = Join-Path $root 'plugins/OrbitAdmin-1.0.0.jar' },
    @{ Source = Join-Path $root 'orbit-smp/build/OrbitSMP-0.3.0.jar'; Target = Join-Path $root 'plugins/OrbitSMP-0.3.0.jar' }
)
foreach ($artifact in $artifacts) {
    if (!(Test-Path -LiteralPath $artifact.Source -PathType Leaf)) { throw "JAR compilado ausente: $($artifact.Source)" }
}

$backup = Join-Path $root ('backups/dragon-packs-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $backup -Force | Out-Null
foreach ($artifact in $artifacts) {
    if (Test-Path -LiteralPath $artifact.Target -PathType Leaf) {
        Copy-Item -LiteralPath $artifact.Target -Destination (Join-Path $backup (Split-Path $artifact.Target -Leaf))
    }
    Copy-Item -LiteralPath $artifact.Source -Destination $artifact.Target -Force
}
Write-Output "Plugins instalados. Backup anterior: $backup"
