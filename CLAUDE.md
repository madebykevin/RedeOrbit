# Rede Orbit — instruções para o Claude

Leia também `AGENTS.md` (regras de codificação de texto e qualidade das mensagens, obrigatórias). Este arquivo complementa o `AGENTS.md`; não o substitui.

## O que é a Rede Orbit

Rede (network) de servidores de Minecraft em português do Brasil. Velocity é a única porta pública (`25565`). Cada modo roda em um backend Paper separado, com forwarding moderno. Parar um backend não derruba os outros.

- Proxy: `velocity/` (`velocity.toml`, plugin próprio em `velocity-router/`).
- Backends: `network/servers/<nome>/` (lobby, smp, creative, randomkits, bridge e futuros minigames).
- Gerenciamento: `network/OrbitManager.bat` abre o `OrbitManager.ps1` (interface com status e console por servidor). A lista de servidores, portas, memória e comando de parada fica em `network/servers.json`; servidor novo entra ali. Os `iniciar-*.bat` antigos abrem um CMD por servidor e não são mais o caminho principal.
- Fontes dos plugins próprios, na raiz: `orbit-admin`, `orbit-smp`, `orbit-crates`, `orbit-creative`, `randomkits-plugin`, `orbit-matchmaking`, `orbit-dialog-router`, `networkguard`, `custom-menus`, `velocity-router`, `orbit-board` (placares, `Ajuda-Orbit/ORBITBOARD.md`), `orbit-party` (Party global: Velocity + Paper, veja `Ajuda-Orbit/ORBITPARTY.md`), `orbit-stats` (abates, horas e vitórias globais no MariaDB + pódio do lobby, veja `Ajuda-Orbit/ORBITSTATS.md`), `orbit-ajuda` (`/ajuda` e `/help` para jogadores, veja `Ajuda-Orbit/ORBITAJUDA.md`), `orbit-notifications` (central de notificações e boas-vindas, veja `Ajuda-Orbit/ORBITNOTIFICACOES.md`). O plugin do modo Bridge fica em `network/servers/bridge/orbit-the-bridge`.
- Resource packs: `resource-pack/` (fontes, glifos, geradores). Guia em `Ajuda-Orbit/RESOURCEPACK.md`.
- Documentação de cada plugin: `Ajuda-Orbit/`. Validador de texto: `tools/validate-text-integrity.ps1`.
- `backups/`, `cache/`, `.orbit-test/`, `.tmp/`: não editar sem pedido explícito.

As pastas dentro de `network/servers/*` contêm cópias de plugins, mundos, dados de jogadores e JARs `.bak`/`.pre-*`. Edite o código nas pastas-fonte da raiz e trate JARs, mundos e dados de jogadores como binários intocáveis, exceto quando o pedido for explícito.

## Resource packs dinâmicos

Cada servidor usa um resource pack dinâmico próprio, porque a rede muda muitos recursos por modo. Ao criar ou alterar um modo, trate o pack como parte da entrega:

- Gere o pack pelos scripts de `resource-pack/` (veja `Ajuda-Orbit/RESOURCEPACK.md`) e não edite o ZIP à mão.
- O SHA-1 do pack é aplicado em cada `server.properties`; o OrbitAdmin serve o pack e precisa reiniciar para carregar um novo hash.
- Não reutilize o pack de outro modo sem confirmar. Mudanças em glifos (`bitmap-glyphs.json`) afetam chat, TAB e menus de todos os servidores que usam aquele pack.
- Ao mudar o pack, diga quais servidores precisam reiniciar e que o jogador pode usar `/textura`.

## Regras fixas

### 1. Verificar sempre os textos

Textos podem quebrar no Minecraft (mojibake, `?`, quadrados vazios, tags de cor vazando). Toda criação ou alteração de plugin exige revisar cada mensagem visível ao jogador: chat, menus, item name e lore, action bar, boss bar, title, holograma, Adventure. Depois rode `.\tools\validate-text-integrity.ps1` e corrija todos os achados confirmados. Confira também a sintaxe do serializador do módulo (MiniMessage, `&` ou `§`); não presuma que todos usam o mesmo. Detalhes completos no `AGENTS.md`.

### 2. Português por padrão

O servidor é brasileiro. Todo texto para o jogador (mensagens, menus, nomes de itens, títulos, hologramas, configs) é escrito em português do Brasil. Plugin novo nasce em português. Inglês só aparece em nomes próprios e em comandos que existam em inglês (regra 6).

