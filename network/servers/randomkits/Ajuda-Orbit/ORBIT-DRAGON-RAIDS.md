# Orbit SMP - Raids do Ender Dragon

## Estado

O modulo `DragonRaidModule` faz parte do OrbitSMP. Cada raid cria um mundo End temporario com nome e UUID aleatorios, grava o registro no SQLite em `plugins/OrbitSMP/raids/raids.db` e cria o marcador `.orbit-raid-instance`. O End normal do SMP nao e alvo da limpeza.

Antes de transportar um participante, o plugin salva inventario, armadura, mao secundaria, mundo, posicao, orientacao, vida, fome, experiencia, modo, fogo, voo e efeitos. A custodia fica no SQLite ate a restauracao. Em uma reinicializacao, a custodia pendente e restaurada quando o jogador entrar.

## Comandos

- `/raid` ou `/raid menu` - menu publico, se CustomMenus estiver disponivel.
- `/raid entrar` e `/raid sair` - entrar ou sair da fila aberta.
- `/raid status`, `/raid participantes`, `/raid proxima` - consultar a raid.
- `/raid bau` - retirar os drops guardados para o jogador.
- `/raid admin` - menu de staff; exige permissao administrativa e Admin Mode por padrao.
- `/raid comecar` - inicia um teste imediato incluindo o staff que executou o comando, se estiver em mundo SMP.
- `/raid abrirfila`, `/raid iniciaragora`, `/raid cancelar`, `/raid encerrar` - controlar a fila/raid.
- `/raid dificuldade <latente|ameacador|letal|apocaliptico|cosmico>` e `/raid tipo <igneo|toxico|glacial|sombrio|tempestuoso>` - definir o proximo sorteio.
- `/raid intervalo <minutos>` e `/raid duracao <minutos>` - alterar o agendamento e limite da batalha.
- `/raid testar <chat|pre-aviso|fila|inicio|vitoria|derrota>` - mostra prévias só para quem executou; a prévia da fila mantém o botão clicável.
- `/raid arena salvar <nome>` - salva a seleção atual do WorldEdit como modelo `.schem` da arena. Selecione a arena com `//wand` antes.
- `/raid arena usar <nome>` - ativa modelo; cada nova raid cola o modelo no centro do End temporário, substituindo também espaços com ar.
- `/raid arena listar` e `/raid arena limpar` - lista modelos e desativa o modelo ativo.
- `/raid resetar` - limpa apenas mundos registrados em estado de recuperacao que passem as validacoes; preserva instancias com jogadores, sem registro ou marcador valido.

A configuração `dragon-raids.arena.paste-y` controla altura do modelo; a origem horizontal fica centralizada em `(0, 0)`. `dragon-raids.arena.max-template-blocks` limita seleções grandes. O modelo fica em `plugins/OrbitSMP/raids/templates/`. WorldEdit precisa estar ativo para salvar e aplicar `.schem`.

Anúncio de preparação usa `dragon-raids.announcements.lead-minutes` (padrão: 5). O elemento e nível de perigo anunciados ficam persistidos e são os mesmos usados na fila seguinte. `0` desativa o pré-aviso.

## Configuracao

A secao `dragon-raids` esta em `config.yml`. O padrao abre fila automatica a cada 180 minutos por 60 segundos, aceita de 1 a 40 jogadores e limita a batalha a 35 minutos. `difficulty.weights` controla as chances dos cinco perigos. `difficulty.<nome>.health` controla o multiplicador de vida base; o escalonamento por jogadores usa `scaling`.

Alteracoes de config precisam de reinicializacao do plugin/servidor; nao use `/reload` do Bukkit.

## Limites desta entrega

- A arena usa a geracao vanilla do End; ainda nao existe template visual proprio validado nem instanciacao a partir de um mapa-base.
- As cinco variantes aplicam habilidades periodicas simples por efeito Bukkit. Nao substituem a IA/NMS do dragao por fases elementais customizadas.
- O espolio guarda drops de criaturas da raid atribuidos ao ultimo atacante participante conhecido; XP de mobs e do dragao nao e concedida. Nao ha recompensa economica de vitoria.
- A integracao com CustomMenus e opcional. Se o plugin/bridge nao estiver ativo, comandos continuam disponiveis, mas os menus nao.
- A agenda implementada e por intervalo persistido, sem calendario de horarios fixos. A chave de fuso fica documentada para evolucao, mas nao altera o intervalo.
- Ainda e necessaria uma validacao dentro do Paper ligado: criar raid, participar, construir/quebrar, morrer, desconectar, vencer/encerrar e reiniciar com custodia pendente. Nao foi feita no mundo de teste para evitar alterar o servidor ativo.
