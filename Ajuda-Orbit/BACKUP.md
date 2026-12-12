# Backup da Rede Orbit

Script: `network/backup.ps1`. Configuração: `network/backup.json`. Agendamento: `network/agendar-backup.ps1`.

## O que é salvo

- Cada backend (`lobby`, `smp`, `creative`, `randomkits`, `bridge`): mundos (`world*`), arenas (`*arena*`), `plugins/` (dados e configs, sem JAR), `config/` e os arquivos soltos (`server.properties`, `ops.json`, bans, whitelist...). Um `.tar.gz` por servidor.
- Velocity: `velocity.toml`, `forwarding.secret`, `plugins/` (sem JAR) e `lang/`.
- PostgreSQL: `pg_dump` (formato custom, já comprimido) do banco `orbit` (LuckPerms, AuthMe, stats, amigos, cosméticos) em `postgres-orbit.dump`.
- `servers.json`, `plugins.json` e `backup.json`.

Fica de fora (regenerável ou só lixo de cópia): `libraries`, `cache`, `versions`, `logs`, `crash-reports`, JARs, `plugins/update`, `session.lock` e as pastas-fonte copiadas para dentro de `network/servers/*`. As fontes dos plugins ficam no repositório (git), então este backup cobre os **dados**, não o código.

Cuidado: o backup contém `forwarding.secret` e hashes de senha do AuthMe. Guarde o destino em lugar privado.

## Rotação (nada cresce para sempre)

| Tipo | Quando (`-Tipo auto`) | Quantos ficam |
|---|---|---|
| diário | todo dia, exceto domingo e dia 1 | 7 |
| semanal | domingo | 4 |
| mensal | dia 1 | 3 |

- Depois de cada backup verificado, os mais antigos de cada tipo são apagados.
- Teto de espaço (`limiteGB`, padrão 80): ao passar, apaga o mais antigo, diário primeiro. O mais novo de cada tipo nunca é apagado.
- Se o backup falhar (tar corrompido, dump incompleto, pouco espaço livre), o resultado parcial é descartado e **nenhum backup antigo é apagado**.
- O script só apaga pastas com nome `AAAAMMDD-HHMMSS` dentro do destino configurado e se recusa a usar um destino dentro do repositório.
- Com os padrões, o total fica em no máximo 14 backups (7 + 4 + 3).

## Configurar (uma vez)

1. Em `network/backup.json`, ajuste `destino` (de preferência outro disco; padrão `E:\OrbitBackups`) e os limites.
2. Credenciais do PostgreSQL: o backup usa o usuário `orbit_backup` (só leitura) e lê a senha do arquivo `%APPDATA%\postgresql\pgpass.conf`, fora do repositório. Crie-o com uma linha:

   ```
   127.0.0.1:5432:orbit:orbit_backup:<senha do orbit_backup>
   ```

   Restrinja o arquivo ao seu usuário do Windows. Não copie a senha para documentação, commits ou chat. Os bancos salvos ficam em `postgres.bancos` no `backup.json`.
3. Teste: `.\network\backup.ps1 -Tipo diario` e depois `.\network\backup.ps1 -Status`.
4. Agende: `.\network\agendar-backup.ps1` (todo dia 04:30; use `-Hora 05:00` para outro horário).
5. Cópia fora da máquina (recomendado antes do lançamento): sincronize `destino` com um disco externo ou nuvem. Disco quebrado leva os backups junto se eles estiverem no mesmo disco.

## Limpar JARs antigos

Já existem muitos `.bak`/`.pre-*` em `backups/` e em `network/servers/*/plugins/` (cerca de 650 MB).

```
.\network\backup.ps1 -LimparJars          relatório (não apaga)
.\network\backup.ps1 -LimparJars -Apply   apaga
```

Regra: por plugin e pasta, ficam os 3 mais novos e tudo com menos de 14 dias (`jars` em `backup.json`). Também mantém as 5 pastas mais novas de `backups\jars\` criadas pelo `deploy.ps1`.

## Restaurar

1. Pare o backend (ou o Velocity).
2. Mova a pasta atual para um nome de segurança (não apague antes de confirmar).
3. Extraia: `tar.exe -xzf <destino>\<tipo>\<data>\smp.tar.gz -C network\servers\smp`.
4. PostgreSQL: `pg_restore -h 127.0.0.1 -U postgres -d orbit --clean --if-exists postgres-orbit.dump` (ou `-C -d postgres` para recriar o banco). Os usuários (`orbit`, `orbit_backup`) não entram no dump: se a máquina for nova, recrie-os antes.
5. Suba o backend e confira. Faça um teste de restauração completo ao menos uma vez antes do lançamento.

## Limitações

- A cópia é feita com o servidor ligado, sem `save-off`. O risco é um arquivo de região pegar um chunk no meio da gravação (raro, o Minecraft recupera). Para um backup totalmente consistente, rode de madrugada com pouca gente ou pare o backend antes.
- O log fica em `<destino>\backup.log` (mantém só as últimas 1000 linhas).
