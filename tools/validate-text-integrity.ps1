[CmdletBinding()]
param([string[]]$Path,[switch]$SelfTest)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$extensions = @('.java','.kt','.yml','.yaml','.json','.properties','.ps1','.md','.txt','.xml','.mcmeta','.toml','.conf','.bat','.gradle','.kts')
$skip = '(?i)[\\/](build|target|backups?|archive|cache|libraries|versions|logs|world|inventories|playerdata|userdata|user-data|\.git|\.tmp|\.orbit-test)[\\/]|\.(jar|zip|png|jpg|jpeg|dat|mca|bak(?:[-.]|$))$'
$utf8 = [Text.UTF8Encoding]::new($false,$true)
$C3 = [string][char]0x00C3
$C2 = [string][char]0x00C2
$E2 = [string][char]0x00E2
$badReplacement = [string][char]0x00EF + [char]0x00BF + [char]0x00BD
$unicodeReplacement = [string][char]0xFFFD
$latin1 = '[\u00A1-\u00FF]'
$cp1252 = '[\u0152\u0153\u0160\u0161\u017D\u017E\u0192\u201A\u201E\u2020\u2021\u2022\u2026\u2030\u20AC\u2122]'
$badSequences = [regex]::Escape($C3) + '(?:' + $latin1 + '|' + $cp1252 + ')|' + [regex]::Escape($C2) + $latin1 + '|' + [regex]::Escape($E2) + '[\u20AC\u2018\u2019\u201A\u201C\u201D\u201E\u2014\u2020\u2021\u2022\u2026\u2122\u0153\u2030\u0098\u009C\u0080-\u009F]|' + [regex]::Escape($badReplacement) + '|' + [regex]::Escape($unicodeReplacement)
$rx = [regex]::new($badSequences)
function Get-TextFiles([string[]]$Roots) {
    $out = [Collections.Generic.List[IO.FileInfo]]::new()
    foreach ($entry in $Roots) {
        $resolved = if ([IO.Path]::IsPathRooted($entry)) { $entry } else { Join-Path $root $entry }
        if (-not (Test-Path -LiteralPath $resolved)) { continue }
        $item = Get-Item -LiteralPath $resolved
        if ($item.PSIsContainer) {
            Get-ChildItem -LiteralPath $resolved -Recurse -File | Where-Object { $extensions -contains $_.Extension.ToLowerInvariant() -and $_.FullName -notmatch $skip } | ForEach-Object { $out.Add($_) }
        } elseif ($extensions -contains $item.Extension.ToLowerInvariant() -and $item.FullName -notmatch $skip) { $out.Add($item) }
    }
    return $out | Sort-Object FullName -Unique
}
function Test-Files([IO.FileInfo[]]$Files,[switch]$Quiet) {
    $issues = [Collections.Generic.List[string]]::new()
    foreach ($file in $Files) {
        try { $text = [IO.File]::ReadAllText($file.FullName,$utf8) } catch { $issues.Add(('[TEXT VALIDATION] UTF-8 inválido: ' + $file.FullName)); continue }
        $lineNo = 0
        foreach ($line in ($text -split ([string][char]10))) {
            $lineNo++
            $glyphMap = ($file.FullName -match '(?i)[\\/]font[\\/]' -and $file.Extension -eq '.json' -and $line.Length -gt 1000)
            if ($rx.IsMatch($line) -and -not $glyphMap) {
                $sample = $line.Trim()
                if ($sample.Length -gt 240) { $sample = $sample.Substring(0,240) + ' ... [linha longa truncada]' }
                $issues.Add(("[TEXT VALIDATION] possível mojibake: " + $file.FullName + ":" + $lineNo + ": " + $sample))
            }
        }
    }
    if (-not $Quiet) {
        if ($issues.Count) { $issues | ForEach-Object { Write-Host $_ } }
    }
    return $issues
}
if ($SelfTest) {
    $good = "São Paulo — ✦ <gradient:#aa00aa:#d580ea>Orbit</gradient> {quantidade} Lumens"
    $bad = $C3 + [char]0x0192 + [char]0x00C2 + [char]0x00A3
    $badDash = $E2 + [char]0x20AC + [char]0x201D
    $replacementSample = 'x' + $badReplacement + 'y'
    if ($rx.IsMatch($good)) { throw 'Self-test falhou: Unicode legítimo detectado.' }
    if (-not $rx.IsMatch($bad)) { throw 'Self-test falhou: mojibake duplo não detectado.' }
    if (-not $rx.IsMatch($badDash)) { throw 'Self-test falhou: pontuação corrompida não detectada.' }
    if (-not $rx.IsMatch($replacementSample)) { throw 'Self-test falhou: marcador de substituição não detectado.' }
    if (-not $good.Contains('{quantidade}') -or -not $good.Contains('<gradient:#aa00aa:#d580ea>')) { throw 'Self-test falhou: amostra de formatação/placeholder.' }
    $temp = Join-Path $root 'orbit-smp\src\TEXT-INTEGRITY-SELFTEST.txt'
    try {
        [IO.File]::WriteAllText($temp,$bad,$utf8)
        $found = Test-Files -Files @((Get-Item -LiteralPath $temp)) -Quiet
        if ($found.Count -eq 0) { throw 'Self-test falhou: arquivo temporário não detectado.' }
        $invalid = Join-Path $root '.tmp\TEXT-INTEGRITY-INVALID-UTF8.tmp'
        [IO.Directory]::CreateDirectory((Split-Path $invalid -Parent)) | Out-Null
        [IO.File]::WriteAllBytes($invalid,[byte[]](0xC3,0x28))
        try { try { [IO.File]::ReadAllText($invalid,$utf8); throw 'Self-test falhou: UTF-8 inválido aceito.' } catch [Text.DecoderFallbackException] { } } finally { Remove-Item -LiteralPath $invalid -Force -ErrorAction SilentlyContinue }
    } finally { Remove-Item -LiteralPath $temp -Force -ErrorAction SilentlyContinue }
    Write-Host 'TEXT_INTEGRITY_SELFTEST_PASS unicode=ok mojibake=ok punctuation=ok replacement=ok placeholder=ok source-probe=ok strict-utf8=ok'
}
$roots = if ($Path -and $Path.Count -gt 0) { $Path } else { @('.') }
$files = @(Get-TextFiles -Roots $roots)
$issues = @(Test-Files -Files $files)
if ($issues.Count -gt 0) { throw ('TEXT_INTEGRITY_FAIL count=' + $issues.Count) }
Write-Host ('TEXT_INTEGRITY_PASS files=' + $files.Count + ' encoding=UTF-8 mojibake=0')
