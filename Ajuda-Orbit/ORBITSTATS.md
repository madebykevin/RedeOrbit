# OrbitStats

Estatísticas globais da Rede Orbit, no MariaDB compartilhado: **abates**, **tempo jogado** e **vitórias de minigames**. Todo backend soma no mesmo banco. No lobby, nove NPCs do FancyNpcs mostram o pódio (top 3 de cada ranking) com a skin e o nome de cada jogador.

## Configuração (uma vez só)

1. Copie `network/orbit-stats.exemplo.yml` para `network/orbit-stats.yml`.
2. Preencha `database.user` e `database.password`. O arquivo `network/orbit-stats.yml` está no `.gitignore`: não copie a senha para documentação, commits ou mensagens.
3. O banco (`name:` em `orbit-stats.yml`) e as tabelas são criados sozinhos quando o usuário tem permissão. Se o usuário não puder criar bancos (caso do usuário `luckperms`), aponte `name:` para um banco que ele já use, como `luckperms`: as tabelas `orbit_*` não conflitam com as do LuckPerms.
4. Reinicie os backends (o JAR chega por `network/deploy.ps1`).

Todos os servidores leem o mesmo arquivo (`../../orbit-stats.yml` a partir da pasta de cada servidor).

## O que é contado

| Ranking | Como conta |
|---|---|
| Abates | Jogador que mata outro jogador, em qualquer servidor. |
| Tempo jogado | Tempo conectado em qualquer servidor da rede. |
| Vitórias | Vitórias de minigames. O The Bridge já envia (partida normal; a casual privada não conta). Minigame novo chama `recordMinigameWin(UUID, String)` do plugin `OrbitStats`. |

Na primeira inicialização de cada servidor, o plugin importa uma vez o histórico local: abates do `OrbitAdmin/mode-stats.yml` e tempo jogado das estatísticas do Minecraft do mundo principal. O arquivo `plugins/OrbitStats/importado.flag` marca que já foi feito.

## Pódio no lobby

NPCs usados (o nome do NPC no FancyNpcs): `NPC_TopAbates_1..3`, `NPC_TopTempo_1..3`, `NPC_TopVitorias_1..3`. O plugin troca skin e nome a cada 30 segundos, quando algo muda:

- `#1 Crownlez - 10k abates`
- `#1 Crownlez - 100 Vitórias`
- `#1 Crownlez - +100Hrs`
- Posição vazia: `#1 Sem posição`, com a skin `MHF_Question`.

Cores: 1º dourado, 2º cinza, 3º bronze.

## Comandos

`/orbitstats` (aliases `/estatisticas`, `/ostats`, `/rankglobal`, `/stats-orbit`), permissão `orbitstats.admin`:

- `status`: mostra se o banco está conectado e o último erro.
- `top <kills|playtime|wins>` (`ranking`): mostra o top 10 no chat.
- `importar` (`import`): roda a importação do histórico deste servidor.
- `atualizar` (`refresh`): atualiza o ranking e o pódio na hora.

## Placeholders (PlaceholderAPI)

`%orbitstats_top_<kills|playtime|wins>_<name|value|label>_<1..10>%`. `label` devolve o texto pronto em MiniMessage, como `#1 Crownlez - 10k abates`.

## Perfil e amigos

Tudo vem do MariaDB compartilhado, então o perfil de qualquer jogador abre em qualquer servidor.

Tabelas: `orbit_player_stats` (abates, mortes, tempo, vitórias e derrotas de minigames, primeiro acesso, último acesso, servidor online e cargo), `orbit_mode_stats` (os mesmos números por modalidade: smp, creative, randomkits, bridge, lobby), `orbit_friends` e `orbit_friend_requests`.

Quem está online: cada servidor grava um batimento a cada ciclo de gravação (`flush-seconds`). Passou de 150 s sem batimento, o jogador aparece como offline. Ao ligar, o servidor limpa as marcas de online dele.

Dados antigos: na primeira inicialização depois da atualização, cada servidor importa uma vez (`importado-perfil.flag`) mortes, tempo, abates da modalidade e a data do primeiro acesso. A gravação da modalidade é idempotente. As mortes são somadas no total uma vez por servidor.

Comandos (português e inglês):
- `/perfil [jogador]` (`/profile`): abre o perfil. Sem nome, abre o seu.
- `/amigos` (`/friends`): lista de amigos, pedidos recebidos e jogadores online para adicionar.
- `/amigo` (`/friend`): `add`, `remover`, `aceitar`, `negar`, `lista`, `ver`. Se o outro já pediu amizade, `add` aceita o pedido.
- Convidar para a Party usa o `/party convidar` do OrbitParty.

Telas: draws `orbit:perfil`, `orbit:amigos`, `orbit:pedidos` e `orbit:adicionar` (as abas da tela de amigos são draws separados, trocados por `/amigo aba <amigos|pedidos|adicionar>`; o Voltar do perfil restaura a aba e as páginas) (fonte em `orbit-stats/resources/drawn`, copiados para `drawn/orbit/` de cada servidor), CustomMenus `perfil` e `amigos` para clientes sem diálogos (`orbit-stats/resources/custommenus`) e, sem ambos, um resumo no chat. Depois de copiar os draws, rode `/de reload` e `/textura`.

Placeholders `%orbitprofile_*%` (sobre a tela aberta pelo jogador): `name`, `rank`, `status`, `since`, `playtime`, `kills`, `deaths`, `kd`, `wins`, `losses`, `mode_<modo>_<kills|deaths|wins|losses|time|kd|line>`, `friend_N`, `friend_N_status`, `friend_count`, `req_N`, `online_N`, `online_N_server` e as condições `online`, `offline`, `own`, `other`, `can_add`, `can_remove`, `can_accept`, `req_sent`, `can_party` (valem 1 ou vazio).

Opções em `orbit-stats.yml`: `friends.max` (limite de amigos, padrão 100) e `mode` (nome da modalidade do servidor; padrão: nome da pasta do servidor).