### 3. Plugins ao criar um servidor novo

Todo servidor novo recebe apenas a base compartilhada. Plugins de modo específico ficam só no servidor dono.

- A lista da base e dos plugins por servidor está em `network/separar-plugins.ps1` (`$common` e `$allow`). Esse script é a fonte da verdade; sincronize a base por ele.
- Base mínima (do `AGENTS.md`): `OrbitAdmin`, `WorldEdit`, `WorldGuard`, `SkinsRestorer`, `TAB`, voice chat e `UnlimitedNameTags`. O `$common` atual também inclui LuckPerms, LPC, AuthMe, GrimAC, NetworkGuard, OrbitDialogRouter, OrbitIdentityMigration, PlaceholderAPI, packetevents, ViaVersion e ViaBackwards.
- Plugins de modo (OrbitSMP, OrbitCrates, OrbitCreative, RandomKits, OrbitTheBridge, Chunky, ShapedPortals, etc.) não vão para outros servidores.
- Rode `separar-plugins.ps1` sem `-Apply` primeiro (dry run) e só use `-Apply` depois de conferir a saída.
- Novo servidor também precisa de: porta própria, entrada em `velocity/velocity.toml`, porta UDP própria do voice chat, o mesmo segredo de forwarding do Velocity e resource pack próprio.
- Minigame novo usa o fluxo de sala de espera compartilhado: jogadores esperam no mundo de espera configurado até a fila encher e então vão para uma arena livre (`orbit-matchmaking`).

### Distribuição de plugins (um JAR, vários servidores)

- `network/plugins.json` é a lista única de plugins por servidor. `network/dist/` guarda o JAR oficial de cada plugin. `network/deploy.ps1` compara `dist/` com os servidores e envia as diferenças para `plugins/update`. `separar-plugins.ps1` usa o mesmo manifesto.
- Fluxo: compilar, copiar o JAR novo para `network/dist/`, rodar `.\network\deploy.ps1` (relatório) e depois `-Apply`. Reiniciar cada backend alterado. Nunca copiar JAR à mão para um servidor só.
- `OrbitAdmin` e `DialogEngine` devem ser idênticos em todos os servidores. Qualquer diferença entre servidores é erro.
- `CustomMenus` usa o mesmo JAR em todos os servidores. O que muda por servidor são os menus (`plugins/CustomMenus/menus/`), que já são separados: lobby, smp, creative e randomkits têm menus próprios.
- `FancyHolograms` e `FancyNpcs` não são obrigatórios em todo servidor: liste no `plugins.json` só onde forem usados.
- Código novo comum a vários plugins deve ir para uma biblioteca compartilhada, não ser copiado entre plugins.

### 4. Plugins próprios e personalizados

Por padrão, crie plugins próprios, totalmente personalizados, na identidade da Orbit, em vez de instalar plugins de terceiros para a função. Antes de propor um plugin externo, avise e justifique. Plugins próprios seguem a estrutura existente: `src/`, `plugin.yml`, `config.yml` e script de build (`build.ps1` ou `compile-now.ps1`) compilando com UTF-8 explícito.

### 5. Todo comando tem aliases

Todo comando de plugin novo declara aliases em `plugin.yml`. Exemplo do projeto: `/gm` com `gmc`, `gms`, `gma` e `gmsp`. Aliases curtos para uso rápido, mais variações em português. Permissões e nomes de permissão não mudam entre o comando e seus aliases.

### 6. Comandos em português e em inglês

Todo comando existe nas duas línguas: o nome em português (padrão do servidor) e o equivalente em inglês, como alias ou comando registrado. Exemplo: `/advertir` (alias `/aviso`) e `/warn`; `/silenciar` e `/mute`; `/desbanir` e `/unban`. Quando o jogador digitar o nome em inglês (por exemplo `/bridge` em vez de `/ponte`), o comando funciona do mesmo jeito. Declare as duas formas no `plugin.yml`, no help e na documentação do plugin. Não troque o nome de um comando já publicado sem manter o antigo como alias.

### 7. Menu novo: draw do Dialog Engine + CustomMenus

Todo menu novo nasce com duas versões, para o mesmo conjunto de ações:

- **Draw do Dialog Engine** (`drawn/orbit/<id>/dialog.yml`, mesmo estilo de `wallet` e `bridge`): é a versão principal, para clientes 1.21.6 ou mais novos. Condições de visibilidade usam `when:` (`value: '{%placeholder%}'`, `is: '!='`, `to: ''`).
- **CustomMenus** (`plugins/CustomMenus/menus/`, inventário): alternativa para clientes sem diálogos nativos. Pode deixar de ser necessária se a rede passar a exigir versões novas; enquanto isso, não deixe jogadores de versão antiga sem menu.
- **Descrições (lore) do CustomMenus com linhas curtas.** Nenhuma linha de lore passa de uns 32 caracteres: quebre o texto em várias linhas em vez de deixar uma linha comprida atravessando a tela. Vale para texto fixo e para placeholders. Placeholder de texto longo (descrição, lista de itens) deve devolver o texto já quebrado com `\n`; o CustomMenus transforma cada `\n` em uma linha nova e mantém a cor do começo da linha. Exemplos na loja: `%orbitloja_<cat>_N_desclines%` e `%orbitloja_combo_items_lines%`. Use uma linha vazia (`''`) para separar blocos.

- **Modo dark obrigatório nos draws novos.** Fundos em preto/cinza/grafite, tirados do pack do draw `bridge_drawn` (`drawn/orbit/bridge_drawn/pack`): painel `#292828`, blocos internos (`well`) `#383838`, variação `#2B2B2B`/`#3F3F3F`, borda `#101010`, texto secundário `#AEADAD`. Cores de destaque do mesmo draw: roxo `#b273ff` (accent), verde `#2dbe5b` (ações positivas), vermelho `#ff5361` (sair/cancelar). Não invente paleta nova por menu; o dono ajusta o resto no Studio.

Entregue as duas **funcionais** e com uma base visual simples: o design final é ajustado pelo dono do projeto (no Studio, via `/de edit`). Não refaça o visual que ele já ajustou. Fonte do `dialog.yml` no repositório do plugin, copiado para `drawn/orbit/<id>/` de cada servidor que usa o menu; o pack é gerado pelo Studio (reinício e `/textura` entram no aviso final). Um menu pode abrir o outro por fallback automático conforme a versão do cliente (veja `orbit-party` como exemplo).

### 8. Todo comando de jogador entra no `/ajuda`

Todo comando novo (ou renomeado) para jogador, em qualquer plugin ou no Velocity, deve ser acrescentado ao catálogo `orbit-ajuda/resources/ajuda.yml` no assunto do modo certo, com nome em português e inglês, `desc`, `perm` e palavras de `busca`. Comando de staff não entra. Detalhes e passos em `Ajuda-Orbit/ORBITAJUDA.md`. A entrega só está completa com o catálogo atualizado e o OrbitAjuda reconstruído.

## Fluxo de trabalho para mudanças em plugin

1. Implementar o pedido.
2. Listar mensagens, comandos, menus e recursos adicionados ou alterados.
3. Conferir UTF-8, português, tags de formatação, placeholders e quebras de linha.
4. Conferir aliases e as versões em português e inglês de cada comando novo, e registrar comandos de jogador em `orbit-ajuda/resources/ajuda.yml` (regra 8).
5. Rodar `.\tools\validate-text-integrity.ps1`.
6. Rodar o build do módulo e os testes existentes, quando for seguro.
7. Informar o que passou e o que não foi verificado (build, renderização dentro do servidor).

## Cuidados

- Nunca use `/reload` para instalar plugins; reinicie o backend.
- Não altere o segredo de forwarding em um lado só: `velocity/forwarding.secret` e `config/paper-global.yml` dos backends devem coincidir.
- Antes de substituir um JAR em `network/servers/*/plugins`, guarde o anterior como `.bak` com data (padrão já usado no projeto) e feche o backend.
- Já existe um MariaDB instalado e funcionando na máquina (`localhost:3306`). Hoje o usam o LuckPerms (banco `luckperms`) e o AuthMe (banco `authme`). Para dados compartilhados entre servidores (éters, estatísticas, configuração comum), use esse MariaDB com um banco ou tabelas próprios, em vez de criar outro armazenamento. Credenciais ficam nas configs dos plugins; nunca as copie para documentação, commits ou mensagens.
- Éters, ranks e estatísticas precisam de armazenamento compartilhado entre backends; inventários, economia e progresso de cada modo ficam independentes.
- Não grave dados de jogadores, mundos ou inventários em testes e auditorias de texto.
