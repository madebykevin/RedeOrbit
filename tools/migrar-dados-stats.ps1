# Copia os dados antigos de OrbitStats/OrbitCosmetics (MariaDB, banco luckperms) para o PostgreSQL (banco orbit).
# Pede as duas senhas sem mostrar na tela. Pode rodar de novo sem duplicar: contadores ficam com o MAIOR valor.
# Servidores podem ficar ligados, mas o ideal é rodar com tudo parado para não perder os últimos minutos.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
function Read-Segredo([string]$texto) {
    $s = Read-Host $texto -AsSecureString
    $b = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($s)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($b) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($b) }
}
$env:MARIADB_USER = 'luckperms'; $env:MARIADB_DB = 'luckperms'
$env:PG_USER = 'orbit'; $env:PG_DB = 'orbit'
$env:MARIADB_PASSWORD = Read-Segredo "Senha do MariaDB (usuario luckperms)"
$env:PG_PASSWORD = Read-Segredo "Senha do PostgreSQL (usuario orbit)"
$maria = (Get-ChildItem (Join-Path $root 'libraries') -Recurse -Filter 'mariadb-java-client-*.jar' | Select-Object -First 1).FullName
$pg = (Get-ChildItem (Join-Path $root 'libraries') -Recurse -Filter 'postgresql-*.jar' | Sort-Object Name -Descending | Select-Object -First 1).FullName
try { & 'C:\Program Files\Java\jdk-25\bin\java.exe' -cp "$maria;$pg" (Join-Path $PSScriptRoot 'MigrarStats.java') }
finally { Remove-Item Env:MARIADB_PASSWORD, Env:PG_PASSWORD -ErrorAction SilentlyContinue }
