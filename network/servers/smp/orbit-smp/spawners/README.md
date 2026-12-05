# Spawners Evolutivos do Orbit SMP

O módulo `net.redeorbit.smp.spawners.SpawnerModule` registra spawners especiais identificados por UUID e guarda o estado em `plugins/OrbitSMP/spawners.db`. Spawners vanilla sem esse UUID continuam usando a mecânica normal do Minecraft. O módulo só permite compra e colocação nos mundos reconhecidos pelo OrbitSMP como SMP.

## Atalhos

- `/spawners loja` abre a loja no CustomMenus.
- `/spawner info` mostra o spawner especial mirado/selecionado.
- `/spawner autorizar <jogador>` e `/spawner revogar <jogador>` controlam acesso, como proprietário.
- `/spawner admin give <jogador> <galinha|esqueleto|blaze|zumbi|breeze|porco> [quantidade]` concede itens de teste/operação.
- `/spawner admin inspect` consulta o spawner mirado.
- `/spawner admin setlevel <1-5>` altera o nível do spawner selecionado.
- `/spawner admin stats` e `/spawner admin reload` mostram métricas e recarregam `spawners.yml`.

Comandos administrativos exigem `orbitsmp.spawners.admin` e Admin Mode ativo para jogadores. A permissão `orbitsmp.spawners.use` é pública.

## Configuração inicial

Edite `plugins/OrbitSMP/spawners.yml`. Os preços da loja começam em `-1` deliberadamente: defina os preços em Lumens antes de vender. Ajuste também espécies, chances/quantidades de drops, XP, raio, limites e custos de melhoria. Recarregue com `/spawner admin reload`.

O padrão acumula virtualmente uma criatura a cada 30/25/20/15/10 segundos nos níveis 1–5, mesmo sem jogadores próximos. O limite de armazenamento é 10.000; se o chunk descarregar, o tempo decorrido é contabilizado quando ele voltar a carregar, sem manter chunks forçados. O mob de representação aparece somente perto de jogadores e pode ser desligado no botão `Visual do mob` do gerenciador; isso não afeta o estoque. O menu é aberto clicando com o botão direito no bloco do spawner especial. Os itens e XP ficam guardados no spawner; o menu permite retirar loot/XP e comprar melhorias com esmeraldas e diamantes.

## Verificação manual no servidor de testes

1. Configure preços positivos e reinicie o servidor com o JAR novo.
2. Compre um spawner especial, coloque-o em mundo SMP e confira nível/tipo no menu.
3. Confirme que ele acumula sem criar mobs físicos em massa; saia do raio e confirme que a representação some sem zerar o estoque.
4. Teste quantidade por golpe, armazenamento e resgate de loot/XP, incluindo inventário cheio.
5. Melhore os níveis com os materiais exigidos e confira intervalo/custos.
6. Teste proprietário/autorizado, outro jogador, Silk Touch, remoção, explosões e pistões.
7. Confirme que spawners naturais em dungeon/trial chamber continuam vanilla.
8. Reinicie e confirme persistência do estoque, XP, loot, melhorias e acessos.

O teste de build não substitui esses fluxos em servidor Paper real. O salvamento é periódico/assíncrono; portanto, a entrega simultânea de inventário e persistência SQLite não oferece garantia transacional contra queda abrupta do processo em cada ponto de resgate.
