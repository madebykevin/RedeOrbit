# OrbitCosmetics - Loja de Éteres

Loja de cosméticos permanentes pagos com Éteres. A posse é global: o que o jogador compra em um servidor vale em todos
(tabelas `orbit_cosmetics_owned` e `orbit_cosmetics_equip` no MariaDB compartilhado, o mesmo banco do OrbitStats, lido de
`network/orbit-stats.yml`). Cada servidor só apresenta os efeitos. Os Éteres vêm do serviço do OrbitAdmin.

## Comandos (português e inglês)

| Comando | Aliases | Função |
| --- | --- | --- |
| `/eterloja` | `/eterstore`, `/etherstore`, `/ethershop`, `/lojadeeters`, `/loja-eters`, `/eloja` | Abre a loja |
| `/emote [id\|lista\|parar\|aceitar] [jogador]` | `/emotes`, `/dancar`, `/animacao`, `/dance`, `/emotar` | Usa um emote que você possui |
| `/aura [id\|lista\|remover\|vista\|previa <id\|n>]` | `/auras`, `/auraorbit`; `previa` também como `preview` e `testar` | Ativa ou remove uma aura; `vista` alterna o modo terceira pessoa (o dono vê a aura inteira); `previa` mostra qualquer aura, mesmo sem tê-la, só para o jogador por `auras.previa-segundos` (padrão 15) |
| `/skinferramenta [id\|lista\|remover]` | `/toolskin`, `/skinarma`, `/skinitem`, `/skinsferramenta`, `/skinarmadura`, `/armorskin`, `/weaponskin` | Aplica uma skin de arma ao item na mão ou uma skin de armadura às peças vestidas; `remover` tira do item na mão ou, se ele não tiver skin, da armadura vestida |
| `/orbitcosmeticos <status\|recarregar\|dar\|tirar>` | `/cosmeticosadmin`, `/ocosmeticos` | Administração (`orbitcosmeticos.admin`) |
| `/visualvip <eclipse\|astral\|quasar\|blazar\|hypernova\|oblivion\|remover>` | `/vipvisual`, `/visualkit`, `/kitvisual`, `/vipskin`, `/visualdevip` | Staff (`orbitcosmeticos.admin`): aplica o visual de um VIP nas peças vestidas e no item da mão (armadura, espada, machado, escudo, arco, maça ou tridente) |

Subcomandos de `/eterloja`: `cat <emotes|auras|skins>`, `combo`, `diario <n>`, `item <cat> <n>`, `saldo`.

## Catálogo (preços em Éteres, editáveis em `config.yml`)

- **Emotes (10):** desligados por enquanto (`emotes.ativo: false`).
- **Auras (16), por faixa de elaboração:**
  - Básicas: Vaga-lumes 350, Brasas Vivas 400, Maré Cristalina 400, Chuva de Estrelas 450, Cristais de Gelo 500.
  - Intermediárias: Constelação 700, Cometas 750, Nebulosa 800, Aurora 900, Halo Celestial 900.
  - Elaboradas: Pulso Solar 1.400, Lótus Lunar 1.500, Anel Orbital 1.600, Runas Arcanas 1.800.
  - Prestígio: Eclipse 2.800, Asas Celestiais 4.000.
- **Skins de arma (13):**
  - Espadas: Sabre Aurora 1.600, Espada Cósmica 1.500, Lâmina Supernova 2.200, Espada do Eclipse 2.500, Gume do Buraco Negro 3.000.
  - Machados: Machado de Europa 1.600, Machado Nebuloso 1.800, Machado Meteoro 1.800.
  - Picaretas: Picareta Estelar 1.200, Picareta Asteroide 1.200, Picareta Quasar 2.000.
  - Arco Constelação 2.200 (arco, não besta) e Maça Pulsar 2.800.
- **Skins de armadura (3, valem para o conjunto):** Armadura Nebulosa 3.000, Traje Astronauta Orbit 3.500, Armadura Supernova 4.000.

## Desconto de coleção

Cada aura que o jogador já tem tira 3% do preço das próximas auras, até 30% (`colecao.percentual-por-aura` e `colecao.maximo`).
Nas ofertas do dia soma com o desconto do dia, até 90%. O botão mostra "(-X% coleção)".

## Banners

- **Banner (combo):** 4 itens com 25% de desconto sobre os que o jogador ainda não tem. Cada banner fica no ar por `combo.dias` (14 = 2 semanas), contados de `combo.inicio`, e depois vem o próximo de `combo.rotacao` (em ciclo). Sem rotação, vale `combo.itens`.
- **Loja rotativa (ofertas do dia):** 6 itens com 20% de desconto, trocados à meia-noite (horário de Brasília) seguindo `diario.rotacao` em ciclo, a partir de `combo.inicio`. É a mesma em todos os servidores.

## Regras de emote

