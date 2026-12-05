# OrbitAdmin

Plugin local da Rede Orbit, compilado para o Paper 26.3 / Java 25 presente neste servidor.

## Anúncios de promoção (v1.4)

Quando um usuário ganha um cargo global superior pelo LuckPerms, todos os jogadores online recebem um título: nick grande na cor do cargo e subtítulo `se tornou [tag]`, usando a textura do resource pack. Também toca `ENTITY_ENDER_DRAGON_GROWL` para cada jogador, na própria localização. O pack das tags precisa estar ativo para renderizar os símbolos.

Exemplo: `/lp user NICK parent set eclipse`. Também acompanha alterações feitas pelo editor/API do LuckPerms neste servidor. Não cria comandos de promoção sem permissão, nem concede permissões. A ordem é Eclipse < Astral < Quasar < Oblivion < Parceiro < Suporte < Mod < Admin < Dono. A referência Mod está preparada com texto `[Mod]` e cor ciano, mas o grupo e seus poderes não são criados por esta atualização.

Só anuncia uma subida do maior cargo global diretamente atribuído ao usuário. Cargo repetido, rebaixamento, mudança de prefixo/permissão, login e mudança de contexto/mundo não são promoções. Cargos herdados por alterações na árvore de grupos não são monitorados nesta versão. A remoção seguida de adição feita por `parent set` é agrupada por meio segundo para evitar anúncios duplicados. Promoções de usuários offline também podem ser anunciadas aos jogadores online quando o LuckPerms disponibiliza o nome.

Configuração: `plugins/OrbitAdmin/promocoes.yml`, criada ao iniciar o JAR atualizado. Contém ordem, cores, símbolos, tempo na tela e volume/tom do som. `/admin reload` aplica alterações futuras; `enabled: false` desativa. Quasar usa cinza-escuro no nick grande para manter leitura sobre o cenário; a tag mantém o fundo preto. Não altera os cargos, as tags do chat nem a estatística de abates.

Reinicie para carregar o novo código. A v1.4 passou 93 verificações em Paper isolado, incluindo eventos reais de adicionar/remover/limpar grupos no LuckPerms com usuário sintético: ECLIPSE e Admin anunciados, repetição e rebaixamento ignorados. Título, símbolo, cor e chamada do som foram verificados com destinatário simulado. Visual e áudio ainda precisam ser conferidos no cliente. Backup anterior: `backups/antes-promocoes/OrbitAdmin-1.0.0.jar`.

Referência da integração: https://github.com/LuckPerms/api-cookbook/blob/master/src/main/java/me/lucko/lpcookbook/listener/PlayerNodeChangeListener.java

## Entradas personalizadas (v1.3)

A mensagem padrão de entrada é substituída por uma frase aleatória. Usa exclusivamente a estatística real `Statistic.PLAYER_KILLS` do Minecraft, sem contar criaturas ou inventar títulos de ranking. Até 99 abates: chegada normal; a partir de 100: combatente; 500: veterano; 1.000: lenda. É usada somente a maior faixa atingida. Por enquanto a contagem é global deste servidor, não separada por modo.

Exemplo para lenda (1.000+): “NICK entrou. Isso é um bom sinal ou uma previsão do fim?”

Configuração: `plugins/OrbitAdmin/entradas.yml`, criada na primeira inicialização da v1.3. Edite frases, limites e intervalo; aplique com `/admin reload`. `{player}` insere o nick e `{kills}` insere a contagem real. O conteúdo é texto simples, sem interpretar comandos ou MiniMessage. `enabled: false` devolve o comportamento original.

Há intervalo de dez minutos por jogador: reconectar nesse intervalo não anuncia novamente. O último anúncio fica no PDC persistente do jogador e não é apagado pelo reload da configuração. Não muda a mensagem de saída. Se outro plugin já tiver silenciado a entrada antes deste listener, ela permanece silenciosa.

O JAR novo precisa de um reinício para carregar o código; as edições futuras de `entradas.yml` não precisam. Não foram alterados abates de jogadores reais para testar.

A v1.3 passou 79 verificações na instância isolada: limites das oito contagens de teste (0/99/100/499/500/999/1000/10000), substituição de nick/contagem, intervalo, recarga, mensagem já silenciada, desativação, substituição do evento real do Bukkit e configuração vazia. Os jogadores/abates desses testes são simulados; a apresentação com cliente conectado ainda precisa ser conferida. Backup anterior: `backups/antes-entradas/OrbitAdmin-1.0.0.jar`.

## Lobby e seletor de modos (v1.2)

