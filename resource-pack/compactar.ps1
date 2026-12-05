$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
$source = Join-Path $PSScriptRoot 'RedeOrbit-Tags'
$destination = Join-Path $PSScriptRoot 'RedeOrbit-Tags.zip'
$generatedOrbit = Join-Path (Split-Path $PSScriptRoot -Parent) 'network/servers/lobby/plugins/CustomMenus/pack-output/assets/orbit'
$orbitAssets = Join-Path $source 'assets/orbit'
$generatedFont = Join-Path $generatedOrbit 'font/custommenus.json'
$generatedTextures = Join-Path $generatedOrbit 'textures/gui/custommenus'
$targetFont = Join-Path $orbitAssets 'font/custommenus.json'
$targetTextures = Join-Path $orbitAssets 'textures/gui/custommenus'
$menuOverrides = Join-Path $PSScriptRoot 'menu-overrides/custommenus'
New-Item -ItemType Directory -Path (Split-Path $targetFont -Parent),(Split-Path $targetTextures -Parent) -Force | Out-Null
if (Test-Path -LiteralPath $generatedFont) {
    Copy-Item -LiteralPath $generatedFont -Destination $targetFont -Force
    if (Test-Path -LiteralPath $targetTextures) { Remove-Item -LiteralPath $targetTextures -Recurse -Force }
    if (Test-Path -LiteralPath $generatedTextures) { Copy-Item -LiteralPath $generatedTextures -Destination $targetTextures -Recurse -Force }
} else {
    Remove-Item -LiteralPath $targetFont -Force -ErrorAction SilentlyContinue
    if (Test-Path -LiteralPath $targetTextures) { Remove-Item -LiteralPath $targetTextures -Recurse -Force }
}
if (Test-Path -LiteralPath $menuOverrides) {
    New-Item -ItemType Directory -Path $targetTextures -Force | Out-Null
    Get-ChildItem -LiteralPath $menuOverrides -File -Filter '*.png' | ForEach-Object {
        Copy-Item -LiteralPath $_.FullName -Destination (Join-Path $targetTextures $_.Name) -Force
    }
}
$stream = [System.IO.File]::Open($destination, [System.IO.FileMode]::Create)
$archive = New-Object System.IO.Compression.ZipArchive($stream, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($file in Get-ChildItem -LiteralPath $source -Recurse -File) {
        $entry = $file.FullName.Substring($source.Length + 1).Replace('\', '/')
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $file.FullName, $entry) | Out-Null
    }
} finally {
    $archive.Dispose()
    $stream.Dispose()
}
Copy-Item -LiteralPath $destination -Destination (Join-Path $env:APPDATA '.minecraft/resourcepacks/RedeOrbit-Tags.zip')
$hash = (Get-FileHash -LiteralPath $destination -Algorithm SHA1).Hash
$serverProperties = Join-Path (Split-Path $PSScriptRoot -Parent) 'server.properties'
if (Test-Path -LiteralPath $serverProperties) {
    $properties = [System.IO.File]::ReadAllText($serverProperties)
    if ($properties -match '(?m)^resource-pack-sha1=') {
        $properties = [System.Text.RegularExpressions.Regex]::Replace($properties, '(?m)^resource-pack-sha1=.*$', "resource-pack-sha1=$hash")
    } else {
        $properties = $properties.TrimEnd("`r", "`n") + "`r`nresource-pack-sha1=$hash`r`n"
    }
    [System.IO.File]::WriteAllText($serverProperties, $properties, [System.Text.UTF8Encoding]::new($false))
}
$networkServers = Join-Path (Split-Path $PSScriptRoot -Parent) 'network/servers'
foreach ($mode in @('lobby','smp','creative','randomkits')) {
    $modeRoot = Join-Path $networkServers $mode
    $modePack = Join-Path $modeRoot 'resource-pack/RedeOrbit-Tags.zip'
    $modeProperties = Join-Path $modeRoot 'server.properties'
    New-Item -ItemType Directory -Path (Split-Path $modePack -Parent) -Force | Out-Null
    Copy-Item -LiteralPath $destination -Destination $modePack -Force
    if (Test-Path -LiteralPath $modeProperties) {
        $modeText = [System.IO.File]::ReadAllText($modeProperties)
        if ($modeText -match '(?m)^resource-pack-sha1=') {
            $modeText = [System.Text.RegularExpressions.Regex]::Replace($modeText, '(?m)^resource-pack-sha1=.*$', "resource-pack-sha1=$hash")
        } else {
            $modeText = $modeText.TrimEnd("`r", "`n") + "`r`nresource-pack-sha1=$hash`r`n"
        }
        [System.IO.File]::WriteAllText($modeProperties, $modeText, [System.Text.UTF8Encoding]::new($false))
    }
}
$generatedRevision = Join-Path (Split-Path $PSScriptRoot -Parent) 'network/servers/lobby/plugins/CustomMenus/pack-output/revision.txt'
$builtRevision = Join-Path (Split-Path $PSScriptRoot -Parent) 'network/servers/lobby/plugins/CustomMenus/pack-output/pack-built-revision.txt'
if (Test-Path -LiteralPath $generatedRevision) {
    Copy-Item -LiteralPath $generatedRevision -Destination $builtRevision -Force
}
Write-Output "SHA-1: $hash"
