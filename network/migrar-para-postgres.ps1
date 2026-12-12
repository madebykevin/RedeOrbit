# Troca LuckPerms, AuthMe e OrbitStats/OrbitCosmetics do MariaDB para o PostgreSQL (banco e usuário 'orbit').
#   .\network\migrar-para-postgres.ps1          relatório do que mudaria (não grava nada)
#   .\network\migrar-para-postgres.ps1 -Apply   aplica (pede a senha do usuário 'orbit', sem mostrar na tela)
# Antes de aplicar: pare TODOS os servidores e o Velocity. Cada arquivo alterado ganha uma cópia .bak-mariadb-<data> ao lado.
# A senha é gravada só nas configs dos plugins (onde precisa ficar). Nada é impresso nem salvo em outro lugar.
param([switch]$Apply)
$ErrorActionPreference = 'Stop'
$network = $PSScriptRoot
$root = Split-Path $network -Parent
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$utf8 = New-Object System.Text.UTF8Encoding($false)

if ($Apply) {
    $abertas = @(25565..25570 | Where-Object { try { $c = New-Object Net.Sockets.TcpClient; $c.Connect('127.0.0.1', $_); $c.Close(); $true } catch { $false } })
    if ($abertas.Count -gt 0) { throw ("Pare os servidores antes. Portas ainda abertas: {0}" -f ($abertas -join ', ')) }
    $sec = Read-Host "Senha do usuario 'orbit' do PostgreSQL" -AsSecureString
    $senha = [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec))
    if ([string]::IsNullOrEmpty($senha)) { throw 'Senha vazia.' }
} else { $senha = 'SENHA' }
$yamlSenha = "'" + $senha.Replace("'", "''") + "'"

function Edit-Arquivo([string]$arquivo, [scriptblock]$transforma) {
    $texto = [IO.File]::ReadAllText($arquivo, $utf8)
    $novo = & $transforma $texto
    if ($novo -eq $texto) { Write-Host ("  sem mudança: {0}" -f $arquivo.Substring($root.Length + 1)); return }
    Write-Host ("  {0}: {1}" -f $(if ($Apply) { 'alterado' } else { 'mudaria' }), $arquivo.Substring($root.Length + 1))
    if ($Apply) {
        Copy-Item -LiteralPath $arquivo -Destination "$arquivo.bak-mariadb-$stamp"
        [IO.File]::WriteAllText($arquivo, $novo, $utf8)
    }
}

# Substitui só a primeira ocorrência (o bloco 'data' do LuckPerms vem antes do bloco do Redis).
function Replace-Primeira([string]$texto, [string]$padrao, [string]$novo) {
    $re = New-Object System.Text.RegularExpressions.Regex($padrao, 'Multiline')
    return $re.Replace($texto, { param($m) $novo }, 1)
}

$servidores = @('lobby', 'smp', 'creative', 'randomkits', 'bridge')
$luckperms = @($servidores | ForEach-Object { Join-Path $network "servers\$_\plugins\LuckPerms\config.yml" }) + (Join-Path $root 'velocity\plugins\luckperms\config.yml')
Write-Host 'LuckPerms:'
foreach ($f in $luckperms) {
    if (-not (Test-Path -LiteralPath $f)) { Write-Host "  não existe: $f"; continue }
    Edit-Arquivo $f {
        param($t)
        $t = Replace-Primeira $t '^storage-method:.*$' 'storage-method: postgresql'
        $t = Replace-Primeira $t '^  address:.*$' '  address: localhost:5432'
        $t = Replace-Primeira $t '^  database:.*$' '  database: orbit'
        $t = Replace-Primeira $t '^  username:.*$' '  username: orbit'
        $t = Replace-Primeira $t '^  password:.*$' "  password: $yamlSenha"
        $t
    }
}

Write-Host 'AuthMe:'
foreach ($s in $servidores) {
    $f = Join-Path $network "servers\$s\plugins\AuthMe\config.yml"
    if (-not (Test-Path -LiteralPath $f)) { Write-Host "  não existe: $f"; continue }
    Edit-Arquivo $f {
        param($t)
        $t = Replace-Primeira $t '^    backend:.*$' '    backend: POSTGRESQL'
        $t = Replace-Primeira $t '^    mySQLPort:.*$' "    mySQLPort: '5432'"
        $t = Replace-Primeira $t '^    mySQLUsername:.*$' '    mySQLUsername: orbit'
        $t = Replace-Primeira $t '^    mySQLPassword:.*$' "    mySQLPassword: $yamlSenha"
        $t = Replace-Primeira $t '^    mySQLDatabase:.*$' '    mySQLDatabase: orbit'
        $t
    }
}

Write-Host 'OrbitStats e OrbitCosmetics (network\orbit-stats.yml):'
$stats = Join-Path $network 'orbit-stats.yml'
if (Test-Path -LiteralPath $stats) {
    Edit-Arquivo $stats {
        param($t)
        $t = Replace-Primeira $t '^  port:.*$' '  port: 5432'
        $t = Replace-Primeira $t '^  name:.*$' '  name: orbit'
        $t = Replace-Primeira $t '^  user:.*$' '  user: orbit'
        $t = Replace-Primeira $t '^  password:.*$' "  password: $yamlSenha"
        $t
    }
} else { Write-Host '  network\orbit-stats.yml não existe (copie o orbit-stats.exemplo.yml e preencha).' }

if (-not $Apply) { Write-Host "`nNada foi gravado. Rode com -Apply para aplicar." } else { Write-Host "`nPronto. Suba o Velocity e os backends e confira os logs." }