- Todos os jogadores: `/modos` abre o seletor; `/modos listar` lista os modos; `/modos ir survival` tenta entrar no Survival; `/modos bussola` recupera a bússola no lobby.
- `/lobby`, `/hub` e `/spawn` voltam ao mesmo lobby central. Não precisam de cargo administrativo.
- Dono/Admin: `/setlobby` salva mundo, posição e direção atuais como lobby; `/modos set survival` salva e ativa o destino do Survival onde o administrador está.
- `/modos adicionar <id> <nome>` cria outro botão como “Em breve”; `/modos desativar <id>` volta o modo a esse estado; `/modos reload` recarrega `plugins/OrbitAdmin/lobby.yml`.

No primeiro início, o spawn do primeiro mundo carregado vira o **lobby provisório**. O mundo existente não é modificado nem substituído. Survival começa desativado. Depois de criar/carregar um mundo de lobby e outro de Survival, use `/setlobby` e `/modos set survival` nos respectivos locais. O plugin rejeita modos no mundo do lobby e rejeita mudar o lobby para um mundo já cadastrado como destino de modo.

A criação/carregamento automático de mundos e o isolamento de inventário, experiência, economia e progresso são a próxima etapa: **mundos separados não isolam esses dados por si só**. Esta versão cadastra destinos em mundos já carregados; não cria mundos e não altera inventários de modos, exceto retirar a bússola identificada do lobby. Após reiniciar, destinos de mundos não carregados ficam indisponíveis até o gerenciador de mundos carregá-los.

Ao entrar no servidor, o jogador vai ao lobby (`join-at-lobby: true`). A bússola é entregue no slot 1 ao entrar nesse mundo e retirada ao sair dele. Não substitui itens existentes: se o slot estiver ocupado, o jogador pode liberar o slot e usar `/modos bussola`, ou usar `/modos` diretamente. Bússolas comuns e a estrela administrativa são preservadas. A bússola do lobby não pode ser dropada, movida para baús, trocada para a outra mão ou usada como ingrediente. Duplicatas marcadas são removidas. A morte não deixa a bússola cair, e o respawn no lobby repõe uma única unidade. Respawn em outro mundo não é redirecionado pelo plugin.

Permissões: `orbitlobby.use` é pública por padrão; `orbitlobby.manage` é de OP e é concedida uma única vez aos grupos Dono/Admin existentes. Suporte não ganha acesso de configuração. O seletor aceita até 45 modos, com identificação por UUID dos mundos. Modos desativados, sem destino, com mundo descarregado ou no mesmo mundo do lobby não teleportam.

Reinicie uma vez para ativar o JAR 1.2. Depois, posição do lobby e destinos são atualizados pelos comandos sem reiniciar. A configuração do servidor real é criada na primeira inicialização; não copie o `lobby.yml` da instância de teste, pois os UUIDs são diferentes.

## Uso

### Comandos diretos (v1.1)

Todas as ações do painel também podem ser feitas por texto dentro do jogo, com as mesmas permissões, proteção da equipe e histórico:

| Comando | Ação |
| --- | --- |
| `/admin ajuda` | Mostra os comandos |
| `/gm 0` ou `/gms` | Survival |
| `/gm 1` ou `/gmc` | Criativo |
| `/gm 2` ou `/gma` | Aventura |
| `/gm 3` ou `/gmsp` | Espectador |
| `/jogadores` | Lista jogadores online visíveis |
| `/tp NICK` | Vai até um jogador online |
| `/bring NICK` (`/tphere`, `/puxar`) | Traz um jogador online |
| `/kick NICK MOTIVO` | Prepara expulsão |
| `/ban NICK MOTIVO` | Prepara banimento permanente |
| `/tempban NICK 1h MOTIVO` | Prepara banimento de uma hora; aceita também `1d` |
| `/bans` | Lista banimentos ativos e motivos |
| `/unban NICK` ou `/unban UUID` | Prepara desbanimento; alias `/desbanir` |
| `/admin confirmar` | Aplica a última punição/desbanimento pendente |
| `/admin cancelar` | Cancela sem aplicar |
| `/fly` | Alterna seu voo, sem abrir menu |
| `/vanish` ou `/v` | Alterna seu vanish, sem abrir menu |
| `/spawn` | Lobby central (público a partir da v1.2) |

Os comandos de punição pedem confirmação **por texto**, sem obrigar o uso do menu. Cada nova solicitação substitui a anterior. Expiração e permissões são revalidadas ao confirmar. `/kick`, `/ban` e `/tempban` trabalham com jogadores online nesta versão, assim como o painel. `/unban` encontra perfis banidos offline pelo nick exato ou UUID, sem buscar identidades externas.

