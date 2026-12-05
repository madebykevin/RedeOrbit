package net.redeorbit.smp.quest;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Built-in, editable catalogue. Each objective uses an event type implemented by QuestModule. */
final class QuestCatalog {
    enum Period { DAILY, WEEKLY, MONTHLY }
    enum Type { CRAFT, MINE, KILL, HARVEST, PLANT, BREED, FISH, WALK, BIOME, SMELT, ENCHANT, PAY, MARKET_BUY, MARKET_SELL, TRADE }
    record Objective(String id, Type type, String target, long amount) {}
    record Definition(String id, Period period, String name, String description, String category, Material icon,
                      long rewardCents, long rewardEthers, int weight, int difficulty, boolean enabled,
                      String logic, List<Objective> objectives) {}

    private final Map<String, Definition> definitions = new LinkedHashMap<>();
    private final EnumMap<Period, List<Definition>> periods = new EnumMap<>(Period.class);
    private QuestCatalog(boolean seedDefaults) { for (Period p : Period.values()) periods.put(p, new ArrayList<>()); if (seedDefaults) seed(); }

    static QuestCatalog load(File folder) throws IOException {
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("Não foi possível criar a pasta quests");
        QuestCatalog result = new QuestCatalog(false);
        QuestCatalog defaults = new QuestCatalog(true);
        for (Period p : Period.values()) {
            File file = new File(folder, p.name().toLowerCase(Locale.ROOT) + ".yml");
            if (!file.exists()) defaults.writeDefaults(file, p);
            else defaults.mergeMissingDefaults(file,p,folder);
            result.read(file, p);
        }
        return result;
    }
    static QuestCatalog seeded() { return new QuestCatalog(true); }
    Collection<Definition> all() { return Collections.unmodifiableCollection(definitions.values()); }
    Definition get(String id) { return definitions.get(id.toLowerCase(Locale.ROOT)); }
    List<Definition> forPeriod(Period p) { return List.copyOf(periods.get(p)); }

    static void setField(File folder, String id, String field, Object value) throws IOException {
        if (!Set.of("enabled", "reward-lumens", "weight", "difficulty", "name", "description", "category", "icon").contains(field)&&!field.startsWith("objective:"))
            throw new IllegalArgumentException("Campo não editável: " + field);
        String safe=id.toLowerCase(Locale.ROOT);
        for (Period period : Period.values()) {
            File file=new File(folder,period.name().toLowerCase(Locale.ROOT)+".yml");
            if (!file.isFile()) continue;
            YamlConfiguration y=YamlConfiguration.loadConfiguration(file);
            String path="missions."+safe;
            if (y.contains(path)) {
                if(field.startsWith("objective:")){String objectiveId=field.substring("objective:".length());List<Map<?,?>> existing=y.getMapList(path+".objectives");List<Map<String,Object>> updated=new ArrayList<>();boolean found=false;for(Map<?,?> raw:existing){Map<String,Object> row=new LinkedHashMap<>();raw.forEach((k,v)->row.put(String.valueOf(k),v));if(objectiveId.equals(String.valueOf(row.get("id")))){row.put("amount",value);found=true;}updated.add(row);}if(!found)throw new IllegalArgumentException("Objetivo não encontrado: "+objectiveId);y.set(path+".objectives",updated);}else y.set(path+"."+field,value);
                y.save(file); return;
            }
        }
        throw new IllegalArgumentException("Missão não encontrada: "+id);
    }

