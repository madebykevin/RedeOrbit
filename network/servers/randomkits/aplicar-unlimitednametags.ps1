$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$plugins = Join-Path $root 'plugins'
$backups = Join-Path $root 'backups'

# Execute after stopping the Minecraft server so its plugin JARs are unlocked.
$better = Join-Path $plugins 'BetterNametags-1.0.0.jar'
if (Test-Path -LiteralPath $better) {
    Move-Item -LiteralPath $better -Destination (Join-Path $backups 'BetterNametags-1.0.0.jar.disabled-for-unlimitednametags') -Force
}

Copy-Item -LiteralPath (Join-Path $root 'orbit-admin\build\OrbitAdmin-1.0.0.jar') -Destination (Join-Path $plugins 'OrbitAdmin-1.0.0.jar') -Force