# OrbitSMP

Implementação progressiva do modo SMP, modular e integrada com OrbitAdmin, AuthMe, LuckPerms, WorldGuard e NetworkGuard.

## Sistemas atuais

- Economia por UUID AuthMe, SQLite assíncrono, valores em centavos, pagamentos transacionais e histórico. API `EconomyService` via Bukkit ServicesManager.
- Economia: `/money` (`/dinheiro`), `/balance` (`/saldo`), `/pay` (`/pagar`), `/baltop` (`/ricos`) e `/smp economy ...` para administração.
- Teleportes: `/spawn` (`/inicio`), `/setspawn`, `/setrtp` (`/rtpcentro`), `/sethome`, `/home`, `/homes`, `/delhome`, `/rtp`, `/tpa`, `/tpahere`, `/tpaccept`, `/tpdeny`, `/tpacancel` e `/tpauto`. `/setspawn` grava o mundo e a posição atuais; `/setrtp` grava centro de RTP separado por mundo. Combat-tag bloqueia teleporte; destinos respeitam segurança e WorldGuard.
- Mercado: `/shop` (`/loja`), `/market` (`/mercado`), `/buy` (`/comprar`), `/sell hand|all` (`/vender mao|tudo`), `/market claim`. Catálogo em `market.yml`; `/smp market reload` e `/smp market stock <produto> <-1|quantidade>` administram produtos e estoque.
- Leilões: `/ah` (`/leilao`), `/ah sell <preço>`, `/ah listings [busca]`, `/ah mine`, `/ah cancel <id>`, `/ah claim`. Anúncios de preço fixo; compra concorrente só conclui uma vez; itens comprados, cancelados ou vencidos vão à caixa persistente.
- Clãs: `/clan` (`/cla`, `/clã`), `create`, `invite`, `join`, `deny`, `leave`, `kick`, `role`, `transfer`, `disband`, `info`, `desc`, `tag`, `chat`, `top`, `sethome`, `home`, `delhome`, `bank`, `deposit`, `withdraw`, `ally`, `enemy`, `allies` e `enemies`, com subcomandos em português.
- Relações entre clãs: `/cla alianca <clã>` envia pedido de 5 minutos; aceite/recusa por `/cla alianca aceitar|recusar <clã>`; `/cla alianca cancelar <clã>` cancela pedido enviado; `/cla aliados` lista alianças e pedidos; `/cla rival <clã>` define rival; `/cla rival remover <clã>` encerra rivalidade; `/cla inimigos` lista rivais. Só líder e vice podem alterar relações.
- Dano entre membros do mesmo clã e entre clãs aliados é bloqueado por padrão. Configuração `clans.friendly-fire` e `clans.allies-friendly-fire` controla cada caso; relações de combate usam cache assíncrono atualizado periodicamente.
- Regras por mundo: `/smp mundo <mundo> <pvp|rtp|homes|market|kits|explosoes|construcao> <on|off>` e `/smp mundo listar`. `smp_spawn` é reconhecido como mundo SMP, com PvP e explosões desligados inicialmente; `/rtp` nele envia ao mundo de destino configurado. Não intercepta lobby nem outros modos.
- Hierarquia de clã: líder, vice-líder, oficial e membro. Convites expiram; a transferência de liderança exige aceite. Banco é transacional e deve estar zerado para dissolver o clã.
- Base compartilhada não protege contra invasões. O teleporte respeita combat-tag, segurança do destino e WorldGuard.
- Almas PvP: `/souls` (`/almas`) e `/soulstop` (`/topalmas`). Contabiliza abates, mortes, sequência atual/melhor e almas. Morte ambiental não concede almas; cooldown por dupla impede farming alternando vencedores. Admin Mode ativo fica fora das estatísticas PvP.
- Rankings: `/top` e `/ranking` aceitam `almas`, `dinheiro`, `clãs`, `almas-clãs`, `sequência` e `tempo`, com paginação; consultas persistentes usam as estatísticas reais. Tempo é contado nos mundos SMP por UUID autenticado e sessões interrompidas são recuperadas na próxima inicialização.
- Menu SMP: integração opcional com CustomMenus cria `orbit_smp_home` com atalhos para mercado, leilão, clãs, kits, perfil, rankings, casas e diária. `/smpmenu` ou `/menusmp` abre o menu no SMP.
- Kits persistentes: `/kits`, `/kit <nome>`, `/kit preview <nome>` e `/kit claim`. Kits podem ser criados/editados por `/smp kit create|edit <nome>` com inventário preparado; permissão e cooldown são configuráveis por kit. Entrega usa pedidos persistentes, protege itens ainda não entregues quando inventário enche e recupera pedidos ao autenticar.
- Administração de kits: `/smp kit permission <nome> <permissão>`, `/smp kit cooldown <nome> <tempo>`, `/smp kit delete <nome>` e `/smp kit reload`. Arquivo `kits.yml` guarda conteúdo, ícone, nome, descrição, permissão e espera.
- Trocas diretas: `/trade <jogador>` (`/trocar`), `/trade accept|deny|cancel` e `/trade money <valor>`. Menu compartilhado permite ofertar pilhas, toda alteração zera confirmações, ambos confirmam, moedas liquidam atomicamente e itens chegam pela caixa persistente (`/ah claim`). Bloqueia itens com dados de plugins, dano, combate e Admin Mode; desconexão/fechamento cancela e devolve ofertas aos espaços de origem.
- Recompensa diária: `/daily` (`/diario`, `/rewards`, `/recompensas`) resgata moedas e itens com cooldown persistente por UUID. `daily.yml` define intervalo, limite, itens e valores por permissão/prioridade; itens entram na caixa persistente. `/smp daily reload` recarrega configuração.
- Scoreboard SMP integrada ao TAB: seção `smp` em `plugins/TAB/config.yml`, selecionada pelo modo configurado no OrbitAdmin. Placeholders `%orbitsmp_balance%`, `%orbitsmp_souls%`, `%orbitsmp_kills%`, `%orbitsmp_deaths%`, `%orbitsmp_streak%`, `%orbitsmp_clan%` e `%orbitsmp_online%` usam cache e consultas assíncronas; `/scoreboard toggle` continua respeitando a ocultação por mundo existente.