    private void add(Period period, String id, String name, String description, String category, String icon,
                     String reward, int weight, int difficulty, String... objectives) {
        List<Objective> list = new ArrayList<>();
        for (String raw : objectives) {
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 4) throw new IllegalArgumentException("Objetivo inválido: " + raw);
            Type type = Type.valueOf(parts[1]);
            long amount = Long.parseLong(parts[3]);
            validateTarget(type, parts[2]);
            list.add(new Objective(parts[0], type, parts[2], amount));
        }
        Material material = Material.matchMaterial(icon);
        if (material == null || material.name().endsWith("AIR") || material.name().equals("MOVING_PISTON")) throw new IllegalArgumentException("Ícone inválido: " + icon);
        Definition d = new Definition(id, period, name, description, category, material, parseMoney(reward), 0,
                weight, difficulty, true, "AND", List.copyOf(list));
        if (definitions.putIfAbsent(id, d) != null) throw new IllegalArgumentException("ID duplicado: " + id);
        periods.get(period).add(d);
    }
    private void many(Period p, String category, String reward, String[][] rows) {
        for (String[] r : rows) add(p, r[0], r[1], r[2], category, r[3], reward, 100, p == Period.DAILY ? 1 : p == Period.WEEKLY ? 2 : 3, r[4]);
    }
    private void seed() {
        many(Period.DAILY,"FABRICAÇÃO","1.25",new String[][]{
                {"d_wood_pick","Primeiros passos","Fabrique uma picareta de madeira.","WOODEN_PICKAXE","item|CRAFT|WOODEN_PICKAXE|1"},
                {"d_stone_axe","Ferramenta essencial","Fabrique um machado de pedra.","STONE_AXE","item|CRAFT|STONE_AXE|1"},
                {"d_stone_sword","Preparação","Fabrique uma espada de pedra.","STONE_SWORD","item|CRAFT|STONE_SWORD|1"},
                {"d_torches","Luz na escuridão","Fabrique 16 tochas.","TORCH","item|CRAFT|TORCH|16"},
                {"d_table","Pequeno artesão","Fabrique uma bancada.","CRAFTING_TABLE","item|CRAFT|CRAFTING_TABLE|1"},
                {"d_furnace","Cozinha improvisada","Fabrique uma fornalha.","FURNACE","item|CRAFT|FURNACE|1"},
                {"d_shield","Proteção inicial","Fabrique um escudo.","SHIELD","item|CRAFT|SHIELD|1"},
                {"d_chest","Organização","Fabrique dois baús.","CHEST","item|CRAFT|CHEST|2"}
        });
        many(Period.DAILY,"MINERAÇÃO","1.50",new String[][]{
                {"d_coal","Carvão para todos","Minere carvão natural.","COAL_ORE","block|MINE|COAL_ORE|12"},
                {"d_iron","O ferro chama","Minere minério de ferro natural.","IRON_ORE","block|MINE|IRON_ORE|6"},
                {"d_stone","Minerador iniciante","Minere pedra natural.","STONE","block|MINE|STONE|24"},
                {"d_redstone","Brilho vermelho","Minere redstone natural.","REDSTONE_ORE","block|MINE|REDSTONE_ORE|5"},
                {"d_copper","Riqueza subterrânea","Minere cobre natural.","COPPER_ORE","block|MINE|COPPER_ORE|8"},
                {"d_cobble","Pedra sobre pedra","Minere blocos de pedra natural.","STONE","block|MINE|STONE|32"},
                {"d_lapis","Azul profundo","Minere lápis-lazúli natural.","LAPIS_ORE","block|MINE|LAPIS_ORE|4"},
                {"d_gold","Veio dourado","Minere ouro natural.","GOLD_ORE","block|MINE|GOLD_ORE|3"},
                {"d_logs","Lenhador","Colete toras de carvalho.","OAK_LOG","block|MINE|OAK_LOG|10"},
                {"d_deepslate","Pedra diferente","Minere ardósia profunda natural.","DEEPSLATE","block|MINE|DEEPSLATE|16"}
        });
        many(Period.DAILY,"COMBATE","1.75",new String[][]{
                {"d_zombie","Caçador de zumbis","Derrote zumbis.","IRON_SWORD","mob|KILL|ZOMBIE|4"},
                {"d_skeleton","Arqueiro da noite","Derrote esqueletos.","BOW","mob|KILL|SKELETON|3"},
                {"d_spider","Oito patas","Derrote aranhas.","SPIDER_EYE","mob|KILL|SPIDER|3"},
                {"d_creeper","Perigo verde","Derrote creepers.","GUNPOWDER","mob|KILL|CREEPER|2"},
                {"d_slime","Pula-pula","Derrote slimes.","SLIME_BALL","mob|KILL|SLIME|3"},
                {"d_drowned","Risco afogado","Derrote afogados.","TRIDENT","mob|KILL|DROWNED|2"},
                {"d_phantom","Céu perigoso","Derrote um phantom.","PHANTOM_MEMBRANE","mob|KILL|PHANTOM|1"},
                {"d_enderman","Olhos atentos","Derrote um enderman.","ENDER_PEARL","mob|KILL|ENDERMAN|1"}
        });
        many(Period.DAILY,"AGRICULTURA","1.25",new String[][]{
                {"d_wheat","Primeira colheita","Colha trigo maduro.","WHEAT","crop|HARVEST|WHEAT|12"},
                {"d_carrot","Fazendeiro de cenouras","Colha cenouras maduras.","CARROT","crop|HARVEST|CARROTS|8"},
                {"d_potato","Cultivo de batatas","Colha batatas maduras.","POTATO","crop|HARVEST|POTATOES|8"},
                {"d_beet","Raízes rubras","Colha beterrabas maduras.","BEETROOT","crop|HARVEST|BEETROOTS|6"},
                {"d_pumpkin","Doce colheita","Colha abóboras.","PUMPKIN","crop|HARVEST|PUMPKIN|3"},
                {"d_melon","Fruto do verão","Colha melões.","MELON","crop|HARVEST|MELON|5"},
                {"d_sugar","Açúcar e papel","Colha cana-de-açúcar.","SUGAR_CANE","crop|HARVEST|SUGAR_CANE|8"},
                {"d_berries","Frutinhas do bosque","Colha frutas doces maduras.","SWEET_BERRIES","crop|HARVEST|SWEET_BERRY_BUSH|6"}
        });
        many(Period.DAILY,"AGRICULTURA","1.00",new String[][]{
                {"d_plant_wheat","Plantando o futuro","Plante sementes de trigo.","WHEAT_SEEDS","plant|PLANT|WHEAT_SEEDS|8"},
                {"d_plant_sapling","Reflorestamento","Plante mudas de carvalho.","OAK_SAPLING","plant|PLANT|OAK_SAPLING|4"},
                {"d_plant_flower","Jardim colorido","Plante flores.","POPPY","plant|PLANT|FLOWER|5"},
                {"d_breed_cow","Rebanho feliz","Reproduza vacas.","WHEAT","breed|BREED|COW|2"},
                {"d_breed_sheep","Lã para depois","Reproduza ovelhas.","SHEARS","breed|BREED|SHEEP|2"},
                {"d_breed_chicken","Companheiros de fazenda","Reproduza galinhas.","WHEAT_SEEDS","breed|BREED|CHICKEN|2"},
                {"d_breed_pig","Pequena criação","Reproduza porcos.","CARROT","breed|BREED|PIG|2"},
                {"d_cactus","Jardim do deserto","Plante cactos.","CACTUS","plant|PLANT|CACTUS|3"}
        });
        many(Period.DAILY,"PESCA","1.25",new String[][]{
                {"d_fish","Primeira pescaria","Pesque três peixes.","FISHING_ROD","fish|FISH|ANY_FISH|3"},
                {"d_cod","Almoço fresco","Pesque bacalhaus.","COD","fish|FISH|COD|2"},
                {"d_salmon","Pesca no rio","Pesque salmões.","SALMON","fish|FISH|SALMON|2"}
        });
        many(Period.DAILY,"EXPLORAÇÃO","1.25",new String[][]{
                {"d_walk","Explorador","Caminhe 800 blocos no SMP.","COMPASS","walk|WALK|BLOCKS|800"},
                {"d_biome","Novos horizontes","Visite dois biomas diferentes.","MAP","biome|BIOME|UNIQUE|2"}
        });
        many(Period.DAILY,"COMÉRCIO","1.00",new String[][]{
                {"d_pay","Generosidade","Transfira pelo menos 100 Lumens para outro jogador.","EMERALD","pay|PAY|MIN_10000|1"},
                {"d_buy","Primeira compra","Conclua uma compra na loja do SMP.","GOLD_INGOT","buy|MARKET_BUY|COUNT|1"},
                {"d_sell","Vendedor iniciante","Conclua uma venda na loja do SMP.","CHEST","sell|MARKET_SELL|COUNT|1"},
                {"d_trade","Boa negociação","Conclua uma troca segura.","EMERALD","trade|TRADE|COUNT|1"}
        });
        many(Period.DAILY,"FABRICAÇÃO","1.00",new String[][]{
                {"d_smelt","Forja acesa","Retire barras de ferro da fornalha.","IRON_INGOT","smelt|SMELT|IRON_INGOT|4"},
                {"d_enchant","Primeiros encantamentos","Encante um item em uma mesa.","ENCHANTING_TABLE","enchant|ENCHANT|ANY|1"},
                {"d_bread","Pão para viagem","Fabrique pães.","BREAD","bread|CRAFT|BREAD|3"},
                {"d_book","Livro de registros","Fabrique um livro.","BOOK","book|CRAFT|BOOK|1"}
        });

        many(Period.WEEKLY,"MINERAÇÃO","5.00",new String[][]{
                {"w_iron","Veio de ferro","Minere 64 minérios de ferro.","IRON_ORE","block|MINE|IRON_ORE|64"},{"w_coal","Reserva de carvão","Minere 96 minérios de carvão.","COAL_ORE","block|MINE|COAL_ORE|96"},{"w_diamond","Caçador de diamantes","Minere diamantes naturais.","DIAMOND_ORE","block|MINE|DIAMOND_ORE|8"},{"w_copper","Cobre em escala","Minere cobre natural.","COPPER_ORE","block|MINE|COPPER_ORE|64"},{"w_gold","Ouro para jornada","Minere ouro natural.","GOLD_ORE","block|MINE|GOLD_ORE|24"},{"w_redstone","Engenharia vermelha","Minere redstone natural.","REDSTONE_ORE","block|MINE|REDSTONE_ORE|48"},{"w_lapis","Pigmento azul","Minere lápis-lazúli natural.","LAPIS_ORE","block|MINE|LAPIS_ORE|32"},{"w_stone","Pedra para obra","Minere pedra natural.","STONE","block|MINE|STONE|256"},{"w_logs","Madeira para todos","Colete toras de carvalho.","OAK_LOG","block|MINE|OAK_LOG|128"},{"w_deepslate","Profundezas","Minere ardósia profunda.","DEEPSLATE","block|MINE|DEEPSLATE|160"}
        });
        many(Period.WEEKLY,"COMBATE","6.00",new String[][]{
                {"w_zombie","Invasão zumbi","Derrote 50 zumbis.","IRON_SWORD","mob|KILL|ZOMBIE|50"},{"w_skeleton","Patrulha noturna","Derrote esqueletos.","BOW","mob|KILL|SKELETON|30"},{"w_creeper","Controle de explosivos","Derrote creepers.","GUNPOWDER","mob|KILL|CREEPER|20"},{"w_spider","Rede desfeita","Derrote aranhas.","SPIDER_EYE","mob|KILL|SPIDER|30"},{"w_hostile","Guardião do SMP","Derrote criaturas hostis.","IRON_SWORD","mob|KILL|HOSTILE|100"},{"w_nether","Patrulha do Nether","Derrote criaturas hostis do Nether.","BLAZE_ROD","mob|KILL|NETHER_HOSTILE|20"},{"w_drowned","Rios perigosos","Derrote afogados.","TRIDENT","mob|KILL|DROWNED|20"},{"w_phantom","Caçador do céu","Derrote phantoms.","PHANTOM_MEMBRANE","mob|KILL|PHANTOM|12"}
        });
        many(Period.WEEKLY,"AGRICULTURA","5.00",new String[][]{
                {"w_wheat","Campos produtivos","Colha trigo maduro.","WHEAT","crop|HARVEST|WHEAT|160"},{"w_carrot","Cenouras para vila","Colha cenouras maduras.","CARROT","crop|HARVEST|CARROTS|120"},{"w_potato","Batatas para inverno","Colha batatas maduras.","POTATO","crop|HARVEST|POTATOES|120"},{"w_beet","Colheita rubra","Colha beterrabas maduras.","BEETROOT","crop|HARVEST|BEETROOTS|96"},{"w_breed","Rebanho crescente","Reproduza animais.","WHEAT","breed|BREED|ANY|20"},{"w_sapling","Raízes no chão","Plante mudas de carvalho.","OAK_SAPLING","plant|PLANT|OAK_SAPLING|40"},{"w_sugar","Papel e açúcar","Colha cana-de-açúcar.","SUGAR_CANE","crop|HARVEST|SUGAR_CANE|96"},{"w_melon","Frutos em escala","Colha melões.","MELON","crop|HARVEST|MELON|64"}
        });
        many(Period.WEEKLY,"EXPLORAÇÃO","6.00",new String[][]{
                {"w_biomes","Viajante das regiões","Visite seis biomas.","MAP","biome|BIOME|UNIQUE|6"},{"w_walk","Longa caminhada","Caminhe 12.000 blocos.","COMPASS","walk|WALK|BLOCKS|12000"},{"w_nether_return","Ida e volta","Complete viagens Nether e Overworld.","OBSIDIAN","biome|BIOME|NETHER_AND_BACK|3"},{"w_forest","Trilhas verdes","Visite biomas de floresta.","OAK_SAPLING","biome|BIOME|FOREST|4"}
        });
        many(Period.WEEKLY,"COMÉRCIO","4.00",new String[][]{
                {"w_pay","Apoio entre jogadores","Faça três pagamentos válidos.","EMERALD","pay|PAY|COUNT|3"},{"w_buy","Comprador frequente","Conclua cinco compras.","GOLD_INGOT","buy|MARKET_BUY|COUNT|5"},{"w_sell","Vendas concluídas","Conclua cinco vendas.","CHEST","sell|MARKET_SELL|COUNT|5"},{"w_trade","Feira de trocas","Conclua três trocas seguras.","EMERALD","trade|TRADE|COUNT|3"},{"w_many_biomes","Mercador viajante","Negocie e explore três biomas.","MAP","buy|MARKET_BUY|COUNT|2","biome|BIOME|UNIQUE|3"}
        });
        many(Period.WEEKLY,"FABRICAÇÃO","5.00",new String[][]{
                {"w_tools","Oficina completa","Fabrique ferramentas de ferro.","IRON_PICKAXE","pick|CRAFT|IRON_PICKAXE|1","axe|CRAFT|IRON_AXE|1","sword|CRAFT|IRON_SWORD|1"},{"w_craft_types","Artesão de variedade","Fabrique dez categorias de itens diferentes.","CRAFTING_TABLE","types|CRAFT|UNIQUE|10"},{"w_enchant","Encantador dedicado","Encante cinco itens.","ENCHANTING_TABLE","enchant|ENCHANT|ANY|5"},{"w_smelt","Produção refinada","Retire 128 itens de fornalhas.","FURNACE","smelt|SMELT|ANY|128"},{"w_bread","Padeiro da vila","Fabrique pães.","BREAD","bread|CRAFT|BREAD|32"}
        });

        String[][] monthly = {
                {"m_survival","Mestre da sobrevivência","Combine mineração, combate e agricultura.","NETHER_STAR","COMPOSTA","ore|MINE|IRON_ORE|128","combat|KILL|HOSTILE|100","farm|HARVEST|WHEAT|256"},
                {"m_cosmic","Explorador cósmico","Descubra biomas, caminhe e visite o Nether.","COMPASS","EXPLORAÇÃO","biome|BIOME|UNIQUE|15","walk|WALK|BLOCKS|30000","nether|BIOME|NETHER_AND_BACK|5"},
                {"m_merchant","Mercador da Orbit","Conclua vendas, compras e trocas.","EMERALD","COMÉRCIO","sales|MARKET_SELL|COUNT|20","buys|MARKET_BUY|COUNT|10","trades|TRADE|COUNT|5"},
                {"m_artisan","Artesão supremo","Fabrique, encante e refine itens.","ANVIL","FABRICAÇÃO","craft|CRAFT|UNIQUE|30","enchant|ENCHANT|ANY|10","smelt|SMELT|ANY|256"},
                {"m_legend","Lenda do SMP","Conclua desafios de combate e exploração.","DRAGON_EGG","COMPOSTA","combat|KILL|HOSTILE|200","biome|BIOME|UNIQUE|10","walk|WALK|BLOCKS|25000"},
                {"m_hostile","Caçador versátil","Derrote vários tipos de criaturas hostis.","DIAMOND_SWORD","COMBATE","hostile|KILL|HOSTILE|300"},{"m_defender","Defensor da vila","Derrote amea·as e fabrique defesas.","SHIELD","COMBATE","zombies|KILL|ZOMBIE|120","skeletons|KILL|SKELETON|80","shields|CRAFT|SHIELD|4"},
                {"m_spiders","Caçador de aranhas","Derrote aranhas e creepers.","SPIDER_EYE","COMBATE","spiders|KILL|SPIDER|100","creepers|KILL|CREEPER|50"},{"m_night","Noites sem medo","Derrote criaturas hostis.","PHANTOM_MEMBRANE","COMBATE","mobs|KILL|HOSTILE|350"},
                {"m_coal","Reserva mineral","Minere carvão em veios naturais.","COAL_ORE","MINERAÇÃO","coal|MINE|COAL_ORE|256"},{"m_iron","Ferro para a comunidade","Minere ferro natural.","IRON_INGOT","MINERAÇÃO","iron|MINE|IRON_ORE|192"},{"m_copper","Cobre orbital","Minere cobre natural.","COPPER_ORE","MINERAÇÃO","copper|MINE|COPPER_ORE|192"},{"m_gold","Veios dourados","Minere ouro natural.","GOLD_ORE","MINERAÇÃO","gold|MINE|GOLD_ORE|96"},{"m_redstone","Engenheiro vermelho","Minere redstone natural.","REDSTONE","MINERAÇÃO","redstone|MINE|REDSTONE_ORE|128"},{"m_diamond","Reserva brilhante","Encontre diamantes naturais.","DIAMOND","MINERAÇÃO","diamond|MINE|DIAMOND_ORE|24"},
                {"m_biomes","Viajante do mundo","Visite muitos biomas diferentes.","MAP","EXPLORAÇÃO","biomes|BIOME|UNIQUE|15"},{"m_nether","Rota do Nether","Viaje entre Nether e Overworld.","OBSIDIAN","EXPLORAÇÃO","journeys|BIOME|NETHER_AND_BACK|12"},{"m_forest","Mosaico de biomas","Explore biomas de floresta.","OAK_SAPLING","EXPLORAÇÃO","forest|BIOME|FOREST|8"},{"m_walk","Peregrino","Caminhe 100.000 blocos no SMP.","LEATHER_BOOTS","EXPLORAÇÃO","walk|WALK|BLOCKS|100000"},
                {"m_sales","Feira do SMP","Conclua compras e vendas válidas.","EMERALD","COMÉRCIO","sales|MARKET_SELL|COUNT|30","buys|MARKET_BUY|COUNT|10"},{"m_generous","Mãos abertas","Faça pagamentos válidos.","EMERALD","COMÉRCIO","pay|PAY|COUNT|20"},{"m_partners","Rede de parceiros","Troque com outros jogadores.","PLAYER_HEAD","COOPERAÇÃO","trades|TRADE|COUNT|15"},
                {"m_wheat","Colheita de trigo","Colha trigo maduro.","WHEAT","AGRICULTURA","wheat|HARVEST|WHEAT|1000"},{"m_carrot","Safra de cenouras","Colha cenouras maduras.","CARROT","AGRICULTURA","carrot|HARVEST|CARROTS|800"},{"m_potato","Safra de batatas","Colha batatas maduras.","POTATO","AGRICULTURA","potato|HARVEST|POTATOES|800"},{"m_breed","Grande rebanho","Reproduza animais.","WHEAT","AGRICULTURA","breed|BREED|ANY|100"},
                {"m_fisher","Mestre da pesca","Pesque peixes em capturas válidas.","FISHING_ROD","PESCA","fish|FISH|ANY_FISH|200"},{"m_smelt","Mestres da forja","Retire itens processados de fornalhas.","BLAST_FURNACE","FABRICAÇÃO","smelt|SMELT|ANY|1000"},{"m_enchant","Biblioteca arcana","Encante itens legitimamente.","ENCHANTING_TABLE","PROGRESSÃO","enchant|ENCHANT|ANY|30"},
                {"m_dragon","Fim de uma era","Derrote o dragão do End no SMP.","DRAGON_EGG","COMBATE","dragon|KILL|ENDER_DRAGON|1"}
        };
        for (String[] r : monthly) add(Period.MONTHLY, r[0], r[1], r[2], r[4], r[3], "22.00", 100, 3, Arrays.copyOfRange(r,5,r.length));
    }

    private void writeDefaults(File file, Period period) throws IOException {
        YamlConfiguration y = new YamlConfiguration(); y.set("catalog-version", 1);
        for (Definition d : periods.get(period)) {
            String p="missions."+d.id(); y.set(p+".name",d.name()); y.set(p+".description",d.description()); y.set(p+".category",d.category()); y.set(p+".icon",d.icon().name());
            y.set(p+".reward-lumens",BigDecimal.valueOf(d.rewardCents(),2).setScale(2).toPlainString()); y.set(p+".reward-ethers",0); y.set(p+".weight",d.weight()); y.set(p+".difficulty",d.difficulty()); y.set(p+".enabled",true); y.set(p+".logic",d.logic());
            List<Map<String,Object>> rows=new ArrayList<>(); for(Objective o:d.objectives()){Map<String,Object> row=new LinkedHashMap<>();row.put("id",o.id());row.put("type",o.type().name());row.put("target",o.target());row.put("amount",o.amount());rows.add(row);} y.set(p+".objectives",rows);
        }
        y.save(file);
    }
    private void mergeMissingDefaults(File file,Period period,File folder)throws IOException{
        File template=null;try{template=File.createTempFile("quest-defaults-",".yml",folder);writeDefaults(template,period);YamlConfiguration current=YamlConfiguration.loadConfiguration(file),defaults=YamlConfiguration.loadConfiguration(template);var all=defaults.getConfigurationSection("missions");if(all==null)return;boolean changed=false;for(String id:all.getKeys(false)){String base="missions."+id;if(current.contains(base))continue;var section=defaults.getConfigurationSection(base);if(section==null)continue;for(var entry:section.getValues(true).entrySet())current.set(base+"."+entry.getKey(),entry.getValue());changed=true;}if(changed)current.save(file);}finally{if(template!=null&&template.exists()&&!template.delete())template.deleteOnExit();}
    }
    private void read(File file, Period period) throws IOException {
        YamlConfiguration y=YamlConfiguration.loadConfiguration(file); var section=y.getConfigurationSection("missions"); if(section==null)throw new IOException("Catálogo sem seção missions: "+file.getName());
        for(String id:section.getKeys(false))try{
            String p="missions."+id, safe=id.toLowerCase(Locale.ROOT); if(!safe.matches("[a-z0-9_]{3,64}"))throw new IllegalArgumentException("ID inválido");
            String name=y.getString(p+".name","").trim(), desc=y.getString(p+".description","").trim(); if(name.isBlank()||desc.isBlank())throw new IllegalArgumentException("Nome e descrição são obrigatórios");
            Material icon=Material.matchMaterial(y.getString(p+".icon","PAPER")); if(icon==null||icon.name().endsWith("AIR")||icon.name().equals("MOVING_PISTON"))throw new IllegalArgumentException("Ícone inválido");
            List<Objective> objectives=new ArrayList<>(); for(Map<?,?> row:y.getMapList(p+".objectives")){String oid=String.valueOf(row.get("id"));Type type=Type.valueOf(String.valueOf(row.get("type")).toUpperCase(Locale.ROOT));String target=String.valueOf(row.containsKey("target")?row.get("target"):"ANY").toUpperCase(Locale.ROOT);long amount=Long.parseLong(String.valueOf(row.get("amount")));if(amount<1||amount>10_000_000||!oid.matches("[a-zA-Z0-9_-]{1,32}"))throw new IllegalArgumentException("Objetivo inválido");validateTarget(type,target);objectives.add(new Objective(oid,type,target,amount));}
            if(objectives.isEmpty()||objectives.size()>8)throw new IllegalArgumentException("Missão precisa de 1 a 8 objetivos"); String logic=y.getString(p+".logic","AND").toUpperCase(Locale.ROOT);if(!Set.of("AND","OR").contains(logic))throw new IllegalArgumentException("Lãgica deve ser AND ou OR");
            long configuredEthers=y.getLong(p+".reward-ethers",0);long ethers=configuredEthers>0?configuredEthers:(period==Period.DAILY?25:period==Period.WEEKLY?100:400);if(ethers<0||ethers>25000)throw new IllegalArgumentException("Recompensa em Éteres inválida");
            Definition d=new Definition(safe,period,name,desc,y.getString(p+".category","GERAL"),icon,parseMoney(y.getString(p+".reward-lumens","0.00")),ethers,Math.clamp(y.getInt(p+".weight",100),1,10000),Math.clamp(y.getInt(p+".difficulty",1),1,5),y.getBoolean(p+".enabled",true),logic,List.copyOf(objectives));if(definitions.putIfAbsent(safe,d)!=null)throw new IllegalArgumentException("ID duplicado: "+safe);periods.get(period).add(d);
        }catch(Exception ex){throw new IOException("Missão inválida em "+file.getName()+" ("+id+"): "+ex.getMessage(),ex);}
    }
    private static void validateTarget(Type type,String target){switch(type){case CRAFT,MINE,HARVEST,PLANT,SMELT->{if(!Set.of("ANY","ANY_CROP","UNIQUE","FLOWER","HOSTILE").contains(target)&&Material.matchMaterial(target)==null)throw new IllegalArgumentException("Material inválido: "+target);}case KILL,BREED->{if(!Set.of("ANY","HOSTILE","NETHER_HOSTILE","ANY_HOSTILE").contains(target)&&EntityType.fromName(target)==null)throw new IllegalArgumentException("Entidade inválida: "+target);}case BIOME->{if(!Set.of("UNIQUE","NETHER_AND_BACK","FOREST","DESERT","PLAINS","CAVE").contains(target))throw new IllegalArgumentException("Alvo de exploração inválido: "+target);}default->{}}}
    private static long parseMoney(String value){return new BigDecimal(value.replace(',','.')).setScale(2,RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();}
}
