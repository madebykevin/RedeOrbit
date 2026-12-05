# Rede Orbit

Primeira etapa: cargos e tags. Lobby central e modos separados ainda serão implementados.

## Ativação

Os arquivos estão instalados. Como o servidor principal estava aberto, os plugins entram no próximo início: digite `stop` no console, aguarde o salvamento e abra `iniciar.bat` novamente. Não use `/reload` para instalar plugins.

## Cargos

| Grupo | Tag | Cor Minecraft | Peso |
| --- | --- | --- | --- |
| dono | [Dono] | Roxo (&5) | 900 |
| admin | [Admin] | Vermelho escuro (&4) | 800 |
| suporte | [Suporte] | Amarelo (&e) | 700 |
| parceiro | [Parceiro] | Vermelho claro (&c) | 600 |
| oblivion | [Oblivion] | Dourado (#FFBF00) | 500 |
| quasar | [Quasar] | Ciano (#00D5FF) | 400 |
| astral | [Astral] | Violeta (#B44AFF) | 300 |
| eclipse | [Eclipse] | Coral (#FF304F) | 200 |
| default | Sem tag | Nick branco normal | 0 |

Formato: `[Cargo] Nick`. Chat: `[Cargo] Nick: mensagem`. Tags configuradas no chat, TAB e acima do personagem. O nick permanece branco. Apenas a tag mais prioritária aparece. No TAB, os cargos seguem a ordem acima.

Os cargos herdam apenas `default`. Nenhum cargo concede OP nem permissões administrativas. Não atribuímos cargos a jogadores automaticamente. OP já existente permanece independente dos cargos.

## Comandos

No console, sem barra; no jogo, com barra e com permissão de administrador:

```text
lp user SEU_NICK parent set dono
lp user NICK parent set eclipse
lp user NICK parent set default
```

`parent set` substitui os grupos do jogador; use `parent add` caso queira acumular um cargo com outro. Para remover somente um cargo: `lp user NICK parent remove eclipse`.

## Plugins e validação

- LuckPerms 5.5.71: https://modrinth.com/plugin/luckperms
- TAB 6.2.1: https://github.com/NEZNAMY/TAB/releases/tag/6.2.1
- LPC 3.7.2: https://modrinth.com/plugin/lpc-free
- Integração de tags: https://github.com/NEZNAMY/TAB/wiki/Feature-guide:-Nametags

Os três plugins carregaram no mesmo Paper 26.3 do servidor, em uma instância isolada em 127.0.0.1:25575. Os grupos, pesos e prefixos foram consultados novamente depois de reiniciar essa instância. A aparência com jogadores conectados ainda precisa ser conferida no Minecraft.

Evidências: `.orbit-test/cargos.log` e `.orbit-test/persistence.log`. Exportação dos cargos: `plugins/LuckPerms/rede-orbit-cargos.json.gz`. Comandos de referência: `cargos-console.txt`.

O servidor usa banco H2 local do LuckPerms. Quando os modos forem distribuídos entre servidores separados, planejar banco compartilhado para cargos e armazenamento independente para inventários/economia/progresso de cada modo.

Backup do arquivo de propriedades anterior: `backups/antes-cargos/server.properties`. Para desfazer esta etapa, desligue o servidor, mova os três novos JARs e suas pastas para fora de `plugins` e restaure esse arquivo. Preserve os dados existentes de ViaVersion, ViaBackwards e dos mundos.
