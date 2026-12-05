# Resource pack da Rede Orbit

## Estrutura

- `RedeOrbit-Tags/assets/minecraft/font/default.json`: fontes bitmap e glifos.
- `RedeOrbit-Tags/assets/minecraft/textures/tags/`: badges dos cargos.
- `RedeOrbit-Tags/assets/minecraft/textures/logo/`: logos Orbit e SMP.
- `RedeOrbit-Tags/assets/minecraft/textures/icons/`: ícones, como voz.
- `RedeOrbit-Tags/assets/orbit/`: modelos e texturas do seletor de modo.
- `rank-badges/` e `branding/`: imagens fonte; não entram no pacote final.
- `bitmap-glyphs.json`: mapa editável de imagem, caractere, `ascent` e `height`.

O exemplo enviado usa o mesmo sistema bitmap e uma organização útil por `tags/` e `logo/`. Mantivemos a estrutura de pastas e não copiamos o `pack.mcmeta` do exemplo: ele declara `pack_format: 9`, antigo para o servidor atual.

## Glifos editáveis

`file` em `bitmap-glyphs.json` aponta para um caminho relativo a `assets/minecraft/textures/`, por exemplo `logo/orbit-wordmark.png`. `chars` aceita codepoint hexadecimal (`E009`) ou caractere direto (`@`). Para imagem dividida horizontalmente, informe caracteres na ordem das partes, da esquerda para a direita.

- Orbit pequeno: `E009`.
- Orbit grande: `E00A`.
- SMP: `E00B` (banner inteiro em um caractere).
- Ícone de voz: `E028`.

O gerador valida imagens, codepoints, conflitos e dimensões. Mapeamentos antigos que usam os mesmos caracteres são removidos para evitar glifos duplicados e quadrados vazios.

Para atualizar o banner SMP, rode `resource-pack/preparar-glifo-smp.ps1`. Ele gera uma textura bitmap de `256x131` a partir de `branding/smp-banner-source.png`.

## Gerar e instalar

1. Exporte badges para `Downloads` e rode `resource-pack/integrar-emblemas.ps1`.
2. Rode `node resource-pack/generate-premium-badges.mjs` para gerar os badges Eclipse, Astral, Quasar e Oblivion.
3. Rode `node criar-tags.mjs` para atualizar badges e gerar os comandos dos prefixos.
4. Rode `node resource-pack/gerar-glifos.mjs` para aplicar `bitmap-glyphs.json` a `default.json`.
5. Rode `resource-pack/compactar.ps1` para gerar o ZIP, atualizar o SHA-1 em `server.properties` e copiar o ZIP para a pasta local de resource packs.

O servidor precisa reiniciar para OrbitAdmin carregar o novo SHA-1. Depois, clientes conectados podem usar `/textura`.

## Cargos

DONO roxo, ADMIN vermelho, MOD ciano, SUPORTE amarelo, PARCEIRO vermelho claro, OBLIVION dourado (`#FFBF00`), QUASAR ciano (`#00D5FF`), ASTRAL violeta (`#B44AFF`) e ECLIPSE coral (`#FF304F`). Jogador sem cargo usa nick cinza e sem badge.

## LuckPerms

Para migrar os quatro grupos existentes sem perder membros, execute `migrar-cargos-premium-console.txt` linha a linha no console do servidor. Ele cria um backup, troca os vínculos dos grupos e aplica prefixos sem importar dados parciais. Para reverter apenas os prefixos bitmap, use `reverter-tags-console.txt`.