`/gm` também aceita os nomes survival/criativo/aventura/espectador e altera apenas o próprio modo. `/tp` é o atalho do painel para um nick, não para coordenadas. Os comandos avançados nativos continuam em `/minecraft:tp`, `/minecraft:gamemode`, `/minecraft:ban` etc., com suas permissões nativas; eles não passam pela confirmação/histórico deste plugin. Em caso de conflito com outros plugins, os comandos desta versão podem ser acessados por `/orbitadmin:ban`, `/orbitadmin:tp` etc. O console continua podendo usar os comandos nativos; os atalhos Orbit são para jogadores.

Reinicie para carregar o JAR atualizado. `/admin reload` recarrega apenas configuração, não código Java. O nome do arquivo JAR foi mantido para substituir a instalação anterior sem carregar dois plugins; a versão interna agora é 1.1.0.

- `/admin`: abre o painel, mesmo sem estrela.
- `/admin item`: entrega a estrela no slot 9, somente se estiver vazio e você não tiver outra estrela no inventário.
- `/admin guardar`: remove somente as estrelas administrativas carregadas. Não remove estrelas normais, nem mexe em baús.
- `/admin motivo <texto>`: informa o motivo da punição selecionada e abre uma confirmação.
- `/admin cancelar`: cancela a punição pendente.
- `/admin reload`: recarrega config.yml; disponível ao Dono/OP.

A estrela pode ser movida, guardada em baús e dropada normalmente. Pegá-la não concede permissões. Ela é oferecida uma vez na primeira entrada da equipe, sem substituir o conteúdo do slot 9. Depois de guardar/remover, ela não reaparece automaticamente ao reconectar. Para recuperá-la, use `/admin item`. Estrelas guardadas em baús continuam lá; pedir outra é permitido.

Guardar a estrela **não muda** modo de jogo, voo ou vanish. Para o x1, escolha Survival e desligue voo/vanish no painel.

## Painel

Modos próprios: Survival, Criativo, Aventura, Espectador. Lista paginada de jogadores, ir até alguém, trazer alguém, kick, ban de 1h/1d/permanente e lista de banimentos com desbanimento. Punições pedem motivo e confirmação (60 segundos por padrão). Utilidades: voo, vanish e spawn do mundo atual.

O vanish oculta o jogador e sua entrada na lista para jogadores sem `orbitadmin.vanish`. A equipe com essa permissão continua vendo. Não é um sistema de anonimato: mensagens de entrada/saída e plugins externos podem revelar presença. É desativado ao sair ou desligar o plugin.

## Permissões

No primeiro início, o plugin configura os grupos existentes do LuckPerms e marca `setup-luckperms: false` para preservar mudanças posteriores.

| Grupo | Acesso |
| --- | --- |
| Dono | Todas as funções, recarga e exceção à proteção da equipe |
| Admin | Modos, teleporte, punições, voo, vanish e spawn |
| Suporte | Painel, lista de jogadores e kick |
| Outros | Nenhum |

Os três grupos recebem `orbitadmin.protected`: Admin/Suporte não podem trazer ou punir membros protegidos. Dono recebe `orbitadmin.override`. OP mantém os acessos completos padrões do servidor. Não é concedido OP ou `*` a nenhum grupo.

As permissões individuais constam no `plugin.yml` e são verificadas novamente ao executar cada ação. Banimentos são associados ao perfil/UUID e ficam no sistema nativo do Paper. As ações ficam em `plugins/OrbitAdmin/historico.log` com horário UTC, administrador, alvo, ação e motivo. Consulte esse arquivo para histórico; não há tela de histórico nesta versão.

## Instalação e manutenção

O JAR fica em `plugins/OrbitAdmin-1.0.0.jar`. Reinicie uma vez com `stop` e `iniciar.bat` para carregar o plugin novo. Não use `/reload` geral nem carregadores de plugins a quente. Depois, o painel, cargos e `/admin reload` funcionam com o servidor ligado.

Código-fonte: `src/net/redeorbit/admin/OrbitAdmin.java`. Para compilar: `powershell -NoProfile -ExecutionPolicy Bypass -File orbit-admin/build.ps1`. Usa as bibliotecas locais do Paper, sem baixar dependências.

## Validação executada

O plugin carregou e encerrou normalmente em uma instância isolada do Paper 26.3. O probe exclusivo de teste passou 14 verificações usando inventários reais do Bukkit e jogadores simulados: controle de acesso, slot ocupado, entrega sem duplicação, preservação de estrelas comuns, remoção, preferência de não devolver, menus e bloqueio de autopunição. Os nós de permissão foram exportados novamente após reiniciar; ECLIPSE/default ficaram sem permissões administrativas. Evidência: `.orbit-test/orbit-admin-validation.log`.

O probe não é instalado no servidor principal. Cliques reais, renderização no cliente, teleporte e expulsão/banimento de jogadores conectados ainda precisam ser exercitados dentro do jogo; não foram usados jogadores reais como alvo de teste.

