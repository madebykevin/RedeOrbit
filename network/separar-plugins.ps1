[CmdletBinding()]
param([switch]$Apply)

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$manifest = Get-Content -LiteralPath (Join-Path $root 'plugins.json') -Raw -Encoding UTF8 | ConvertFrom-Json
$allow = @{}
foreach($prop in $manifest.servers.PSObject.Properties){ $allow[$prop.Name] = @($manifest.common) + @($prop.Value) }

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