- Bloqueados em combate (15 s depois de dar ou levar dano de jogador) e nos servidores `emotes.servidores-bloqueados` (padrão: randomkits e bridge).
- Cancelam ao andar ou levar dano. Recarga de 3 s. Não rodam em veículo, planando, nadando, voando ou dormindo.
- Em dupla: quem convida precisa ter o emote; o convidado aceita com `/emote aceitar` (20 s, até 6 blocos de distância) e não precisa comprar.

## Auras e texturas

As auras usam partículas vanilla (cor, movimento e padrão próprios). Elas não alteram nenhuma textura de partícula do jogo.
Uma textura de partícula é global por tipo de partícula: não dá para valer só para uma aura, e trocá-la mudaria o efeito
original em todo o jogo. Por isso cada aura também tem sprites próprios: entidades `item_display` com o modelo
`orbit:aura/<id>`, que só existem para quem tem a aura equipada.

- Texturas geradas por `resource-pack/gerar-auras.mjs` (128x128, modelo de plano fino, 21 sprites para 16 auras; algumas ficam deitadas no chão, outras nas costas) em `RedeOrbit-Tags/assets/orbit/` (texturas, modelos e `items/aura/<id>.json`). Depois rode `resource-pack/compactar.ps1`.
- Config: `auras.sprites` (liga ou desliga os sprites) e `auras.sprites-visiveis-para-dono` (se o dono vê os próprios sprites).
- Em primeira pessoa o dono só vê a aura atrás da linha do olhar e longe dos olhos (`auras.raio-olhos`); os outros veem tudo.
- Sem o pack carregado (`/textura`), o jogador vê só as partículas.
- Prévia (clique direito no menu de auras ou `/aura previa <id|número>`): o menu fecha e a aura aparece por 15 s só para o jogador. Partículas vão só para ele e os sprites nascem invisíveis para os outros; ele vê a aura inteira também em primeira pessoa. Uma prévia nova troca a anterior; no fim, o jogador recebe um aviso. Não funciona em `auras.servidores-bloqueados`.
- Para trocar o visual, edite o PNG ou o gerador e recompacte o pack; reinicie os backends para o novo hash.

## Skins de arma e de armadura

O desbloqueio é global, mas a skin só vai para um item que o jogador possui no servidor onde está. Hoje ela grava a skin
na descrição do item (e no PDC) e, com `skins.aplicar-modelo: true` (padrão), troca o modelo do item para `orbit:skin/<id>`.
As texturas são geradas por `resource-pack/gerar-skins.mjs`: cada skin tem silhueta própria desenhada por código em 32x32
e é animada (20 quadros numa tira vertical + `.png.mcmeta`). Para ver uma prévia ampliada, passe uma pasta:
`node resource-pack/gerar-skins.mjs <pasta>`. Depois rode `resource-pack/compactar.ps1` e, como a loja usa o primeiro
quadro de cada skin, `node orbit-cosmetics/tools/gerar-loja.mjs`. A pasta `source-originals/skin-base` não é mais usada.
O arco tem quatro texturas (parado e `_pulling_0` a `_pulling_2`) e a definição de item segue a do vanilla. A maça usa a pose
de `minecraft:item/handheld_mace`. Não há skin de tridente: na mão ele usa um modelo 3D especial e, arremessado, sempre aparece
vanilla.

Armadura: a skin vale para o conjunto e vai para todas as peças vestidas (qualquer material; elytra, abóbora e cabeças
ficam de fora). Cada peça ganha o ícone `orbit:skin/<id>-capacete`, `<id>` (peitoral), `<id>-calca` ou `<id>-botas` e o
componente `equippable` com o equipment `orbit:<id>`, copiado do vanilla da peça (slot, som, regras); remover a skin volta
o componente ao padrão. Gerador: `resource-pack/gerar-armaduras.mjs` (camadas vestidas em 128x64, o dobro do vanilla, e
ícones em 32x32), a partir das bases vanilla de diamante em `source-originals/armor-base` (client 26.3). Armadura vestida não
anima. Clientes antigos (via ViaBackwards) veem a armadura normal.

Trava de dono: o item guarda o UUID de quem aplicou a skin (PDC `skin-dono`). Se o item chega a outro jogador (pegar do
chão, clicar num baú, trocar de slot, fechar um inventário ou entrar no servidor), a skin sai e o item volta ao normal.
O jogador recebe o aviso "A skin deste item pertence a outro jogador e foi removida." O dono pode aplicar a skin em
outro item quando quiser. Itens com skin da versão antiga, sem dono gravado, perdem a skin na primeira checagem.

## Visual dos kits VIP

Cada VIP tem um visual próprio para os itens dos kits, no estilo do card da loja do site. Só a aparência muda: material,
proteção, encantamentos e durabilidade continuam os do item. Esses visuais não são vendidos na `/eterloja`.

