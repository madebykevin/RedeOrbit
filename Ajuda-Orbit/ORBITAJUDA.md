# OrbitAjuda - guia de comandos para jogadores

`/ajuda` (e `/help`) abre um guia com todos os comandos que o jogador pode usar, separados por assunto e por modo.

- Cliente 1.21.6 ou mais novo: diálogo nativo do DialogEngine, com lista de assuntos, páginas e pesquisa.
- Cliente mais antigo (ou sem DialogEngine): o mesmo conteúdo no chat, com clique para colocar o comando na caixa de texto.

## Comandos

| Português | Inglês | O que faz |
|---|---|---|
| `/ajuda` | `/help`, `/commands` | Abre o guia. |
| `/ajuda <assunto>` | `/help <topic>` | Abre um assunto direto (`geral`, `conta`, `viagem`, `social`, `cosmeticos`, `smp_economia`, `smp_teleporte`, `smp_progresso`, `creative`, `randomkits`, `bridge`). |
| `/ajuda <palavra>` | `/help <word>` | Pesquisa em todos os comandos (ex.: `/ajuda skin`, `/ajuda casa`). |
| `/ajuda buscar <texto>` | `/help search <text>` | Pesquisa explícita. |
| `/ajuda recarregar` | `/help reload` | Recarrega o catálogo (permissão `orbitajuda.admin`). |

Aliases: `/comandos`, `/guia`, `/cmds`, `/commands`. O plugin também assume `/help` e `/?` do servidor.

Permissões: `orbitajuda.usar` (padrão: liberado) e `orbitajuda.admin` (padrão: operador). Cada comando do catálogo pode ter `perm:`; o jogador só vê o que pode usar.

## REGRA: todo comando novo para jogador entra aqui

O catálogo fica em `orbit-ajuda/resources/ajuda.yml` (único lugar). Ao criar ou renomear um comando de jogador em qualquer plugin ou no Velocity:

1. Acrescente a entrada no assunto certo (ou crie um assunto novo para um modo novo).
2. Campos: `cmd` (nome principal), `uso` (argumentos), `alias` (inclua português e inglês), `desc` (uma frase curta), `perm` (se o comando exige permissão), `busca` (palavras que o jogador usaria para procurar: sinônimos, "como faço para...").
3. Não use `{` nem `}` nos textos. O sinal `<` é escapado pelo plugin.
4. Só liste comandos reais: confira o `plugin.yml`/registro do comando e os aliases.
5. Rode `.\orbit-ajuda\build.ps1`, copie o JAR para `network\dist` e use `.\network\deploy.ps1` (relatório, depois `-Apply`). Reinicie os backends.

Comandos de staff (kick, ban, gm, etc.) não entram no guia de jogadores.

## Arquivos

- `orbit-ajuda/resources/ajuda.yml`: catálogo (assuntos e comandos).
- `orbit-ajuda/resources/dialogs/ajuda.yml`: layout do diálogo (`ajuda:menu`, `ajuda:categoria`, `ajuda:busca`).
- `orbit-ajuda/src/`: plugin. `orbit-ajuda/test/src/.../CatalogoTest.java`: teste do catálogo e da pesquisa.
- Ambos os arquivos são regravados em `plugins/OrbitAjuda/` a cada início; edite só na fonte.

## Pendências de verificação

O diálogo ainda não foi aberto dentro do servidor (a renderização depende do DialogEngine). A caixa de pesquisa do menu já existe; o dono pode refinar o visual com `/de edit`.
