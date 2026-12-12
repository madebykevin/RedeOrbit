# CustomMenus — Rede Orbit

Plugin Paper independente, compilado para Paper 26.3 / Java 25, sem dependências obrigatórias. Dados ficam em `plugins/CustomMenus/menus/`, com exportações e backups em diretórios separados.

## Comandos

- `/menus editor`: gerenciador visual.
- `/menus create <id>`: cria menu vazio e abre editor.
- `/menus edit <id>`: edita slots visualmente.
- `/menus settings <id>`: título, linhas, acesso, cópia, exportação e exclusão.
- `/menus preview <id>`: prévia sem executar ações.
- `/menus duplicate <id> <novo_id>`: duplica menu.
- `/menus delete <id>`: abre confirmação; exclusão faz backup.
- `/menus list`, `/menus open <id> [jogador]`, `/menus reload`.
- `/menus export <id>` e `/menus import <id>`: exportam/importam só pelo ID dentro da pasta `exports`.
- `/menus give <id> <jogador> [item]`: cria item especial assinado por PDC.
- `/menus npc bind <menu>`: clique no NPC para vincular; `/menus npc unbind` usa clique; `/menus npc list` lista total.

No editor, clique em qualquer slot para criar/editar o item. Propriedades, ações em sequência, condições por permissão/mundo, cópia e movimentação ficam nas telas visuais. Texto usa MiniMessage; lore separa linhas com `|`. Item bloqueado aparece como barreira e ação é revalidada no clique.

## Edição por comando e código

Comando: `/menus item <id> <slot 1-54> <material|nome|lore|quantidade|brilho|oculto|permissao|mundo|modelo|acao|remover> <valor>`. Material aceita nomes Bukkit; nome e lore aceitam MiniMessage para cor, gradiente, negrito e sombra. Lore separa linhas com `|`; use `-` para limpar campos de texto. `oculto on` preserva o item e suas ações, mas não renderiza ícone nem tooltip; `oculto off` exibe de novo. Clique em slot oculto não executa ações. Ações: `/menus item <id> <slot> acao <clique> <tipo> <valor>`.

A API `CustomMenusAPI` permite criar/editar menus e itens, definir nome, lore MiniMessage, material, brilho, condições, modelo e sequências de ações via Java. Slots API usam base zero (0-53); comandos usam base um (1-54).

## Ações disponíveis

`OPEN_MENU`, `BACK`, `CLOSE`, `REFRESH`, `PLAYER_COMMAND`, `MESSAGE`, `ACTIONBAR`, `TITLE`, `PLAY_SOUND`, `TELEPORT_WORLD`, `CONNECT_SERVER` e `CUSTOM` registrado por API. Comandos de jogador usam permissões do próprio jogador; não existe comando de console genérico.

`CONNECT_SERVER` envia mensagem no canal de plugin BungeeCord/Velocity. O servidor atual não tem Velocity habilitado, então transferência real exige proxy configurado e permanece pendente de validação.

## Aparência limpa por menu

No gerenciador, clique com o botão direito no menu para abrir configurações. Use **Aparência** para alternar entre `VANILLA`, `CLEAN` e `CUSTOM`. No editor, clique em um slot e use **Aparência do slot** para escolher moldura, sem moldura ou oculto. `CLEAN` cobre somente slots vazios; slots com itens permanecem visíveis. A máscara respeita o número de linhas e colunas configurado. `CUSTOM` usa moldura como padrão e respeita os ajustes individuais. Um slot oculto não mostra item nem executa ação.

As texturas de sobreposição são geradas em `plugins/CustomMenus/pack-output/`. Depois de mudar aparência, execute `resource-pack/compactar.ps1`, reinicie Paper para anunciar o novo hash do pacote e aceite o resource pack. Enquanto revisão do menu, revisão empacotada e pacote aceito não coincidirem, o menu abre no visual vanilla. Inventário inferior do jogador e contêineres vanilla não recebem as sobreposições.

O `compactar.ps1` junta a saída do CustomMenus de lobby, smp, creative e randomkits em um único pack. Cada menu usa um código de fonte fixo, tirado do nome do menu (faixa `U+F2000`–`U+FEFFF`; espaçadores `U+F1000`/`U+F1001`), igual em todos os servidores. Por isso, um menu com o mesmo nome precisa ter a mesma aparência em todos os servidores. Se dois menus caírem no mesmo código, o CustomMenus e o script avisam; renomeie um deles. O script também grava o `pack-built-revision.txt` de cada servidor; sem esse arquivo, as capas não ligam e as molduras aparecem.

Textura feita à mão (por exemplo, o rodapé do lobby): salve como `resource-pack/menu-overrides/custommenus/<id do menu>.png`, do mesmo tamanho da gerada. Ela substitui a gerada de qualquer servidor. Ordem depois de mudar menus: reiniciar o servidor (o CustomMenus gera as capas), rodar `compactar.ps1`, reiniciar de novo para anunciar o hash novo e o jogador usar `/textura`.

A sobreposição cobre visualmente molduras com um bitmap no título do próprio menu; não torna fundo do cliente transparente. A moldura de foco/hover é desenhada pelo cliente depois dessa camada e continua aparecendo ao passar mouse. Removê-la só em menus selecionados exigiria alterar sprites de destaque globalmente, afetando contêineres vanilla.

## NPCs e API

O vínculo genérico usa UUID da entidade clicada. Para NPCs com interação interceptada pelo próprio plugin, use ação do NPC para executar `/menus open <id>` como jogador. API pública fica em `net.redeorbit.custommenus.api.CustomMenusAPI`, registrada no `ServicesManager`; permite abrir menus, registrar ações e placeholders.

## Limites nesta versão

Editor cobre núcleo de criação, configuração, slots, navegação, ações comuns, condições simples, importação/exportação, itens especiais, NPC UUID e API. Provedores de talentos/recompensas, disponibilidade de servidores, paginação de listas dinâmicas e testes com rede Velocity/Citizens/FancyNpcs requerem adaptadores próprios e validação com esses plugins ativos.

Compilar: `powershell -NoProfile -ExecutionPolicy Bypass -File custom-menus/build.ps1`. Instalação requer reiniciar Paper; não usar `/reload`.
