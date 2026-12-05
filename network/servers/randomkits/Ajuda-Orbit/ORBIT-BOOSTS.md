# Orbit SMP: boosts e eventos

## O que está implementado

- Calendário persistente em `plugins/OrbitSMP/events.db`, com dois horários diários, fuso configurável e modo `SMART`, `FIXED` ou `MANUAL`.
- Coleta de população elegível a cada cinco minutos. A previsão usa amostras reais por dia da semana e janela; sem histórico mínimo, mantém 16:00 e 20:30.
- Quinze modelos de evento, rotação por pesos, durações e percentuais no `config.yml`, avisos de início/fim e histórico.
- Boosts `PLAYER`, `CLAN` e `GLOBAL`, com um efeito ativo por escopo/dono, teto percentual, persistência, pausa do relógio pessoal fora do SMP e tempo real para clã/global.
- Tokens de boost assinados com PDC, entregues pela staff e consumidos só depois de ativação válida. Boost de clã exige líder ou vice-líder.
- Efeitos ligados: XP vanilla, bônus controlado de recompensas de missões em Lumens, chance extra em mineração/colheitas/pesca, e desconto na taxa de compra do leilão.
- Metas comunitárias de criaturas, plantações, minérios, pesca e exploração. Participação mínima e recompensa Lumens são configuráveis; fila persistente impede perda da entrega após reinício.
- Menus públicos/admin no CustomMenus quando o plugin/API está disponível; comandos seguem funcionais sem ele.
- Auditoria SQLite para criação/ativação/encerramento de boosts e ações administrativas de eventos.

## Comandos

Jogadores:

- `/eventos` — agenda; `/eventos atual`; `/eventos historico`.
- `/boosts` — menu de boosts; `/boosts ativos`, `/boosts meus`, `/boosts cla`.

Staff (permissão `orbitsmp.events.admin` ou `orbitsmp.boosts.admin`; jogadores precisam estar no SMP e em Admin Mode, console não):

- `/eventos admin` — painel CustomMenus.
- `/eventos admin listar` — IDs e efeitos.
- `/eventos admin iniciar <id> [minutos] confirmar`.
- `/eventos admin encerrar <id> confirmar`.
- `/eventos admin agendar <id> <dd/MM/aaaa> <HH:mm> confirmar`.
- `/eventos admin pausar <id>` e `/eventos admin retomar <id>`.
- `/eventos admin picos`, `/eventos admin configuracoes`.
- `/eventos admin automatico <smart|fixed|manual>` — afeta novas agendas; dias já gerados ficam persistidos.
- `/boosts admin ativar <global|individual|cla> <global|jogador-online> <efeito> <percentual> <minutos>`.
- `/boosts admin item <jogador-online> <individual|cla> <efeito> <percentual> <minutos>` — entrega estrela/token ativável com clique direito.
- `/boosts admin listar`; `/boosts admin parar <id> confirmar`.

Anfitriões (parceiros ou outros cargos autorizados com `orbitsmp.events.host`; precisam estar em mundo SMP, sem exigir Admin Mode):

- `/evento iniciar <id> [minutos] confirmar` — alias singular também funciona.
- `/eventos agendar <id> <dd/MM/aaaa> <HH:mm> confirmar`.
- `/eventos admin` continua reservado à administração completa e exige `orbitsmp.events.admin` mais Admin Mode.

Para liberar anfitriões pelo LuckPerms: `/lp group parceiro permission set orbitsmp.events.host true`. O mesmo nó pode ser dado a qualquer grupo/cargo. Admins mantêm controles completos pelo nó `orbitsmp.events.admin`.

Efeitos aceitos: `xp`, `lumens`, `minerios`, `colheitas`, `pesca`, `missao`, `mob`, `fornalha`, `taxa`.

## Configuração

Edite `plugins/OrbitSMP/config.yml`, seção `orbit-events`. Percentuais de efeitos são limitados por `effects.max-percent`; boosts manuais aceitam de 1 a 240 minutos. Eventos aceitam duração de 15 a 240 minutos. A agenda do dia é criada e salva; mudar fallback, peso ou duração não reescreve ocorrências já persistidas.

`Tempestade de Lumens` não multiplica transferências, mercado, leilão ou Bounty Hunt. Bônus Lumens atualmente se limita a recompensas de missões elegíveis. `Ethers` não recebe multiplicador. `Horizontes Infinitos` e metas comunitárias não concedem bônus financeiro automático.

## Verificação manual no servidor

1. Reinicie o SMP com o novo JAR e confirme no console que OrbitSMP carregou sem erro.
2. Teste `/eventos`, `/eventos atual`, `/eventos historico`, `/boosts` e `/boosts ativos` em mundo SMP.
3. Em Admin Mode, abra `/eventos admin`; inicie um modelo e confirme o cancelamento/início no menu.
4. Teste `item` individual e de clã, uso fora do SMP, mão principal, clã sem permissão, efeito duplicado e consumo somente após sucesso.
5. Confirme agenda SMART/FIXED/MANUAL, avisos, pausa de boost individual ao sair do SMP e persistência após reinício.
6. Observe eventos comunitários e leilão/missões em ambiente de teste antes de ajustar pesos, metas e recompensas.

## Limites que continuam explícitos

- A suite automatizada não simula Paper em execução, permissões LuckPerms, menus carregados nem os eventos de jogo reais; esses pontos exigem o checklist acima.
- O probe de economia atual falha na asserção pré-existente `vice pode convidar` em `EconomyStoreProbe.java:180`, fora deste módulo.
- A implementação é local a uma instância SMP; não há coordenação distribuída entre múltiplas instâncias Velocity.
- Configuração de avisos `actionbar`, `title` e `sound` ainda é apenas reservada; avisos atuais são chat.
- A gestão completa de todos os campos por GUI ainda não está pronta. Configuração avançada de eventos permanece no YAML; o painel permite iniciar eventos e comandos cobrem agenda/consulta.
