# WorldGuard — Rede Orbit

## Instalado

- WorldGuard 7.0.21, compatível com Paper 26.3.
- Dependência WorldEdit Bukkit já instalada: 7.4.6.
- O JAR está em `plugins/worldguard-bukkit-7.0.21.jar`.

WorldGuard exige servidor Bukkit/Paper e WorldEdit Bukkit. Consulte [instalação oficial](https://worldguard.enginehub.org/en/latest/install/) e [permissões oficiais](https://worldguard.enginehub.org/en/latest/permissions/).

## Ativar e aplicar cargos

1. Inicie/reinicie o servidor para carregar o JAR. Não use `/reload` para instalar plugin.
2. No console, execute `lp import orbit-tags-visuais` (sem `/`). Esse arquivo importa também permissões WorldGuard para os grupos.
3. Confirme o carregamento no log: `WorldGuard` deve aparecer na lista de plugins ativos.

## Permissões preparadas

- `dono` e `admin`: `worldguard.*`, acesso completo ao WorldGuard, incluindo bypass de regiões.
- `mod`: ferramentas de seleção, consulta e gerenciamento de regiões/flags; sem bypass geral.
- `suporte`: seleção e consulta de regiões; sem alterar flags ou ignorar proteção.
- `parceiro`, `oblivion`, `quasar`, `astral`, `eclipse` e `default`: sem comandos administrativos do WorldGuard.

As regiões ainda precisam ser criadas no mapa. Um jogador comum não recebe acesso de construção automaticamente numa região protegida.

## Começo rápido

Com permissão de administrador:

```text
//wand
/rg define nome-da-regiao
/rg flag nome-da-regiao pvp deny
/rg flag nome-da-regiao block-break deny
/rg flag nome-da-regiao block-place deny
```

`//wand` marca os dois cantos; `/rg define` cria região. Para deixar admins construírem numa região mesmo com bloqueios, adicione-os como membros: `/rg addmember nome-da-regiao NICK`.
