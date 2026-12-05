$ErrorActionPreference = 'Stop'
$repositoryRoot = $PSScriptRoot
while ($repositoryRoot -and -not (Test-Path -LiteralPath (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1'))) {
    $parent = Split-Path $repositoryRoot -Parent
    if ($parent -eq $repositoryRoot) { $repositoryRoot = $null; break }
    $repositoryRoot = $parent
}
if (-not $repositoryRoot) { throw 'Não encontrei o validador de integridade textual do repositório.' }
& (Join-Path $repositoryRoot 'tools/validate-text-integrity.ps1')

$root = Split-Path $PSScriptRoot -Parent
$probeRoot = Join-Path $env:TEMP ('orbit-custommenus-' + [guid]::NewGuid().ToString('N'))
$started = $null
try {
    $plugins = Join-Path $probeRoot 'plugins'
    New-Item -ItemType Directory -Path $plugins -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $root 'paper.jar') -Destination $probeRoot
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'build/CustomMenus-0.1.0.jar') -Destination $plugins
    $menuDir = Join-Path $plugins 'CustomMenus/menus'
    New-Item -ItemType Directory -Path $menuDir -Force | Out-Null
    Get-ChildItem -LiteralPath (Join-Path $root 'plugins/CustomMenus/menus') -Filter '*.yml' | Copy-Item -Destination $menuDir

    $testClasses = Join-Path $PSScriptRoot 'build/test-plugin'
    New-Item -ItemType Directory -Path $testClasses -Force | Out-Null
    $classpath = ((Get-ChildItem -LiteralPath (Join-Path $root 'libraries') -Recurse -Filter '*.jar').FullName -join ';')
    $classpath += ';' + (Join-Path $PSScriptRoot 'build/CustomMenus-0.1.0.jar')
    $source = Join-Path $PSScriptRoot 'test/CustomMenusSmokeProbe.java'
    & javac -encoding UTF-8 -classpath $classpath -d $testClasses $source
    if ($LASTEXITCODE -ne 0) { throw 'Falha compilando o probe Paper' }
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'test/plugin.yml') -Destination $testClasses
    & 'C:\Program Files\Java\jdk-25\bin\jar.exe' --create --file (Join-Path $plugins 'CustomMenusProbe.jar') -C $testClasses .
    if ($LASTEXITCODE -ne 0) { throw 'Falha empacotando o probe Paper' }

    @('eula=true') | Set-Content -LiteralPath (Join-Path $probeRoot 'eula.txt') -Encoding ASCII
    @('server-port=0','online-mode=true','level-name=probe_world','max-players=1','spawn-protection=0','view-distance=2','simulation-distance=2','motd=CustomMenus isolated probe') | Set-Content -LiteralPath (Join-Path $probeRoot 'server.properties') -Encoding ASCII
    $stdout = Join-Path $probeRoot 'stdout.log'
    $stderr = Join-Path $probeRoot 'stderr.log'
    $started = Start-Process -FilePath 'java' -ArgumentList @('-Xms512M','-Xmx1536M','-jar','paper.jar','--nogui') -WorkingDirectory $probeRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput $stdout -RedirectStandardError $stderr
    $deadline = [DateTime]::UtcNow.AddMinutes(4)
    while (-not $started.HasExited -and [DateTime]::UtcNow -lt $deadline) { Start-Sleep -Seconds 2; $started.Refresh() }
    if (-not $started.HasExited) { throw 'Servidor de teste excedeu quatro minutos.' }
    $logFile = Join-Path $probeRoot 'logs/latest.log'
    if (-not (Test-Path -LiteralPath $logFile)) { throw 'Paper não gerou log de inicialização.' }
    $log = Get-Content -LiteralPath $logFile -Raw
    if ($log -notmatch 'CUSTOMMENUS_PROBE_PASS=') { $failure = $log -split "`r?`n" | Where-Object { $_ -match 'CUSTOMMENUS_PROBE_FAIL=|AssertionError|Exception' } | Select-Object -First 8; throw ('Probe falhou: ' + ($failure -join "`n")) }
    $passLine = ($log -split "`r?`n" | Where-Object { $_ -match 'CUSTOMMENUS_PROBE_PASS=' } | Select-Object -Last 1)
    Write-Output $passLine
} finally {
    if ($started -and -not $started.HasExited) { Stop-Process -Id $started.Id -Force -ErrorAction SilentlyContinue; $started.WaitForExit() }
    $tempBase = [IO.Path]::GetFullPath($env:TEMP).TrimEnd('\') + '\'
    $resolved = [IO.Path]::GetFullPath($probeRoot)
    if ($resolved.StartsWith($tempBase,[StringComparison]::OrdinalIgnoreCase) -and (Split-Path $resolved -Leaf).StartsWith('orbit-custommenus-')) {
        Remove-Item -LiteralPath $resolved -Recurse -Force -ErrorAction SilentlyContinue
    }
}