A v1.1 passou 39 verificações no mesmo servidor isolado, incluindo registro dos 12 comandos diretos, atalhos e argumentos de modo de jogo, bloqueio por permissão, alternância de voo sem interface, desbanimento por nome/UUID, cancelamento e revalidação de permissão na confirmação. O teste de desbanimento usou um perfil sintético exclusivamente na instância isolada e removeu a entrada ao terminar. Backup do JAR anterior: `backups/orbit-admin-1.0/OrbitAdmin-1.0.0.jar`.

A v1.2 passou 63 verificações: inclui jogador normal abrindo o seletor, restrições de configuração, slot ocupado, preservação de bússola comum, deduplicação, retirada da bússola fora do lobby, teleporte cancelado, comando público `/spawn`, destinos em mundos separados, persistência por gravação/recarga e modos desativados. Testes de jogadores/teleporte usam proxies simulados sobre o servidor Paper real. A aparência e as transições com um cliente conectado ainda precisam de validação no jogo. Backup anterior à v1.2: `backups/antes-lobby/OrbitAdmin-1.0.0.jar`.

### Scoreboard do lobby (v1.7)

TAB exibe scoreboard apenas no mundo `lobby`: jogadores online, abates PvP, mortes e tempo jogado do próprio jogador. Usa estatísticas globais do Minecraft, compartilhadas entre os modos. Layout em `plugins/TAB/config.yml`; placeholders em `OrbitAdmin`. Reinicie Paper após mudar o código e use `/tab reload` após alterar o layout.

### Criar mundos e grupos (v1.6)

Comandos de Dono/Admin, dentro do jogo:

```text
/mundo listar
/mundo criarnovo lobby flat
/mundo criarnovo survival normal nether end
/mundo criarnovo skywars vazio
/mundo dimensoes survival nether end
/mundo sub criar skywars prisma vazio
/mundo vincular skywars prisma
/mundo listar skywars
/mundo deletar skywars
/mundo deletar skywars confirmar
/mundo tp lobby
/mundo survival tp
/mundo lobby
```

As formas de teleporte levam ao spawn do mundo carregado; a canônica é `/mundo tp <nome>`. `/mundo listar` mostra apenas mundos principais. `/mundo listar <mundo>` mostra o grupo e seus submundos em árvore.

Tipos: `normal`, `amplified`, `flat`, `vazio`. Mundo `vazio` usa gerador vazio e uma plataforma de pedra de 6×6 sob o spawn. `nether` e `end` são opcionais e criam dimensões separadas, com portais vinculados automaticamente nos dois sentidos. Sem esses parâmetros, portais de Nether e End ficam desativados nesse mundo. `lobby` vira ponto de entrada e recebe o jogador que executou o comando. `survival` é cadastrado e ativado no seletor. Outros mapas são cadastrados como “Em breve”; para ativar, vá até destino e use `/modos set <id>`.

Para adicionar dimensões a um Overworld já criado, use `/mundo dimensoes <mundo> [nether] [end]`. Exemplo: `/mundo dimensoes survival nether end`. Para criar um mapa dentro de um grupo, use `/mundo sub criar <pai> <nome> <tipo> [nether] [end]`; `/mundo vincular <pai> <filho>` agrupa um Overworld existente. Submundos aceitam as mesmas regras e dimensões independentes.

`/mundo deletar <mundo>` mostra prévia do grupo; confirme com `/mundo deletar <mundo> confirmar`. A exclusão remove os submundos e dimensões vinculados. O mundo padrão e o lobby atual são protegidos; exclusão também é bloqueada enquanto houver jogadores no grupo.

Nomes limitados a letras minúsculas, números, `_` e `-`; máximo 32 caracteres. Se world já estiver carregado ou pasta já existir, criação recusa sem sobrescrever. Criação é operação síncrona e pode pausar jogo enquanto Paper gera chunks. Preserve pasta e level data de `world`; nenhum rename/reset é necessário.

Cada world tem pasta e UUID próprios. Paper ainda compartilha inventário, experiência e economia entre worlds: criar world não separa esses dados. Configuração fica em `plugins/OrbitAdmin/lobby.yml`; mundos são identificados por UUID, então mover a pasta para outra instalação requer atualizar a configuração. Requer reiniciar para instalar o plugin v1.5; depois criação/listagem é imediata.

O JAR v1.6 compila contra a API local do Paper 26.3/Java 25. Atualização instalada e carregada no servidor em 16/11/2026.

Para remover, pare o servidor e mova o JAR para fora de `plugins`. Dados e estrelas ficam preservados, mas a estrela não abre mais nada. Banimentos nativos continuam ativos. Remova os nós `orbitadmin.*` dos grupos no LuckPerms se quiser desfazer também as permissões.
