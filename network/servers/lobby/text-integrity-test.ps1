[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$validator = Join-Path $root 'tools/validate-text-integrity.ps1'
if (-not (Test-Path -LiteralPath $validator)) { throw 'Validador global ausente.' }
& $validator -SelfTest
& $validator
$strictUtf8 = [Text.UTF8Encoding]::new($false, $true)
$bountyPath = Join-Path $root 'orbit-smp/src/net/redeorbit/smp/bounty/BountyModule.java'
$bounty = [IO.File]::ReadAllText($bountyPath, $strictUtf8)
$helpMatch = [regex]::Match($bounty, 'private void help\(CommandSender sender\).*?lines\.forEach\(line -> say\(sender, line\)\);', [Text.RegularExpressions.RegexOptions]::Singleline)
$failures = [Collections.Generic.List[string]]::new()
if (-not $helpMatch.Success) { $failures.Add('Ajuda do Bounty não foi localizada.') }
foreach ($command in @('/bounty add <jogador> <Lumens>','/bounty list','/bounty info <jogador>','/bounty me','/bounty sightings','/bounty history')) {
    if (-not $helpMatch.Success -or -not $helpMatch.Value.Contains('<gray>' + $command)) {
        $failures.Add(('Comando ausente na ajuda Bounty: ' + $command))
    }
}
if ($bounty.Contains('repairMojibake')) { $failures.Add('Rotina superficial de reparo em runtime permaneceu no Bounty.') }
if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Error $_ }
    throw ('TEXT_INTEGRITY_FAIL count=' + $failures.Count)
}
Write-Output 'TEXT_INTEGRITY_BOUNTY_HELP_PASS commands=6 runtime-repair=absent'