# Orbit Crates — escopo e operação

## Etapa das chaves Orbit — 24/11/2026

As cinco chaves configuradas agora têm `item-model` próprio e PNG/modelo/item-definition no resource pack oficial:

- `sazonal` → `orbit:crates/keys/natalina`
- `nebulosa` → `orbit:crates/keys/nebulosa`
- `singularidade` → `orbit:crates/keys/singularidade`
- `antimateria` → `orbit:crates/keys/antimateria`
- `supernova` → `orbit:crates/keys/supernova`

O material vanilla e o PDC `crate_key` de cada chave permanecem iguais. O plugin aplica o modelo configurado ao criar/dar/comprar a chave e o usa também no botão de abertura. A Trial Key vanilla não foi alterada. PNGs são 64×64 com transparência; definições ficam em `assets/orbit/items/crates/keys/`, modelos em `assets/orbit/models/item/crates/keys/` e texturas em `assets/orbit/textures/item/crates/keys/`.

Validação desta etapa: catálogo sazonal contém 40 recompensas (machadinha existente preservada, 17 recompensas físicas já cadastradas e 22 novos desbloqueios cosméticos); os cinco modelos de chave também permanecem configurados. O JAR de staging precisa ser carregado e os itens vistos no cliente antes de publicar.

## O que existe hoje

Atualização de recompensas: cada item dentro de `items:` aparece individualmente no catálogo, inclusive cada peça dos kits permanentes. Recompensas repetidas podem sair novamente; após a primeira obtenção, seu peso passa a ser `collection.duplicate-weight-multiplier` (padrão `0.15`, 15% do peso original). A equipe pode entregar um prêmio específico com `/caixas recompensa dar <jogador> <caixa> <recompensa> [quantidade]`; kits são entregues completos e exigem espaço para todos os itens.

O `OrbitCrates` existente foi ampliado com configuração por caixa, IDs persistentes de coleção, estados de publicação, janela de temporada, pesos de sorteio, bloqueio opcional de repetição, recompensa em item ou conjunto de itens, roleta do CustomMenus, transações pendentes, cópia/exportação/importação de definições e modelos de temporada. A coleção histórica antiga de `sazonal` é migrada para `orbit:christmas_2026` sem apagar os registros.

As caixas permanentes continuam na configuração existente. Uma nova definição começa em `DRAFT`; a loja oculta caixas que ainda não estão disponíveis. O resultado é escolhido e gravado no servidor antes da animação. A abertura verifica espaço para todos os itens, registra a chave consumida e mantém uma transação recuperável em caso de logout/reinício.

## Limites conhecidos, sem fingir recursos

- A roleta atual é visual e reutiliza a interface do CustomMenus; ainda não oferece skins independentes de fundo, marcador, som e partículas por tema.
- A prévia de recompensas usa catálogo paginado; cada peça de um conjunto aparece como item separado, com o nome do kit na descrição.
- Conjuntos são suportados como uma recompensa com a seção `items:`. Não há validação visual de armadura/modelo nem garantia transacional entre o inventário Bukkit e os arquivos do plugin diante de falha física de disco.
- Os 22 cosméticos novos têm desbloqueio persistente na coleção, ícone/modelo próprio e slots equipáveis. Pets/companheiros e acessórios são `ItemDisplay` sem colisão que seguem o jogador; não são mobs articulados. Auras, rastros, gadgets, teleporte, abate e vitória têm efeitos específicos. `Nevasca Festiva` dispara ao derrotar o Ender Dragon.
- `Espírito Natalino` e `Guardião da Noite Feliz` estão cadastrados como tipo `title`, mas ainda não são exibidos no chat, TAB ou nametag; não alterei esses sistemas para evitar sobrescrever tags de cargo/clã.
- Modelos de itens cosméticos usam arte pixelada extrudada com pouca espessura; não são modelos Blockbench complexos. Os dois conjuntos têm texturas de equipamento humanoide e encantamentos definidos. Aparência equipada ainda precisa de conferência no cliente.
- A coleção contém 40 IDs únicos: machadinha existente, dois conjuntos, armas/ferramentas/escudo/Elytra já cadastrados e 22 cosméticos adicionados. Cada conjunto é uma recompensa com quatro peças; Elytra continua item físico normal.
- A administração cria rascunhos, alterna rascunho/ativo, arquiva, clona e importa/exporta. A edição detalhada de catálogo, datas, tema e probabilidades ainda é feita em `plugins/OrbitCrates/config.yml`; o painel não possui um editor interativo de todos esses campos.
- PNGs dos 22 cosméticos, definições de item/modelo, cinco chaves e modelos/texturas de equipamento estão no resource pack oficial. Textura já baixada pelo cliente exige atualização/novo download do pack.
- Não foram simulados os 54 cenários no Minecraft. Build e integridade dos arquivos não substituem teste visual e funcional no servidor.

## Configuração de uma caixa

Cada entrada dentro de `crates:` tem ID estável, nome, ícone, chave, compra, coleção, tema, agenda, roleta e mapa de recompensas. Exemplo de recompensa única:

