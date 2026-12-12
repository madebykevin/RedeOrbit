package net.redeorbit.randomkits;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import net.redeorbit.custommenus.api.CustomMenusAPI;
import net.redeorbit.admin.EthersService;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** RandomKits gameplay and per-arena, persistent block rollback. */
public final class RandomKits extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private JavaPlugin plugin;
    private NamespacedKey powerKey;
    private NamespacedKey talentKey, talentSlotKey;
    private NamespacedKey arenaMobKey;
    private File folder, arenasFile, kitsFile, premiumKitsFile, powersFile, configFile, combatFile, analyticsFile;
    private File lobbyConfigFile;
    private long lobbyConfigStamp;
    private boolean worldGuardWarning;
    private final Map<String, Arena> arenas = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<UUID, Long> lastCombat = new HashMap<>(), fallProtection = new HashMap<>();
    private final Map<UUID, Long> lastPvpAt = new HashMap<>();
    private final Set<UUID> arenaParticipants = new HashSet<>();
    private final Map<UUID, Long> lastArenaNotice = new HashMap<>();
    private final Map<UUID, KillCredit> lastDamager = new HashMap<>();
    private final Map<UUID, Integer> killStreaks = new HashMap<>();
    private final Map<UUID, List<String>> selectedTalents = new HashMap<>();
    private final Set<UUID> secondChanceUsed = new HashSet<>();
    private final Map<UUID, Long> levelXp = new HashMap<>();
    private final Map<UUID, Integer> levelPlaySeconds = new HashMap<>();
    private final Map<UUID, List<String>> activeKitItems = new HashMap<>();
    private final Map<UUID, String> activeKitPowers = new HashMap<>();
    private final Map<UUID, String> activePremiumKits = new HashMap<>();
    private final Map<UUID, Long> premiumKitCooldowns = new HashMap<>(), kitRerollCooldowns = new HashMap<>();
    private final Map<String, Long> pairXpCooldowns = new HashMap<>();
    private final Map<String, Long> nextArenaMobSpawn = new HashMap<>();
    private final Map<UUID, Long> offlineAt = new HashMap<>();
    private final Set<UUID> reconnectingFromMode = new HashSet<>();
    private final Set<UUID> dirtyCombat = new HashSet<>();
    private long lastCombatFlush;
    private final Map<UUID, Integer> campingStage = new HashMap<>();
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private final Set<UUID> systemDamage = new HashSet<>();
    private final Set<UUID> entryTeleports = new HashSet<>();
    private final Set<UUID> arenaBypasses = new HashSet<>();
    private final Map<UUID, Location> firstSelections = new HashMap<>(), secondSelections = new HashMap<>();
    private YamlConfiguration config, kits, premiumKits, powers, analytics;
    private YamlConfiguration lobbyConfig;
    private CustomMenusAPI customMenus;
    private BukkitTask ticker;

    private record TalentInfo(String id, String name, Material icon, String description, int unlockLevel) {}
    private static final List<TalentInfo> TALENTS = List.of(
        new TalentInfo("vampiro", "Vampiro", Material.REDSTONE, "35% de chance de roubar meio coração ao acertar um jogador.", 25),
        new TalentInfo("segunda-chance", "Segunda Chance", Material.TOTEM_OF_UNDYING, "Uma vez por vida na arena, evita um golpe fatal e restaura sua vida.", 100),
        new TalentInfo("berserker", "Instinto Berserker", Material.BLAZE_POWDER, "Abaixo de 2 corações, ganha Força I e Velocidade I por 6 s. Recarga: 45 s.", 70),
        new TalentInfo("pele-de-ferro", "Pele de Ferro", Material.IRON_CHESTPLATE, "A cada 18 s, reduz em 30% o dano do próximo golpe recebido.", 55),
        new TalentInfo("cacador", "Caçador de Estrelas", Material.TRIDENT, "Causa 12% mais dano contra adversários acima de 75% da vida.", 40),
        new TalentInfo("passos-do-cometa", "Passos do Cometa", Material.FIREWORK_STAR, "Ao eliminar um adversário, ganha Velocidade II e recupera meio coração.", 85)
    );

    private static final class Arena {
        String id, world;
        int minX, minY, minZ, maxX, maxY, maxZ;
        Location spawn;
        int intervalSeconds = 600;
        long nextReset;
        boolean paused, resetting;
        int fluidCleanupTicks;
        final LinkedHashMap<String, String> changed = new LinkedHashMap<>();
        final Set<String> temporaryBlocks = new HashSet<>();
        final ArrayDeque<String> restoreQueue = new ArrayDeque<>();
        BukkitTask restoreTask;
        BukkitTask fluidCleanupTask;
        boolean waitingFluidCleanup;
        Arena(String id) { this.id = id; }
        boolean contains(Location l) {
            return l != null && l.getWorld() != null && l.getWorld().getName().equalsIgnoreCase(world)
                && l.getBlockX() >= minX && l.getBlockX() <= maxX && l.getBlockY() >= minY && l.getBlockY() <= maxY
                && l.getBlockZ() >= minZ && l.getBlockZ() <= maxZ;
        }
        boolean contains(Block b) { return contains(b.getLocation()); }
    }
    private static final class Kit { final ItemStack[] storage=new ItemStack[36]; final ItemStack[] armor=new ItemStack[4]; ItemStack offHand; }
    private record KillCredit(UUID attacker,long timestamp) {}

    @Override public void onEnable() {
        plugin = this;
        powerKey = new NamespacedKey(this, "randomkits_power");
        talentKey = new NamespacedKey(this, "talent");
        talentSlotKey = new NamespacedKey(this, "talent_slot");
        arenaMobKey = new NamespacedKey(this, "arena_event_mob");
        folder = getDataFolder();
        arenasFile = new File(folder, "arenas.yml"); kitsFile = new File(folder, "kits.yml"); premiumKitsFile = new File(folder, "premium-kits.yml");
        powersFile = new File(folder, "powers.yml"); configFile = new File(folder, "config.yml"); analyticsFile = new File(folder, "analytics.yml");
        ensureFiles(); load();
        customMenus = Bukkit.getServicesManager().load(CustomMenusAPI.class);
        if (customMenus != null) registerKitMenus();
        else plugin.getLogger().warning("CustomMenus indisponível; menu de kits não será vinculado nesta inicialização.");
        Bukkit.getPluginManager().registerEvents(this, this);
        for (String commandName : List.of("randomkits", "random-kits", "talentos", "kits")) {
            PluginCommand registered = getCommand(commandName);
            if (registered == null) { plugin.getLogger().warning("Comando /" + commandName + " ausente no plugin.yml; ignorado."); continue; }
            registered.setExecutor(this);
            registered.setTabCompleter(this);
        }
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        applyArenaWorldSettings();
        for (Arena arena : arenas.values()) {
            if (duplicateArenaWithoutSpawn(arena)) {
                plugin.getLogger().warning("Arena " + arena.id + " duplica região de arena com spawn; reset automático ignorado.");
                continue;
            }
            if (arena.resetting) Bukkit.getScheduler().runTask(plugin, () -> reset(arena, false));
            if (arena.nextReset <= 0) arena.nextReset = System.currentTimeMillis() + arena.intervalSeconds * 1000L;
        }
        for (Player player : Bukkit.getOnlinePlayers()) scheduleKitIfInMode(player, false);
    }

    @Override public void onDisable() { close(); }

    private void applyArenaWorldSettings(){
        for(Arena arena:arenas.values()){World world=Bukkit.getWorld(arena.world);if(world!=null){world.setDifficulty(parseDifficulty(config.getString("world-difficulty","NORMAL")));world.setPVP(config.getBoolean("world-pvp",true));}}
    }

    private void ensureFiles() {
        if (!folder.exists()) folder.mkdirs();
        writeDefault(configFile, "enabled: true\nmode-id: randomkits\nforce-survival: true\nworld-difficulty: NORMAL\nworld-pvp: true\nblock-restore-per-tick: 150\nfall-protection-seconds: 15\nprotect-tile-blocks: true\narena-reset:\n  enabled: true\n  interval-seconds: 600\n  warning:\n    enabled: true\n    start-seconds: 10\n  completion:\n    enabled: true\narena-mobs:\n  enabled: true\n  max-per-arena: 3\n  interval-seconds: 45\nanti-camping:\n  enabled: true\n  warning-seconds: 90\n  grace-seconds: 30\n  damage-interval-seconds: 4\n  initial-damage: 1.0\n  damage-increase: 0.5\n  max-damage: 5.0\n  combat-hit-cooldown-ms: 1500\n");
        writeDefault(arenasFile, "arenas: {}\n");
        combatFile = new File(folder, "players.yml"); writeDefault(combatFile, "players: {}\n");
        writeDefault(kitsFile, "kit:\n  min-items: 4\n  max-items: 7\n  power-budget: 38\n  armor-chance: 1.0\n  snowball-damage: 1.0\n  enchant-chance: 0.30\n  enchant-max-level: 2\n  items:\n    weapons:\n      - IRON_SWORD\n      - STONE_SWORD\n      - IRON_AXE\n      - STONE_AXE\n      - BOW\n      - CROSSBOW\n    tools:\n      - IRON_PICKAXE\n      - STONE_PICKAXE\n      - IRON_AXE\n    blocks:\n      - COBBLESTONE\n      - STONE\n      - OAK_PLANKS\n      - SPRUCE_PLANKS\n      - ANDESITE\n    utilities:\n      - WATER_BUCKET\n      - LAVA_BUCKET\n      - COBWEB:8\n      - SNOWBALL:8\n      - ENDER_PEARL:1\n      - GOLDEN_APPLE:1\n      - ARROW:8\n    armor:\n      helmet: [LEATHER_HELMET, CHAINMAIL_HELMET, IRON_HELMET, GOLDEN_HELMET, DIAMOND_HELMET]\n      chestplate: [LEATHER_CHESTPLATE, CHAINMAIL_CHESTPLATE, IRON_CHESTPLATE, GOLDEN_CHESTPLATE, DIAMOND_CHESTPLATE]\n      leggings: [LEATHER_LEGGINGS, CHAINMAIL_LEGGINGS, IRON_LEGGINGS, GOLDEN_LEGGINGS, DIAMOND_LEGGINGS]\n      boots: [LEATHER_BOOTS, CHAINMAIL_BOOTS, IRON_BOOTS, GOLDEN_BOOTS, DIAMOND_BOOTS]\n");
        migratePowers();
        writeDefault(powersFile, DEFAULT_POWERS);
    }
    private String defaultPremiumKitsYaml() {
        return """
                max-enchantment-level: 2
                kit-cooldown-after-death-seconds: 1800
                reroll-cooldown-seconds: 300
                kits:
                  eclipse:
                    permission: orbit.nametag.eclipse
                    items:
                      - {slot: 1, material: IRON_SWORD, amount: 1, enchantments: {sharpness: 1}}
                      - {slot: 2, material: IRON_AXE, amount: 1}
                      - {slot: 3, material: COBBLESTONE, amount: 32}
                      - {slot: 4, material: WATER_BUCKET, amount: 1}
                      - {slot: 5, material: COBWEB, amount: 4}
                      - {slot: 6, material: COOKED_BEEF, amount: 32}
                      - {slot: 7, material: BOW, amount: 1, enchantments: {power: 1}}
                      - {slot: 8, material: ARROW, amount: 16}
                    armor:
                      boots: {material: CHAINMAIL_BOOTS, enchantments: {protection: 1}}
                      leggings: {material: CHAINMAIL_LEGGINGS}
                      chestplate: {material: IRON_CHESTPLATE}
                      helmet: {material: CHAINMAIL_HELMET}
                    offhand: {material: SHIELD, enchantments: {unbreaking: 1}}
                  astral:
                    permission: orbit.nametag.astral
                    items:
                      - {slot: 1, material: DIAMOND_SWORD, amount: 1, enchantments: {sharpness: 1}}
                      - {slot: 2, material: IRON_AXE, amount: 1}
                      - {slot: 3, material: STONE, amount: 32}
                      - {slot: 4, material: WATER_BUCKET, amount: 1}
                      - {slot: 5, material: COBWEB, amount: 6}
                      - {slot: 6, material: COOKED_BEEF, amount: 32}
                      - {slot: 7, material: BOW, amount: 1, enchantments: {power: 1}}
                      - {slot: 8, material: ARROW, amount: 24}
                      - {slot: 9, material: GOLDEN_APPLE, amount: 1}
                    armor:
                      boots: {material: DIAMOND_BOOTS, enchantments: {protection: 1}}
                      leggings: {material: IRON_LEGGINGS, enchantments: {protection: 1}}
                      chestplate: {material: IRON_CHESTPLATE, enchantments: {protection: 1}}
                      helmet: {material: DIAMOND_HELMET}
                    offhand: {material: SHIELD, enchantments: {unbreaking: 1}}
                  quasar:
                    permission: orbit.nametag.quasar
                    items:
                      - {slot: 1, material: DIAMOND_SWORD, amount: 1, enchantments: {sharpness: 2}}
                      - {slot: 2, material: DIAMOND_AXE, amount: 1, enchantments: {sharpness: 1}}
                      - {slot: 3, material: STONE_BRICKS, amount: 32}
                      - {slot: 4, material: LAVA_BUCKET, amount: 1}
                      - {slot: 5, material: COBWEB, amount: 8}
                      - {slot: 6, material: COOKED_BEEF, amount: 32}
                      - {slot: 7, material: CROSSBOW, amount: 1, enchantments: {quick_charge: 1}}
                      - {slot: 8, material: ARROW, amount: 24}
                      - {slot: 9, material: GOLDEN_APPLE, amount: 2}
                    armor:
                      boots: {material: DIAMOND_BOOTS, enchantments: {protection: 1}}
                      leggings: {material: DIAMOND_LEGGINGS, enchantments: {protection: 1}}
                      chestplate: {material: DIAMOND_CHESTPLATE, enchantments: {protection: 1}}
                      helmet: {material: DIAMOND_HELMET, enchantments: {protection: 1}}
                    offhand: {material: SHIELD, enchantments: {unbreaking: 1}}
                   blazar:
                     permission: orbit.nametag.blazar
                     items:
                       - {slot: 1, material: DIAMOND_SWORD, amount: 1, enchantments: {sharpness: 2}}
                       - {slot: 2, material: DIAMOND_AXE, amount: 1, enchantments: {sharpness: 1}}
                       - {slot: 3, material: STONE_BRICKS, amount: 32}
                       - {slot: 4, material: LAVA_BUCKET, amount: 1}
                       - {slot: 5, material: COBWEB, amount: 8}
                       - {slot: 6, material: COOKED_BEEF, amount: 32}
                       - {slot: 7, material: BOW, amount: 1, enchantments: {power: 1}}
                       - {slot: 8, material: ARROW, amount: 24}
                       - {slot: 9, material: GOLDEN_APPLE, amount: 2}
                     armor:
                       boots: {material: DIAMOND_BOOTS, enchantments: {protection: 1, feather_falling: 1}}
                       leggings: {material: DIAMOND_LEGGINGS, enchantments: {protection: 1}}
                       chestplate: {material: DIAMOND_CHESTPLATE, enchantments: {protection: 1, thorns: 1}}
                       helmet: {material: DIAMOND_HELMET, enchantments: {protection: 1}}
                     offhand: {material: SHIELD, enchantments: {unbreaking: 1}}
                   hypernova:
                     permission: orbit.nametag.hypernova
                     items:
                       - {slot: 1, material: DIAMOND_SWORD, amount: 1, enchantments: {sharpness: 2, unbreaking: 1}}
                       - {slot: 2, material: DIAMOND_AXE, amount: 1, enchantments: {sharpness: 1}}
                       - {slot: 3, material: STONE_BRICKS, amount: 32}
                       - {slot: 4, material: LAVA_BUCKET, amount: 1}
                       - {slot: 5, material: COBWEB, amount: 9}
                       - {slot: 6, material: COOKED_BEEF, amount: 32}
                       - {slot: 7, material: CROSSBOW, amount: 1, enchantments: {quick_charge: 1, piercing: 1}}
                       - {slot: 8, material: ARROW, amount: 28}
                       - {slot: 9, material: GOLDEN_APPLE, amount: 2}
                     armor:
                       boots: {material: DIAMOND_BOOTS, enchantments: {protection: 2, feather_falling: 1}}
                       leggings: {material: DIAMOND_LEGGINGS, enchantments: {protection: 1}}
                       chestplate: {material: DIAMOND_CHESTPLATE, enchantments: {protection: 2}}
                       helmet: {material: DIAMOND_HELMET, enchantments: {protection: 1, respiration: 1}}
                     offhand: {material: SHIELD, enchantments: {unbreaking: 1}}
                   oblivion:
                    permission: orbit.nametag.oblivion
                    items:
                      - {slot: 1, material: DIAMOND_SWORD, amount: 1, enchantments: {sharpness: 2, unbreaking: 1}}
                      - {slot: 2, material: DIAMOND_AXE, amount: 1, enchantments: {sharpness: 1}}
                      - {slot: 3, material: STONE_BRICKS, amount: 32}
                      - {slot: 4, material: LAVA_BUCKET, amount: 1}
                      - {slot: 5, material: COBWEB, amount: 10}
                      - {slot: 6, material: COOKED_BEEF, amount: 32}
                      - {slot: 7, material: BOW, amount: 1, enchantments: {power: 2}}
                      - {slot: 8, material: ARROW, amount: 32}
                      - {slot: 9, material: GOLDEN_APPLE, amount: 2}
                    armor:
                      boots: {material: DIAMOND_BOOTS, enchantments: {protection: 2}}
                      leggings: {material: DIAMOND_LEGGINGS, enchantments: {protection: 2}}
                      chestplate: {material: DIAMOND_CHESTPLATE, enchantments: {protection: 2}}
                      helmet: {material: DIAMOND_HELMET, enchantments: {protection: 2}}
                    offhand: {material: SHIELD, enchantments: {unbreaking: 1}}
                """;
    }

    /** Versão 3 do powers.yml: Prisão de Gelo e Chuva de Meteoros. Arquivos mais antigos são guardados como powers.yml.bak-vN. */
    private static final String DEFAULT_POWERS = ""
            + "version: 3\n"
            + "powers:\n"
            + "  reino-das-aranhas: {enabled: true, item: SNOWBALL, rarity: comum, weight: 12, size: 3, duration-seconds: 6, cooldown-seconds: 36}\n"
            + "  passos-do-espectro: {enabled: true, item: PHANTOM_MEMBRANE, rarity: comum, weight: 12, speed-level: 3, duration-seconds: 5, cooldown-seconds: 33}\n"
            + "  eco-do-trovao: {enabled: true, item: AMETHYST_SHARD, rarity: raro, weight: 7, radius: 5.5, damage: 6.0, cooldown-seconds: 36}\n"
            + "  veu-da-fumaca: {enabled: true, item: GRAY_DYE, rarity: incomum, weight: 10, radius: 6, duration-seconds: 4, cooldown-seconds: 36}\n"
            + "  salto-do-cometa: {enabled: true, item: FIREWORK_STAR, rarity: comum, weight: 12, horizontal: 1.7, vertical: 1.0, cooldown-seconds: 24}\n"
            + "  correntes-do-abismo: {enabled: true, item: CHAIN, rarity: raro, weight: 7, range: 20, strength: 1.6, cooldown-seconds: 30}\n"
            + "  coracao-da-fenix: {enabled: true, item: BLAZE_POWDER, rarity: raro, weight: 7, heal: 8.0, regeneration-seconds: 5, cooldown-seconds: 52}\n"
            + "  raizes-de-gaia: {enabled: true, item: ROOTED_DIRT, rarity: incomum, weight: 10, radius: 5, height: 4, pillars: 14, duration-seconds: 4, cooldown-seconds: 33}\n"
            + "  muralha-instantanea: {enabled: true, item: BRICKS, rarity: incomum, weight: 10, width: 5, height: 4, duration-seconds: 4, cooldown-seconds: 39}\n"
            + "  mordida-do-inverno: {enabled: true, item: PRISMARINE_CRYSTALS, rarity: incomum, weight: 10, range: 20, duration-seconds: 4, damage: 4.0, cooldown-seconds: 33}\n"
            + "  furia-do-berserker: {enabled: true, item: BLAZE_ROD, rarity: epico, weight: 5, duration-seconds: 6, cooldown-seconds: 45}\n"
            + "  troca-de-destino: {enabled: true, item: ENDER_EYE, rarity: epico, weight: 4, range: 20, cooldown-seconds: 54}\n"
            + "  prisao-de-gelo: {enabled: true, item: PACKED_ICE, rarity: raro, weight: 7, range: 20, duration-seconds: 4, damage: 2.0, cooldown-seconds: 42}\n"
            + "  chuva-de-meteoros: {enabled: true, item: FIRE_CHARGE, rarity: epico, weight: 4, range: 30, meteors: 4, spread: 4.0, crater-radius: 2, damage: 5.0, cooldown-seconds: 60}\n";
    private void migratePowers() {
        if (!powersFile.exists()) return;
        if (YamlConfiguration.loadConfiguration(powersFile).getInt("version", 1) >= 3) return;
        try {
            int old = YamlConfiguration.loadConfiguration(powersFile).getInt("version", 1);
            Files.move(powersFile.toPath(), new File(folder, "powers.yml.bak-v" + old).toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("powers.yml atualizado para a versão 3 (o anterior ficou em powers.yml.bak-vN).");
        } catch (IOException e) { plugin.getLogger().warning("Não foi possível migrar powers.yml: " + e.getMessage()); }
    }
    private void writeDefault(File file, String text) {
        if (file.exists()) return;
        try { Files.writeString(file.toPath(), text, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW); }
        catch (IOException e) { plugin.getLogger().warning("Não foi possível criar " + file + ": " + e.getMessage()); }
    }
    private void load() {
        config = YamlConfiguration.loadConfiguration(configFile); kits = YamlConfiguration.loadConfiguration(kitsFile);
        writeDefault(premiumKitsFile, defaultPremiumKitsYaml());
        premiumKits = YamlConfiguration.loadConfiguration(premiumKitsFile);
        if(!config.contains("anti-xp-farm.pair-cooldown-minutes"))config.set("anti-xp-farm.pair-cooldown-minutes",60);
        try{config.save(configFile);}catch(IOException e){plugin.getLogger().warning("Falha salvando proteção contra farm: "+e.getMessage());}
        loadAnalytics();
        if(!config.contains("progression.kill-xp"))config.set("progression.kill-xp",40);
        if(!config.contains("progression.active-xp"))config.set("progression.active-xp",10);
        if(!config.contains("progression.active-minutes-per-award"))config.set("progression.active-minutes-per-award",5);
        if(!config.contains("progression.base-xp-per-level"))config.set("progression.base-xp-per-level",120);
        if(!config.contains("progression.xp-increase-per-level"))config.set("progression.xp-increase-per-level",25);
        if(!config.getBoolean("talents.requirements-v2",false)){
            Map<String,Integer> newRequirements=Map.of("vampiro",25,"cacador",40,"pele-de-ferro",55,"berserker",70,"passos-do-cometa",85,"segunda-chance",100);
            Map<String,Integer> oldRequirements=Map.of("vampiro",5,"cacador",10,"pele-de-ferro",15,"berserker",20,"passos-do-cometa",25,"segunda-chance",30);
            for(Map.Entry<String,Integer> entry:newRequirements.entrySet()){
                String path="talents.unlock-levels."+entry.getKey();
                if(!config.contains(path)||config.getInt(path)>=oldRequirements.get(entry.getKey()))config.set(path,entry.getValue());
            }
            config.set("talents.requirements-v2",true);
        }
        if(!config.contains("ethers.kill-drop-chance-percent"))config.set("ethers.kill-drop-chance-percent",2.0);
        if(!config.contains("ethers.kill-drop-amount"))config.set("ethers.kill-drop-amount",1);
        for(TalentInfo talent:TALENTS)if(!config.contains("talents.unlock-levels."+talent.id()))config.set("talents.unlock-levels."+talent.id(),talent.unlockLevel());
        try{config.save(configFile);}catch(IOException e){plugin.getLogger().warning("Falha salvando progressão: "+e.getMessage());}
        if(kits.getInt("kit.min-items",4)<5)kits.set("kit.min-items",5);
        if(!kits.contains("kit.shield-chance"))kits.set("kit.shield-chance",0.55);
        if(!kits.contains("kit.shield-enchant-chance"))kits.set("kit.shield-enchant-chance",0.4);
        if(!kits.contains("kit.food-chance"))kits.set("kit.food-chance",0.8);
        if(!kits.contains("kit.food-steak-weight"))kits.set("kit.food-steak-weight",0.7);
        if(!kits.contains("kit.golden-apple-min"))kits.set("kit.golden-apple-min",1);
        if(!kits.contains("kit.golden-apple-max"))kits.set("kit.golden-apple-max",4);
        try{kits.save(kitsFile);}catch(IOException e){plugin.getLogger().warning("Falha salvando configurações do kit: "+e.getMessage());}
        if(!config.contains("kill-credit-seconds")){config.set("kill-credit-seconds",15);}
        List<String> killMessages=List.of("§d⚔ {killer_tag}§f{killer} §7eliminou {victim_tag}§d{victim}§7!","§d✦ {killer_tag}§f{killer} §7venceu o duelo contra {victim_tag}§d{victim}§7!","§d☄ {victim_tag}§d{victim} §7foi derrotado por {killer_tag}§f{killer}§7!");
        List<String> deathMessages=List.of("{victim_tag}§d{victim} §7foi eliminado na arena Random Kits.","{victim_tag}§d{victim} §7não resistiu ao combate.","{victim_tag}§d{victim} §7saiu da batalha.");
        if(!config.contains("messages.kills")||config.getStringList("messages.kills").stream().noneMatch(line->line.contains("{killer_tag}")))config.set("messages.kills",killMessages);
        if(!config.contains("messages.deaths")||config.getStringList("messages.deaths").stream().noneMatch(line->line.contains("{victim_tag}")))config.set("messages.deaths",deathMessages);
        try{config.save(configFile);}catch(IOException e){plugin.getLogger().warning("Não consegui salvar mensagens do RandomKits: "+e.getMessage());}
        if(kits.getInt("kit.min-items",4)<5){kits.set("kit.min-items",5);try{kits.save(kitsFile);}catch(IOException e){plugin.getLogger().warning("Não consegui atualizar o mínimo de espaços do kit: "+e.getMessage());}}
        if(!config.contains("arena-exit-combat-seconds")){config.set("arena-exit-combat-seconds",20);try{config.save(configFile);}catch(IOException e){plugin.getLogger().warning("Não consegui salvar o tempo de saída da arena: "+e.getMessage());}}
        lobbyConfig = loadLobbyConfig();
        powers = YamlConfiguration.loadConfiguration(powersFile); YamlConfiguration stored = YamlConfiguration.loadConfiguration(arenasFile); loadCombatState();
        arenas.clear(); ConfigurationSection section = stored.getConfigurationSection("arenas");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            String p = "arenas." + id; Arena a = new Arena(id); a.world = stored.getString(p + ".world", "");
            a.minX = stored.getInt(p + ".bounds.min-x"); a.minY = stored.getInt(p + ".bounds.min-y"); a.minZ = stored.getInt(p + ".bounds.min-z");
            a.maxX = stored.getInt(p + ".bounds.max-x"); a.maxY = stored.getInt(p + ".bounds.max-y"); a.maxZ = stored.getInt(p + ".bounds.max-z");
            a.intervalSeconds = Math.max(60, stored.getInt(p + ".reset.interval-seconds", config.getInt("arena-reset.interval-seconds", 600)));
            a.nextReset = stored.getLong(p + ".reset.next-at", 0); a.paused = stored.getBoolean(p + ".reset.paused", false);
            a.resetting = stored.getBoolean(p + ".reset.in-progress", false);
            World w = Bukkit.getWorld(a.world);
            if (w != null && stored.contains(p + ".spawn.x")) a.spawn = new Location(w, stored.getDouble(p + ".spawn.x"), stored.getDouble(p + ".spawn.y"), stored.getDouble(p + ".spawn.z"), (float)stored.getDouble(p + ".spawn.yaw"), (float)stored.getDouble(p + ".spawn.pitch"));
            if (!a.world.isBlank()) { loadJournal(a); arenas.put(id, a); }
        }
    }
    private boolean saveArenas() {
        YamlConfiguration out = new YamlConfiguration();
        for (Arena a : arenas.values()) {
            String p = "arenas." + a.id; out.set(p + ".world", a.world);
            out.set(p + ".bounds.min-x", a.minX); out.set(p + ".bounds.min-y", a.minY); out.set(p + ".bounds.min-z", a.minZ);
            out.set(p + ".bounds.max-x", a.maxX); out.set(p + ".bounds.max-y", a.maxY); out.set(p + ".bounds.max-z", a.maxZ);
            out.set(p + ".reset.interval-seconds", a.intervalSeconds); out.set(p + ".reset.next-at", a.nextReset);
            out.set(p + ".reset.paused", a.paused); out.set(p + ".reset.in-progress", a.resetting);
            if (a.spawn != null) { out.set(p + ".spawn.x", a.spawn.getX()); out.set(p + ".spawn.y", a.spawn.getY()); out.set(p + ".spawn.z", a.spawn.getZ()); out.set(p + ".spawn.yaw", a.spawn.getYaw()); out.set(p + ".spawn.pitch", a.spawn.getPitch()); }
        }
        try { out.save(arenasFile); return true; } catch (IOException e) { plugin.getLogger().severe("Falha ao salvar arenas.yml: " + e.getMessage()); return false; }
    }
    private void loadCombatState(){
        lastCombat.clear();offlineAt.clear();killStreaks.clear();levelXp.clear();levelPlaySeconds.clear();selectedTalents.clear();
        activeKitItems.clear();activeKitPowers.clear();activePremiumKits.clear();premiumKitCooldowns.clear();kitRerollCooldowns.clear();
        YamlConfiguration data=YamlConfiguration.loadConfiguration(combatFile);ConfigurationSection states=data.getConfigurationSection("players");if(states==null)return;
        for(String key:states.getKeys(false))try{
            UUID id=UUID.fromString(key);String path="players."+key;
            long last=data.getLong(path+".last-combat",0),quit=data.getLong(path+".quit-at",0),premiumUntil=data.getLong(path+".premium-kit-until",0),rerollUntil=data.getLong(path+".kit-reroll-until",0);
            if(last>0)lastCombat.put(id,last);if(quit>0)offlineAt.put(id,quit);if(premiumUntil>0)premiumKitCooldowns.put(id,premiumUntil);if(rerollUntil>0)kitRerollCooldowns.put(id,rerollUntil);
            int streak=data.getInt(path+".kill-streak",0);if(streak>0)killStreaks.put(id,streak);levelXp.put(id,data.getLong(path+".level-xp",0));levelPlaySeconds.put(id,data.getInt(path+".level-active-seconds",0));
            List<String> items=data.getStringList(path+".active-kit-items");if(!items.isEmpty())activeKitItems.put(id,new ArrayList<>(items));
            String power=data.getString(path+".active-kit-power");if(power!=null&&!power.isBlank())activeKitPowers.put(id,power);
            String premium=data.getString(path+".active-premium-kit");if(premium!=null&&!premium.isBlank())activePremiumKits.put(id,premium);
            List<String> talents=data.getStringList(path+".talents.slots");if(!talents.isEmpty()){ArrayList<String> saved=new ArrayList<>(Collections.nCopies(5,""));for(int i=0;i<Math.min(5,talents.size());i++)if(talents.get(i)!=null&&knownTalent(talents.get(i)))saved.set(i,talents.get(i));selectedTalents.put(id,saved);}
        }catch(IllegalArgumentException ignored){}
    }
    private void saveCombatState(UUID id){
        YamlConfiguration data=YamlConfiguration.loadConfiguration(combatFile);String path="players."+id;Long last=lastCombat.get(id),quit=offlineAt.get(id),premiumUntil=premiumKitCooldowns.get(id),rerollUntil=kitRerollCooldowns.get(id);List<String> items=activeKitItems.get(id);String power=activeKitPowers.get(id),premium=activePremiumKits.get(id);
        data.set(path+".last-combat",last);data.set(path+".quit-at",quit);data.set(path+".kill-streak",killStreaks.getOrDefault(id,0));data.set(path+".level-xp",levelXp.getOrDefault(id,0L));data.set(path+".level-active-seconds",levelPlaySeconds.getOrDefault(id,0));
        data.set(path+".active-kit-items",items==null||items.isEmpty()?null:items);data.set(path+".active-kit-power",power);data.set(path+".active-premium-kit",premium);data.set(path+".premium-kit-until",premiumUntil);data.set(path+".kit-reroll-until",rerollUntil);
        List<String> talents=selectedTalents.get(id);data.set(path+".talents.slots",talents==null||talents.stream().allMatch(String::isBlank)?null:talents);
        if(last==null&&quit==null&&premiumUntil==null&&rerollUntil==null&&premium==null&&killStreaks.getOrDefault(id,0)==0&&levelXp.getOrDefault(id,0L)==0&&levelPlaySeconds.getOrDefault(id,0)==0&&(items==null||items.isEmpty())&&power==null)data.set(path,null);
        try{data.save(combatFile);}catch(IOException error){plugin.getLogger().warning("Falha salvando cronômetro anti-camping de "+id+": "+error.getMessage());}
    }

    private void registerKitMenus(){
        customMenus.registerAction("randomkits.kit.preview",(player,value)->{
            String tier=value.toLowerCase(Locale.ROOT);
            if(!List.of("eclipse","astral","quasar","blazar","hypernova","oblivion").contains(tier)){player.sendMessage("§cEsse kit não existe.");return true;}
            customMenus.openSubmenu(player,"rdk_kit_"+tier);return true;
        });
        customMenus.registerAction("randomkits.kit.confirm",(player,value)->{
            String tier=value.toLowerCase(Locale.ROOT);
            if(!hasKitTier(player,tier)){player.sendMessage("§cEsse kit exige o cargo "+tier.toUpperCase(Locale.ROOT)+" ou superior.");return true;}
            if(!inMode(player)){player.sendMessage("§cEntre no modo Random Kits para usar esse kit.");return true;}
            long remaining=premiumKitCooldowns.getOrDefault(player.getUniqueId(),0L)-System.currentTimeMillis();
            if(remaining>0){player.sendMessage("§cSeu kit de cargo está em recarga por "+formatCooldown(remaining)+".");return true;}
            Kit kit=buildPremiumKit(tier);if(kit==null){player.sendMessage("§cEsse kit está configurado incorretamente. Avise a equipe.");return true;}
            giveKit(player,kit,tier);customMenus.closeMenu(player);player.sendMessage("§aKit "+tier.toUpperCase(Locale.ROOT)+" equipado. Seus itens atuais foram substituídos.");return true;
        });
        customMenus.registerAction("randomkits.kit.reroll",(player,value)->{
            if(!inMode(player)){player.sendMessage("§cEntre no modo Random Kits para sortear um kit.");return true;}
            long remaining=kitRerollCooldowns.getOrDefault(player.getUniqueId(),0L)-System.currentTimeMillis();
            if(remaining>0){player.sendMessage("§cVocê poderá sortear outro kit em "+formatCooldown(remaining)+".");return true;}
            giveKit(player);long until=System.currentTimeMillis()+Math.max(60,premiumKits.getLong("reroll-cooldown-seconds",300))*1000L;
            kitRerollCooldowns.put(player.getUniqueId(),until);saveCombatState(player.getUniqueId());customMenus.closeMenu(player);
            player.sendMessage("§aKit aleatório sorteado! Você pode sortear novamente em 5 minutos.");return true;
        });
        registerTalentMenus();
        syncKitPreviewMenus();
    }

    private int talentSlotCount(Player player){
        int slots=1;
        if(player.isOp()||player.hasPermission("randomkits.admin")||player.hasPermission("orbit.adminmode"))return 5;
        List<String> ranks=List.of("eclipse","astral","quasar","blazar","hypernova","oblivion");
        for(int i=0;i<ranks.size();i++)if(hasKitTier(player,ranks.get(i)))slots=Math.max(slots,i+2);
        return Math.min(5,slots);
    }
    private List<String> talentsFor(UUID id){return selectedTalents.computeIfAbsent(id,key->new ArrayList<>(Collections.nCopies(5,"")));}
    private int talentUnlockLevel(TalentInfo talent){return Math.max(1,config.getInt("talents.unlock-levels."+talent.id(),talent.unlockLevel()));}
    // ---------- Talentos (menus no CustomMenus: rdk_talentos e rdk_talentos_escolha) ----------
    private static final String TALENT_SLOTS_MENU="rdk_talentos", TALENT_CHOICE_MENU="rdk_talentos_escolha";
    private final Map<UUID,Integer> talentEditingSlot=new HashMap<>();
    private TalentInfo talentById(String id){return TALENTS.stream().filter(t->t.id().equals(id)).findFirst().orElse(null);}
    private static Component legacyText(String text){return LegacyComponentSerializer.legacySection().deserialize(text).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false);}
    /** Quebra o texto em linhas curtas (regra da lore do CustomMenus: até uns 32 caracteres). */
    private static List<String> wrapLore(String color,String text,int max){
        List<String> lines=new ArrayList<>();StringBuilder line=new StringBuilder();
        for(String word:text.split(" ")){if(line.length()>0&&line.length()+1+word.length()>max){lines.add(color+line);line.setLength(0);}if(line.length()>0)line.append(' ');line.append(word);}
        if(line.length()>0)lines.add(color+line);return lines;
    }
    private static ItemStack talentIcon(Material material,String name,List<String> lore,boolean glow){
        ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.displayName(legacyText(name));
        meta.lore(lore.stream().map(RandomKits::legacyText).toList());if(glow)meta.setEnchantmentGlintOverride(true);item.setItemMeta(meta);return item;
    }
    /** Tira dos espaços os talentos cujo nível o jogador não tem mais. */
    private void clearLockedTalents(Player player){
        List<String> selected=talentsFor(player.getUniqueId());int level=getLevel(player.getUniqueId());boolean changed=false;
        for(int i=0;i<selected.size();i++){TalentInfo info=talentById(selected.get(i));if(info!=null&&level<talentUnlockLevel(info)){selected.set(i,"");changed=true;}}
        if(changed)saveCombatState(player.getUniqueId());
    }
    private void openTalentSlots(Player player){
        if(!inMode(player)){player.sendMessage("§cTalentos só podem ser configurados no modo Random Kits.");return;}
        if(customMenus==null||!customMenus.openMenu(player,TALENT_SLOTS_MENU))player.sendMessage("§cO menu de talentos está indisponível.");
    }
    private ItemStack talentSlotItem(Player player,String value){
        int slot;try{slot=Integer.parseInt(value.trim());}catch(NumberFormatException e){return null;}
        if(slot<0||slot>=5)return null;
        clearLockedTalents(player);
        if(slot>=talentSlotCount(player))return talentIcon(Material.GRAY_DYE,"§8Espaço "+(slot+1)+" bloqueado",List.of("§7Desbloqueie com um","§7cargo superior."),false);
        TalentInfo info=talentById(talentsFor(player.getUniqueId()).get(slot));
        if(info==null)return talentIcon(Material.BOOK,"§dEspaço "+(slot+1)+" vazio",List.of("§eClique para escolher","§eum talento."),false);
        List<String> lore=new ArrayList<>(wrapLore("§7",info.description(),30));lore.add("");lore.add("§8Nível necessário: "+talentUnlockLevel(info));lore.add("§eClique para trocar.");
        return talentIcon(info.icon(),"§dEspaço "+(slot+1)+": §f"+info.name(),lore,true);
    }
    private ItemStack talentChoiceItem(Player player,String value){
        TalentInfo info=talentById(value.trim());if(info==null)return null;
        int slot=talentEditingSlot.getOrDefault(player.getUniqueId(),0);List<String> selected=talentsFor(player.getUniqueId());
        int required=talentUnlockLevel(info),level=getLevel(player.getUniqueId());
        List<String> lore=new ArrayList<>(wrapLore("§7",info.description(),30));lore.add("");
        if(level<required){lore.add("§cDesbloqueia no nível "+required+".");lore.add("§7Seu nível: "+level);return talentIcon(Material.GRAY_DYE,"§8Bloqueado: §f"+info.name(),lore,false);}
        boolean active=info.id().equals(selected.get(slot)),elsewhere=!active&&selected.contains(info.id());
        lore.add(active?"§aEquipado neste espaço.":elsewhere?"§cJá equipado em outro espaço.":"§eClique para equipar.");
        return talentIcon(info.icon(),(active?"§a§l":"§d§l")+info.name(),lore,active);
    }
    private void registerTalentMenus(){
        customMenus.registerAction("randomkits.talents.open",(player,value)->{openTalentSlots(player);return true;});
        customMenus.registerDynamicItem("randomkits.talents.slot",this::talentSlotItem);
        customMenus.registerDynamicItem("randomkits.talents.choose",this::talentChoiceItem);
        customMenus.registerAction("randomkits.talents.slot",(player,value)->{
            if(!inMode(player)){player.sendMessage("§cTalentos só podem ser configurados no modo Random Kits.");return true;}
            int slot;try{slot=Integer.parseInt(value.trim());}catch(NumberFormatException e){return true;}
            if(slot<0||slot>=5)return true;
            if(slot>=talentSlotCount(player)){player.sendMessage("§cEsse espaço exige o cargo ECLIPSE ou superior.");return true;}
            talentEditingSlot.put(player.getUniqueId(),slot);customMenus.openSubmenu(player,TALENT_CHOICE_MENU);return true;
        });
        customMenus.registerAction("randomkits.talents.choose",(player,value)->{
            if(!inMode(player)){player.sendMessage("§cTalentos só podem ser configurados no modo Random Kits.");return true;}
            TalentInfo talent=talentById(value.trim());if(talent==null)return true;
            Integer slot=talentEditingSlot.get(player.getUniqueId());
            if(slot==null||slot>=talentSlotCount(player)){openTalentSlots(player);return true;}
            if(getLevel(player.getUniqueId())<talentUnlockLevel(talent)){player.sendMessage("§cEsse talento desbloqueia no nível "+talentUnlockLevel(talent)+".");return true;}
            List<String> selected=talentsFor(player.getUniqueId());
            if(!talent.id().equals(selected.get(slot))&&selected.contains(talent.id())){player.sendMessage("§eVocê já usa esse talento em outro espaço.");return true;}
            selected.set(slot,talent.id());saveCombatState(player.getUniqueId());talentEditingSlot.remove(player.getUniqueId());
            player.playSound(player.getLocation(),Sound.UI_BUTTON_CLICK,.7f,1.2f);openTalentSlots(player);return true;
        });
    }
    private boolean hasTalent(Player player,String id){TalentInfo talent=TALENTS.stream().filter(info->info.id().equals(id)).findFirst().orElse(null);return talent!=null&&getLevel(player.getUniqueId())>=talentUnlockLevel(talent)&&talentsFor(player.getUniqueId()).contains(id);}
    private boolean knownTalent(String id){return TALENTS.stream().anyMatch(talent->talent.id().equals(id));}
    private boolean talentActive(Player player,String id){Arena arena=arena(player.getLocation());return arena!=null&&!arena.resetting&&inMode(player)&&arenaParticipants.contains(player.getUniqueId())&&hasTalent(player,id);}
    private long talentCooldown(UUID player,String id){return cooldowns.getOrDefault(player,Map.of()).getOrDefault("talent:"+id,0L);}
    private void setTalentCooldown(UUID player,String id,int seconds){cooldowns.computeIfAbsent(player,key->new HashMap<>()).put("talent:"+id,System.currentTimeMillis()+seconds*1000L);}
    private boolean hasKitTier(Player player,String tier){
        List<String> tiers=List.of("eclipse","astral","quasar","blazar","hypernova","oblivion");int required=tiers.indexOf(tier);if(required<0)return false;
        if(player.isOp())return true;
        if(Bukkit.getPluginManager().isPluginEnabled("LuckPerms"))try{
            User user=LuckPermsProvider.get().getUserManager().getUser(player.getUniqueId());
            if(user!=null){
                Set<String> groups=new HashSet<>();groups.add(user.getPrimaryGroup().toLowerCase(Locale.ROOT));
                user.getInheritedGroups(user.getQueryOptions()).forEach(group->groups.add(group.getName().toLowerCase(Locale.ROOT)));
                if(groups.contains("dono")||groups.contains("admin"))return true;
                for(int i=tiers.size()-1;i>=required;i--){
                    String rank=tiers.get(i);String permission=premiumKits.getString("kits."+rank+".permission","orbit.nametag."+rank);
                    if(groups.contains(rank)||user.getCachedData().getPermissionData().checkPermission(permission).asBoolean())return true;
                }
                return false;
            }
        }catch(IllegalStateException ignored){}
        for(int i=tiers.size()-1;i>=required;i--){String permission=premiumKits.getString("kits."+tiers.get(i)+".permission","orbit.nametag."+tiers.get(i));if(player.hasPermission(permission))return true;}
        return false;
    }
    private String formatCooldown(long millis){long seconds=Math.max(1,(millis+999)/1000);return String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);}
    private void syncKitPreviewMenus(){
        if(customMenus==null)return;
        for(String tier:List.of("eclipse","astral","quasar","blazar","hypernova","oblivion")){
            String id="rdk_kit_"+tier;if(!customMenus.hasMenu(id))continue;
            Kit kit=buildPremiumKit(tier);if(kit==null)continue;
            // Linha 1 do menu = hotbar; linha 2 = primeira linha do inventário (itens extras e poder do kit).
            for(int slot=0;slot<18;slot++){
                ItemStack stack=kit.storage[slot];if(stack==null||stack.getType().isAir())customMenus.removeItem(id,slot);
                else customMenus.setItemStack(id,slot,stack,"",List.of(),true);
            }
            for(int i=0;i<4;i++){ItemStack stack=kit.armor[i];if(stack!=null)customMenus.setItemStack(id,18+i,stack,"",List.of(),true);}
            if(kit.offHand!=null)customMenus.setItemStack(id,22,kit.offHand,"<white> Escudo (mão secundária)",List.of(),true);
        }
    }
    private Kit buildPremiumKit(String tier){
        ConfigurationSection section=premiumKits.getConfigurationSection("kits."+tier);if(section==null)return null;
        Kit kit=new Kit();ConfigurationSection items=section.getConfigurationSection("items");
        if(items!=null)for(String key:items.getKeys(false))try{
            ConfigurationSection itemSection=items.getConfigurationSection(key);if(itemSection==null)continue;
            int slot=itemSection.contains("slot")?itemSection.getInt("slot")-1:Integer.parseInt(key)-1;
            if(slot<0||slot>35)continue;ItemStack stack=configuredStack(itemSection);if(stack!=null)kit.storage[slot]=stack;
        }catch(NumberFormatException ignored){}
        else for(Map<?,?> itemMap:premiumKits.getMapList("kits."+tier+".items")){
            int slot=parseInt(String.valueOf(itemMap.get("slot")),0)-1;if(slot<0||slot>35)continue;
            ItemStack stack=configuredStack(itemMap);if(stack!=null)kit.storage[slot]=stack;
        }
        ConfigurationSection armor=section.getConfigurationSection("armor");String[] names={"boots","leggings","chestplate","helmet"};String[] defaults={"IRON_BOOTS","IRON_LEGGINGS","IRON_CHESTPLATE","IRON_HELMET"};
        for(int i=0;i<4;i++){ItemStack stack=configuredStack(armor==null?null:armor.getConfigurationSection(names[i]));if(stack==null)stack=item(defaults[i]);kit.armor[i]=stack;}
        kit.offHand=configuredStack(section.getConfigurationSection("offhand"));if(kit.offHand==null)kit.offHand=new ItemStack(Material.SHIELD);
        applyVipVisual(kit,tier);
        // Poder fixo do kit (power: <id> em premium-kits.yml). Sem ele, o kit recebe um poder sorteado ao ser entregue.
        String power=section.getString("power","");
        if(!power.isBlank()&&powers.contains("powers."+power))for(int slot=0;slot<kit.storage.length;slot++)if(kit.storage[slot]==null){kit.storage[slot]=powerItem(power);break;}
        return kit;
    }
    /** Nome, descrição e poção opcionais de um item do kit VIP (name e lore em MiniMessage; potion = tipo de poção do Paper). */
    private ItemStack decorateKitItem(ItemStack stack,Object name,Object lore,Object potion){
        ItemMeta meta=stack.getItemMeta();if(meta==null)return stack;
        net.kyori.adventure.text.minimessage.MiniMessage mini=net.kyori.adventure.text.minimessage.MiniMessage.miniMessage();
        if(name!=null&&!String.valueOf(name).isBlank())meta.displayName(mini.deserialize(String.valueOf(name)).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false));
        if(lore instanceof List<?> lines&&!lines.isEmpty())meta.lore(lines.stream().map(line->mini.deserialize(String.valueOf(line)).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false)).toList());
        if(potion!=null&&meta instanceof org.bukkit.inventory.meta.PotionMeta potionMeta)try{potionMeta.setBasePotionType(org.bukkit.potion.PotionType.valueOf(String.valueOf(potion).trim().toUpperCase(Locale.ROOT)));}
            catch(IllegalArgumentException error){getLogger().warning("Poção desconhecida em premium-kits.yml: "+potion);}
        stack.setItemMeta(meta);return stack;
    }
    /**
     * Visual do VIP nos itens do kit (armas, escudo, armadura e coroa), o mesmo do SMP. Usa o VipVisual do OrbitCosmetics,
     * que guarda o visual no próprio item: se o item cair e outro jogador pegar, o visual vai junto.
     * Sem OrbitCosmetics, o kit sai sem visual.
     */
    private java.lang.reflect.Method vipVisualApply;
    private boolean vipVisualMissing;
    private void applyVipVisual(Kit kit,String tier){
        if(vipVisualMissing)return;
        if(vipVisualApply==null)try{
            org.bukkit.plugin.Plugin cosmetics=Bukkit.getPluginManager().getPlugin("OrbitCosmetics");
            if(cosmetics==null||!cosmetics.isEnabled())return;
            vipVisualApply=cosmetics.getClass().getClassLoader().loadClass("net.redeorbit.cosmetics.VipVisual").getDeclaredMethod("apply",ItemStack.class,String.class);
            vipVisualApply.setAccessible(true);
        }catch(ReflectiveOperationException|RuntimeException error){vipVisualMissing=true;getLogger().warning("Visual dos kits VIP indisponível (OrbitCosmetics): "+error.getMessage());return;}
        List<ItemStack> stacks=new ArrayList<>(Arrays.asList(kit.storage));stacks.addAll(Arrays.asList(kit.armor));stacks.add(kit.offHand);
        for(ItemStack stack:stacks)if(stack!=null&&!stack.getType().isAir())try{vipVisualApply.invoke(null,stack,tier.toLowerCase(Locale.ROOT));}
            catch(ReflectiveOperationException|RuntimeException error){getLogger().warning("Falha ao aplicar o visual VIP "+tier+": "+error.getMessage());return;}
    }
    private ItemStack configuredStack(ConfigurationSection section){
        if(section==null)return null;Material type=Material.matchMaterial(section.getString("material",""));if(type==null||!type.isItem()||type.isAir())return null;
        int amount=Math.max(1,Math.min(type.getMaxStackSize(),section.getInt("amount",1)));ItemStack stack=new ItemStack(type,amount);
        ConfigurationSection enchants=section.getConfigurationSection("enchantments");Map<String,Integer> levels=new HashMap<>();if(enchants!=null)for(String key:enchants.getKeys(false))levels.put(key,enchants.getInt(key,1));
        return decorateKitItem(addConfiguredEnchants(stack,levels),section.getString("name"),section.getList("lore"),section.getString("potion"));
    }
    private ItemStack configuredStack(Map<?,?> values){
        Object materialValue=values.get("material"),amountValue=values.get("amount");Material type=Material.matchMaterial(materialValue==null?"":String.valueOf(materialValue));if(type==null||!type.isItem()||type.isAir())return null;
        int amount=Math.max(1,Math.min(type.getMaxStackSize(),parseInt(amountValue==null?"1":String.valueOf(amountValue),1)));ItemStack stack=new ItemStack(type,amount);
        Object raw=values.get("enchantments");if(raw instanceof Map<?,?> map){Map<String,Integer> levels=new HashMap<>();map.forEach((key,value)->levels.put(String.valueOf(key),parseInt(String.valueOf(value),1)));stack=addConfiguredEnchants(stack,levels);}
        return decorateKitItem(stack,values.get("name"),values.get("lore"),values.get("potion"));
    }
    private ItemStack addConfiguredEnchants(ItemStack stack,Map<String,Integer> levels){
        if(levels.isEmpty())return stack;ItemMeta meta=stack.getItemMeta();int cap=Math.max(1,Math.min(5,premiumKits.getInt("max-enchantment-level",2)));
        for(Map.Entry<String,Integer> entry:levels.entrySet()){String key=entry.getKey().toLowerCase(Locale.ROOT).replace('-','_');Enchantment enchant=Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key));if(enchant==null)continue;int level=Math.max(1,Math.min(cap,entry.getValue()));try{meta.addEnchant(enchant,level,true);}catch(IllegalArgumentException ignored){}}
        stack.setItemMeta(meta);return stack;
    }
    private void giveKit(Player p,Kit kit,String premiumTier){
        addRandomPremiumPower(kit,premiumTier);
        PlayerInventory inv=p.getInventory();inv.clear();inv.setStorageContents(kit.storage);inv.setArmorContents(kit.armor);inv.setItemInOffHand(kit.offHand);inv.setHeldItemSlot(0);p.updateInventory();
        recordKitIssued(p,kit);activePremiumKits.put(p.getUniqueId(),premiumTier);saveCombatState(p.getUniqueId());
    }
    private void addRandomPremiumPower(Kit kit,String tier){
        if(!premiumKits.getString("kits."+tier.toLowerCase(Locale.ROOT)+".power","").isBlank())return; // já tem poder fixo
        int budget=switch(tier.toLowerCase(Locale.ROOT)){case "eclipse"->5;case "astral"->6;case "quasar"->8;case "blazar"->9;case "hypernova"->10;case "oblivion"->11;default->0;};
        if(budget<=0)return;String power=choosePower(ThreadLocalRandom.current(),budget);if(power==null)return;
        for(int slot=0;slot<kit.storage.length;slot++)if(kit.storage[slot]==null){kit.storage[slot]=powerItem(power);return;}
    }
    public void resetKillStreak(UUID playerId){if(playerId==null)return;killStreaks.remove(playerId);saveCombatState(playerId);}

    @EventHandler(priority=EventPriority.MONITOR)
    public void trackArenaDeath(PlayerDeathEvent event){
        Player victim=event.getEntity();if(!inMode(victim))return;
        UUID victimId=victim.getUniqueId();
        secondChanceUsed.remove(victimId);
        if(activePremiumKits.remove(victimId)!=null){long until=System.currentTimeMillis()+Math.max(60,premiumKits.getLong("kit-cooldown-after-death-seconds",1800))*1000L;premiumKitCooldowns.put(victimId,until);saveCombatState(victimId);}
        Arena arena=arena(victim.getLocation());if(arena==null)return;
        recordKitResult(victimId,false);killStreaks.remove(victimId);saveCombatState(victimId);
        KillCredit credit=lastDamager.remove(victimId);long now=System.currentTimeMillis();long window=Math.max(1,config.getLong("kill-credit-seconds",15))*1000L;
        UUID killerId=null;
        if(credit!=null&&now-credit.timestamp()<=window&&!credit.attacker().equals(victimId))killerId=credit.attacker();
        else if(victim.getKiller()!=null&&!victim.getKiller().getUniqueId().equals(victimId))killerId=victim.getKiller().getUniqueId();
        if(killerId==null)return;
        Player killer=Bukkit.getPlayer(killerId);if(killer==null||!inMode(killer)||arena(killer.getLocation())!=arena)return;
        double ethersChance=Math.max(0,Math.min(100,config.getDouble("ethers.kill-drop-chance-percent",2.0)));
        if(ethersChance>0&&ThreadLocalRandom.current().nextDouble(100)<ethersChance){
            EthersService ethers=Bukkit.getServicesManager().load(EthersService.class);
            long amount=Math.max(1,config.getLong("ethers.kill-drop-amount",1));
            if(ethers!=null&&ethers.deposit(killerId,amount)){
                killer.sendActionBar(Component.text("✦ Você encontrou "+amount+" Éter(es)! Saldo: "+ethers.balance(killerId),NamedTextColor.LIGHT_PURPLE));
                killer.playSound(killer.getLocation(),Sound.ENTITY_EXPERIENCE_ORB_PICKUP,.8f,1.6f);
            }
        }
        recordKitResult(killerId,true);int streak=killStreaks.merge(killerId,1,Integer::sum);saveCombatState(killerId);saveAnalytics();
        if(talentActive(killer,"passos-do-cometa")){killer.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED,100,1));killer.setHealth(Math.min(killer.getMaxHealth(),killer.getHealth()+1.0));killer.getWorld().playSound(killer.getLocation(),Sound.ENTITY_FIREWORK_ROCKET_TWINKLE,.8f,1.2f);killer.sendActionBar(Component.text("Passos do Cometa: velocidade e meio coracao restaurados.",NamedTextColor.LIGHT_PURPLE));}
        Plugin orbit=Bukkit.getPluginManager().getPlugin("OrbitAdmin");
        if(orbit!=null)try{orbit.getClass().getMethod("recordRandomKitsKill",UUID.class,int.class).invoke(orbit,killerId,streak);}catch(ReflectiveOperationException ex){plugin.getLogger().warning("Não foi possível atualizar abates do modo no OrbitAdmin: "+ex.getMessage());}
        if(claimKillXp(killerId,victimId))addLevelXp(killerId,config.getInt("progression.kill-xp",40));
    }
    private void loadAnalytics(){analytics=YamlConfiguration.loadConfiguration(analyticsFile);pairXpCooldowns.clear();ConfigurationSection pairs=analytics.getConfigurationSection("anti-farm.pair-last-xp");long now=System.currentTimeMillis(),window=Math.max(1,config.getLong("anti-xp-farm.pair-cooldown-minutes",60))*60000L;if(pairs!=null)for(String key:new HashSet<>(pairs.getKeys(false))){long last=pairs.getLong(key,0);if(last>0&&now-last<window)pairXpCooldowns.put(key,last);else analytics.set("anti-farm.pair-last-xp."+key,null);}saveAnalytics();}
    private void saveAnalytics(){try{analytics.save(analyticsFile);}catch(IOException e){plugin.getLogger().warning("Falha salvando dados de balanceamento: "+e.getMessage());}}
    private void count(String path,long amount){analytics.set(path,analytics.getLong(path,0)+amount);}
    private String itemPower(ItemStack item){return item==null||!item.hasItemMeta()?null:item.getItemMeta().getPersistentDataContainer().get(powerKey,PersistentDataType.STRING);}
    private void recordKitIssued(Player player,Kit kit){List<String> items=new ArrayList<>();String power=null;for(ItemStack item:kit.storage)if(item!=null&&!item.getType().isAir()){String material=item.getType().name();items.add(material);count("kits.items."+material+".issued",1);String id=itemPower(item);if(id!=null)power=id;}for(ItemStack item:kit.armor)if(item!=null&&!item.getType().isAir()){String material=item.getType().name();items.add(material);count("kits.items."+material+".issued",1);}if(kit.offHand!=null&&!kit.offHand.getType().isAir()){String material=kit.offHand.getType().name();items.add(material);count("kits.items."+material+".issued",1);}UUID id=player.getUniqueId();activeKitItems.put(id,items);if(power==null)activeKitPowers.remove(id);else{activeKitPowers.put(id,power);count("powers."+power+".issued",1);}count("kits.issued",1);saveAnalytics();}
    private void recordKitResult(UUID id,boolean kill){String result=kill?"kills":"deaths";count("results."+result,1);for(String item:activeKitItems.getOrDefault(id,List.of()))count("kits.items."+item+"."+result,1);String power=activeKitPowers.get(id);if(power!=null)count("powers."+power+"."+result,1);}
    private String pairKey(UUID first,UUID second){String a=first.toString(),b=second.toString();return a.compareTo(b)<0?a+"_"+b:b+"_"+a;}
    private boolean claimKillXp(UUID killer,UUID victim){long now=System.currentTimeMillis(),window=Math.max(1,config.getLong("anti-xp-farm.pair-cooldown-minutes",60))*60000L;pairXpCooldowns.entrySet().removeIf(entry->{if(now-entry.getValue()>=window){analytics.set("anti-farm.pair-last-xp."+entry.getKey(),null);return true;}return false;});String pair=pairKey(killer,victim);Long last=pairXpCooldowns.get(pair);if(last!=null&&now-last<window)return false;pairXpCooldowns.put(pair,now);analytics.set("anti-farm.pair-last-xp."+pair,now);return true;}
    private void showAnalytics(CommandSender sender){sender.sendMessage("§d§lRANDOMKITS — DADOS DE BALANCEAMENTO");sender.sendMessage("§fKits entregues: §d"+analytics.getLong("kits.issued",0)+"  §fAbates: §a"+analytics.getLong("results.kills",0)+"  §fMortes: §c"+analytics.getLong("results.deaths",0));ConfigurationSection powersSection=analytics.getConfigurationSection("powers");if(powersSection!=null){sender.sendMessage("§dPoderes — entregues / ativações / abates / mortes:");powersSection.getKeys(false).stream().sorted(Comparator.comparingLong((String id)->analytics.getLong("powers."+id+".issued",0)).reversed()).limit(5).forEach(id->sender.sendMessage("§7"+id+" §8» §f"+analytics.getLong("powers."+id+".issued",0)+" / "+analytics.getLong("powers."+id+".activations",0)+" / "+analytics.getLong("powers."+id+".kills",0)+" / "+analytics.getLong("powers."+id+".deaths",0)));}ConfigurationSection itemsSection=analytics.getConfigurationSection("kits.items");if(itemsSection!=null){sender.sendMessage("§dItens mais distribuídos — kits / abates / mortes:");itemsSection.getKeys(false).stream().sorted(Comparator.comparingLong((String id)->analytics.getLong("kits.items."+id+".issued",0)).reversed()).limit(5).forEach(id->sender.sendMessage("§7"+id+" §8» §f"+analytics.getLong("kits.items."+id+".issued",0)+" / "+analytics.getLong("kits.items."+id+".kills",0)+" / "+analytics.getLong("kits.items."+id+".deaths",0)));}sender.sendMessage("§8XP contra a mesma dupla libera de novo após "+config.getLong("anti-xp-farm.pair-cooldown-minutes",60)+" min.");}
    private int xpForNextLevel(int level){return config.getInt("progression.base-xp-per-level",120)+Math.max(1,level)*config.getInt("progression.xp-increase-per-level",25);}
    public int getLevel(UUID id){long xp=levelXp.getOrDefault(id,0L);int level=1;while(xp>=xpForNextLevel(level)&&level<Integer.MAX_VALUE-1){xp-=xpForNextLevel(level);level++;}return level;}
    public String getLevelProgress(UUID id){long xp=levelXp.getOrDefault(id,0L);int level=1;while(xp>=xpForNextLevel(level)&&level<Integer.MAX_VALUE-1){xp-=xpForNextLevel(level);level++;}return xp+"/"+xpForNextLevel(level)+" XP";}
    public String getLevelBar(UUID id){long xp=levelXp.getOrDefault(id,0L);int level=1;while(xp>=xpForNextLevel(level)&&level<Integer.MAX_VALUE-1){xp-=xpForNextLevel(level);level++;}int required=xpForNextLevel(level),filled=(int)Math.min(8,(xp*8)/Math.max(1,required));return "§d"+"●".repeat(filled)+"§0"+"●".repeat(8-filled);}
    private void addLevelXp(UUID id,int amount){if(id==null||amount<=0)return;int oldLevel=getLevel(id);levelXp.merge(id,(long)amount,Long::sum);int newLevel=getLevel(id);saveCombatState(id);Player player=Bukkit.getPlayer(id);if(player==null)return;player.sendActionBar(Component.text("+"+amount+" XP  •  Nível "+newLevel,NamedTextColor.LIGHT_PURPLE));if(newLevel>oldLevel){player.showTitle(Title.title(Component.text("NÍVEL "+newLevel,NamedTextColor.LIGHT_PURPLE),Component.text("Sua jornada no RandomKits continua!",NamedTextColor.WHITE)));player.playSound(player.getLocation(),Sound.ENTITY_PLAYER_LEVELUP,1f,1f);}}
    private void tickLevelProgress(){Map<Arena,Integer> active=new HashMap<>();for(Player p:Bukkit.getOnlinePlayers())if(inMode(p)&&!p.isDead()&&(p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.ADVENTURE)){Arena a=arena(p.getLocation());if(a!=null&&!a.resetting)active.merge(a,1,Integer::sum);}int secondsPerAward=Math.max(60,config.getInt("progression.active-minutes-per-award",5)*60);for(Player p:Bukkit.getOnlinePlayers()){Arena a=arena(p.getLocation());if(!inMode(p)||a==null||a.resetting||p.isDead()||(p.getGameMode()!=GameMode.SURVIVAL&&p.getGameMode()!=GameMode.ADVENTURE)||active.getOrDefault(a,0)<2)continue;UUID id=p.getUniqueId();int seconds=levelPlaySeconds.merge(id,1,Integer::sum);if(seconds>=secondsPerAward){levelPlaySeconds.put(id,seconds-secondsPerAward);addLevelXp(id,config.getInt("progression.active-xp",5));}else if(seconds%30==0)saveCombatState(id);}}
    private File journal(Arena a) { return new File(folder, "journal-" + a.id + ".txt"); }
    private void loadJournal(Arena a) {
        File file = journal(a); if (!file.isFile()) return;
        try {
            for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                String[] part = line.split("\\t", 5); if (part.length != 5) continue;
                String key = part[0] + "," + part[1] + "," + part[2];
                String original = new String(Base64.getDecoder().decode(part[3]), StandardCharsets.UTF_8);
                if (!isFluidMaterial(originalMaterial(original))) a.changed.putIfAbsent(key, original);
            }
        } catch (Exception e) { plugin.getLogger().severe("Journal de arena ilegível " + a.id + "; rollback automático pausado: " + e.getMessage()); a.paused = true; }
    }
    private String blockKey(Block b) { return b.getX() + "," + b.getY() + "," + b.getZ(); }
    private void record(Block b) {
        record(b,b.getBlockData().getAsString());
    }
    private void record(Block b,String data) {
        Arena a = arena(b.getLocation()); if (a == null || a.resetting || !isModeWorld(b.getWorld(),lobbyConfig)) return;
        if (isFluidMaterial(originalMaterial(data))) return;
        String key = blockKey(b); if (a.changed.containsKey(key)) return;
        String[] pos = key.split(",");
        String line = pos[0] + "\t" + pos[1] + "\t" + pos[2] + "\t" + Base64.getEncoder().encodeToString(data.getBytes(StandardCharsets.UTF_8)) + "\t0\n";
        try {
            Files.writeString(journal(a).toPath(), line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            a.changed.put(key, data);
        } catch (IOException e) { plugin.getLogger().severe("Não registrei bloco antes da alteração em " + a.id + ": " + e.getMessage()); }
    }
    private Arena arena(Location l) {
        return arenas.values().stream().filter(a->a.contains(l))
                .min(Comparator.comparingInt(a->a.spawn==null?1:0)).orElse(null);
    }
    private boolean insideArenaFootprint(Arena arena, Location location) {
        return arena!=null&&location!=null&&location.getWorld()!=null
                &&location.getWorld().getName().equalsIgnoreCase(arena.world)
                &&location.getBlockX()>=arena.minX&&location.getBlockX()<=arena.maxX
                &&location.getBlockZ()>=arena.minZ&&location.getBlockZ()<=arena.maxZ;
    }
    private boolean nearArenaEntry(Arena arena, Location location) {
        return arena!=null&&arena.spawn!=null&&location!=null&&location.getWorld()!=null
                &&arena.spawn.getWorld()!=null&&location.getWorld().equals(arena.spawn.getWorld())
                &&location.distanceSquared(arena.spawn)<=36.0;
    }
    private void showArenaExitNotice(Player player, long remainingMillis, boolean walking) {
        long now=System.currentTimeMillis(), next=lastArenaNotice.getOrDefault(player.getUniqueId(),0L);
        if(now<next)return;
        lastArenaNotice.put(player.getUniqueId(),now+1500L);
        String message=walking?"Não dá para sair andando da arena. Use /spawn após o combate.":
                "Você está em combate. Saída liberada em "+Math.max(1,(remainingMillis+999)/1000)+"s sem receber dano.";
        player.sendActionBar(Component.text(message,NamedTextColor.YELLOW));
    }
    private Arena arenaForPlayer(Player p) { return arena(p.getLocation()); }
    private Arena arenaInWorld(World world){for(Arena a:arenas.values())if(a.world.equalsIgnoreCase(world.getName())&&a.spawn!=null)return a;return null;}
    private boolean duplicateArenaWithoutSpawn(Arena candidate){
        if(candidate.spawn!=null)return false;
        for(Arena other:arenas.values())if(other!=candidate&&other.spawn!=null&&other.world.equalsIgnoreCase(candidate.world)
                &&other.minX==candidate.minX&&other.maxX==candidate.maxX&&other.minY==candidate.minY&&other.maxY==candidate.maxY
                &&other.minZ==candidate.minZ&&other.maxZ==candidate.maxZ)return true;
        return false;
    }
    private boolean overlaps(Arena one,Arena two){
        return one.world.equalsIgnoreCase(two.world)&&one.minX<=two.maxX&&one.maxX>=two.minX
                &&one.minY<=two.maxY&&one.maxY>=two.minY&&one.minZ<=two.maxZ&&one.maxZ>=two.minZ;
    }
    private YamlConfiguration loadLobbyConfig(){
        Plugin orbit=Bukkit.getPluginManager().getPlugin("OrbitAdmin");
        lobbyConfigFile=orbit==null?new File(new File(getDataFolder().getParentFile(),"OrbitAdmin"),"lobby.yml"):new File(orbit.getDataFolder(),"lobby.yml");
        lobbyConfigStamp=fileStamp(lobbyConfigFile);
        return YamlConfiguration.loadConfiguration(lobbyConfigFile);
    }
    private long fileStamp(File file){return file.exists()?file.lastModified()*31L+file.length():0L;}
    private void refreshLobbyConfig(){long stamp=fileStamp(lobbyConfigFile);if(stamp!=lobbyConfigStamp){lobbyConfig=YamlConfiguration.loadConfiguration(lobbyConfigFile);lobbyConfigStamp=stamp;}}
    private boolean isModeWorld(World world,YamlConfiguration lobby){
        if(world==null||lobby==null)return false;
        String root=world.getName();Set<String> seen=new HashSet<>();
        while(seen.add(root)){String parent=lobby.getString("world-hierarchy."+root+".parent");if(parent==null||parent.isBlank())break;root=parent;}
        return config.getString("mode-id","randomkits").equalsIgnoreCase(lobby.getString("world-game-modes."+root,""));
    }
    private Difficulty parseDifficulty(String value){try{return Difficulty.valueOf(value.trim().toUpperCase(Locale.ROOT));}catch(Exception ignored){return Difficulty.NORMAL;}}
    private int parseInt(String value,int fallback){try{return Integer.parseInt(value);}catch(Exception ignored){return fallback;}}
    private boolean inMode(Player p) {
        refreshLobbyConfig();
        return isModeWorld(p.getWorld(), lobbyConfig);
    }
    private void scheduleKitIfInMode(Player p, boolean protectFall) {
        scheduleKitIfInMode(p, protectFall, false);
    }
    private void scheduleKitIfInMode(Player p, boolean protectFall, boolean forceKit) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || !config.getBoolean("enabled", true) || !inMode(p)) return;
            Arena a=arenaForPlayer(p);if(a==null)a=arenaInWorld(p.getWorld());
            if(a!=null&&(a.contains(p.getLocation())||nearArenaEntry(a,p.getLocation()))){
                arenaParticipants.add(p.getUniqueId());
                lastPvpAt.putIfAbsent(p.getUniqueId(),System.currentTimeMillis());
            }
            if(protectFall&&a!=null&&a.spawn!=null){
                if(!p.getWorld().equals(a.spawn.getWorld())||p.getLocation().distanceSquared(a.spawn)>0.25)systemTeleport(p,a.spawn);
                protectFall(p);
            }
            if(forceKit||!lastCombat.containsKey(p.getUniqueId())){
                if(config.getBoolean("force-survival",true))p.setGameMode(GameMode.SURVIVAL);
                giveKit(p);lastCombat.put(p.getUniqueId(),System.currentTimeMillis());saveCombatState(p.getUniqueId());
            }
            lastPvpAt.putIfAbsent(p.getUniqueId(),System.currentTimeMillis());
            campingStage.remove(p.getUniqueId());
        });
    }
    private void sendToArenaSpawn(Player player){
        if(!player.isOnline()||!config.getBoolean("enabled",true)||!inMode(player))return;
        Arena arena=arenaInWorld(player.getWorld());
        if(arena==null||arena.spawn==null||arena.resetting)return;
        if(!player.getWorld().equals(arena.spawn.getWorld())||player.getLocation().distanceSquared(arena.spawn)>0.25){systemTeleport(player,arena.spawn);protectFall(player);}
    }
    private void protectFall(Player player){
        long seconds=Math.max(15,config.getLong("fall-protection-seconds",15));
        fallProtection.put(player.getUniqueId(),System.currentTimeMillis()+seconds*1000L);
    }
    @EventHandler public void changedWorld(PlayerChangedWorldEvent event){
        Player player=event.getPlayer();
        boolean wasInMode=isModeWorld(event.getFrom(),lobbyConfig);
        if(!inMode(player)){
            arenaParticipants.remove(player.getUniqueId());lastArenaNotice.remove(player.getUniqueId());secondChanceUsed.remove(player.getUniqueId());
            return;
        }
        if(!wasInMode)scheduleKitIfInMode(player,true,true);
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!player.isOnline()||!inMode(player))return;
            Arena arena=arenaInWorld(player.getWorld());
            if(arena!=null&&(arena.contains(player.getLocation())||nearArenaEntry(arena,player.getLocation()))){
                arenaParticipants.add(player.getUniqueId());
                lastPvpAt.putIfAbsent(player.getUniqueId(),System.currentTimeMillis());
            }else arenaParticipants.remove(player.getUniqueId());
        });
    }
    @EventHandler public void join(PlayerJoinEvent event){
        Player player=event.getPlayer();scheduleKitIfInMode(player,true,false);
        // Ao entrar, sempre no spawn da arena (nunca no último lugar); repete depois do login, que pode mover o jogador.
        Bukkit.getScheduler().runTaskLater(plugin,()->sendToArenaSpawn(player),40L);
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!player.isOnline()||!inMode(player))return;
            Arena arena=arenaInWorld(player.getWorld());
            if(arena!=null&&(arena.contains(player.getLocation())||nearArenaEntry(arena,player.getLocation()))){
                arenaParticipants.add(player.getUniqueId());
                lastPvpAt.putIfAbsent(player.getUniqueId(),System.currentTimeMillis());
            }
        });
    }
    @EventHandler public void quit(PlayerQuitEvent event){
        UUID id=event.getPlayer().getUniqueId();
        // Persist remaining active-play seconds immediately; quit can happen before the 30-second checkpoint.
        saveCombatState(id);dirtyCombat.remove(id);arenaParticipants.remove(id);arenaBypasses.remove(id);lastArenaNotice.remove(id);secondChanceUsed.remove(id);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void respawn(PlayerRespawnEvent event){
        Player player=event.getPlayer();
        secondChanceUsed.remove(player.getUniqueId());
        if(!config.getBoolean("enabled",true)||!isModeWorld(player.getWorld(),lobbyConfig))return;
        Arena arena=arenaInWorld(player.getWorld());
        if(arena!=null&&arena.spawn!=null)event.setRespawnLocation(arena.spawn.clone());
        if(arena!=null){arenaParticipants.add(player.getUniqueId());lastPvpAt.put(player.getUniqueId(),System.currentTimeMillis());}
        protectFall(player);
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!player.isOnline()||!inMode(player))return;
            if(config.getBoolean("force-survival",true))player.setGameMode(GameMode.SURVIVAL);
            giveKit(player);
            long now=System.currentTimeMillis();lastCombat.put(player.getUniqueId(),now);lastPvpAt.put(player.getUniqueId(),now);
            campingStage.remove(player.getUniqueId());saveCombatState(player.getUniqueId());
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void enteringArena(PlayerMoveEvent event){
        if(event.getTo()==null||!inMode(event.getPlayer()))return;
        if(arena(event.getFrom())==null&&arena(event.getTo())!=null){
            Player player=event.getPlayer();arenaParticipants.add(player.getUniqueId());secondChanceUsed.remove(player.getUniqueId());protectFall(player);
            long now=System.currentTimeMillis();lastCombat.put(player.getUniqueId(),now);lastPvpAt.put(player.getUniqueId(),now);campingStage.remove(player.getUniqueId());
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void preventWalkingOut(PlayerMoveEvent event){
        Location to=event.getTo();if(to==null)return;
        Player player=event.getPlayer();UUID id=player.getUniqueId();
        if(!config.getBoolean("enabled",true)||!inMode(player)||!arenaParticipants.contains(id)
                ||player.hasPermission("randomkits.admin")||worldGuardBypass(player)||arenaBypasses.contains(id)
                ||(player.getGameMode()!=GameMode.SURVIVAL&&player.getGameMode()!=GameMode.ADVENTURE))return;
        Arena arena=arenaInWorld(player.getWorld());
        if(arena==null||insideArenaFootprint(arena,to))return;
        Location held=event.getFrom().clone();held.setYaw(to.getYaw());held.setPitch(to.getPitch());event.setTo(held);
        showArenaExitNotice(player,0,true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void restrictArenaTeleport(PlayerTeleportEvent event){
        Player player=event.getPlayer();UUID id=player.getUniqueId();
        if(!config.getBoolean("enabled",true)||!inMode(player)||!arenaParticipants.contains(id)||entryTeleports.contains(id)||worldGuardBypass(player)||arenaBypasses.contains(id))return;
        Arena arena=arenaInWorld(player.getWorld());Location destination=event.getTo();
        if(arena==null||destination==null||arena.contains(destination))return;
        if(player.hasPermission("randomkits.admin")){arenaParticipants.remove(id);secondChanceUsed.remove(id);return;}
        long exitDelay=Math.max(0L,config.getLong("arena-exit-combat-seconds",20L))*1000L;
        long elapsed=System.currentTimeMillis()-lastPvpAt.getOrDefault(id,System.currentTimeMillis());
        if(elapsed<exitDelay){event.setCancelled(true);showArenaExitNotice(player,exitDelay-elapsed,false);return;}
        arenaParticipants.remove(id);secondChanceUsed.remove(id);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void playerCombat(EntityDamageByEntityEvent event){
        if(!(event.getEntity() instanceof Player victim))return;
        Player attacker=event.getDamager() instanceof Player direct?direct:
                event.getDamager() instanceof Projectile projectile&&projectile.getShooter() instanceof Player shooter?shooter:null;
        if(attacker==null||attacker.equals(victim)||systemDamage.contains(victim.getUniqueId())||!inMode(attacker)||!inMode(victim))return;
        Arena arena=arena(attacker.getLocation());if(arena==null||arena!=arena(victim.getLocation()))return;
        long now=System.currentTimeMillis();
        for(Player player:List.of(attacker,victim)){UUID id=player.getUniqueId();lastCombat.put(id,now);lastPvpAt.put(id,now);campingStage.remove(id);dirtyCombat.add(id);}
        lastDamager.put(victim.getUniqueId(),new KillCredit(attacker.getUniqueId(),now));
        if(talentActive(attacker,"vampiro")&&ThreadLocalRandom.current().nextDouble()<0.35){attacker.setHealth(Math.min(attacker.getMaxHealth(),attacker.getHealth()+1.0));attacker.getWorld().playSound(attacker.getLocation(),Sound.ENTITY_BAT_TAKEOFF,.65f,1.4f);attacker.sendActionBar(Component.text("Vampiro: meio coracao roubado.",NamedTextColor.RED));}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void talentIncomingDamage(EntityDamageEvent event){
        if(!(event.getEntity() instanceof Player victim))return;
        UUID id=victim.getUniqueId();
        if(talentActive(victim,"segunda-chance")&&!secondChanceUsed.contains(id)&&event.getFinalDamage()>=victim.getHealth()){
            secondChanceUsed.add(id);event.setCancelled(true);victim.setHealth(victim.getMaxHealth());victim.setFireTicks(0);
            victim.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.ABSORPTION,200,1));
            victim.getWorld().playSound(victim.getLocation(),Sound.ITEM_TOTEM_USE,1f,1f);victim.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING,victim.getLocation().add(0,1,0),30,.5,.8,.5,.1);
            victim.showTitle(Title.title(Component.text("SEGUNDA CHANCE",NamedTextColor.GOLD),Component.text("Totem ativado automaticamente",NamedTextColor.YELLOW)));return;
        }
        if(event instanceof EntityDamageByEntityEvent hit){
            if(talentActive(victim,"pele-de-ferro")&&talentCooldown(id,"pele-de-ferro")<=System.currentTimeMillis()){
                event.setDamage(event.getDamage()*.70);setTalentCooldown(id,"pele-de-ferro",18);victim.getWorld().playSound(victim.getLocation(),Sound.ITEM_SHIELD_BLOCK,.8f,.9f);victim.sendActionBar(Component.text("Pele de Ferro: golpe reduzido.",NamedTextColor.GRAY));
            }
            Player attacker=hit.getDamager() instanceof Player direct?direct:hit.getDamager() instanceof Projectile projectile&&projectile.getShooter() instanceof Player shooter?shooter:null;
            if(attacker!=null&&talentActive(attacker,"cacador")&&arena(attacker.getLocation())==arena(victim.getLocation())&&victim.getHealth()/victim.getMaxHealth()>.75)event.setDamage(event.getDamage()*1.12);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void talentBerserker(EntityDamageEvent event){
        if(!(event.getEntity() instanceof Player player)||!talentActive(player,"berserker"))return;
        Bukkit.getScheduler().runTask(plugin,()->{
            UUID id=player.getUniqueId();if(!player.isOnline()||player.isDead()||!talentActive(player,"berserker")||player.getHealth()>4.0||talentCooldown(id,"berserker")>System.currentTimeMillis())return;
            player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.STRENGTH,120,0));player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED,120,0));setTalentCooldown(id,"berserker",45);player.getWorld().playSound(player.getLocation(),Sound.ENTITY_RAVAGER_ROAR,.7f,1.4f);player.sendActionBar(Component.text("Instinto Berserker: Forca e Velocidade ativadas!",NamedTextColor.RED));
        });
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void entryFallDamage(EntityDamageEvent event){
        if(!(event.getEntity() instanceof Player player)||event.getCause()!=EntityDamageEvent.DamageCause.FALL)return;
        Long until=fallProtection.get(player.getUniqueId());
        if(until==null)return;
        if(until>=System.currentTimeMillis()&&inMode(player))event.setCancelled(true);
        fallProtection.remove(player.getUniqueId());
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void arenaBlockBreak(BlockBreakEvent event){
        Arena arena=arena(event.getBlock().getLocation());if(arena==null||!inMode(event.getPlayer()))return;
        if(arena.resetting){event.setCancelled(true);event.getPlayer().sendMessage("§eAguarde a restauração da arena terminar.");return;}
        if(config.getBoolean("protect-tile-blocks",true)&&event.getBlock().getState() instanceof TileState){
            event.setCancelled(true);event.getPlayer().sendMessage("§cContêineres e blocos com dados estão protegidos na arena.");return;
        }
        record(event.getBlock());
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void arenaBlockPlace(BlockPlaceEvent event){
        Arena arena=arena(event.getBlock().getLocation());if(arena==null||!inMode(event.getPlayer()))return;
        if(arena.resetting){event.setCancelled(true);event.getPlayer().sendMessage("§eAguarde a restauração da arena terminar.");return;}
        if(config.getBoolean("protect-tile-blocks",true)&&event.getBlockReplacedState().getBlock().getState() instanceof TileState){
            event.setCancelled(true);event.getPlayer().sendMessage("§cBlocos com dados estão protegidos na arena.");return;
        }
        record(event.getBlock(),event.getBlockReplacedState().getBlockData().getAsString());
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void arenaEntityExplosion(EntityExplodeEvent event){recordExplosionBlocks(event.blockList());}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void arenaBlockExplosion(BlockExplodeEvent event){recordExplosionBlocks(event.blockList());}
    private void recordExplosionBlocks(List<Block> blocks){
        for(Block block:blocks){Arena arena=arena(block.getLocation());if(arena!=null&&!arena.resetting&&isModeWorld(block.getWorld(),lobbyConfig))record(block);}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void trackArenaFluidFlow(BlockFromToEvent event){
        Block source=event.getBlock();if(!source.isLiquid())return;
        Arena sourceArena=arena(source.getLocation()),targetArena=arena(event.getToBlock().getLocation());
        if(sourceArena==null&&targetArena==null)return;
        if(sourceArena==null||targetArena!=sourceArena){event.setCancelled(true);return;}
        if(!isModeWorld(source.getWorld(),lobbyConfig))return;
        if(sourceArena.resetting){event.setCancelled(true);return;}
        record(event.getToBlock());
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void trackArenaBucketPour(PlayerBucketEmptyEvent event){
        Block target=event.getBlock().getRelative(event.getBlockFace());
        Arena targetArena=arena(target.getLocation());
        if(targetArena==null||!inMode(event.getPlayer()))return;
        if(targetArena.resetting){event.setCancelled(true);return;}
        record(target);
    }
    private void giveKit(Player p) {
        Kit kit=generateKit();activePremiumKits.remove(p.getUniqueId());PlayerInventory inv = p.getInventory(); inv.clear(); inv.setStorageContents(kit.storage); inv.setArmorContents(kit.armor); inv.setItemInOffHand(kit.offHand);inv.setHeldItemSlot(0);p.updateInventory();recordKitIssued(p,kit);saveCombatState(p.getUniqueId());
    }
    private boolean systemTeleport(Player player,Location destination){entryTeleports.add(player.getUniqueId());try{return player.teleport(destination);}finally{entryTeleports.remove(player.getUniqueId());}}
    private Kit generateKit(){
        Kit kit=new Kit();Random random=ThreadLocalRandom.current();int min=Math.max(5,kits.getInt("kit.min-items",5));
        int max=Math.max(min,Math.min(7,kits.getInt("kit.max-items",7)));int count=min+random.nextInt(max-min+1);
        int budget=Math.max(1,kits.getInt("kit.power-budget",38));
        List<String> categories=List.of("weapons","tools","blocks","utilities");
        String power=choosePower(random,budget);if(power!=null){kit.storage[4]=powerItem(power);budget-=powerCost(power);}
        budget=putRandomMeleeWeapon(kit,0,budget,random);
        String secondary=random.nextBoolean()?"tools":"weapons";budget=putRandomItem(kit,1,secondary,budget,random);
        if(kit.storage[1]==null)budget=putRandomItem(kit,1,secondary.equals("tools")?"weapons":"tools",budget,random);
        budget=putRandomItem(kit,2,"blocks",budget,random);
        if(random.nextDouble()<0.3){int foodBudget=putRandomFood(kit,3,budget,random);if(foodBudget>=0)budget=foodBudget;else budget=putRandomItem(kit,3,"utilities",budget,random);}
        else budget=putRandomItem(kit,3,"utilities",budget,random);
        if(count>=6){if(random.nextDouble()<kits.getDouble("kit.food-chance",0.8)){int foodBudget=putRandomFood(kit,5,budget,random);if(foodBudget>=0)budget=foodBudget;else budget=putRandomItem(kit,5,kits.getStringList("kit.items.consumables").isEmpty()?"utilities":"consumables",budget,random);}else budget=putRandomItem(kit,5,kits.getStringList("kit.items.consumables").isEmpty()?"utilities":"consumables",budget,random);}
        if(count>=7)budget=putRandomItem(kit,6,categories.get(random.nextInt(categories.size())),budget,random);
        boolean hasRangedWeapon=Arrays.stream(kit.storage).filter(Objects::nonNull).anyMatch(stack->stack.getType()==Material.BOW||stack.getType()==Material.CROSSBOW);
        if(hasRangedWeapon){
            if(kit.storage[6]!=null){for(int i=9;i<kit.storage.length;i++)if(kit.storage[i]==null){kit.storage[i]=kit.storage[6];break;}}
            if(kit.storage[5]!=null)kit.storage[6]=kit.storage[5];
            kit.storage[5]=new ItemStack(Material.ARROW,16);
        }
        String[] armorSlots={"boots","leggings","chestplate","helmet"};
        String[] armorFallbacks={"LEATHER_BOOTS","LEATHER_LEGGINGS","LEATHER_CHESTPLATE","LEATHER_HELMET"};
        for(int i=0;i<armorSlots.length;i++){
            List<ItemStack> choices=new ArrayList<>();
            for(String value:kits.getStringList("kit.items.armor."+armorSlots[i])){ItemStack candidate=item(value);if(candidate!=null)choices.add(candidate);}
            ItemStack base=choices.isEmpty()?item(armorFallbacks[i]):choices.get(random.nextInt(choices.size()));
            if(base==null)base=new ItemStack(Material.matchMaterial(armorFallbacks[i]));
            ItemStack chosen=base.clone();
            if(random.nextDouble()<kits.getDouble("kit.enchant-chance",.30)){
                ItemStack enchanted=chosen.clone();enchant(enchanted,random);
                if(itemCost(enchanted)<=budget){chosen=enchanted;budget-=itemCost(enchanted);}
            }
            kit.armor[i]=chosen;
        }
        if(random.nextDouble()<kits.getDouble("kit.shield-chance",0.55)){ItemStack shield=new ItemStack(Material.SHIELD);if(random.nextDouble()<kits.getDouble("kit.shield-enchant-chance",0.4))enchant(shield,random);kit.offHand=shield;}
        return kit;
    }
    private int putRandomFood(Kit kit,int slot,int budget,Random random){
        ItemStack food;
        if(random.nextDouble()<kits.getDouble("kit.food-steak-weight",0.7))food=new ItemStack(Material.COOKED_BEEF,32);
        else{int min=Math.max(1,kits.getInt("kit.golden-apple-min",1)),max=Math.max(min,kits.getInt("kit.golden-apple-max",4));food=new ItemStack(Material.GOLDEN_APPLE,min+random.nextInt(max-min+1));}
        int cost=itemCost(food);if(cost>budget)return -1;kit.storage[slot]=food;return budget-cost;
    }
    private int putRandomItem(Kit kit,int slot,String category,int budget,Random random){
        List<String> values=new ArrayList<>(kits.getStringList("kit.items."+category));Collections.shuffle(values,random);
        for(String spec:values){ItemStack base=item(spec);if(base==null)continue;if(category.equalsIgnoreCase("blocks"))base.setAmount(Math.min(base.getType().getMaxStackSize(),Math.max(32,base.getAmount())));if(base.getType()==Material.COBWEB)base.setAmount(8+random.nextInt(3));ItemStack chosen=base.clone();if(random.nextDouble()<kits.getDouble("kit.enchant-chance",.30))enchant(chosen,random);int cost=itemCost(chosen);if(cost>budget){chosen=base;cost=itemCost(base);}if(cost<=budget||base.getType()==Material.COBWEB&&category.equalsIgnoreCase("utilities")){kit.storage[slot]=chosen;return Math.max(0,budget-cost);}}
        return budget;
    }
    private int putRandomMeleeWeapon(Kit kit,int slot,int budget,Random random){
        List<String> values=new ArrayList<>(kits.getStringList("kit.items.weapons"));
        values.removeIf(spec->{Material material=Material.matchMaterial(spec.split(":",2)[0]);return material==null||!(material.name().endsWith("_SWORD")||material.name().endsWith("_AXE"));});
        Collections.shuffle(values,random);
        for(String spec:values){
            ItemStack base=item(spec);if(base==null)continue;
            ItemStack chosen=base.clone();if(random.nextDouble()<kits.getDouble("kit.enchant-chance",.30))enchant(chosen,random);
            int cost=itemCost(chosen);if(cost>budget){chosen=base;cost=itemCost(base);}
            if(cost<=budget){kit.storage[slot]=chosen;return budget-cost;}
        }
        ItemStack fallback=new ItemStack(Material.IRON_SWORD);
        if(budget<itemCost(fallback))fallback=new ItemStack(Material.STONE_SWORD);
        kit.storage[slot]=fallback;
        return Math.max(0,budget-itemCost(fallback));
    }
    private int itemCost(ItemStack item){
        String name=item.getType().name();int cost=1;
        if(name.contains("NETHERITE"))cost=8;else if(name.contains("DIAMOND"))cost=6;else if(name.contains("IRON"))cost=4;else if(name.contains("GOLDEN")||name.contains("GOLD"))cost=3;else if(name.contains("CHAINMAIL"))cost=3;else if(name.contains("LEATHER"))cost=2;
        else if(name.contains("WOODEN")||name.contains("STONE")||name.contains("BOW")||name.contains("CROSSBOW"))cost=2;
        else if(name.contains("ENDER")||name.contains("GOLDEN_APPLE")||name.contains("TOTEM"))cost=5;
        else if(name.contains("BUCKET")||name.contains("PEARL")||name.contains("COBWEB")||name.contains("POTION"))cost=3;
        cost+=Math.min(3,Math.max(0,item.getAmount()-1)/8);
        cost+=Math.min(3,item.getEnchantments().values().stream().mapToInt(Integer::intValue).sum());
        return cost;
    }
    private int powerCost(String id){
        String path="powers."+id;int configured=powers.getInt(path+".cost",-1);if(configured>0)return configured;
        return switch(powers.getString(path+".rarity","comum").toLowerCase(Locale.ROOT)){case "incomum"->6;case "raro"->8;case "epico","épico"->10;default->4;};
    }
    private ItemStack item(String spec) {
        String[] parts = spec.split(":", 2); Material material = Material.matchMaterial(parts[0]); if (material == null || !material.isItem()) return null;
        int amount = parts.length == 2 ? parseInt(parts[1], 1) : 1; return new ItemStack(material, Math.max(1, Math.min(material.getMaxStackSize(), amount)));
    }
    private void enchant(ItemStack item, Random random) {
        int count=1+random.nextInt(2);List<Enchantment> selected=new ArrayList<>();
        for(int i=0;i<count;i++){
            List<Enchantment> valid=Arrays.stream(Enchantment.values()).filter(e->e.canEnchantItem(item)&&selected.stream().noneMatch(e::conflictsWith)).toList();
            if(valid.isEmpty())break;Enchantment e=valid.get(random.nextInt(valid.size()));selected.add(e);
            int level=1+random.nextInt(Math.max(1,Math.min(e.getMaxLevel(),kits.getInt("kit.enchant-max-level",2))));item.addUnsafeEnchantment(e,level);
        }
    }
    private String choosePower(Random random,int budget) {
        ConfigurationSection section = powers.getConfigurationSection("powers"); if (section == null) return null;
        List<String> enabled = section.getKeys(false).stream().filter(id -> powers.getBoolean("powers." + id + ".enabled", true)&&powerCost(id)<=budget).toList();
        if(enabled.isEmpty())return null;
        int total=enabled.stream().mapToInt(id->Math.max(1,powers.getInt("powers."+id+".weight",1))).sum();int ticket=random.nextInt(total);
        for(String id:enabled){ticket-=Math.max(1,powers.getInt("powers."+id+".weight",1));if(ticket<0)return id;}return enabled.getFirst();
    }
    private ItemStack powerItem(String id) {
        Material material = Material.matchMaterial(powers.getString("powers." + id + ".item", "AMETHYST_SHARD"));
        ItemStack item = new ItemStack(material == null ? Material.AMETHYST_SHARD : material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(titleCase(id.replace('-', ' ')), NamedTextColor.LIGHT_PURPLE));
        meta.lore(List.of(Component.text(powerDescription(id), NamedTextColor.GRAY), Component.text("Ativação: " + powerActivation(id), NamedTextColor.YELLOW)));
        meta.getPersistentDataContainer().set(powerKey, PersistentDataType.STRING, id);
        meta.setMaxStackSize(1); // poder não empilha: cada item é um poder
        item.setItemMeta(meta);
        return item;
    }
    private String powerDescription(String id) {
        return switch (id) {
            case "reino-das-aranhas" -> "Lança uma bola que prende todos em uma área 3x3 de teias por 6 segundos.";
            case "passos-do-espectro" -> "Velocidade III por 5 segundos e remove lentidão.";
            case "eco-do-trovao" -> "Raio de 5,5 blocos: 3 corações de dano, empurrão forte e lentidão curta.";
            case "veu-da-fumaca" -> "Cega e atrasa inimigos próximos; você fica invisível por 3 segundos.";
            case "salto-do-cometa" -> "Grande impulso para frente e para o alto, com queda suave.";
            case "correntes-do-abismo" -> "Puxa com força o adversário visível mais próximo e o atrasa.";
            case "coracao-da-fenix" -> "Cura 4 corações, regeneração II por 5 segundos e escudo de absorção.";
            case "raizes-de-gaia" -> "Raízes brotam do chão, erguem inimigos próximos 4 blocos e os prendem: lentidão IV, fraqueza e sem pulo por 4 segundos.";
            case "muralha-instantanea" -> "Ergue uma muralha de 5 de largura por 4 de altura por 4 segundos.";
            case "mordida-do-inverno" -> "Congela um adversário visível: 2 corações de dano e lentidão por 4 segundos.";
            case "furia-do-berserker" -> "Força II, Velocidade I e Resistência I por 6 segundos.";
            case "troca-de-destino" -> "Troca de lugar com um adversário visível, cega ele e acelera você.";
            case "prisao-de-gelo" -> "Prende um adversário visível numa caixa de gelo por 4 segundos, com lentidão e 1 coração de dano.";
            case "chuva-de-meteoros" -> "Chama 4 meteoros no ponto que você olha: cada um abre uma cratera, explode e queima inimigos próximos.";
            default -> "Poder especial do Random Kits.";
        };
    }
    private String powerActivation(String id) {
        return id.equals("reino-das-aranhas") ? "clique direito (ar ou bloco) para lançar; as teias surgem no impacto." : "clique direito (ar ou bloco) para usar.";
    }
    private String titleCase(String value) {
        StringBuilder result = new StringBuilder();
        for (String word : value.split(" ")) {
            if (word.isEmpty()) continue;
            if (!result.isEmpty()) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }
    /**
     * Ativa o poder com o clique direito no ar ou em bloco. Não ignora evento cancelado: o clique no ar chega cancelado quando há
     * escudo na outra mão (ou região protegida) e o poder precisa funcionar mesmo assim. Poder na mão secundária só vale se a
     * principal não tiver poder, para não ativar duas vezes.
     */
    @EventHandler(priority = EventPriority.HIGHEST) public void usePower(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack held = e.getHand() == EquipmentSlot.OFF_HAND ? p.getInventory().getItemInOffHand() : p.getInventory().getItemInMainHand();
        if (!isPower(held)) return;
        if (e.getHand() == EquipmentSlot.OFF_HAND && isPower(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        Arena activeArena=arena(p.getLocation());
        if (!inMode(p) || activeArena == null || activeArena.resetting || p.isDead()) { p.sendActionBar(Component.text("Poder disponível somente na arena RandomKits.", NamedTextColor.RED)); return; }
        String id = held.getItemMeta().getPersistentDataContainer().get(powerKey, PersistentDataType.STRING); activate(p, id);
    }
    private boolean isPower(ItemStack item) { return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(powerKey, PersistentDataType.STRING); }
    private boolean ready(Player p, String id) {
        long now = System.currentTimeMillis(), until = cooldowns.getOrDefault(p.getUniqueId(), Map.of()).getOrDefault(id, 0L);
        if (now < until) {
            p.sendActionBar(Component.text("Poder recarregando: " + ((until - now + 999) / 1000) + "s", NamedTextColor.YELLOW));
            return false;
        }
        return true;
    }
    private void activate(Player p, String id) {
        if (id == null || !powers.getBoolean("powers." + id + ".enabled", true) || !ready(p, id)) return;
        Location at = p.getLocation(); World w = p.getWorld(); double radius;
        switch (id) {
            case "reino-das-aranhas" -> {
                Snowball webBall = p.launchProjectile(Snowball.class);
                webBall.getPersistentDataContainer().set(powerKey, PersistentDataType.STRING, id);
                p.sendActionBar(Component.text("Lance a bola; teias surgem onde ela atingir.", NamedTextColor.LIGHT_PURPLE));
            }
            case "passos-do-espectro" -> {
                int ticks = powers.getInt("powers."+id+".duration-seconds",5)*20;
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, ticks, Math.max(0,powers.getInt("powers."+id+".speed-level",3)-1)));
                p.removePotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS);
                w.spawnParticle(Particle.SOUL, at, 24, .4,.5,.4,.04); w.spawnParticle(Particle.CLOUD, at, 10, .3,.1,.3,.02);
            }
            case "eco-do-trovao" -> {
                radius=powers.getDouble("powers."+id+".radius",5.5); double damage=powers.getDouble("powers."+id+".damage",6);
                w.strikeLightningEffect(at); w.spawnParticle(Particle.ELECTRIC_SPARK,at,60,radius/2,.6,radius/2,.15);
                for(Player target:enemiesAround(p,at,radius)){
                    target.damage(damage,p);
                    Vector away=target.getLocation().toVector().subtract(at.toVector()); if(away.lengthSquared()<.01)away=new Vector(0,0,1);
                    target.setVelocity(away.normalize().multiply(1.1).setY(.45));
                    target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 40, 1));
                }
            }
            case "veu-da-fumaca" -> {
                radius=powers.getDouble("powers."+id+".radius",6); int ticks=powers.getInt("powers."+id+".duration-seconds",4)*20;
                w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE,at,120,radius/3,1,radius/3,.02);
                for(Player target:enemiesAround(p,at,radius)){ target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS, ticks, 0)); target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 60, 0)); }
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY, 60, 0)); p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 60, 0));
            }
            case "salto-do-cometa" -> {
                Vector dir=at.getDirection().setY(0); if(dir.lengthSquared()<.01)dir=at.getDirection().setY(0).add(new Vector(0,0,.01));
                dir=dir.normalize().multiply(powers.getDouble("powers."+id+".horizontal",1.7)); dir.setY(powers.getDouble("powers."+id+".vertical",1.0));
                p.setVelocity(dir); p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOW_FALLING, 100, 0));
                w.spawnParticle(Particle.END_ROD,at,30,.3,.3,.3,.1); w.spawnParticle(Particle.FIREWORK,at,12,.3,.1,.3,.05);
            }
            case "correntes-do-abismo" -> {
                Player t=targetPlayer(p,powers.getDouble("powers."+id+".range",20));
                if(t==null){p.sendActionBar(Component.text("Nenhum adversario visivel no alcance.",NamedTextColor.YELLOW));return;}
                Vector pull=at.toVector().subtract(t.getLocation().toVector()); if(pull.lengthSquared()<1){p.sendActionBar(Component.text("Adversario perto demais para puxar.",NamedTextColor.YELLOW));return;}
                pull=pull.normalize().multiply(powers.getDouble("powers."+id+".strength",1.6)).setY(.35);
                Location destination=t.getLocation().add(pull.clone().setY(0));
                if(arena(destination)!=arena(at)||!destination.getBlock().isPassable()||!destination.clone().add(0,1,0).getBlock().isPassable()){p.sendActionBar(Component.text("Nao ha espaco seguro para puxar esse adversario.",NamedTextColor.YELLOW));return;}
                t.setVelocity(pull); t.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 40, 2));
                w.spawnParticle(Particle.CRIT,t.getLocation().add(0,1,0),20,.3,.5,.3,.1); t.getWorld().playSound(t.getLocation(),Sound.BLOCK_CHAIN_BREAK,1f,.8f);
            }
            case "coracao-da-fenix" -> {
                p.setHealth(Math.min(p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue(),p.getHealth()+powers.getDouble("powers."+id+".heal",8)));
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.REGENERATION, powers.getInt("powers."+id+".regeneration-seconds",5)*20, 1));
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.ABSORPTION, 160, 1));
                w.spawnParticle(Particle.FLAME,at.clone().add(0,1,0),40,.5,.7,.5,.03); w.spawnParticle(Particle.HEART,at.clone().add(0,2,0),6,.4,.3,.4,0);
            }
            case "raizes-de-gaia" -> {
                radius=powers.getDouble("powers."+id+".radius",5); int seconds=Math.max(1,powers.getInt("powers."+id+".duration-seconds",4)),ticks=seconds*20;
                Arena own=arena(at);
                if(own==null)return;
                List<Player> victims=enemiesAround(p,at,radius);
                for(Player target:victims){
                    target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, ticks, 3)); target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.WEAKNESS, ticks, 0)); target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.JUMP_BOOST, ticks, 200));
                    growRootPillar(own,target,powers.getInt("powers."+id+".height",4),seconds);
                }
                growRootField(own,p,victims,at,radius,powers.getInt("powers."+id+".pillars",14),seconds);
                w.spawnParticle(Particle.HAPPY_VILLAGER,at,30,radius/2,.2,radius/2,.01);
                w.playSound(at,Sound.BLOCK_ROOTS_PLACE,1f,.7f);
            }
            case "muralha-instantanea" -> {
                Vector forward=at.getDirection().setY(0); if(forward.lengthSquared()<.01)forward=new Vector(0,0,1); forward.normalize();
                Location center=at.clone().add(forward.clone().multiply(2.5)); Vector side=new Vector(-forward.getZ(),0,forward.getX());
                int width=powers.getInt("powers."+id+".width",5), height=powers.getInt("powers."+id+".height",4), seconds=powers.getInt("powers."+id+".duration-seconds",4), placed=0;
                for(int x=-(width/2);x<=width/2;x++)for(int y=0;y<height;y++){
                    Block b=center.clone().add(side.clone().multiply(x)).add(0,y,0).getBlock();
                    if(arena(b.getLocation())==arena(at)&&temporaryBlock(b,Material.BRICKS,seconds))placed++;
                }
                if(placed==0){p.sendActionBar(Component.text("Sem espaco livre para erguer a muralha.",NamedTextColor.YELLOW));return;}
                w.spawnParticle(Particle.CLOUD,center.clone().add(0,2,0),30,width/2.0,1.2,.3,.02);
            }
            case "mordida-do-inverno" -> {
                Player t=targetPlayer(p,powers.getDouble("powers."+id+".range",20));
                if(t==null){p.sendActionBar(Component.text("Nenhum adversario visivel no alcance.",NamedTextColor.YELLOW));return;}
                int ticks=powers.getInt("powers."+id+".duration-seconds",4)*20;
                t.damage(powers.getDouble("powers."+id+".damage",4),p); t.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, ticks, 2)); t.setFreezeTicks(Math.max(t.getFreezeTicks(),ticks+60));
                t.getWorld().spawnParticle(Particle.SNOWFLAKE,t.getLocation().add(0,1,0),40,.4,.6,.4,.03);
            }
            case "furia-do-berserker" -> {
                int ticks=powers.getInt("powers."+id+".duration-seconds",6)*20;
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.STRENGTH, ticks, 1)); p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, ticks, 0)); p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.RESISTANCE, ticks, 0));
                w.spawnParticle(Particle.ANGRY_VILLAGER,at.clone().add(0,2,0),8,.4,.3,.4,0); w.spawnParticle(Particle.FLAME,at,25,.4,.6,.4,.03);
            }
            case "troca-de-destino" -> {
                Player t=targetPlayer(p,powers.getDouble("powers."+id+".range",20));
                if(t==null){p.sendActionBar(Component.text("Nenhum adversario visivel no alcance.",NamedTextColor.YELLOW));return;}
                Location mine=p.getLocation().clone(), theirs=t.getLocation().clone();
                if(arena(theirs)!=arena(mine)||!theirs.getBlock().isPassable()||!theirs.clone().add(0,1,0).getBlock().isPassable()||!mine.getBlock().isPassable()||!mine.clone().add(0,1,0).getBlock().isPassable()){p.sendActionBar(Component.text("Nao ha espaco seguro para trocar de lugar.",NamedTextColor.YELLOW));return;}
                p.teleport(theirs); t.teleport(mine);
                t.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS, 40, 0)); p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 40, 1));
                w.spawnParticle(Particle.PORTAL,mine.clone().add(0,1,0),40,.4,.6,.4,.4); w.spawnParticle(Particle.PORTAL,theirs.clone().add(0,1,0),40,.4,.6,.4,.4);
            }
            case "prisao-de-gelo" -> {
                Player t=targetPlayer(p,powers.getDouble("powers."+id+".range",20));
                if(t==null){p.sendActionBar(Component.text("Nenhum adversario visivel no alcance.",NamedTextColor.YELLOW));return;}
                Arena own=arena(at);
                if(own==null||arena(t.getLocation())!=own)return;
                int secs=Math.max(1,powers.getInt("powers."+id+".duration-seconds",4));
                iceCage(own,t,secs);
                t.damage(powers.getDouble("powers."+id+".damage",2),p); t.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, secs*20, 3)); t.setFreezeTicks(Math.max(t.getFreezeTicks(),secs*20+60));
            }
            case "chuva-de-meteoros" -> {
                Arena own=arena(at);
                if(own==null)return;
                if(!meteorShower(own,p,powers.getDouble("powers."+id+".range",30),powers.getInt("powers."+id+".meteors",4),powers.getDouble("powers."+id+".spread",4.0),powers.getInt("powers."+id+".crater-radius",2),powers.getDouble("powers."+id+".damage",5.0))){p.sendActionBar(Component.text("Mire em um ponto dentro da arena.",NamedTextColor.YELLOW));return;}
            }
            default -> { return; }
        }
        int seconds=Math.max(1,powers.getInt("powers."+id+".cooldown-seconds",20));
        cooldowns.computeIfAbsent(p.getUniqueId(),x->new HashMap<>()).put(id,System.currentTimeMillis()+seconds*1000L);
        count("powers."+id+".attempts",1);count("powers."+id+".activations",1);saveAnalytics();playPowerSound(p,id);
    }
    private void playPowerSound(Player player, String id) {
        Sound sound = switch (id) {
            case "reino-das-aranhas" -> Sound.ENTITY_SPIDER_AMBIENT;
            case "passos-do-espectro" -> Sound.ENTITY_PHANTOM_FLAP;
            case "eco-do-trovao" -> Sound.ENTITY_LIGHTNING_BOLT_THUNDER;
            case "veu-da-fumaca" -> Sound.BLOCK_FIRE_EXTINGUISH;
            case "salto-do-cometa" -> Sound.ENTITY_FIREWORK_ROCKET_LAUNCH;
            case "correntes-do-abismo" -> Sound.BLOCK_CHAIN_PLACE;
            case "coracao-da-fenix" -> Sound.ENTITY_BLAZE_AMBIENT;
            case "raizes-de-gaia" -> Sound.BLOCK_ROOTED_DIRT_PLACE;
            case "muralha-instantanea" -> Sound.BLOCK_STONE_PLACE;
            case "mordida-do-inverno" -> Sound.BLOCK_GLASS_BREAK;
            case "furia-do-berserker" -> Sound.ENTITY_RAVAGER_ROAR;
            case "troca-de-destino" -> Sound.ENTITY_ENDERMAN_TELEPORT;
            case "prisao-de-gelo" -> Sound.BLOCK_GLASS_BREAK;
            case "chuva-de-meteoros" -> Sound.ENTITY_BLAZE_SHOOT;
            default -> Sound.BLOCK_NOTE_BLOCK_PLING;
        };
        player.getWorld().playSound(player.getLocation(), sound, .8f, 1f);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void snowballDamage(ProjectileHitEvent event){
        if(!(event.getEntity() instanceof Snowball ball)||ball.getPersistentDataContainer().has(powerKey,PersistentDataType.STRING)
                ||!(ball.getShooter() instanceof Player shooter)||!(event.getHitEntity() instanceof Player target)
                ||shooter.equals(target)||!inMode(shooter)||!inMode(target))return;
        Arena arena=arena(shooter.getLocation());
        if(arena==null||arena.resetting||arena(target.getLocation())!=arena||!worldGuardAllows(target.getLocation(),"PVP"))return;
        double damage=Math.max(0,kits.getDouble("kit.snowball-damage",1.0));
        if(damage>0)target.damage(damage,shooter);
    }
    /** Reino das Aranhas: a bola cria uma área 3x3 de teias, em duas camadas, onde cair. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void spiderPowerImpact(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball snowball)
                || !"reino-das-aranhas".equals(snowball.getPersistentDataContainer().get(powerKey,PersistentDataType.STRING))) return;
        if (!(snowball.getShooter() instanceof Player owner) || !inMode(owner)) return;
        Arena arena=arena(owner.getLocation());
        if(arena==null||arena.resetting){snowball.remove();return;}
        Block base;
        if(event.getHitBlock()!=null) base=event.getHitBlock().getRelative(event.getHitBlockFace()==null?BlockFace.UP:event.getHitBlockFace());
        else if(event.getHitEntity()!=null) base=event.getHitEntity().getLocation().getBlock();
        else base=snowball.getLocation().getBlock();
        World world=base.getWorld();
        int half=Math.max(1,powers.getInt("powers.reino-das-aranhas.size",3)/2);
        int duration=Math.max(1,powers.getInt("powers.reino-das-aranhas.duration-seconds",6)),placed=0;
        for(int dx=-half;dx<=half;dx++)for(int dz=-half;dz<=half;dz++){
            Block cell=null;
            for(int y=base.getY()+1;y>=base.getY()-2;y--){
                Block candidate=world.getBlockAt(base.getX()+dx,y,base.getZ()+dz);
                if(candidate.getType().isAir()&&world.getBlockAt(candidate.getX(),y-1,candidate.getZ()).getType().isSolid()){cell=candidate;break;}
            }
            if(cell==null)continue;
            for(int layer=0;layer<2;layer++){
                Block web=world.getBlockAt(cell.getX(),cell.getY()+layer,cell.getZ());
                if(arena.contains(web)&&temporaryBlock(web,Material.COBWEB,duration))placed++;
            }
        }
        Location impact=base.getLocation().add(.5,.5,.5);
        if(placed>0){
            count("powers.reino-das-aranhas.effects",1);saveAnalytics();
            world.playSound(impact,Sound.BLOCK_COBWEB_PLACE,1f,.8f);
            world.spawnParticle(Particle.WHITE_ASH,impact,40,1.2,.6,1.2,.01);
        }else owner.sendActionBar(Component.text("Teias nao encontraram espaco livre no terreno.",NamedTextColor.YELLOW));
    }
    private int findWebSupport(Arena arena,World world,int x,int z,int hintY){
        for(int y=Math.min(arena.maxY-1,hintY+1);y>=Math.max(arena.minY,hintY-2);y--){
            Block block=world.getBlockAt(x,y,z);
            if(arena.contains(block)&&block.getType().isSolid())return y;
        }
        return Integer.MIN_VALUE;
    }
    /** Bloco temporário que só entra se estiver dentro da arena do dono do poder. */
    private boolean ownCell(Arena own, Block block, Material type, int seconds) {
        return own.contains(block) && arena(block.getLocation()) == own && temporaryBlock(block, type, seconds);
    }
    /** Caixa 3x3x3 oca de gelo em volta do alvo; o gelo some sozinho e só existe dentro da arena. */
    private void iceCage(Arena own, Player target, int seconds) {
        Location l = target.getLocation(); World world = l.getWorld(); int cx = l.getBlockX(), cy = l.getBlockY(), cz = l.getBlockZ();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 2; dy++) {
            boolean shell = Math.abs(dx) == 1 || Math.abs(dz) == 1 || dy == 2;
            if (shell) ownCell(own, world.getBlockAt(cx + dx, cy + dy, cz + dz), Material.PACKED_ICE, seconds);
        }
        world.spawnParticle(Particle.SNOWFLAKE, l.clone().add(0, 1, 0), 60, 1, 1, 1, .05);
        world.playSound(l, Sound.BLOCK_GLASS_PLACE, 1f, .6f);
    }
    /** Ponto mirado (bloco atingido ou fim do alcance); {@code null} se cair fora da arena. */
    private Location meteorTarget(Arena own, Player p, double range) {
        var hit = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), range, FluidCollisionMode.NEVER, true);
        Location point = hit != null && hit.getHitBlock() != null ? hit.getHitBlock().getLocation().add(.5, 1, .5)
                : p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(range));
        return arena(point) == own ? point : null;
    }
    private boolean meteorShower(Arena own, Player owner, double range, int count, double spread, int craterRadius, double damage) {
        Location target = meteorTarget(own, owner, range);
        if (target == null) return false;
        World world = target.getWorld(); ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < Math.max(1, count); i++) {
            double angle = rnd.nextDouble(Math.PI * 2), dist = i == 0 ? 0 : rnd.nextDouble(spread);
            int x = target.getBlockX() + (int) Math.round(Math.cos(angle) * dist), z = target.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
            int ground = Integer.MIN_VALUE;
            for (int y = target.getBlockY() + 6; y >= target.getBlockY() - 6; y--) if (world.getBlockAt(x, y, z).getType().isSolid()) { ground = y; break; }
            if (ground == Integer.MIN_VALUE) continue;
            Location impact = new Location(world, x + .5, ground + 1, z + .5);
            if (arena(impact) != own) continue;
            long delay = 12L * i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> dropMeteor(own, owner, impact, craterRadius, damage), delay);
        }
        world.playSound(target, Sound.ENTITY_BLAZE_SHOOT, 1.2f, .5f);
        return true;
    }
    private void dropMeteor(Arena own, Player owner, Location impact, int craterRadius, double damage) {
        if (own.resetting) return;
        World world = impact.getWorld();
        new org.bukkit.scheduler.BukkitRunnable() {
            int tick = 0;
            @Override public void run() {
                if (own.resetting) { cancel(); return; }
                double height = 18 - tick * 3.0;
                if (height <= 0) { cancel(); meteorImpact(own, owner, impact, craterRadius, damage); return; }
                Location at = impact.clone().add(0, height, 0);
                world.spawnParticle(Particle.FLAME, at, 18, .25, .25, .25, .02);
                world.spawnParticle(Particle.LAVA, at, 4, .2, .2, .2, 0);
                if (tick == 0) world.playSound(impact, Sound.ENTITY_GHAST_SHOOT, 1.4f, .6f);
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }
    private boolean craterProtected(Block block) {
        Material m = block.getType();
        return m == Material.BEDROCK || m == Material.BARRIER || m == Material.LIGHT || m == Material.STRUCTURE_VOID || m == Material.END_PORTAL_FRAME
                || m == Material.END_PORTAL || m == Material.NETHER_PORTAL || m.name().contains("COMMAND_BLOCK") || m.name().startsWith("STRUCTURE_BLOCK") || m == Material.JIGSAW
                || block.getState() instanceof TileState;
    }
    /** Explosão controlada: sem dano de bloco do servidor; a cratera é feita aqui, só dentro da arena, e fica registrada para a restauração. */
    private void meteorImpact(Arena own, Player owner, Location impact, int craterRadius, double damage) {
        World world = impact.getWorld();
        world.createExplosion(impact, 0f, false, false);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, impact, 1);
        world.spawnParticle(Particle.FLAME, impact, 50, 1.2, .6, 1.2, .08);
        int r = Math.max(1, craterRadius), cx = impact.getBlockX(), cy = impact.getBlockY() - 1, cz = impact.getBlockZ();
        for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dy * dy + dz * dz > r * r + 1) continue;
            Block block = world.getBlockAt(cx + dx, cy + dy, cz + dz);
            if (block.getType().isAir() || block.isLiquid() || !own.contains(block) || arena(block.getLocation()) != own) continue;
            if (craterProtected(block) || !worldGuardAllows(block.getLocation(), "BUILD")) continue;
            record(block);
            if (own.changed.containsKey(blockKey(block))) block.setType(Material.AIR, false);
        }
        for (Player target : enemiesAround(owner, impact, r + 1.5)) {
            target.damage(damage, owner); target.setFireTicks(60);
            Vector away = target.getLocation().toVector().subtract(impact.toVector()); if (away.lengthSquared() < .01) away = new Vector(0, 0, 1);
            target.setVelocity(away.normalize().multiply(.9).setY(.5));
        }
    }
    private static final Material[] ROOT_BLOCKS = {Material.OAK_LOG, Material.DARK_OAK_LOG, Material.MANGROVE_LOG, Material.MANGROVE_ROOTS, Material.STRIPPED_DARK_OAK_LOG};
    private Material rootBlock() { return ROOT_BLOCKS[ThreadLocalRandom.current().nextInt(ROOT_BLOCKS.length)]; }
    /** Bloco só vale se estiver dentro da arena do dono do poder. */
    private boolean rootCell(Arena own, Block block, int seconds) {
        return own.contains(block) && arena(block.getLocation()) == own && temporaryBlock(block, rootBlock(), seconds);
    }
    private boolean rootFree(Arena own, Block block) { return own.contains(block) && block.isPassable() && !block.isLiquid(); }
    /** Uma raiz sobe do chão sob o alvo, bloco a bloco, e o ergue até {@code height} blocos. Para antes de sair da arena ou bater no teto. */
    private void growRootPillar(Arena own, Player target, int height, int seconds) {
        Location start = target.getLocation(); World world = start.getWorld();
        int x = start.getBlockX(), y0 = start.getBlockY(), z = start.getBlockZ(), max = Math.max(1, height);
        if (!target.isOnGround() && !world.getBlockAt(x, y0 - 1, z).getType().isSolid()) return;
        new org.bukkit.scheduler.BukkitRunnable() {
            int step = 0;
            @Override public void run() {
                if (step >= max || !target.isOnline() || target.isDead() || arena(target.getLocation()) != own || own.resetting) { cancel(); return; }
                Block cell = world.getBlockAt(x, y0 + step, z);
                Block head1 = world.getBlockAt(x, y0 + step + 1, z), head2 = world.getBlockAt(x, y0 + step + 2, z);
                if (!rootFree(own, head1) || !rootFree(own, head2) || !rootCell(own, cell, seconds)) { cancel(); return; }
                Location up = target.getLocation(); up.setX(x + .5); up.setZ(z + .5); up.setY(y0 + step + 1);
                target.teleport(up); target.setVelocity(new Vector(0, 0, 0)); target.setFallDistance(0);
                world.spawnParticle(Particle.BLOCK, up, 14, .3, .1, .3, 0, cell.getBlockData());
                world.playSound(up, Sound.BLOCK_ROOTS_PLACE, .8f, .8f + step * .1f);
                step++;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }
    /** Floresta de raízes aleatórias (1 a 3 blocos) ao redor, sem tocar nas colunas dos jogadores nem sair da arena. */
    private void growRootField(Arena own, Player owner, List<Player> victims, Location center, double radius, int count, int seconds) {
        World world = center.getWorld(); ThreadLocalRandom rnd = ThreadLocalRandom.current();
        List<Location> avoid = new ArrayList<>(); avoid.add(owner.getLocation()); for (Player v : victims) avoid.add(v.getLocation());
        for (int i = 0; i < Math.max(0, count); i++) {
            double angle = rnd.nextDouble(Math.PI * 2), dist = 1.5 + rnd.nextDouble(Math.max(.1, radius - 1.5));
            int x = center.getBlockX() + (int) Math.round(Math.cos(angle) * dist), z = center.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
            boolean near = false;
            for (Location a : avoid) if (Math.abs(a.getBlockX() - x) <= 1 && Math.abs(a.getBlockZ() - z) <= 1) { near = true; break; }
            if (near) continue;
            int ground = Integer.MIN_VALUE;
            for (int y = center.getBlockY() + 2; y >= center.getBlockY() - 3; y--) {
                Block below = world.getBlockAt(x, y - 1, z);
                if (below.getType().isSolid() && world.getBlockAt(x, y, z).getType().isAir()) { ground = y; break; }
            }
            if (ground == Integer.MIN_VALUE) continue;
            int height = 1 + rnd.nextInt(3);
            for (int h = 0; h < height; h++) if (!rootCell(own, world.getBlockAt(x, ground + h, z), seconds)) break;
        }
    }
    /** Adversários na mesma arena, dentro do raio, onde o PvP é permitido. */
    private List<Player> enemiesAround(Player owner, Location center, double radius) {
        Arena ownArena = arena(center); List<Player> found = new ArrayList<>();
        if (ownArena == null) return found;
        for (Player target : center.getWorld().getPlayers())
            if (!target.equals(owner) && inMode(target) && arena(target.getLocation()) == ownArena && worldGuardAllows(target.getLocation(), "PVP")
                    && target.getLocation().distanceSquared(center) <= radius * radius) found.add(target);
        return found;
    }
    private Player targetPlayer(Player p, double range) {
        Arena ownArena=arena(p.getLocation());
        return p.getNearbyEntities(range,range,range).stream()
            .filter(entity->entity instanceof Player)
            .map(entity->(Player)entity)
            .filter(target->!target.equals(p)&&inMode(target)&&arena(target.getLocation())==ownArena&&worldGuardAllows(target.getLocation(),"PVP")&&p.hasLineOfSight(target))
            .min(Comparator.comparingDouble(target->target.getLocation().distanceSquared(p.getLocation())))
            .orElse(null);
    }
    private boolean temporaryBlock(Block block, Material type, int seconds) {
        if(!(block.getType().isAir()||(block.isReplaceable()&&!block.isLiquid()))||!worldGuardAllows(block.getLocation(),"BUILD"))return false;
        Arena a=arena(block.getLocation());if(a==null||a.resetting)return false;
        record(block);String key=blockKey(block);if(!a.changed.containsKey(key))return false;block.setType(type,false);a.temporaryBlocks.add(key);
        Bukkit.getScheduler().runTaskLater(plugin,()->{if(a.changed.containsKey(key)&&block.getType()==type&&!a.resetting)restoreEntry(a,key);},Math.max(1,seconds)*20L);
        return true;
    }
    private boolean worldGuardBypass(Player player){
        if(player==null||!Bukkit.getPluginManager().isPluginEnabled("WorldGuard"))return false;
        try{
            Class<?> worldGuard=Class.forName("com.sk89q.worldguard.WorldGuard"),adapter=Class.forName("com.sk89q.worldguard.bukkit.BukkitAdapter");
            Object instance=worldGuard.getMethod("getInstance").invoke(null),platform=invokeNoArg(instance,"getPlatform"),sessions=invokeNoArg(platform,"getSessionManager");
            Object localPlayer=invokeCompatible(adapter,null,"adapt",player),world=invokeCompatible(adapter,null,"adapt",player.getWorld());
            for(java.lang.reflect.Method method:sessions.getClass().getMethods())if(method.getName().equals("hasBypass")&&method.getParameterCount()==2&&method.getParameterTypes()[0].isAssignableFrom(localPlayer.getClass())&&method.getParameterTypes()[1].isAssignableFrom(world.getClass()))return Boolean.TRUE.equals(method.invoke(sessions,localPlayer,world));
        }catch(Throwable ignored){}
        return false;
    }
    private boolean worldGuardAllows(Location location,String flagName){
        if(!Bukkit.getPluginManager().isPluginEnabled("WorldGuard"))return true;
        try{
            Class<?> worldGuard=Class.forName("com.sk89q.worldguard.WorldGuard");Object instance=worldGuard.getMethod("getInstance").invoke(null);
            Object platform=worldGuard.getMethod("getPlatform").invoke(instance);Object regions=platform.getClass().getMethod("getRegionContainer").invoke(platform);
            Object query=regions.getClass().getMethod("createQuery").invoke(regions);Class<?> adapter=Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Object adapted=null;for(java.lang.reflect.Method method:adapter.getMethods())if(method.getName().equals("adapt")&&method.getParameterCount()==1&&method.getParameterTypes()[0].isAssignableFrom(Location.class)){adapted=method.invoke(null,location);break;}
            if(adapted==null)throw new IllegalStateException("BukkitAdapter não aceitou Location");
            Object applicable=null;for(java.lang.reflect.Method method:query.getClass().getMethods())if(method.getName().equals("getApplicableRegions")&&method.getParameterCount()==1&&method.getParameterTypes()[0].isInstance(adapted)){applicable=method.invoke(query,adapted);break;}
            if(applicable==null)throw new IllegalStateException("Consulta de regiões indisponível");
            Object flag=Class.forName("com.sk89q.worldguard.protection.flags.Flags").getField(flagName).get(null);
            Player actor=location.getWorld().getPlayers().stream().min(Comparator.comparingDouble(p->p.getLocation().distanceSquared(location))).orElse(null);
            if(actor==null)return false;
            Class<?> wgPluginClass=Class.forName("com.sk89q.worldguard.bukkit.WorldGuardPlugin");Object wgPlugin=wgPluginClass.getMethod("inst").invoke(null);Object subject=null;
            for(java.lang.reflect.Method method:wgPluginClass.getMethods())if(method.getName().equals("wrapPlayer")&&method.getParameterCount()==1&&method.getParameterTypes()[0].isAssignableFrom(actor.getClass())){subject=method.invoke(wgPlugin,actor);break;}
            if(subject==null)throw new IllegalStateException("WorldGuard could not wrap player for region query");
            for(java.lang.reflect.Method method:applicable.getClass().getMethods())if(method.getName().equals("testState")&&method.getParameterCount()==2&&method.getParameterTypes()[1].isArray()){
                Object array=java.lang.reflect.Array.newInstance(method.getParameterTypes()[1].getComponentType(),1);java.lang.reflect.Array.set(array,0,flag);return Boolean.TRUE.equals(method.invoke(applicable,subject,array));
            }
            throw new IllegalStateException("Verificação de flag indisponível");
        }catch(Throwable error){if(!worldGuardWarning){worldGuardWarning=true;plugin.getLogger().log(java.util.logging.Level.WARNING,"WorldGuard não respondeu à consulta de proteção; habilidade bloqueada por segurança.",error);}return false;}
    }
    private void restoreEntry(Arena a, String key) {
        String[] xyz=key.split(","); World w=Bukkit.getWorld(a.world); if(w==null)return;
        try { Block b=w.getBlockAt(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2])); String original=a.changed.get(key); if(original!=null)b.setBlockData(Bukkit.createBlockData(original),false); a.changed.remove(key);a.temporaryBlocks.remove(key);rewriteJournal(a); }
        catch(Exception e){plugin.getLogger().warning("Não restaurei bloco temporário "+key+": "+e.getMessage());}
    }
    private void rewriteJournal(Arena a) {
        try { File tmp=new File(folder,"journal-"+a.id+".tmp");
            try(BufferedWriter out=Files.newBufferedWriter(tmp.toPath(),StandardCharsets.UTF_8)){for(Map.Entry<String,String> entry:a.changed.entrySet()){String[] c=entry.getKey().split(",");out.write(c[0]+"\t"+c[1]+"\t"+c[2]+"\t"+Base64.getEncoder().encodeToString(entry.getValue().getBytes(StandardCharsets.UTF_8))+"\t0\n");}}
            try{Files.move(tmp.toPath(),journal(a).toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException ignored){Files.move(tmp.toPath(),journal(a).toPath(),StandardCopyOption.REPLACE_EXISTING);}
        }catch(Exception e){plugin.getLogger().severe("Falha atualizando journal "+a.id+": "+e.getMessage());}
    }

    private void tickArenaMobs(long now){
        if(!config.getBoolean("arena-mobs.enabled",true))return;
        long interval=Math.max(10,config.getLong("arena-mobs.interval-seconds",45))*1000L;
        for(Arena arena:arenas.values()){
            if(arena.resetting||arena.paused||duplicateArenaWithoutSpawn(arena)||now<nextArenaMobSpawn.getOrDefault(arena.id,0L))continue;
            nextArenaMobSpawn.put(arena.id,now+interval);
            World world=Bukkit.getWorld(arena.world);if(world==null)continue;
            long active=world.getLivingEntities().stream().filter(entity->isArenaMob(entity)&&arena.contains(entity.getLocation())).count();
            int max=Math.max(1,Math.min(3,config.getInt("arena-mobs.max-per-arena",3)));if(active>=max)continue;
            if(world.getPlayers().stream().noneMatch(player->inMode(player)&&arena.contains(player.getLocation())))continue;
            spawnArenaMob(arena,world);
        }
    }
    /** Verdadeiro só enquanto o plugin cria um mob de evento: o WorldGuard nega mob-spawning na arena e cancelaria o spawn. */
    private boolean spawningArenaMob;
    /** Dentro da arena nenhum mob nasce, exceto os de evento criados pelo plugin (máximo 3, veja tickArenaMobs). */
    @EventHandler(priority=EventPriority.HIGHEST)
    public void arenaMobSpawnControl(CreatureSpawnEvent event){
        if(!(event.getEntity() instanceof Mob))return;
        Arena arena=arena(event.getLocation());
        if(arena==null||!isModeWorld(event.getLocation().getWorld(),lobbyConfig))return;
        event.setCancelled(!spawningArenaMob);
    }
    private void spawnArenaMob(Arena arena,World world){
        Location location=findArenaMobLocation(arena,world);if(location==null)return;
        EntityType type=ARENA_MOB_TYPES.get(ThreadLocalRandom.current().nextInt(ARENA_MOB_TYPES.size()));
        Entity spawned;spawningArenaMob=true;try{spawned=world.spawnEntity(location,type);}finally{spawningArenaMob=false;}
        if(spawned==null||!(spawned instanceof LivingEntity mob))return;
        double health=arenaMobHealth(type);mob.getPersistentDataContainer().set(arenaMobKey,PersistentDataType.BYTE,(byte)1);mob.setMaxHealth(health);mob.setHealth(health);mob.setCustomNameVisible(true);updateArenaMobName(mob,type);
        // Alcance de perseguição menor: o mob só procura jogadores perto.
        var follow=mob.getAttribute(org.bukkit.attribute.Attribute.FOLLOW_RANGE);if(follow!=null)follow.setBaseValue(ARENA_MOB_FOLLOW_RANGE);
        Player target=world.getPlayers().stream().filter(player->inMode(player)&&arena.contains(player.getLocation())&&player.getLocation().distance(location)<=ARENA_MOB_FOLLOW_RANGE).min(Comparator.comparingDouble(player->player.getLocation().distanceSquared(location))).orElse(null);
        if(mob instanceof Mob creature&&target!=null)creature.setTarget(target);
    }
    /** Mobs de evento da arena: só zumbi, esqueleto e aranha. */
    private static final List<EntityType> ARENA_MOB_TYPES=List.of(EntityType.ZOMBIE,EntityType.SKELETON,EntityType.SPIDER);
    private static final double ARENA_MOB_FOLLOW_RANGE=12, ARENA_SKELETON_SHOOT_RANGE=9;
    /** Esqueleto de evento só atira em quem está a até ARENA_SKELETON_SHOOT_RANGE blocos (o vanilla atira de 15). */
    @EventHandler(ignoreCancelled=true)
    public void arenaSkeletonRange(org.bukkit.event.entity.EntityShootBowEvent event){
        if(!(event.getEntity() instanceof Mob shooter)||!isArenaMob(shooter))return;
        LivingEntity target=shooter.getTarget();
        if(target==null||!target.getWorld().equals(shooter.getWorld())||target.getLocation().distance(shooter.getLocation())>ARENA_SKELETON_SHOOT_RANGE)event.setCancelled(true);
    }
    private Location findArenaMobLocation(Arena arena,World world){
        for(int attempt=0;attempt<40;attempt++){
            int x=ThreadLocalRandom.current().nextInt(Math.min(arena.minX,arena.maxX)+1,Math.max(arena.minX,arena.maxX));
            int z=ThreadLocalRandom.current().nextInt(Math.min(arena.minZ,arena.maxZ)+1,Math.max(arena.minZ,arena.maxZ));
            for(int y=arena.maxY-1;y>=arena.minY+1;y--){
                Block ground=world.getBlockAt(x,y,z),feet=ground.getRelative(BlockFace.UP),head=feet.getRelative(BlockFace.UP);
                if(ground.getType().isSolid()&&feet.isPassable()&&head.isPassable()){
                    Location candidate=feet.getLocation().add(.5,0,.5);
                    boolean crowded=false;
                    for(LivingEntity other:world.getLivingEntities())if(isArenaMob(other)&&other.getLocation().distanceSquared(candidate)<144){crowded=true;break;}
                    if(!crowded)return candidate;
                    break;
                }
            }
        }
        return null;
    }
    private boolean isArenaMob(Entity entity){return entity!=null&&entity.getPersistentDataContainer().has(arenaMobKey,PersistentDataType.BYTE);}
    private double arenaMobHealth(EntityType type){return switch(type){case ZOMBIE->24;case SPIDER->20;case SKELETON->20;case STRAY->32;case HUSK,CREEPER->38;case WITCH->44;case BLAZE->48;case ENDERMAN->55;case PIGLIN_BRUTE->62;case WITHER_SKELETON->70;default->30;};}
    private String arenaMobLabel(EntityType type){return switch(type){case ZOMBIE->"Zumbi de Evento";case SKELETON->"Arqueiro de Evento";case SPIDER->"Aranha de Evento";case HUSK->"Morto-vivo de Evento";case STRAY->"Errante de Evento";case CREEPER->"Creeper de Evento";case WITCH->"Bruxa de Evento";case BLAZE->"Blaze de Evento";case ENDERMAN->"Enderman de Evento";case PIGLIN_BRUTE->"Brutamontes de Evento";case WITHER_SKELETON->"Esqueleto Wither de Evento";default->"Invasor de Evento";};}
    /** Nome com barra de vida: "Zumbi [■■■■■■■□□□] 17❤". A cor da barra vai de verde a vermelho conforme a vida cai. */
    private void updateArenaMobName(LivingEntity mob,EntityType type){
        double max=Math.max(1,mob.getMaxHealth()),health=Math.max(0,Math.min(max,mob.getHealth()));double ratio=health/max;
        int filled=(int)Math.ceil(ratio*10);
        net.kyori.adventure.text.format.TextColor bar=ratio>.6?net.kyori.adventure.text.format.TextColor.color(0x55FF55):ratio>.3?net.kyori.adventure.text.format.TextColor.color(0xFFD23F):net.kyori.adventure.text.format.TextColor.color(0xFF5361);
        String name=switch(type){case ZOMBIE->"Zumbi";case SKELETON->"Esqueleto";case SPIDER->"Aranha";default->arenaMobLabel(type);};
        mob.customName(Component.text(name+" ",NamedTextColor.RED)
            .append(Component.text("[",NamedTextColor.DARK_GRAY))
            .append(Component.text("■".repeat(filled),bar))
            .append(Component.text("■".repeat(10-filled),NamedTextColor.DARK_GRAY))
            .append(Component.text("] ",NamedTextColor.DARK_GRAY))
            .append(Component.text((int)Math.ceil(health),NamedTextColor.WHITE))
            .append(Component.text("❤",NamedTextColor.RED)));
    }
    private int arenaMobTier(EntityType type){return switch(type){case ZOMBIE,SPIDER,SKELETON,STRAY->1;case HUSK,CREEPER,WITCH->2;case BLAZE,ENDERMAN->3;case PIGLIN_BRUTE,WITHER_SKELETON->4;default->1;};}
    private ItemStack arenaMobReward(EntityType type){
        int tier=arenaMobTier(type);ThreadLocalRandom random=ThreadLocalRandom.current();
        return switch(tier){
            case 4->{ItemStack item=new ItemStack(random.nextBoolean()?Material.DIAMOND_CHESTPLATE:Material.DIAMOND_SWORD);yield addConfiguredEnchants(item,Map.of(random.nextBoolean()?"protection":"sharpness",2));}
            case 3->{ItemStack item=new ItemStack(random.nextBoolean()?Material.DIAMOND_HELMET:Material.IRON_SWORD);yield addConfiguredEnchants(item,Map.of(random.nextBoolean()?"protection":"sharpness",2));}
            case 2->{ItemStack item=new ItemStack(random.nextBoolean()?Material.IRON_HELMET:Material.IRON_SWORD);yield addConfiguredEnchants(item,Map.of(random.nextBoolean()?"protection":"sharpness",1));}
            default->{ItemStack item=new ItemStack(random.nextBoolean()?Material.IRON_HELMET:Material.IRON_SWORD);yield addConfiguredEnchants(item,Map.of("unbreaking",1));}
        };
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void arenaMobDamage(EntityDamageByEntityEvent event){
        if(!(event.getEntity() instanceof LivingEntity mob)||!isArenaMob(mob))return;
        Player attacker=event.getDamager() instanceof Player player?player:event.getDamager() instanceof Projectile projectile&&projectile.getShooter() instanceof Player player?player:null;
        if(attacker!=null&&mob instanceof Mob creature)creature.setTarget(attacker);
        Bukkit.getScheduler().runTask(plugin,()->{if(mob.isValid()&&!mob.isDead())updateArenaMobName(mob,mob.getType());});
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void arenaMobDeath(EntityDeathEvent event){
        LivingEntity mob=event.getEntity();if(!isArenaMob(mob))return;
        event.getDrops().clear();event.getDrops().add(arenaMobReward(mob.getType()));event.setDroppedExp(8+arenaMobTier(mob.getType())*4);
    }
    private void removeArenaMobs(Arena arena,World world){for(LivingEntity entity:world.getLivingEntities())if(isArenaMob(entity)&&arena.contains(entity.getLocation()))entity.remove();}

    private void tick() {
        refreshLobbyConfig();
        long now=System.currentTimeMillis();
        tickLevelProgress();
        if(!dirtyCombat.isEmpty()&&now-lastCombatFlush>=5000){for(UUID id:new HashSet<>(dirtyCombat))saveCombatState(id);dirtyCombat.clear();lastCombatFlush=now;}
        for (Arena a : arenas.values()) {
            if(duplicateArenaWithoutSpawn(a))continue;
            if (config.getBoolean("arena-reset.enabled",true) && !a.paused && !a.resetting && a.nextReset <= now) reset(a,true);
            else if (config.getBoolean("arena-reset.enabled",true) && config.getBoolean("arena-reset.warning.enabled",true) && !a.paused && !a.resetting && a.nextReset - now <= config.getInt("arena-reset.warning.start-seconds",10)*1000L) warn(a, (int)Math.max(0,(a.nextReset-now+999)/1000));
        }
        tickArenaMobs(now);
        if(!config.getBoolean("anti-camping.enabled",true))return;
        long warning=config.getLong("anti-camping.warning-seconds",90)*1000L, grace=config.getLong("anti-camping.grace-seconds",30)*1000L;
        Map<Arena,Integer> activeByArena=new HashMap<>();
        for(Player candidate:Bukkit.getOnlinePlayers())if(inMode(candidate)&&!candidate.isDead()&&(candidate.getGameMode()==GameMode.SURVIVAL||candidate.getGameMode()==GameMode.ADVENTURE)){Arena candidateArena=arena(candidate.getLocation());if(candidateArena!=null)activeByArena.merge(candidateArena,1,Integer::sum);}
        for(Player p:Bukkit.getOnlinePlayers()) {
            Arena currentArena=arena(p.getLocation());if(!inMode(p)||currentArena==null||p.isDead()||(p.getGameMode()!=GameMode.SURVIVAL&&p.getGameMode()!=GameMode.ADVENTURE))continue;
            if(activeByArena.getOrDefault(currentArena,0)<2){lastCombat.put(p.getUniqueId(),now);campingStage.remove(p.getUniqueId());if(now-lastCombatFlush>=5000)dirtyCombat.add(p.getUniqueId());continue;}
            long elapsed=now-lastCombat.getOrDefault(p.getUniqueId(),now);
            if(elapsed<warning){campingStage.remove(p.getUniqueId());continue;}
            int remaining=(int)Math.max(0,(warning+grace-elapsed+999)/1000); int stage=campingStage.getOrDefault(p.getUniqueId(),0);
            if(remaining>0){if(stage==0){p.showTitle(Title.title(Component.text("SEM COMBATE",NamedTextColor.RED),Component.text("Volte ao PvP em "+Math.max(1,grace/1000)+"s.",NamedTextColor.YELLOW)));p.playSound(p.getLocation(),Sound.BLOCK_NOTE_BLOCK_PLING,.5f,.8f);campingStage.put(p.getUniqueId(),1);}if(remaining%5==0||remaining<=5)p.sendActionBar(Component.text("Penalidade anti-camping em "+remaining+"s",NamedTextColor.YELLOW));}
            else {campingStage.put(p.getUniqueId(),2);int every=Math.max(1,config.getInt("anti-camping.damage-interval-seconds",4)); if(elapsed%(every*1000L)<1000){int hits=(int)Math.max(0,(elapsed-warning-grace)/(every*1000L));double damage=Math.min(config.getDouble("anti-camping.max-damage",5),config.getDouble("anti-camping.initial-damage",1)+hits*config.getDouble("anti-camping.damage-increase",.5));systemDamage.add(p.getUniqueId());p.damage(damage);systemDamage.remove(p.getUniqueId());p.sendActionBar(Component.text("Dano anti-camping: "+damage,NamedTextColor.RED));}}
        }
    }
    private void warn(Arena a,int seconds){
        if(seconds<=0)return;
        for(Player p:Bukkit.getOnlinePlayers())if(inMode(p)&&arena(p.getLocation())==a){
            if(seconds==10){p.showTitle(Title.title(Component.text("LIMPEZA DA ARENA",NamedTextColor.LIGHT_PURPLE),Component.text("TODAS AS CONSTRUÇÕES SERÃO REMOVIDAS!",NamedTextColor.YELLOW)));p.playSound(p.getLocation(),Sound.BLOCK_NOTE_BLOCK_PLING,.5f,1.2f);}
            p.sendActionBar(Component.text("Limpeza da arena em "+seconds+"...",seconds<=5?NamedTextColor.RED:NamedTextColor.LIGHT_PURPLE));
        }
    }
    private void reset(Arena a, boolean announce) {
        if(duplicateArenaWithoutSpawn(a)){plugin.getLogger().warning("Reset ignorado para arena duplicada sem ponto de spawn: "+a.id);return;}
        if(a.resetting&&a.restoreTask!=null)return; World world=Bukkit.getWorld(a.world); if(world==null){plugin.getLogger().warning("Arena "+a.id+" não carregada; reset pausado.");a.paused=true;saveArenas();return;}
        if(a.fluidCleanupTask!=null){a.fluidCleanupTask.cancel();a.fluidCleanupTask=null;}a.waitingFluidCleanup=false;
        removeArenaMobs(a,world);
        a.changed.entrySet().removeIf(entry->isFluidMaterial(originalMaterial(entry.getValue())));
        a.resetting=true; a.restoreQueue.clear(); a.restoreQueue.addAll(a.changed.keySet()); if(!saveArenas()){a.resetting=false;a.paused=true;return;}
        int batch=Math.max(10,config.getInt("block-restore-per-tick",150));
        a.restoreTask=Bukkit.getScheduler().runTaskTimer(plugin,()->{
            int count=0;
            while(count++<batch&&!a.restoreQueue.isEmpty()){
                String key=a.restoreQueue.removeFirst();String original=a.changed.get(key);if(original==null)continue;
                try{String[] xyz=key.split(",");Block b=world.getBlockAt(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]));b.setBlockData(Bukkit.createBlockData(original),false);}
                catch(Exception ex){plugin.getLogger().warning("Falha restaurando "+a.id+" "+key+": "+ex.getMessage());}
            }
            if(a.restoreQueue.isEmpty()&&!a.waitingFluidCleanup){
                a.waitingFluidCleanup=true;
                a.fluidCleanupTicks=0;
                cleanupArenaFluids(a,world);
                a.fluidCleanupTask=Bukkit.getScheduler().runTaskTimer(plugin,()->{
                    if(!a.resetting){a.fluidCleanupTask.cancel();a.fluidCleanupTask=null;return;}
                    cleanupArenaFluids(a,world);
                    if(++a.fluidCleanupTicks<10)return;
                    a.fluidCleanupTask.cancel();a.fluidCleanupTask=null;a.waitingFluidCleanup=false;finishReset(a,announce);
                },1L,1L);
            }
        },1L,1L);
    }
    private void cleanupArenaFluids(Arena arena,World world){
        for(int x=arena.minX;x<=arena.maxX;x++)for(int y=arena.minY;y<=arena.maxY;y++)for(int z=arena.minZ;z<=arena.maxZ;z++){
            Block block=world.getBlockAt(x,y,z);
            if(!block.isLiquid())continue;
            String key=blockKey(block), original=arena.changed.get(key);
            try{
                if(original!=null&&originalMaterial(original)!=Material.WATER&&originalMaterial(original)!=Material.LAVA)
                    block.setBlockData(Bukkit.createBlockData(original),false);
                else block.setType(Material.AIR,false);
            }catch(Exception ex){plugin.getLogger().warning("Falha removendo fluido residual em "+arena.id+" "+key+": "+ex.getMessage());}
        }
    }
    private void safePlayerForReset(Player p,Arena a){
        Location loc=p.getLocation();Block feet=loc.getBlock(),head=feet.getRelative(0,1,0),ground=feet.getRelative(0,-1,0);
        boolean affected=a.changed.containsKey(blockKey(feet))||a.changed.containsKey(blockKey(head))||a.changed.containsKey(blockKey(ground));
        if(!affected&&feet.isPassable()&&head.isPassable()&&ground.getType().isSolid())return;
        Location base=a.spawn!=null?a.spawn.clone():new Location(p.getWorld(),(a.minX+a.maxX)/2.0,(a.minY+a.maxY)/2.0,(a.minZ+a.maxZ)/2.0);
        for(int radius=0;radius<=8;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)for(int y=Math.max(a.minY,base.getBlockY()-3);y<=Math.min(a.maxY-1,base.getBlockY()+3);y++){
            Location candidate=new Location(p.getWorld(),base.getBlockX()+dx+.5,y,base.getBlockZ()+dz+.5,loc.getYaw(),loc.getPitch());
            Block f=candidate.getBlock(),h=f.getRelative(0,1,0),g=f.getRelative(0,-1,0);
            if(a.contains(candidate)&&passableAfterRestore(a,f)&&passableAfterRestore(a,h)&&solidAfterRestore(a,g)){systemTeleport(p,candidate);return;}
        }
    }
    private boolean passableAfterRestore(Arena a,Block block){String data=a.changed.get(blockKey(block));if(data==null)return block.isPassable()&&!block.isLiquid();Material type=originalMaterial(data);return type!=null&&(!type.isSolid()||type.isAir());}
    private boolean solidAfterRestore(Arena a,Block block){String data=a.changed.get(blockKey(block));if(data==null)return block.getType().isSolid();Material type=originalMaterial(data);return type!=null&&type.isSolid();}
    private Material originalMaterial(String blockData){int properties=blockData.indexOf('[');String id=properties<0?blockData:blockData.substring(0,properties);return Material.matchMaterial(id);}
    private boolean isFluidMaterial(Material material){return material==Material.WATER||material==Material.LAVA;}
    private void finishReset(Arena a,boolean announce){
        if(a.restoreTask!=null){a.restoreTask.cancel();a.restoreTask=null;}
        if(a.fluidCleanupTask!=null){a.fluidCleanupTask.cancel();a.fluidCleanupTask=null;}
        try{Files.deleteIfExists(journal(a).toPath());}catch(IOException e){plugin.getLogger().severe("Não limpei journal após reset "+a.id+": "+e.getMessage());a.paused=true;saveArenas();return;}
        a.changed.clear();a.temporaryBlocks.clear();a.restoreQueue.clear();a.resetting=false;
        a.nextReset=System.currentTimeMillis()+a.intervalSeconds*1000L;saveArenas();
        if(announce&&config.getBoolean("arena-reset.completion.enabled",true)){World w=Bukkit.getWorld(a.world);if(w!=null)for(Player p:w.getPlayers())if(inMode(p)&&a.contains(p.getLocation())){p.showTitle(Title.title(Component.text("ARENA RESTAURADA!",NamedTextColor.GREEN),Component.text("Um novo ciclo de combate começou!",NamedTextColor.WHITE)));p.playSound(p.getLocation(),Sound.ENTITY_EXPERIENCE_ORB_PICKUP,.6f,1.2f);}}
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        refreshLobbyConfig();
        if(command.getName().equalsIgnoreCase("random-kits")){if(sender instanceof Player player)Bukkit.dispatchCommand(player,"jogar randomkits");else sender.sendMessage("Use este comando dentro do jogo.");return true;}
        if(command.getName().equalsIgnoreCase("talentos")){if(sender instanceof Player player)openTalentSlots(player);else sender.sendMessage("Este menu so pode ser aberto dentro do jogo.");return true;}
        if(command.getName().equalsIgnoreCase("kits")){if(!(sender instanceof Player player)){sender.sendMessage("Este menu só pode ser aberto dentro do jogo.");return true;}if(!inMode(player)){player.sendMessage("§cO menu de kits só abre no modo Random Kits.");return true;}if(customMenus==null||!customMenus.openMenu(player,"rdk_kits"))player.sendMessage("§cO menu de kits está indisponível.");return true;}
        if(args.length==0||args[0].equalsIgnoreCase("help")){help(sender);return true;}
        if(args[0].equalsIgnoreCase("talentos")||args[0].equalsIgnoreCase("talents")){if(sender instanceof Player player)openTalentSlots(player);else sender.sendMessage("Este menu so pode ser aberto dentro do jogo.");return true;}
        if(args[0].equalsIgnoreCase("power")&&args.length>=2&&args[1].equalsIgnoreCase("list")){ConfigurationSection s=powers.getConfigurationSection("powers");if(s!=null)for(String id:s.getKeys(false))sender.sendMessage("§d"+id+" §7— "+(powers.getBoolean("powers."+id+".enabled",true)?"ativo":"desativado"));return true;}
        if(args[0].equalsIgnoreCase("analytics")||args[0].equalsIgnoreCase("dados")){if(!admin(sender))return true;showAnalytics(sender);return true;}
        if(args[0].equalsIgnoreCase("status")){sender.sendMessage("§dOrbit » §fRandomKits "+(config.getBoolean("enabled",true)?"ativo":"desativado")+"; arenas: "+arenas.size());for(Arena a:arenas.values())sender.sendMessage("§d"+a.id+" §7— "+a.world+"; blocos pendentes: "+a.changed.size()+(a.paused?"; pausada":""));return true;}
        if(args[0].equalsIgnoreCase("reload")){if(!admin(sender))return true;for(Arena a:arenas.values())if(a.resetting){sender.sendMessage("§cAguarde limpeza de arena terminar antes do reload.");return true;}load();applyArenaWorldSettings();syncKitPreviewMenus();sender.sendMessage("§aConfigurações do RandomKits recarregadas.");return true;}
        if(args[0].equalsIgnoreCase("kits")&&sender instanceof Player player){if(customMenus==null||!customMenus.openMenu(player,"rdk_kits"))player.sendMessage("§cO menu de kits está indisponível.");return true;}
        if(args[0].equalsIgnoreCase("kit")&&args.length>=2&&args[1].equalsIgnoreCase("preview")){if(!admin(sender))return true;Kit kit=generateKit();sender.sendMessage("§dPrévia do kit — hotbar:");for(int i=0;i<7;i++)if(kit.storage[i]!=null)sender.sendMessage("§7Slot "+(i+1)+": §f"+kit.storage[i].getAmount()+"x "+kit.storage[i].getType());sender.sendMessage("§dArmadura:");for(int i=0;i<kit.armor.length;i++)if(kit.armor[i]!=null)sender.sendMessage("§7"+kit.armor[i].getType());return true;}
        if(args[0].equalsIgnoreCase("power")&&args.length>=3&&args[1].equalsIgnoreCase("test")){if(!admin(sender)||!(sender instanceof Player p))return true;String id=args[2].toLowerCase(Locale.ROOT);if(!powers.contains("powers."+id)||!powers.getBoolean("powers."+id+".enabled",true)){sender.sendMessage("§cPoder inexistente ou desativado.");return true;}ItemStack testItem=powerItem(id);int slot=p.getInventory().getHeldItemSlot();ItemStack held=p.getInventory().getItemInMainHand();if(held==null||held.getType().isAir())p.getInventory().setItemInMainHand(testItem);else{int free=p.getInventory().firstEmpty();if(free<0){sender.sendMessage("§cInventário cheio; libere um espaço para receber o poder.");return true;}p.getInventory().setItem(free,testItem);p.getInventory().setHeldItemSlot(free);}p.updateInventory();sender.sendMessage("§aPoder entregue na sua mão. Clique com o botão direito dentro da arena para testar.");return true;}
        if(args[0].equalsIgnoreCase("pos1")||args[0].equalsIgnoreCase("pos2")){if(!admin(sender)||!(sender instanceof Player p))return true;(args[0].equalsIgnoreCase("pos1")?firstSelections:secondSelections).put(p.getUniqueId(),p.getLocation().getBlock().getLocation());sender.sendMessage("§a"+args[0]+" definida: "+p.getLocation().getBlockX()+", "+p.getLocation().getBlockY()+", "+p.getLocation().getBlockZ());return true;}
        if(args[0].equalsIgnoreCase("arena"))return arenaCommand(sender,args);
        sender.sendMessage("§cSubcomando inválido. Use /randomkits help.");return true;
    }
    private Location[] arenaSelection(Player player){
        Location fallbackOne=firstSelections.get(player.getUniqueId()),fallbackTwo=secondSelections.get(player.getUniqueId());
        Location[] fallback=fallbackOne==null||fallbackTwo==null?null:new Location[]{fallbackOne,fallbackTwo};
        if(!Bukkit.getPluginManager().isPluginEnabled("WorldEdit"))return fallback;
        try{
            Class<?> worldEdit=Class.forName("com.sk89q.worldedit.WorldEdit"),adapter=Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Object instance=worldEdit.getMethod("getInstance").invoke(null),actor=invokeCompatible(adapter,null,"adapt",player),world=invokeCompatible(adapter,null,"adapt",player.getWorld());
            Object sessions=invokeNoArg(instance,"getSessionManager"),session=invokeCompatible(sessions,sessions,"get",actor),region=invokeCompatible(session,session,"getSelection",world);
            Object min=invokeNoArg(region,"getMinimumPoint"),max=invokeNoArg(region,"getMaximumPoint");
            if(min==null||max==null)return fallback;
            return new Location[]{new Location(player.getWorld(),coordinate(min,"getBlockX","x"),coordinate(min,"getBlockY","y"),coordinate(min,"getBlockZ","z")),new Location(player.getWorld(),coordinate(max,"getBlockX","x"),coordinate(max,"getBlockY","y"),coordinate(max,"getBlockZ","z"))};
        }catch(Throwable ignored){return fallback;}
    }
    private Object invokeNoArg(Object target,String name)throws Exception{
        if(target==null)throw new IllegalStateException("WorldEdit selection unavailable");
        for(java.lang.reflect.Method method:target.getClass().getMethods())if(method.getName().equals(name)&&method.getParameterCount()==0)return method.invoke(target);
        throw new NoSuchMethodException(name);
    }
    private Object invokeCompatible(Object owner,Object target,String name,Object argument)throws Exception{
        for(java.lang.reflect.Method method:owner instanceof Class<?> type?type.getMethods():owner.getClass().getMethods())
            if(method.getName().equals(name)&&method.getParameterCount()==1&&argument!=null&&method.getParameterTypes()[0].isAssignableFrom(argument.getClass()))return method.invoke(target,argument);
        throw new NoSuchMethodException(name);
    }
    private int coordinate(Object point,String primary,String fallback)throws Exception{
        try{return ((Number)point.getClass().getMethod(primary).invoke(point)).intValue();}
        catch(NoSuchMethodException ignored){return ((Number)point.getClass().getMethod(fallback).invoke(point)).intValue();}
    }
    private boolean arenaCommand(CommandSender sender,String[] args){
        if(!admin(sender))return true;
        if(args.length<2){sender.sendMessage("§dArenas: create, redefine, setspawn, info, reset, resettime, setreset, resetpause, resetresume, snapshot, delete, bypass");return true;}
        String action=args[1].toLowerCase(Locale.ROOT);
        if(action.equals("bypass")){
            if(!(sender instanceof Player player)){sender.sendMessage("§cUse este comando dentro do jogo.");return true;}
            if(arenaBypasses.remove(player.getUniqueId()))sender.sendMessage("§eBypass da arena desativado. Restrições RandomKits ativas.");
            else {arenaBypasses.add(player.getUniqueId());sender.sendMessage("§aBypass da arena ativado. Restrições RandomKits ignoradas para você.");}
            return true;
        }
        if(action.equals("create")&&sender instanceof Player p&&args.length>=3){
            Location[] selection=arenaSelection(p);
            Location one=selection==null?null:selection[0],two=selection==null?null:selection[1];
            if(selection!=null){firstSelections.put(p.getUniqueId(),one);secondSelections.put(p.getUniqueId(),two);}
            if(one!=null&&two!=null&&one.getWorld().equals(two.getWorld())){
                Arena candidate=new Arena(args[2].toLowerCase(Locale.ROOT));candidate.world=one.getWorld().getName();
                candidate.minX=Math.min(one.getBlockX(),two.getBlockX());candidate.maxX=Math.max(one.getBlockX(),two.getBlockX());
                candidate.minY=Math.min(one.getBlockY(),two.getBlockY());candidate.maxY=Math.max(one.getBlockY(),two.getBlockY());
                candidate.minZ=Math.min(one.getBlockZ(),two.getBlockZ());candidate.maxZ=Math.max(one.getBlockZ(),two.getBlockZ());
                if(arenas.values().stream().anyMatch(existing->overlaps(candidate,existing))){sender.sendMessage("§cEssa região sobrepõe uma arena existente. Escolha outra área.");return true;}
            }
        }
        if(action.equals("create")&&sender instanceof Player p&&args.length>=3){Location one=firstSelections.get(p.getUniqueId()),two=secondSelections.get(p.getUniqueId());if(one==null||two==null){sender.sendMessage("§cDefina /randomkits pos1 e pos2 primeiro.");return true;}if(!one.getWorld().equals(two.getWorld())){sender.sendMessage("§cAs posições devem estar no mesmo mundo.");return true;}if(!isModeWorld(one.getWorld(),lobbyConfig)){sender.sendMessage("§cAssocie mundo ao modo RandomKits com /mundo "+one.getWorld().getName()+" setarmodojogo randomkits.");return true;}Arena a=new Arena(args[2].toLowerCase(Locale.ROOT));if(arenas.containsKey(a.id)){sender.sendMessage("§cJá existe arena com esse nome.");return true;}a.world=one.getWorld().getName();a.minX=Math.min(one.getBlockX(),two.getBlockX());a.maxX=Math.max(one.getBlockX(),two.getBlockX());a.minY=Math.min(one.getBlockY(),two.getBlockY());a.maxY=Math.max(one.getBlockY(),two.getBlockY());a.minZ=Math.min(one.getBlockZ(),two.getBlockZ());a.maxZ=Math.max(one.getBlockZ(),two.getBlockZ());a.intervalSeconds=config.getInt("arena-reset.interval-seconds",600);a.nextReset=System.currentTimeMillis()+a.intervalSeconds*1000L;one.getWorld().setDifficulty(parseDifficulty(config.getString("world-difficulty","NORMAL")));one.getWorld().setPVP(config.getBoolean("world-pvp",true));arenas.put(a.id,a);saveArenas();sender.sendMessage("§aArena "+a.id+" criada em "+a.world+". Spawn de entrada pode ficar fora dos limites.");return true;}
        if(action.equals("redefine")){
            if(!(sender instanceof Player p)){sender.sendMessage("§cUse este comando dentro do jogo.");return true;}
            if(args.length<3){sender.sendMessage("§cUse /randomkits arena redefine <arena>.");return true;}
            Arena existing=arenas.get(args[2].toLowerCase(Locale.ROOT));
            if(existing==null){sender.sendMessage("§cArena não encontrada.");return true;}
            if(existing.resetting){sender.sendMessage("§cAguarde o reset da arena terminar.");return true;}
            Location[] selection=arenaSelection(p);
            Location one=selection==null?null:selection[0],two=selection==null?null:selection[1];
            if(one==null||two==null){sender.sendMessage("§cMarque os cantos externos com /randomkits pos1 e /randomkits pos2.");return true;}
            if(one.getWorld()==null||two.getWorld()==null||!one.getWorld().equals(two.getWorld())||!one.getWorld().getName().equalsIgnoreCase(existing.world)||!isModeWorld(one.getWorld(),lobbyConfig)){sender.sendMessage("§cAs seleções precisam estar no mundo da arena.");return true;}
            Arena redefined=new Arena(existing.id);redefined.world=existing.world;
            redefined.minX=Math.min(one.getBlockX(),two.getBlockX());redefined.maxX=Math.max(one.getBlockX(),two.getBlockX());
            redefined.minY=Math.min(one.getBlockY(),two.getBlockY());redefined.maxY=Math.max(one.getBlockY(),two.getBlockY());
            redefined.minZ=Math.min(one.getBlockZ(),two.getBlockZ());redefined.maxZ=Math.max(one.getBlockZ(),two.getBlockZ());
            if(arenas.values().stream().anyMatch(other->other!=existing&&overlaps(redefined,other))){sender.sendMessage("§cA nova área sobrepõe outra arena.");return true;}
            int minX=existing.minX,minY=existing.minY,minZ=existing.minZ,maxX=existing.maxX,maxY=existing.maxY,maxZ=existing.maxZ;
            existing.minX=redefined.minX;existing.minY=redefined.minY;existing.minZ=redefined.minZ;existing.maxX=redefined.maxX;existing.maxY=redefined.maxY;existing.maxZ=redefined.maxZ;
            if(!saveArenas()){existing.minX=minX;existing.minY=minY;existing.minZ=minZ;existing.maxX=maxX;existing.maxY=maxY;existing.maxZ=maxZ;sender.sendMessage("§cNão consegui salvar os novos limites.");return true;}
            sender.sendMessage("§aLimites da arena atualizados. Spawn, configurações e histórico de restauração foram preservados.");return true;
        }
        if(args.length<3){sender.sendMessage("§cInforme arena: /randomkits arena "+action+" <nome>.");return true;}Arena a=arenas.get(args[2]);if(a==null){sender.sendMessage("§cArena não encontrada.");return true;}
        switch(action){
            case "setspawn"->{if(!(sender instanceof Player p)){sender.sendMessage("§cUse no jogo.");return true;}if(!p.getWorld().getName().equalsIgnoreCase(a.world)){sender.sendMessage("§cVá ao mundo da arena; spawn pode ficar fora dos limites dela.");return true;}a.spawn=p.getLocation().clone();p.getWorld().setSpawnLocation(a.spawn);saveArenas();sender.sendMessage("§aPonto de entrada/respawn salvo com sua direção de olhar.");}
            case "info"->sender.sendMessage("§d"+a.id+" §7— mundo "+a.world+", região "+a.minX+","+a.minY+","+a.minZ+" até "+a.maxX+","+a.maxY+","+a.maxZ+"; pendentes "+a.changed.size()+"; reset em "+Math.max(0,(a.nextReset-System.currentTimeMillis())/1000)+"s.");
            case "reset"->{reset(a,true);sender.sendMessage("§eReset seguro iniciado em lotes.");}
            case "resettime"->sender.sendMessage("§d"+a.id+" §7— "+(a.paused?"pausada":"próximo reset em "+Math.max(0,(a.nextReset-System.currentTimeMillis())/1000)+" segundos"));
            case "setreset"->{if(args.length<4){sender.sendMessage("§cUse /randomkits arena setreset <arena> <segundos>.");return true;}int sec=parseInt(args[3],-1);if(sec<60||sec>86400){sender.sendMessage("§cIntervalo aceito: 60 a 86400 segundos.");return true;}a.intervalSeconds=sec;a.nextReset=System.currentTimeMillis()+sec*1000L;saveArenas();sender.sendMessage("§aIntervalo definido: "+sec+" segundos.");}
            case "resetpause"->{a.paused=true;saveArenas();sender.sendMessage("§eTemporizador pausado. Reset manual continua disponível.");}
            case "resetresume"->{a.paused=false;a.nextReset=System.currentTimeMillis()+a.intervalSeconds*1000L;saveArenas();sender.sendMessage("§aTemporizador retomado.");}
            case "snapshot"->{if(args.length<4||!args[3].equalsIgnoreCase("confirmar")){sender.sendMessage("§cIsso aceita o estado atual como novo original e descarta rollback pendente. Confirme: /randomkits arena snapshot "+a.id+" confirmar");return true;}if(a.resetting){sender.sendMessage("§cAguarde o reset terminar.");return true;}if(!a.temporaryBlocks.isEmpty()){sender.sendMessage("§cAguarde poderes de blocos temporários expirarem antes do snapshot.");return true;}a.changed.clear();try{Files.deleteIfExists(journal(a).toPath());}catch(IOException ex){sender.sendMessage("§cFalha removendo journal; snapshot não aplicado.");return true;}saveArenas();sender.sendMessage("§aSnapshot atualizado explicitamente. Estado atual vira original.");}
            case "delete"->{if(args.length<4||!args[3].equalsIgnoreCase("confirmar")){sender.sendMessage("§cConfirme com /randomkits arena delete "+a.id+" confirmar.");return true;}if(a.resetting||!a.changed.isEmpty()){sender.sendMessage("§cArena tem reset ou alterações pendentes. Execute reset e tente de novo.");return true;}arenas.remove(a.id);try{Files.deleteIfExists(journal(a).toPath());}catch(IOException ignored){}saveArenas();sender.sendMessage("§eConfiguração da arena removida; mundo não foi apagado.");}
            default->sender.sendMessage("§cAção desconhecida. Use /randomkits arena.");
        }return true;
    }
    private boolean admin(CommandSender sender){if(sender instanceof ConsoleCommandSender||sender.hasPermission("randomkits.admin")||sender.isOp())return true;sender.sendMessage("§cVocê não tem permissão.");return false;}
    private void help(CommandSender sender){sender.sendMessage("§d§lRANDOMKITS §7— §fmodo de PvP aleatório");sender.sendMessage("§d/randomkits kits §7abre kits de cargo e novo sorteio aleatório.");sender.sendMessage("§d/talentos §7organiza seus talentos passivos; tambem: /randomkits talentos.");sender.sendMessage("§fPoder: clique direito no item especial. Ao morrer, kit troca e drops ficam na arena.");if(admin(sender)){sender.sendMessage("§d/randomkits pos1|pos2 §7marca região; §d/randomkits arena create <nome>");sender.sendMessage("§dWorldEdit pos1/pos2 também funciona em create e redefine.");sender.sendMessage("§d/randomkits arena redefine <arena> §7pode ampliar ou reduzir usando seleção.");sender.sendMessage("§d/randomkits arena bypass §7alterna bypass pessoal das restrições da arena.");sender.sendMessage("§d/randomkits arena setspawn|info|reset|resettime <arena>");sender.sendMessage("§d/randomkits arena setreset <arena> <segundos> | resetpause|resetresume <arena>");sender.sendMessage("§d/randomkits arena snapshot <arena> confirmar §7aceita construção administrativa como baseline");sender.sendMessage("§d/randomkits status|analytics|reload|kit preview|power list|power test <id>");}}
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
        if(command.getName().equalsIgnoreCase("randomkits")&&alias.equalsIgnoreCase("random-kits")&&sender instanceof Player player&&!inMode(player))return List.of();
        if(command.getName().equalsIgnoreCase("talentos")||command.getName().equalsIgnoreCase("kits"))return List.of();
        if(!command.testPermissionSilent(sender))return List.of();
        boolean canAdminSuggest=sender instanceof ConsoleCommandSender||sender.isOp()||sender.hasPermission("randomkits.admin");
        if(args.length==1){List<String> values=new ArrayList<>(List.of("help","kits","talentos","talents"));if(canAdminSuggest)values.addAll(List.of("status","analytics","dados","reload","pos1","pos2","arena","kit","power"));return match(values,args[0]);}
        if(!canAdminSuggest)return List.of();
        if(args[0].equalsIgnoreCase("arena")&&args.length==2)return match(List.of("create","redefine","setspawn","info","reset","resettime","setreset","resetpause","resetresume","snapshot","delete","bypass"),args[1]);
        if(args[0].equalsIgnoreCase("arena")&&args.length==3&&!args[1].equalsIgnoreCase("create"))return match(new ArrayList<>(arenas.keySet()),args[2]);
        if(args[0].equalsIgnoreCase("arena")&&args.length==4&&Set.of("snapshot","delete").contains(args[1].toLowerCase(Locale.ROOT)))return match(List.of("confirmar"),args[3]);
        if(args[0].equalsIgnoreCase("arena")&&args.length==4&&args[1].equalsIgnoreCase("setreset"))return match(List.of("3600","7200","86400"),args[3]);
        if(args[0].equalsIgnoreCase("power")&&args.length==2)return match(List.of("list","test"),args[1]);
        if(args[0].equalsIgnoreCase("power")&&args.length==3&&powers.getConfigurationSection("powers")!=null)return match(new ArrayList<>(powers.getConfigurationSection("powers").getKeys(false)),args[2]);
        return List.of();
    }
    private List<String> match(List<String> values,String prefix){return values.stream().filter(v->v.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))).toList();}
    void close(){
        if(ticker!=null)ticker.cancel();
        for(Player player:Bukkit.getOnlinePlayers())saveCombatState(player.getUniqueId());
        for(Arena a:arenas.values()){if(a.restoreTask!=null)a.restoreTask.cancel();if(a.fluidCleanupTask!=null)a.fluidCleanupTask.cancel();saveArenas();}
    }
}
