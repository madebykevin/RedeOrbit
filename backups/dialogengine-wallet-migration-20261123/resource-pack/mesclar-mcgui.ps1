$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

$root = Split-Path $PSScriptRoot -Parent
$sourceZip = Join-Path $root 'plugins/MCGUI/pack.zip'
$targetRoot = Join-Path $PSScriptRoot 'RedeOrbit-Tags'
$manifest = Join-Path $PSScriptRoot 'mcgui-merged-files.txt'
$metaPath = Join-Path $targetRoot 'pack.mcmeta'

if (-not (Test-Path -LiteralPath $sourceZip -PathType Leaf)) { throw "Pacote do MCGUI não encontrado: $sourceZip" }
if (-not (Test-Path -LiteralPath $metaPath -PathType Leaf)) { throw "Metadados do resource pack Orbit não encontrados: $metaPath" }

$targetFull = [IO.Path]::GetFullPath($targetRoot).TrimEnd('\') + '\'
if (Test-Path -LiteralPath $manifest -PathType Leaf) {
    foreach ($relative in Get-Content -LiteralPath $manifest) {
        if ([string]::IsNullOrWhiteSpace($relative)) { continue }
        $candidate = [IO.Path]::GetFullPath((Join-Path $targetRoot $relative))
        if (-not $candidate.StartsWith($targetFull, [StringComparison]::OrdinalIgnoreCase)) { throw "Caminho inválido no manifesto MCGUI: $relative" }
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { Remove-Item -LiteralPath $candidate -Force }
    }
}

$archive = [IO.Compression.ZipFile]::OpenRead($sourceZip)
try {
    $mcMetaEntry = $archive.GetEntry('pack.mcmeta')
    if ($null -eq $mcMetaEntry) { throw 'pack.mcmeta ausente no pacote MCGUI.' }
    $reader = [IO.StreamReader]::new($mcMetaEntry.Open())
    try { $mcMeta = $reader.ReadToEnd() | ConvertFrom-Json } finally { $reader.Dispose() }

    $imported = [Collections.Generic.List[string]]::new()
    $directories = @($mcMeta.overlays.entries | Where-Object { $_.directory -match '^uiengine_(1_21_11|26_1|26_2|26_3)$' })
    foreach ($overlay in $directories) {
        $prefix = $overlay.directory + '/'
        foreach ($entry in $archive.Entries) {
            if (-not $entry.FullName.StartsWith($prefix, [StringComparison]::Ordinal)) { continue }
            $relative = $entry.FullName.Replace('/', '\')
            $destination = [IO.Path]::GetFullPath((Join-Path $targetRoot $relative))
            if (-not $destination.StartsWith($targetFull, [StringComparison]::OrdinalIgnoreCase)) { throw "Caminho inválido no pacote MCGUI: $($entry.FullName)" }
            if ($entry.FullName.EndsWith('/')) { continue }
            if (Test-Path -LiteralPath $destination -PathType Leaf) { throw "Arquivo existente fora do manifesto MCGUI; mesclagem interrompida para preservar: $relative" }
            $parent = Split-Path -Parent $destination
            New-Item -ItemType Directory -Path $parent -Force | Out-Null
            $input = $entry.Open()
            try {
                $output = [IO.File]::Create($destination)
                try { $input.CopyTo($output) } finally { $output.Dispose() }
            } finally { $input.Dispose() }
            $imported.Add($relative)
        }
    }

    $existingMeta = Get-Content -LiteralPath $metaPath -Raw -Encoding UTF8 | ConvertFrom-Json
    $existingEntries = @()
    if ($null -ne $existingMeta.overlays -and $null -ne $existingMeta.overlays.entries) {
        $existingEntries = @($existingMeta.overlays.entries | Where-Object { $_.directory -notmatch '^uiengine_' })
    }
    $combined = @($existingEntries) + @($directories)
    $existingMeta | Add-Member -MemberType NoteProperty -Name overlays -Value ([pscustomobject]@{ entries = $combined }) -Force
    $json = ConvertTo-Json -InputObject $existingMeta -Depth 32
    [IO.File]::WriteAllText($metaPath, $json + "`n", [Text.UTF8Encoding]::new($false))
    [IO.File]::WriteAllLines($manifest, $imported, [Text.UTF8Encoding]::new($false))
} finally { $archive.Dispose() }

Write-Output "MCGUI integrado no resource pack Orbit: $($imported.Count) arquivos de shader em $($directories.Count) versões."
Write-Output 'Agora execute resource-pack/compactar.ps1 e reinicie o servidor para recalcular SHA-1 e carregar o pack unificado.'
