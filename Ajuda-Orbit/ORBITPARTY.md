# Orbit Party (Party global da rede)

Uma única Party por jogador (UUID) em toda a rede, com até 4 integrantes contando o líder. A Party nunca é dividida por servidor ou modo: trocar de servidor não remove ninguém.

## Arquitetura

| Parte | Pasta | Papel |
|---|---|---|
| Comum | `orbit-party/common` | `Protocol`: contrato de mensagens no canal `orbit:party`. |
| Velocity | `orbit-party/velocity` | **Fonte da verdade**: Parties, convites, líder, chat, seguir, reunir, filas, persistência (`plugins/orbitparty/parties.json`). |
| Paper | `orbit-party/paper` | Só ações locais: comandos que encaminham ao proxy, diálogos (DialogEngine), teleporte com validação, entrada na fila, placeholders do HUD. |
| Testes | `orbit-party/test` | Testes do núcleo (39 verificações). |

Compilar: `.\orbit-party\build.ps1` (roda o validador de texto, compila, testa e gera `OrbitParty-Velocity-1.0.0.jar` e `OrbitParty-1.0.0.jar` em `orbit-party/build`). O JAR do Paper vai para `network/dist` e segue o fluxo do `deploy.ps1`; o JAR do Velocity vai para `velocity/plugins`. Reinicie o Velocity e os backends alterados.

## Comandos

Todos funcionam em português e inglês. `/party` tem os aliases `/grupo`, `/parties` e `/orbitparty`; `/pc` tem `/partychat`, `/pchat`, `/chatgrupo` e `/gc`.

| Português | Inglês | O que faz |
|---|---|---|
| `/party`, `/grupo` | `panel` | Abre o painel (diálogo; texto em clientes abaixo do 1.21.6). |
| `criar` | `create` | Cria a Party. |
| `convidar <jogador>` | `invite` | Convida (60s). Se o jogador não tem Party, ela é criada. |
| `aceitar` / `recusar [jogador]` | `accept` / `decline` | Responde convites. Aceitar não teleporta. |
| `sair` | `leave` | Sai; se for o líder, a liderança passa para o integrante mais antigo. |
| `expulsar <jogador>` | `kick` | Só o líder. O líder não pode ser expulso. |
| `lider <jogador>` | `leader` | Passa a liderança. |
| `membros` | `members` | Lista os integrantes. |
| `tp <jogador>` | `teleport` | Pede teleporte até o integrante (ele precisa aceitar). |
| `seguir <jogador>` | `follow` | Vai ao servidor do integrante (nunca teleporta sozinho). |
| `reunir [servidor]` | `gather` | Pede que todos se juntem; cada um aceita ou recusa. |
| `fila <modo> <fila>` | `queue` | Entra em uma fila com a Party (`bridge 1v1`, `bridge 2v2`). |
| `chat <mensagem>`, `/pc` | `chat` | Chat da Party em toda a rede. |
| `hud [on\|off\|compacto]` | `hud` | Preferência do HUD. |
| `dissolver` | `disband` | Só o líder. |
| `admin stats\|info\|inspect\|dissolve\|reload` | idem | Somente `orbitparty.admin`. Também existe `partyadmin` no console do Velocity. |

## Permissões (LuckPerms)

- `orbitparty.use`: usar a Party (padrão: liberado).
- `orbitparty.admin`: administração e ver jogadores invisíveis na lista (padrão: operador).

## Convites e liderança

- Convite expira em 60s, com intervalo de 5s entre convites do mesmo jogador.
- Integrantes podem convidar e iniciar filas; só o líder expulsa, dissolve e passa a liderança.
- Desconexão curta (300s) não dissolve a Party; o jogador volta como integrante.

## Filas e Bridge

A Party usa a fila real do `OrbitMatchmaking` (`joinGroup`), sem fila paralela:

- Grupo de até metade da partida (ex.: dupla no 2v2) entra **no mesmo time**.
- Grupo que preenche a partida inteira (ex.: dupla no 1v1, quarteto no 2v2) joga uma **partida privada casual**, sem recompensas (`OrbitTheBridge.joinGroupQueue`).
- **Sem comando extra:** `/bridge fila 1v1|2v2` (e `/bridge solo|duo`) já leva a Party junto, sem confirmação. Se o modo não comporta todos, integrantes sorteados vão com quem pediu (1v1 leva 1 companheiro; 2v2 leva 1 no mesmo time ou 3 em partida privada; Party de 3 no 2v2 vira 2). Sem companheiros disponíveis, é a fila normal.
- Quem não confirma ou não chega a tempo fica de fora, sem sair da Party.

## HUD

O módulo Paper publica placeholders para o TAB ou scoreboards: `%orbitparty_in_party%`, `_size`, `_max`, `_leader`, `_is_leader`, `_hud_title`, `_hud_line_1` a `_hud_line_4`, `_member_1` a `_member_4` e `_member_N_server`. Os textos de HUD usam códigos `&` (formato do TAB). O HUD **não** altera scoreboards existentes: ele só aparece onde o TAB/menus usarem os placeholders.

## Configuração

Global (Velocity): `plugins/orbitparty/config.properties` (`maximum-members`, `invite.expiration-seconds`, `invite.cooldown-seconds`, `offline.grace-seconds`, `chat.*`, `teleport.*`, `gather.*`, `queue.*`, `hud.default`). Local (cada Paper): `plugins/OrbitParty/config.yml` (tempo de espera e combate do teleporte, mundos e regiões bloqueados, plugin que recebe a fila de cada modo).
