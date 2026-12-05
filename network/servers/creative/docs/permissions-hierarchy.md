# Hierarquia de cargos e permissões Orbit

Este documento registra a política implementada em `OrbitAdmin` e os limites que ainda dependem da integração com outros plugins. A autoridade vem dos grupos herdados no LuckPerms, nunca de prefixo, peso, nickname ou OP.

## Ordem e herança

| Nível | Grupo LuckPerms | Peso de autoridade | Herda `default` | Gestão de cargos |
|---|---|---:|---|---|
| 1 | `dono` | 100 | Sim | Todos abaixo; conta Crownlez protegida contra alteração por outros |
| 2 | `gerente` | 80 | Sim | Admin, Moderador, Suporte, Parceiro e VIP; não concede Gerente/Dono |
| 3 | `admin` | 60 | Sim | Nenhuma |
| 4 | `mod` | 40 | Sim | Nenhuma |
| 5 | `suporte` | 20 | Sim | Nenhuma |
| — | `parceiro` | 0 | Mantém heranças existentes | Nenhuma autoridade |
| — | `eclipse`, `astral`, `quasar`, `oblivion` | 0 | Mantêm heranças existentes | Benefícios VIP independentes do cargo staff |
| — | `default` | 0 | Base pública | Acesso normal de jogador |

Uma promoção staff substitui apenas o grupo staff anterior. Grupos VIP e Parceiro são preservados. A migração mantém prefixos e pesos LuckPerms existentes e remove grants administrativos genéricos dos grupos staff.

## Permissões OrbitAdmin

Todos os staffs herdam as permissões públicas de `default`. Os nós abaixo são concessões explícitas de `orbitadmin`:

| Cargo | Nós explícitos |
|---|---|
| Suporte | `open`, `warn`, `mute` |
| Moderador | Suporte + `kick`, `tempban`, `teleport`, `vanish` |
| Admin | Moderador + `ban`, `unban`, `fly`, `gamemode`, `stats.reset` |
| Gerente | Admin + `staff.manage`, `partner.manage`, `vip.manage`, `worldrules`, `give`, `heal`, `repair`, `enchant`, `inventory` |
| Dono | Gerente + `override`, `reload`, `orbies.manage` |

Gerente e Dono também recebem `orbitlobby.manage`, `orbitdisplay.manage`, `orbitcreative.admin` e `custommenus.edit`. Admin, Gerente e Dono recebem `networkguard.alerts`. Somente Dono recebe os nós administrativos explícitos de SMP, NetworkGuard, CustomMenus e bypass de WorldEdit que o projeto já declara.

Os grupos staff não recebem `*`, `plugin.*`, `minecraft.command.*`, `worldguard.*` ou `worldedit.*`. Permissões públicas e benefícios VIP vêm das heranças existentes; nenhum wildcard é concedido para corrigir acesso de jogador.

## Moderação

| Ação | Suporte | Moderador | Admin | Gerente/Dono |
|---|---|---|---|---|
| Advertir jogador online | Sim | Sim | Sim | Sim |
| Silenciar jogador online | Até 30 min | Até 24 h | Até 30 dias | Até 30 dias |
| Kick de jogador comum | Não | Sim | Sim | Sim |
| Ban temporário de jogador comum | Não | Até 7 dias | Até 7 dias | Até 7 dias |
| Ban permanente de jogador comum | Não | Não | Sim | Sim |
| Punir staff | Não | Não | Apenas cargo abaixo | Apenas cargo abaixo |
| Punir OP/protegido | Não | Não | Apenas se abaixo | Apenas se abaixo |

O alvo deve estar online para `kick`, `ban`, `tempban`, `warn`, `mute` e `unmute`; nomes offline ou UUIDs desconhecidos falham fechados. Motivo é obrigatório para punições. Ações críticas pelo painel pedem confirmação e motivo. O painel verifica novamente a hierarquia ao confirmar.

Comandos implementados: `/warn` (`/advertir`, `/aviso`), `/mute` (`/silenciar`, `/mutar`) e `/unmute` (`/dessilenciar`). Duração aceita `m`, `h` ou `d`, por exemplo `/mute jogador 15m spam`. As durações máximas ficam em `plugins/OrbitAdmin/moderacao.yml`.

## Gestão de equipe

`/staff cargo <jogador> <cargo|remover>`, `/staff parceiro <jogador> <on|off>` e `/staff vip <jogador> <vip|remover>` são restritos a `orbitadmin.staff.manage`, `orbitadmin.partner.manage` e `orbitadmin.vip.manage`. Somente Gerente e Dono recebem esses nós. O comando evita autoalteração, protege a conta proprietária, consulta o usuário pelo LuckPerms e grava a mudança e o executor em `plugins/OrbitAdmin/historico.log`.

## Admin Mode e dados

Admin Mode usa um contexto de negação apenas para nós administrativos Orbit e bypasses identificados. Ao desligar, o jogador mantém heranças `default`, VIP e Parceiro. A hierarquia não altera inventários, propriedades de terrenos ou grupos de benefício.

Advertências e silêncios ficam em `plugins/OrbitAdmin/moderacao.yml`; a trilha administrativa fica em `plugins/OrbitAdmin/historico.log`. O chat consulta mutes em memória para evitar acesso concorrente ao YAML no evento assíncrono.

## Integrações e validação pendente

- LuckPerms é integrado pela API para criar/atualizar grupos e pela consulta de grupos herdados para autoridade.
- O sistema de cargos não executa comandos LP genéricos para conceder `*`. OP é removido de jogadores que não sejam a conta proprietária.
- CustomMenus ainda não chama o serviço de autorização/auditoria de cargos; o comando `/staff` é o fluxo funcional disponível.
- NetworkGuard tem o grant de alertas e acesso administrativo explícito, mas ações clicáveis de punição/freeze e seus limites precisam chamar a mesma política antes de serem consideradas integradas.
- Não há proxy Velocity configurado neste servidor. A hierarquia e a moderação operam no Paper atual; compartilhamento de punições entre múltiplos servidores não está validado.
- As permissões internas de SMP, Creative, RandomKits e plugins externos não foram todas enumeradas em runtime. Suas permissões públicas e VIP permanecem por herança; testar cada modo com contas reais continua necessário.
- Não foi executado teste de runtime nesta retomada: `.orbit-test` está sem `paper.jar` e sem plugins de teste. O build de produção compilou com sucesso. Não consultar nem alterar o H2 do LuckPerms enquanto o servidor real estiver em execução.