## Configuração e dados

- `config.yml`: mundos, moeda, limites, taxa/duração dos leilões, regras de almas, relações e regras de mundo.
- `teleport.yml`: spawn, RTP, TPA, combate, cooldowns e casas.
- `market.yml`: categorias, materiais, descrições, preços, permissões e estoque inicial.
- `kits.yml`: kits e suas permissões/cooldowns.
- `trade` em `config.yml`: ativação, duração dos convites, exigência de mesmo mundo e bloqueios de combate/Admin Mode.
- `daily.yml`: cooldown, teto de moedas e faixas de recompensa por permissão.
- `economy.db`: contas, transações, estoque, pedidos, anúncios, caixa, clãs, bancos e estatísticas PvP. Almas ficam em tabela separada do dinheiro.
- `teleports.db`: casas e preferências. Faça backup dos bancos com servidor desligado.

## Build e provas

- `build.ps1` compila para a API Paper local e inclui SQLite JDBC.
- `test.ps1` verifica identidade, economia, concorrência, persistência, estoque, leilões, clãs, banco, almas e teletransportes.
- RTP leva jogadores do mundo de entrada configurado ao mundo `rtp-target-world`, usando o centro salvo por `/setrtp` (ou o spawn nativo do mundo), com raio configurável; padrão 5.000–50.000 blocos. O world border continua respeitado e RTP segue habilitado só em mundos permitidos.
- Proteção territorial de spawn permanece configurável pelo WorldGuard. Marque uma região protegida com as flags adequadas para preservar a semi-anarquia fora dela.
- Validação manual de PvP, cliques do menu e experiência dos jogadores ainda depende do teste dentro do servidor.
- Limite de estoque por mundo para kits ainda não implementado; a disponibilidade geral de kits pode ser alternada por mundo.
