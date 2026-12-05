# OrbitKits: kits separados por modo

O núcleo fica no OrbitSMP. Cada catálogo usa `modes.<modo>.kits.<kit>` em `plugins/OrbitSMP/kits.yml`; IDs são sempre `modo:kit`. Nomes iguais em modos diferentes são independentes. A resolução consulta `OrbitAdmin.resolveGameMode(World)` e só usa o fallback SMP quando o mundo está explicitamente configurado no OrbitSMP. Sem modo confiável, não há entrega.

## Comandos
- `/kits` abre catálogo do modo atual; `/kit` usa `default-kit` configurado para o modo.
- `/kit <nome>` busca apenas no catálogo do modo atual; `/kit preview <nome>` abre prévia.
- `/kits add <nome>` captura o inventário do modo atual. `/kits update <nome>` substitui conteúdo existente.
- `/kits edit <nome>` abre editor de slots: 0–35 inventário, 36–39 armadura, 40 mão secundária, 49 salvar, 45 cancelar.
- `/kits mode <modo> add|update|edit|remove|rename|duplicate|list ...` administra outro catálogo explicitamente.
- `/kits mode <modo> policy disabled|claim|select` define política; `setdefault <kit>`, `permission <kit> <permissão>` e `cooldown <kit> <segundos>` configuram regras.
- `/kits admin` abre editor visual para escolher modo e kit; os comandos acima continuam disponíveis.
- Os mesmos subcomandos administrativos podem ser usados sob `/smp kit` para manter compatibilidade.

## Configuração e permissões

`mode-settings.<modo>` aceita `enabled`, `policy` (`disabled`, `claim` ou `select`), `default-kit`, `cooldown-seconds` e `defaults-by-permission`. Exemplo:

```yaml
mode-settings:
  smp:
    enabled: true
    policy: claim
    default-kit: basico
    cooldown-seconds: 86400
    defaults-by-permission:
      - permission: orbit.eclipse
        kit: eclipse
modes:
  smp:
    kits: {}
```

Cada kit usa `orbitkits.kit.<modo>.<kit>` por padrão; use `permission` para trocar nó. Admins precisam de `orbitsmp.admin.kit` (já usado pela rede) ou `orbitkits.admin`. RandomKits permanece isolado e não aceita política OrbitKits. Lobby e Creative ficam desativados por padrão.

## Inventários e integração

A captura mantém cópias serializadas dos 36 slots, armadura, offhand e metadados; não remove itens do administrador. `OrbitKitsAPI` é publicado no Bukkit ServicesManager. Plugins usam `resolveMode`, `listKits`, `getDefaultKit`, `canClaim`, `getCooldownMillis`, `getKitContents`, `selectKit`, `deliverSelectedKit` e `deliverKit`, sempre passando o modo. As consultas de cooldown/claim são assíncronas. Em modo `select`, a API do minigame deve entregar o kit no início da partida, chamando `deliverSelectedKit(player, modo, matchId)`; a seleção feita pelo comando `/kit <nome>` vale para a próxima partida (`next`). Chamadas que alteram inventário devem ocorrer na thread principal do servidor.

SkyWars/BedWars só receberão kit na partida após integração do plugin de partida com essa API. Este servidor não tem callback de partida demonstrado neste código. Não habilite `claim` em minigame se o jogo exige seleção pré-partida.

## Migração

Kits antigos em `kits.<nome>` são copiados para `modes.smp.kits.<nome>` com backup `kits.yml.before-universal-<timestamp>.bak`; fonte antiga não é apagada. O formato legado contém itens achatados, então a migração preserva item e metadado, mas não consegue reconstruir slots/armadura que não foram armazenados.
