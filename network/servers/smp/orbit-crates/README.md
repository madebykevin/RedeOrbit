# OrbitCrates

Plugin separado para caixas e itens sazonais do SMP. Recompensas físicas continuam sujeitas às regras normais de perda do SMP. Recompensas com `cosmetic-type` são desbloqueios persistentes da coleção e podem ser equipadas nos mundos permitidos. Pets e acessórios atuais são `ItemDisplay` sem colisão, não mobs articulados.

Consulte [UNIVERSAL-CAIXAS.md](UNIVERSAL-CAIXAS.md) para configuração por coleção, temporadas, bundles, probabilidades, painel, importação/exportação e limitações atuais. Modelos vazios de Páscoa, Halloween e Ano-Novo ficam em `templates/seasonal/`.

## Instalação

1. Compile com `./build.ps1` e copie `build/OrbitCrates-1.0.0.jar` para `plugins/` quando o servidor estiver desligado.
2. Reinicie o servidor para carregar o plugin.
3. Os menus iniciais são criados no CustomMenus com escopo `smp_`; edite visual e disposição com `/menus edit smp_orbit_crates_store` e `/menus edit smp_orbit_crate_sazonal`.
4. No flutuante sazonal, use a ação `caixas abrir sazonal`.

## Comandos

- `/caixas loja` ou `/caixas`: abre a vitrine.
- `/caixas abrir <id>`: abre o menu da caixa.
- `/caixas chave dar <jogador> <id> [quantidade]`: entrega chaves para testes (equipe).
- `/caixas reload`: recarrega `plugins/OrbitCrates/config.yml`.
- `/caixas admin`: abre o painel CustomMenus (permissão `orbitcrates.admin`).
- `/caixas sazonal <tema> <ano> adicionar [id]`: equipe salva na coleção a cópia do item que está segurando.
- `/kit sazonal <tema> <ano>`: abre o catálogo daquele ano (equipe).

## Configuração

`config.yml` define IDs, nome, chave, ícone, moeda/preço, pesos e recompensas. Moeda inicial disponível para compra é `LUMENS`. Cada recompensa aceita material, quantidade, MiniMessage no nome/lore, encantamentos, `item-model` e `cosmetic-id`. O valor `cosmetic-id` é gravado na cópia física do item, que pode ser perdida no SMP; `item-model` aponta para um modelo no pacote de recursos, por exemplo `orbit:cosmetics/reindeer_axe`. A textura visual precisa existir no resource pack para esse identificador.

As coleções ficam em `seasonal-kits.<tema>.<ano>.items`, permitindo manter `natal.2026` e `natal.2027` separados.
