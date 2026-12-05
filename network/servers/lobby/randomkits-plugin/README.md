# RandomKits — Rede Orbit

Plugin Paper separado. Lê os vínculos de mundo/modo em `plugins/OrbitAdmin/lobby.yml`; não cria ou altera mundos.

## Primeira arena

1. Associe o mundo: `/mundo randomkits setarmodojogo randomkits`.
2. Selecione os cantos opostos da arena: `/randomkits pos1` e `/randomkits pos2`.
3. Crie a região: `/randomkits arena create principal`.
4. Vá ao ponto de entrada/queda, que pode ficar fora da região, e use `/randomkits arena setspawn principal`.
5. Ative o modo no seletor: `/modos set randomkits`. Ao entrar, jogador é enviado ao ponto salvo em `arena setspawn`.

## Comandos

- `/randomkits help`, `/randomkits status`, `/randomkits reload`
- `/randomkits kit preview`, `/randomkits power list`, `/randomkits power test <id>`

`/randomkits power test <id>` entrega poder na mão principal; não ativa sozinho. Clique direito dentro da arena para testar. Cada poder mostra no item o efeito e como ativar.
- `/randomkits arena info <arena>`
- `/randomkits arena reset <arena>`, `resettime <arena>`, `setreset <arena> <segundos>`
- `/randomkits arena resetpause <arena>`, `resetresume <arena>`
- `/randomkits arena snapshot <arena> confirmar` aceita estado atual como novo original.
- `/randomkits arena delete <arena> confirmar` apaga somente configuração e journal, nunca mundo.

`randomkits.admin` protege comandos administrativos. Dono/Admin com permissões wildcard LuckPerms já podem usá-los.

Ao entrar no modo pelo seletor, jogador é enviado ao ponto salvo e recebe kit imediatamente, em Sobrevivência. Entrada e respawn podem ficar fora da região. Dano fica desativado fora da região; dentro, combate e dano normal ficam ativos. Se jogador cruzar para arena caindo, queda fica protegida até aterrissar (máximo 15 s). Criaturas não nascem dentro da região. Mundo da arena usa dificuldade `NORMAL` e PvP ligado; ajuste `world-difficulty` e `world-pvp` em `config.yml` se quiser. Anti-camping só conta quando há ao menos dois jogadores ativos na mesma arena.

Saída da arena para `/spawn` ou `/lobby` só é permitida após 20 segundos sem dano PvP. `/spawn` leva ao spawn do mundo atual; `/lobby` leva ao lobby central.

## Persistência e reset

Cada primeira alteração em bloco da arena é registrada no journal antes do rollback. O mapa restaura somente posições alteradas, preservando `BlockData`; alterações administrativas feitas por jogador com `randomkits.admin` viram baseline e não entram no journal. Blocos de dados especiais e inventários ficam protegidos contra quebra, abertura e explosão. Reset reinicia após 10 minutos; o horário previsto persiste durante reinício. Se desligar durante limpeza, journal recupera rollback no próximo início. Processa até 150 blocos/tick.

O reset não restaura conteúdo de bloco de dados especiais editado por outros plugins ou alterações externas ao journal. Evite usar inventários/blocos com dados especiais como parte jogável da arena.

## Geração e equilíbrio dos kits

`kits.yml` define `kit.min-items` (mínimo efetivo 5), `kit.max-items` (limitado a sete espaços da hotbar) e `kit.power-budget` (padrão 38). Armadura, poder, itens e encantamentos consomem esse orçamento; itens inválidos ou caros demais podem deixar um espaço vazio. O custo de poder pode ser definido individualmente por `powers.<id>.cost`; sem esse valor, usa a raridade (`comum` 4, `incomum` 6, `raro` 8, `épico` 10). Ajuste o orçamento e os materiais em `kits.yml`/`powers.yml` e use `/randomkits reload`.

Hotbar segue ordem fixa: slot 1 arma principal; 2 arma/ferramenta; 3 blocos; 4 utilitário; 5 minipoder; 6 utilitário/consumível; 7 complemento aleatório. Slots 8 e 9 ficam vazios. Mínimo efetivo é cinco itens para manter poder no slot 5.

## Arquivos gerados

`plugins/RandomKits/config.yml`, `kits.yml`, `powers.yml`, `arenas.yml` e `journal-<arena>.txt`.
