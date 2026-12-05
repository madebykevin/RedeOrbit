# Orbit Bounty Hunt

Sistema de recompensas do Orbit SMP. Contribuições são debitadas e reservadas em transação SQLite. Um abate PvP válido paga a recompensa acumulada uma única vez.

## Comandos

- `/bounty`, `/recompensa` ou `/cacada`: menu de caçadas.
- `/bounty colocar <jogador> <Lumens>` (`add`): cria ou aumenta recompensa.
- `/bounty listar` (`list`, `top`): procurados por valor.
- `/bounty info <jogador>`: perfil da recompensa.
- `/bounty minha` (`me`): recompensa pela sua cabeça.
- `/bounty avistamentos` (`sightings`): pistas públicas recentes.
- `/bounty historico` (`history`): histórico de pagamentos/caçadas recebidas.
- `/bounty ajuda` (`help`): ajuda.
- Admin: /bounty admin pendentes|liberar|cancelar-revisao|cancelar|historico|status. Auditoria: /bounty admin historico [24h|7d|30d] [patrocinador=Nick] [alvo=Nick] (aliases history/audit e sponsor=/target=).

Contribuição aceita alvo offline se a conta já existe na economia SMP. Alvo online precisa estar jogando normalmente no SMP. Contribuição é confirmada depois de validar os limites e reservar o saldo.

## Persistência e proteção financeira

- Recompensas acumulam contribuições; os valores permanecem em custódia SQLite.
- Claims e pagamentos têm identificadores únicos e proteção contra resgate duplicado.
- Cancelamento administrativo reembolsa os financiadores originais.
- Cooldown de mortes é por par canônico, sem permitir alternar o vencedor.
- Mortes de membros do mesmo clã podem ser retidas para análise.
- Nenhuma regra usa IP como sinal de fraude.
- Alvos offline permanecem procurados e conservam a recompensa.

Valores `*-cents` usam 100 centavos por Lumen. Configuração é carregada ao iniciar o OrbitSMP em `plugins/OrbitSMP/bounty/config.yml`.

## Abate elegível

Requer conta autenticada no SMP, Survival, atacante e alvo no mesmo mundo, PvP habilitado e dano real dentro do tempo de combat-tag. Admin Mode, vanish, Creative, suicídio, morte administrativa, regiões com `pvp deny`, mundo com PvP desligado e margem de spawn não geram pagamento. WorldGuard ausente bloqueia a validação por padrão.
Regiões com pvp deny, margem do spawn e IDs informados em protection.safe-regions.<mundo> bloqueiam pagamento e publicação de avistamentos. As pistas atrasadas são validadas novamente na região original antes de sair.

Pagamento suspeito fica em revisão e mantém os fundos reservados até um admin liberar ou reembolsar.

## Avistamentos

- Rumores ocasionais usam posição real amostrada de procurado online.
- Avistamento de testemunha usa movimento real do procurado perto de jogador elegível, raio, chance e cooldown configuráveis.
- Pistas registram dimensão correta, arredondam coordenadas, atrasam publicação e expiram.
- Spawn e regiões sem PvP são excluídos; pistas não são GPS em tempo real.
- O alvo recebe aviso quando uma pista é divulgada.
- Não são carregados chunks para localizar procurados.

Configurações principais: sightings.worlds.*, player-sightings, witness-radius-blocks, player-target-cooldown-minutes, player-chance, require-line-of-sight, value-chance-tiers-cents, village-sightings e village-cache-minutes, rounding-blocks, delay-seconds e expiry-minutes.

## Integração e permissões

Menus são registrados pelo CustomMenus quando disponível; sem ele, comandos continuam acessíveis. Jogadores usam comandos públicos sem permissão VIP. Administração exige `orbitsmp.admin.bounty`; OrbitAdmin concede essa permissão aos grupos administrativos configurados.

O módulo registra somente a economia SMP e não altera sistemas de RandomKits, Creative, Lobby, kits, inventários ou regras de PvP.

## Limitações conhecidas

- A contribuição pelo menu usa entrada do CustomMenus e tela de resumo com alvo, valor, total atual e novo total; a confirmação revalida condições e recalcula antes do débito. O comando continua disponível como atalho direto.
- Lista/ranking: paginação de 28 alvos, busca por nick, ordenação por maior recompensa/mais recentes/mais antigas e última pista aproximada no perfil.
- Menu principal inclui tela de regras; procurados exibem opções de ordenação e perfis incluem a última pista válida enquanto ela estiver ativa.
- Avistamento temático de vila usa busca de estrutura existente com cache; a busca não força geração de chunks.
- Anúncios agrupam contribuições por alvo; chat, actionbar, título, sons, intervalo e marcos por valor são configuráveis em announcements.
- A auditoria administrativa permite filtrar registros por período, patrocinador/ator e alvo.
- Teste automatizado cobre custódia e fluxo de economia, mas não substitui teste manual no servidor de jogo.

## Instalação

JAR compilado em `orbit-smp/build/OrbitSMP-0.1.0.jar`. Substituir o plugin e reiniciar o servidor para carregar o módulo e criar as tabelas; não use `/reload`.


## Configuracao de anuncios e auditoria

Os marcos em announcements.milestones-cents usam centavos (1.000.000 = 10.000 Lumens). Placeholders: {target}, {total}, {milestone}. A auditoria le contribuicoes, claims e acoes administrativas da mesma base SQLite, sem movimentar saldo. Exemplo: /bounty admin historico 7d patrocinador=Alex alvo=Steve.

## Níveis de procurado e avistamentos

Os níveis são calculados do total ativo da recompensa, sem gravar cargo separado: Procurado (100 Lumens), Caçado (5.000), Alvo Prioritário (25.000) e Inimigo Público (100.000). Nomes, limites, cores, textos e intervalos ficam em `bounty/config.yml`; o último nível não tem teto. Reembolso e encerramento removem a classificação conforme o saldo ativo.

Avistamentos usam intervalo aleatório próprio do nível, atraso padrão de 60 segundos e modo de coordenadas `APPROXIMATE` com arredondamento padrão de 100 blocos. `EXACT` e `REGIONAL` também são aceitos. Há limite global de anúncios, cooldown, retenção do histórico e suspensão individual. Os horários do limite global e a última pista publicada são preservados entre reinicializações; eventos que ainda aguardavam o atraso não são publicados após restart.

Comandos administrativos (permissão `orbitsmp.admin.bounty`):

- `/bounty admin niveis`
- `/bounty admin nivel <wanted|hunted|priority|public-enemy> <limite|nome|cor|intervalo> ...`
- Exemplo: `/bounty admin nivel hunted limite 6000`
- Exemplo: `/bounty admin nivel priority cor #EF5350`
- Exemplo: `/bounty admin nivel wanted intervalo 18 25`
- `/bounty admin avistamentos <jogador>` e `/bounty admin diagnostico [jogador]`
- `/bounty admin suspender <jogador> <on|off>`; `on` pausa pistas para esse alvo.
- `/bounty admin avistamentos-on|avistamentos-off|recarregar`

As alterações de limite são validadas antes de salvar. Limites precisam continuar crescentes; cores precisam ser HEX `#RRGGBB`; intervalos devem ser positivos e ordenados. O comando `/bounty` agora normaliza caracteres portugueses corrompidos antes do MiniMessage para impedir que `§a` acidental seja interpretado como formatação legada.