```yaml
rewards:
  machado_sombrio:
    weight: 8
    material: DIAMOND_AXE
    amount: 1
    name: "<gradient:#6b21a8:#f97316><bold>Machado Sombrio</bold></gradient>"
    lore: ["<gray>Machado temático."]
    item-model: orbit:seasonal/halloween_2027/items/machado_sombrio
    cosmetic-id: halloween_2027.machado_sombrio
    enchants:
      sharpness: 2
```

`weight` é peso relativo entre os prêmios, não uma porcentagem de raridade predefinida. Se o jogador já recebeu aquele prêmio na coleção, o peso efetivo é multiplicado por `collection.duplicate-weight-multiplier` (padrão `0.15`). Assim a repetição continua possível, com chance menor.

Exemplo de conjunto recebido como uma única recompensa:

```yaml
rewards:
  conjunto_halloween:
    weight: 1
    name: "<dark_purple>Conjunto Halloween"
    material: PAPER
    amount: 1
    items:
      capacete:
        material: DIAMOND_HELMET
        amount: 1
        name: "<dark_purple>Elmo Sombrio"
        enchants: {protection: 2}
      botas:
        material: DIAMOND_BOOTS
        amount: 1
        name: "<dark_purple>Botas Sombrias"
```

Todos os componentes precisam caber no inventário. A caixa preserva a conquista mesmo se o item físico for perdido. O bundle atual suporta itens com material, quantidade, nome, lore, modelo e encantamentos.

## Temporadas e estados

- `DRAFT`: oculto e não abre.
- `ACTIVE`: disponível enquanto a janela configurada permitir.
- `SCHEDULED`: exige `season.start`; começa no horário informado.
- `ARCHIVED`: oculto, mantendo a definição e histórico.

Datas devem ser instantes ISO-8601, por exemplo `2027-10-01T03:00:00Z`. `season.timezone` é validado e registrado como configuração da temporada; o instante ISO inclui o deslocamento de UTC. Para reabrir a mesma coleção, mantenha seu `collection.id`. Para criar uma coleção nova, use outro ID, como `orbit:halloween_2027`.

O botão de estado no painel alterna `ACTIVE` e `DRAFT`; agendamento e arquivamento são definidos pela configuração/botão de arquivar. Desativar uma caixa não remove chaves ou coleção.

## CustomMenus e administração

`/caixas admin` abre o painel (permissão `orbitcrates.admin`, padrão OP). Criar rascunho pede `id;nome;material_caixa;material_chave`. Detalhes permitem clonar, alternar estado, arquivar e exportar. Importar aceita somente um nome `.yml` dentro de `plugins/OrbitCrates/exports/`, valida materiais/pesos/IDs e nunca sobrescreve uma caixa existente. Arquivos importados são tratados como YAML, não como código.

Após editar `plugins/OrbitCrates/config.yml`, use `/caixas reload`. Antes de ativar, mantenha um backup e confira o catálogo, peso, item-model e IDs. O painel de caixas e os menus de loja/prévia são menus do CustomMenus existentes; a aparência pode ser ajustada no editor de menus.

## Tutorial: Caixa de Halloween 2027

1. Faça backup de `plugins/OrbitCrates/config.yml`.
2. Copie `templates/seasonal/halloween-2027.yml` para dentro de `crates:`. O bloco começa em `halloween_2027:` e fica como rascunho vazio.
3. Defina a janela em `season.start` e `season.end` usando ISO-8601; mantenha `status: DRAFT` durante a edição.
4. Adicione recompensas reais sob `rewards:`. Use IDs únicos, materiais válidos, `weight > 0`, e `items:` para bundles.
5. Para usar textura, crie o PNG/modelo no resource pack oficial e referencie o ID namespaced em `item-model`. Essa configuração não cria o asset.
6. Configure `collection.id: orbit:halloween_2027` e `duplicate-weight-multiplier: 0.15` para reduzir a chance de repetição. Não reutilize ID se quiser progresso independente.
7. Escolha `theme: halloween`, ligue/desligue `roulette.enabled` e ajuste `duration-ticks`. A troca do tema altera metadados; os elementos visuais específicos do tema ainda não são suportados.
8. Execute `/caixas reload`, revise no CustomMenus e teste com uma chave de teste em ambiente de teste.
9. Só depois de conferir os itens, altere `status` para `ACTIVE` ou `SCHEDULED` e recarregue.

Sem alterar Java, é possível criar/editar definição YAML, itens e bundles suportados, janela, pesos, identidade da coleção e metadados de modelo. O fluxo completo de editor gráfico, pets/auras e criação/publicação automática de assets permanece pendente.

## Arquivos de modelo

Os arquivos `templates/seasonal/easter-2027.yml`, `halloween-2027.yml` e `new-year-2027.yml` são exemplos vazios em rascunho. Eles não são caixas publicadas e não anunciam prêmios/recursos inexistentes.
