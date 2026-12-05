[CmdletBinding()]
param([switch]$Apply)

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$common = @(
    'AuthMe-6.0.1-Paper.jar','GrimAC-2.3.75-c6e8b37.jar','LPC-3.7.2.jar',
    'LuckPerms-Bukkit-5.5.71.jar','NetworkGuard-0.1.0.jar','OrbitAdmin-1.0.0.jar',
    'OrbitIdentityMigration-1.0.0.jar','packetevents-spigot-2.14.0.jar','PlaceholderAPI-2.12.3.jar',
    'SkinsRestorer-15.12.6.jar','TAB.v6.2.1.jar','UnlimitedNameTags-2.0.1.jar','OrbitDialogRouter-1.0.0.jar',
    'ViaBackwards-5.12.3-SNAPSHOT.jar','ViaVersion-5.12.3-SNAPSHOT.jar','voicechat-bukkit-2.6.25.jar',
    'worldedit-bukkit-7.4.6.jar','worldguard-bukkit-7.0.21.jar',
    'WorldGuardExtraFlagsPlus-4.4.6.jar','syncmatica-paper-0.3.0.jar'
)

$allow = @{
    lobby = $common + @('CustomMenus-0.1.0.jar','DialogEngine-0.8.1.jar','FancyHolograms-2.12.0.jar','FancyNpcs-2.12.1.jar','ShapedPortals-2.0.0.jar')
    smp = $common + @('CustomMenus-0.1.0.jar','DialogEngine-0.8.1.jar','FancyHolograms-2.12.0.jar','FancyNpcs-2.12.1.jar','ShapedPortals-2.0.0.jar','OrbitCrates-1.0.0.jar','OrbitSMP-0.3.0.jar','Chunky-Paper-1.5.66.jar')
    creative = $common + @('CustomMenus-0.1.0.jar','DialogEngine-0.8.1.jar','FancyHolograms-2.12.0.jar','FancyNpcs-2.12.1.jar','OrbitCreative-1.0.0.jar')
    randomkits = $common + @('CustomMenus-0.1.0.jar','DialogEngine-0.8.1.jar','FancyHolograms-2.12.0.jar','FancyNpcs-2.12.1.jar','RandomKits-1.0.0.jar')
    bridge = $common + @('DialogEngine-0.8.1.jar','OrbitTheBridge-0.1.0.jar')
}

foreach($server in $allow.Keys){
    $plugins = Join-Path $root "servers\$server\plugins"
    $disabled = Join-Path $plugins 'plugins-disabled'
    if(-not (Test-Path $plugins)){ throw "Plugins não encontrados: $plugins" }
    $allowedNames = @($allow[$server])
    $files = Get-ChildItem -LiteralPath $plugins -Filter '*.jar' -File
    foreach($file in $files){
        if($allowedNames -notcontains $file.Name){
            $target = Join-Path $disabled $file.Name
            if($Apply){
                New-Item -ItemType Directory -Force -Path $disabled | Out-Null
                if(-not (Test-Path $target)){ Move-Item -LiteralPath $file.FullName -Destination $target }
            }
            Write-Host "${server}: $($file.Name) -> plugins-disabled"
        }
    }
}
if(-not $Apply){ Write-Host 'Dry run. Use -Apply para mover os plugins.' }
