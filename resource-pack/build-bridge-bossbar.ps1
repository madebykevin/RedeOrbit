$ErrorActionPreference = 'Stop'
# Deixa a boss bar do cliente transparente no pack do Bridge, para o placar de topo (OrbitBoard) aparecer sem a barra.
# Só altera network/servers/bridge/resource-pack/RedeOrbit-Tags.zip (guarda um .bak com data). Reinicie o OrbitAdmin do Bridge depois.
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root = Split-Path $PSScriptRoot -Parent
$zip = Join-Path $root 'network/servers/bridge/resource-pack/RedeOrbit-Tags.zip'
$backup = "$zip.bak-" + (Get-Date -Format 'yyyyMMdd-HHmmss')
Copy-Item -LiteralPath $zip -Destination $backup -Force

$bmp = New-Object System.Drawing.Bitmap 182, 5, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$ms = New-Object System.IO.MemoryStream
$bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
$bytes = $ms.ToArray()
$bmp.Dispose(); $ms.Dispose()

$names = @()
foreach ($color in 'pink', 'blue', 'red', 'green', 'yellow', 'purple', 'white') {
    $names += "${color}_background"; $names += "${color}_progress"
}
foreach ($n in 6, 10, 12, 20) { foreach ($kind in 'background', 'progress') { $names += "notched_${n}_$kind" } }

$archive = [System.IO.Compression.ZipFile]::Open($zip, [System.IO.Compression.ZipArchiveMode]::Update)
try {
    foreach ($name in $names) {
        $entryName = "assets/minecraft/textures/gui/sprites/boss_bar/$name.png"
        $old = $archive.GetEntry($entryName)
        if ($old) { $old.Delete() }
        $entry = $archive.CreateEntry($entryName)
        $stream = $entry.Open()
        $stream.Write($bytes, 0, $bytes.Length)
        $stream.Dispose()
    }
} finally { $archive.Dispose() }
Write-Output "Boss bar transparente aplicada em $zip (backup: $backup)"
Write-Output ("SHA-1: " + (Get-FileHash -LiteralPath $zip -Algorithm SHA1).Hash)