- Armadura: conjuntos `vip-<vip>` em `resource-pack/gerar-armaduras.mjs` (ícones `orbit:skin/vip-<vip>[-peça]` e equipment `orbit:vip-<vip>`).
- Coroa (Oblivion e Blazar): modelo 3D `orbit:vip/coroa-<vip>` em `resource-pack/gerar-coroas.mjs`. O capacete fica com esse
  modelo e com equippable sem asset, então o jogo desenha a coroa na cabeça; a proteção do capacete continua valendo.
- Armas: espada e machado de cada VIP em `resource-pack/gerar-skins.mjs` (`orbit:vip/<vip>-espada` e `-machado`), na cor do
  tema e diferentes das skins da loja. Valem para qualquer material (madeira a netherite). A espada do Oblivion é maior.
- Arma especial (mesmo script): arco do Quasar e do Blazar (`-arco`), maça do Hypernova (`-maca`) e cajado do Astral,
  aplicado no tridente (`-cajado`): ícone plano no inventário e modelo 3D na mão (geometria e poses do tridente vanilla,
  em `gerar-escudos.mjs`). Lançado, o tridente fica escondido e um display do cajado acompanha o voo (`VipTridents`).
- Escudo de cada VIP em `resource-pack/gerar-escudos.mjs` (`orbit:vip/<vip>-escudo`): modelo de blocos com a geometria e as
  poses do escudo vanilla, trocando de pose ao defender. Padrões de estandarte não aparecem nesses escudos.
- `/visualvip <vip>` grava o visual nos itens. Como os componentes ficam no item, um kit do SMP salvo no editor já sai com o visual.
- Prontos: Eclipse (elmo aberto), Astral e Quasar (capuz), Blazar (coroa pequena), Hypernova (capacete fechado) e Oblivion (coroa). Espada, machado e escudo de todos e as armas especiais prontos. O Eclipse ainda não tem arma especial. Falta o suporte no `premium-kits.yml` do RandomKits.

## Menus

- Draw do DialogEngine (para 1.21.6+): só a loja principal. Auras (`eterloja_auras`) e skins (`eterloja_skins`) abrem no CustomMenus para todas as versões, por enquanto. Os draws antigos dessas duas telas no lobby, com o trabalho do Studio, foram guardados em `network/servers/lobby/plugins/DialogEngine/desativados/orbit/`.
- A loja principal tem uma tela por banner e por dia da rotação (`eterloja_b<banner>_d<dia>`), porque o DialogEngine desenha a tela como imagem fixa e só o texto com placeholder muda ao vivo. Cada tela traz as imagens dos itens do banner e os cards da loja rotativa daquele dia (imagem, nome, faixa e botão com o preço). O plugin abre a tela de hoje; se ela não existir, abre o CustomMenus.
- As telas são geradas por `node orbit-cosmetics/tools/gerar-loja.mjs` a partir do modelo `orbit-cosmetics/resources/drawn/eterloja.template.yml` (o visual que o dono ajustou no Studio, com os marcadores `#@BANNER@`, `#@CARDS@` e `#@IMAGES@`). As imagens vêm das texturas das auras e das skins do resource pack. Mudou a rotação no `config.yml` ou o visual no modelo: rode o gerador, copie `resources/drawn/eterloja_b*_d*` para `plugins/DialogEngine/drawn/orbit/` de cada servidor e rode `/de reload` (precisa de internet).
- CustomMenus: `eterloja` (alternativa para clientes sem diálogos nativos), `eterloja_auras` e `eterloja_skins` (espadas, machados e picaretas, arco e maça, armaduras).
- Fonte em `orbit-cosmetics/resources/`, gerada por `node orbit-cosmetics/tools/gerar-menus.mjs` (o layout das skins fica em `SKIN_LAYOUT`). Os ícones das skins usam a chave `item-model: orbit:skin/<id>` do CustomMenus, que mostra a textura da skin; sem o resource pack, aparece o material. Copiar para `plugins/CustomMenus/menus/` de cada servidor.
- O visual é base escura simples; o ajuste final é feito no Studio (`/de edit`).

## Placeholders (`%orbitloja_*%`)

`balance`, `combo_label`, `combo_items`, `combo_price`, `combo_reset`, `daily_reset`, `daily_N_label`, `daily_N_desc`, `daily_N_price`,
`emote_N_label`, `aura_N_label`, `skin_N_label` (e `_desc`), `aura_active`.

Para lore do CustomMenus (texto já quebrado com `\n`, linhas de até 32 caracteres): `combo_items_lines` (um item por linha, `✔` nos que o jogador já tem) e `<cat>_N_desclines` / `daily_N_desclines`. Os placeholders de uma linha só continuam valendo para o draw.

## Distribuição

Compilar com `orbit-cosmetics/build.ps1`, copiar o JAR para `network/dist/`, rodar `network/deploy.ps1` e `-Apply`, reiniciar os backends.
