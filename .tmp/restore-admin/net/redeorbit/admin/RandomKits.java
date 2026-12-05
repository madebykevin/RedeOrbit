/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  net.kyori.adventure.title.Title
 *  org.bukkit.Bukkit
 *  org.bukkit.GameMode
 *  org.bukkit.Location
 *  org.bukkit.Material
 *  org.bukkit.NamespacedKey
 *  org.bukkit.Particle
 *  org.bukkit.Sound
 *  org.bukkit.World
 *  org.bukkit.attribute.Attribute
 *  org.bukkit.block.Block
 *  org.bukkit.block.Container
 *  org.bukkit.block.TileState
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.enchantments.Enchantment
 *  org.bukkit.entity.Entity
 *  org.bukkit.entity.HumanEntity
 *  org.bukkit.entity.Player
 *  org.bukkit.entity.Projectile
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.block.Action
 *  org.bukkit.event.block.BlockBreakEvent
 *  org.bukkit.event.block.BlockBurnEvent
 *  org.bukkit.event.block.BlockExplodeEvent
 *  org.bukkit.event.block.BlockFadeEvent
 *  org.bukkit.event.block.BlockFormEvent
 *  org.bukkit.event.block.BlockFromToEvent
 *  org.bukkit.event.block.BlockPhysicsEvent
 *  org.bukkit.event.block.BlockPlaceEvent
 *  org.bukkit.event.block.BlockSpreadEvent
 *  org.bukkit.event.entity.EntityDamageByEntityEvent
 *  org.bukkit.event.entity.EntityDamageEvent
 *  org.bukkit.event.entity.EntityDamageEvent$DamageCause
 *  org.bukkit.event.entity.EntityExplodeEvent
 *  org.bukkit.event.entity.PlayerDeathEvent
 *  org.bukkit.event.inventory.InventoryOpenEvent
 *  org.bukkit.event.player.PlayerBucketEmptyEvent
 *  org.bukkit.event.player.PlayerBucketFillEvent
 *  org.bukkit.event.player.PlayerChangedWorldEvent
 *  org.bukkit.event.player.PlayerInteractEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerMoveEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.event.player.PlayerRespawnEvent
 *  org.bukkit.event.player.PlayerTeleportEvent
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.PlayerInventory
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.persistence.PersistentDataType
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.potion.PotionEffect
 *  org.bukkit.potion.PotionEffectType
 *  org.bukkit.projectiles.ProjectileSource
 *  org.bukkit.scheduler.BukkitTask
 *  org.bukkit.util.Vector
 */
package net.redeorbit.admin;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

final class RandomKits
implements Listener,
CommandExecutor,
TabCompleter {
    private final JavaPlugin plugin;
    private final NamespacedKey powerKey;
    private final File folder;
    private final File arenasFile;
    private final File kitsFile;
    private final File powersFile;
    private final File configFile;
    private final Map<String, Arena> arenas = new TreeMap<String, Arena>(String.CASE_INSENSITIVE_ORDER);
    private final Map<UUID, Long> lastCombat = new HashMap<UUID, Long>();
    private final Map<UUID, Long> fallProtection = new HashMap<UUID, Long>();
    private final Map<UUID, Integer> campingStage = new HashMap<UUID, Integer>();
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<UUID, Map<String, Long>>();
    private final Set<UUID> systemDamage = new HashSet<UUID>();
    private final Map<UUID, Location> firstSelections = new HashMap<UUID, Location>();
    private final Map<UUID, Location> secondSelections = new HashMap<UUID, Location>();
    private YamlConfiguration config;
    private YamlConfiguration kits;
    private YamlConfiguration powers;
    private YamlConfiguration lobbyConfig;
    private BukkitTask ticker;

    RandomKits(JavaPlugin javaPlugin) {
        this.plugin = javaPlugin;
        this.powerKey = new NamespacedKey((Plugin)javaPlugin, "randomkits_power");
        this.folder = new File(javaPlugin.getDataFolder(), "randomkits");
        this.arenasFile = new File(this.folder, "arenas.yml");
        this.kitsFile = new File(this.folder, "kits.yml");
        this.powersFile = new File(this.folder, "powers.yml");
        this.configFile = new File(this.folder, "config.yml");
        this.ensureFiles();
        this.load();
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
        Objects.requireNonNull(javaPlugin.getCommand("randomkits")).setExecutor((CommandExecutor)this);
        javaPlugin.getCommand("randomkits").setTabCompleter((TabCompleter)this);
        this.ticker = Bukkit.getScheduler().runTaskTimer((Plugin)javaPlugin, this::tick, 20L, 20L);
        for (Arena arena : this.arenas.values()) {
            if (arena.resetting) {
                Bukkit.getScheduler().runTask((Plugin)javaPlugin, () -> this.reset(arena, false));
            }
            if (arena.nextReset > 0L) continue;
            arena.nextReset = System.currentTimeMillis() + (long)arena.intervalSeconds * 1000L;
        }
        for (Arena arena : Bukkit.getOnlinePlayers()) {
            this.scheduleKitIfInMode((Player)arena, false);
        }
    }

    private void ensureFiles() {
        if (!this.folder.exists()) {
            this.folder.mkdirs();
        }
        this.writeDefault(this.configFile, "enabled: true\nmode-id: randomkits\nblock-restore-per-tick: 150\nfall-protection-seconds: 15\nprotect-tile-blocks: true\narena-reset:\n  enabled: true\n  interval-seconds: 600\n  warning:\n    enabled: true\n    start-seconds: 10\n  completion:\n    enabled: true\nanti-camping:\n  enabled: true\n  warning-seconds: 90\n  grace-seconds: 30\n  damage-interval-seconds: 4\n  initial-damage: 1.0\n  damage-increase: 0.5\n  max-damage: 5.0\n  combat-hit-cooldown-ms: 1500\n");
        this.writeDefault(this.arenasFile, "arenas: {}\n");
        this.writeDefault(this.kitsFile, "kit:\n  min-items: 4\n  max-items: 7\n  armor-chance: 0.82\n  enchant-chance: 0.30\n  enchant-max-level: 2\n  items:\n    weapons:\n      - IRON_SWORD\n      - STONE_SWORD\n      - IRON_AXE\n      - STONE_AXE\n      - BOW\n      - CROSSBOW\n    tools:\n      - IRON_PICKAXE\n      - STONE_PICKAXE\n      - IRON_AXE\n    blocks:\n      - COBBLESTONE\n      - STONE\n      - OAK_PLANKS\n      - SPRUCE_PLANKS\n      - ANDESITE\n    utilities:\n      - WATER_BUCKET\n      - COBWEB\n      - SNOWBALL:8\n      - ENDER_PEARL:1\n      - GOLDEN_APPLE:1\n      - ARROW:8\n    armor:\n      helmet: [LEATHER_HELMET, CHAINMAIL_HELMET, IRON_HELMET, GOLDEN_HELMET, DIAMOND_HELMET]\n      chestplate: [LEATHER_CHESTPLATE, CHAINMAIL_CHESTPLATE, IRON_CHESTPLATE, GOLDEN_CHESTPLATE, DIAMOND_CHESTPLATE]\n      leggings: [LEATHER_LEGGINGS, CHAINMAIL_LEGGINGS, IRON_LEGGINGS, GOLDEN_LEGGINGS, DIAMOND_LEGGINGS]\n      boots: [LEATHER_BOOTS, CHAINMAIL_BOOTS, IRON_BOOTS, GOLDEN_BOOTS, DIAMOND_BOOTS]\n");
        this.writeDefault(this.powersFile, "powers:\n  reino-das-aranhas: {enabled: true, item: SNOWBALL, rarity: comum, weight: 12, radius: 2, duration-seconds: 6, cooldown-seconds: 24}\n  passos-do-espectro: {enabled: true, item: PHANTOM_MEMBRANE, rarity: comum, weight: 12, speed-level: 2, duration-seconds: 4, cooldown-seconds: 22}\n  eco-do-trovao: {enabled: true, item: AMETHYST_SHARD, rarity: raro, weight: 7, radius: 4, damage: 4.0, cooldown-seconds: 24}\n  veu-da-fumaca: {enabled: true, item: GRAY_DYE, rarity: incomum, weight: 10, radius: 5, duration-seconds: 5, cooldown-seconds: 24}\n  salto-do-cometa: {enabled: true, item: FIREWORK_STAR, rarity: comum, weight: 12, horizontal: 1.0, vertical: 0.8, cooldown-seconds: 18}\n  correntes-do-abismo: {enabled: true, item: CHAIN, rarity: raro, weight: 7, range: 16, strength: 1.15, cooldown-seconds: 22}\n  coracao-da-fenix: {enabled: true, item: BLAZE_POWDER, rarity: raro, weight: 7, heal: 4.0, regeneration-seconds: 3, cooldown-seconds: 35}\n  raizes-de-gaia: {enabled: true, item: ROOTED_DIRT, rarity: incomum, weight: 10, radius: 4, duration-seconds: 4, cooldown-seconds: 22}\n  muralha-instantanea: {enabled: true, item: BRICKS, rarity: incomum, weight: 10, width: 3, height: 2, duration-seconds: 8, cooldown-seconds: 28}\n  mordida-do-inverno: {enabled: true, item: PRISMARINE_CRYSTALS, rarity: incomum, weight: 10, range: 18, duration-seconds: 3, cooldown-seconds: 24}\n  furia-do-berserker: {enabled: true, item: BLAZE_ROD, rarity: epico, weight: 5, duration-seconds: 5, cooldown-seconds: 30}\n  troca-de-destino: {enabled: true, item: ENDER_EYE, rarity: epico, weight: 4, range: 16, cooldown-seconds: 40}\n");
    }

    private void writeDefault(File file, String string) {
        if (file.exists()) {
            return;
        }
        try {
            Files.writeString(file.toPath(), (CharSequence)string, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        }
        catch (IOException iOException) {
            this.plugin.getLogger().warning("N\u00e3o foi poss\u00edvel criar " + String.valueOf(file) + ": " + iOException.getMessage());
        }
    }

    private void load() {
        this.config = YamlConfiguration.loadConfiguration((File)this.configFile);
        this.kits = YamlConfiguration.loadConfiguration((File)this.kitsFile);
        this.lobbyConfig = YamlConfiguration.loadConfiguration((File)new File(this.plugin.getDataFolder(), "lobby.yml"));
        this.powers = YamlConfiguration.loadConfiguration((File)this.powersFile);
        YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)this.arenasFile);
        this.arenas.clear();
        ConfigurationSection configurationSection = yamlConfiguration.getConfigurationSection("arenas");
        if (configurationSection == null) {
            return;
        }
        for (String string : configurationSection.getKeys(false)) {
            String string2 = "arenas." + string;
            Arena arena = new Arena(string);
            arena.world = yamlConfiguration.getString(string2 + ".world", "");
            arena.minX = yamlConfiguration.getInt(string2 + ".bounds.min-x");
            arena.minY = yamlConfiguration.getInt(string2 + ".bounds.min-y");
            arena.minZ = yamlConfiguration.getInt(string2 + ".bounds.min-z");
            arena.maxX = yamlConfiguration.getInt(string2 + ".bounds.max-x");
            arena.maxY = yamlConfiguration.getInt(string2 + ".bounds.max-y");
            arena.maxZ = yamlConfiguration.getInt(string2 + ".bounds.max-z");
            arena.intervalSeconds = Math.max(60, yamlConfiguration.getInt(string2 + ".reset.interval-seconds", this.config.getInt("arena-reset.interval-seconds", 600)));
            arena.nextReset = yamlConfiguration.getLong(string2 + ".reset.next-at", 0L);
            arena.paused = yamlConfiguration.getBoolean(string2 + ".reset.paused", false);
            arena.resetting = yamlConfiguration.getBoolean(string2 + ".reset.in-progress", false);
            World world = Bukkit.getWorld((String)arena.world);
            if (world != null && yamlConfiguration.contains(string2 + ".spawn.x")) {
                arena.spawn = new Location(world, yamlConfiguration.getDouble(string2 + ".spawn.x"), yamlConfiguration.getDouble(string2 + ".spawn.y"), yamlConfiguration.getDouble(string2 + ".spawn.z"), (float)yamlConfiguration.getDouble(string2 + ".spawn.yaw"), (float)yamlConfiguration.getDouble(string2 + ".spawn.pitch"));
            }
            if (arena.world.isBlank()) continue;
            this.loadJournal(arena);
            this.arenas.put(string, arena);
        }
    }

    private boolean saveArenas() {
        YamlConfiguration yamlConfiguration = new YamlConfiguration();
        for (Arena arena : this.arenas.values()) {
            String string = "arenas." + arena.id;
            yamlConfiguration.set(string + ".world", (Object)arena.world);
            yamlConfiguration.set(string + ".bounds.min-x", (Object)arena.minX);
            yamlConfiguration.set(string + ".bounds.min-y", (Object)arena.minY);
            yamlConfiguration.set(string + ".bounds.min-z", (Object)arena.minZ);
            yamlConfiguration.set(string + ".bounds.max-x", (Object)arena.maxX);
            yamlConfiguration.set(string + ".bounds.max-y", (Object)arena.maxY);
            yamlConfiguration.set(string + ".bounds.max-z", (Object)arena.maxZ);
            yamlConfiguration.set(string + ".reset.interval-seconds", (Object)arena.intervalSeconds);
            yamlConfiguration.set(string + ".reset.next-at", (Object)arena.nextReset);
            yamlConfiguration.set(string + ".reset.paused", (Object)arena.paused);
            yamlConfiguration.set(string + ".reset.in-progress", (Object)arena.resetting);
            if (arena.spawn == null) continue;
            yamlConfiguration.set(string + ".spawn.x", (Object)arena.spawn.getX());
            yamlConfiguration.set(string + ".spawn.y", (Object)arena.spawn.getY());
            yamlConfiguration.set(string + ".spawn.z", (Object)arena.spawn.getZ());
            yamlConfiguration.set(string + ".spawn.yaw", (Object)Float.valueOf(arena.spawn.getYaw()));
            yamlConfiguration.set(string + ".spawn.pitch", (Object)Float.valueOf(arena.spawn.getPitch()));
        }
        try {
            yamlConfiguration.save(this.arenasFile);
            return true;
        }
        catch (IOException iOException) {
            this.plugin.getLogger().severe("Falha ao salvar arenas.yml: " + iOException.getMessage());
            return false;
        }
    }

    private File journal(Arena arena) {
        return new File(this.folder, "journal-" + arena.id + ".txt");
    }

    private void loadJournal(Arena arena) {
        File file = this.journal(arena);
        if (!file.isFile()) {
            return;
        }
        try {
            for (String string : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                String[] stringArray = string.split("\\t", 5);
                if (stringArray.length != 5) continue;
                String string2 = stringArray[0] + "," + stringArray[1] + "," + stringArray[2];
                arena.changed.putIfAbsent(string2, new String(Base64.getDecoder().decode(stringArray[3]), StandardCharsets.UTF_8));
            }
        }
        catch (Exception exception) {
            this.plugin.getLogger().severe("Journal de arena ileg\u00edvel " + arena.id + "; rollback autom\u00e1tico pausado: " + exception.getMessage());
            arena.paused = true;
        }
    }

    private String blockKey(Block block) {
        return block.getX() + "," + block.getY() + "," + block.getZ();
    }

    private void record(Block block) {
        Arena arena = this.arena(block.getLocation());
        if (arena == null || arena.resetting || !this.isModeWorld(block.getWorld(), this.lobbyConfig)) {
            return;
        }
        String string = this.blockKey(block);
        if (arena.changed.containsKey(string)) {
            return;
        }
        String string2 = block.getBlockData().getAsString();
        String[] stringArray = string.split(",");
        String string3 = stringArray[0] + "\t" + stringArray[1] + "\t" + stringArray[2] + "\t" + Base64.getEncoder().encodeToString(string2.getBytes(StandardCharsets.UTF_8)) + "\t0\n";
        try {
            Files.writeString(this.journal(arena).toPath(), (CharSequence)string3, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            arena.changed.put(string, string2);
        }
        catch (IOException iOException) {
            this.plugin.getLogger().severe("N\u00e3o registrei bloco antes da altera\u00e7\u00e3o em " + arena.id + ": " + iOException.getMessage());
        }
    }

    private Arena arena(Location location) {
        for (Arena arena : this.arenas.values()) {
            if (!arena.contains(location)) continue;
            return arena;
        }
        return null;
    }

    private Arena arenaForPlayer(Player player) {
        return this.arena(player.getLocation());
    }

    private boolean inMode(Player player) {
        return this.isModeWorld(player.getWorld(), this.lobbyConfig);
    }

    private void scheduleKitIfInMode(Player player, boolean bl) {
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            if (!(player.isOnline() && this.config.getBoolean("enabled", true) && this.inMode(player))) {
                return;
            }
            Arena arena = this.arenaForPlayer(player);
            if (arena == null) {
                player.sendMessage("\u00a7cRandomKits: arena sem regi\u00e3o configurada neste ponto.");
                return;
            }
            this.giveKit(player, arena);
            this.lastCombat.put(player.getUniqueId(), System.currentTimeMillis());
            this.campingStage.remove(player.getUniqueId());
            if (bl) {
                this.fallProtection.put(player.getUniqueId(), System.currentTimeMillis() + this.config.getLong("fall-protection-seconds", 15L) * 1000L);
            }
        });
    }

    private void giveKit(Player player, Arena arena) {
        List list;
        Object object;
        int n;
        String[] stringArray;
        PlayerInventory playerInventory = player.getInventory();
        playerInventory.clear();
        playerInventory.setArmorContents(new ItemStack[4]);
        playerInventory.setItemInOffHand(null);
        ThreadLocalRandom threadLocalRandom = ThreadLocalRandom.current();
        int n2 = Math.max(1, this.kits.getInt("kit.min-items", 4));
        int n3 = Math.max(n2, Math.min(7, this.kits.getInt("kit.max-items", 7)));
        int n4 = n2 + ((Random)threadLocalRandom).nextInt(n3 - n2 + 1);
        List<String> list2 = List.of("weapons", "tools", "blocks", "utilities");
        int n5 = 0;
        if (((Random)threadLocalRandom).nextDouble() < this.kits.getDouble("kit.armor-chance", 0.82)) {
            stringArray = new String[]{"boots", "leggings", "chestplate", "helmet"};
            for (n = 0; n < stringArray.length; ++n) {
                object = this.kits.getStringList("kit.items.armor." + stringArray[n]);
                if (object.isEmpty() || (list = this.item((String)object.get(((Random)threadLocalRandom).nextInt(object.size())))) == null) continue;
                playerInventory.setArmorContents(this.setArmor(playerInventory.getArmorContents(), n, (ItemStack)list));
            }
        }
        if ((stringArray = this.choosePower(threadLocalRandom)) != null && n5 < n4) {
            playerInventory.setItem(n5++, this.powerItem((String)stringArray));
        }
        for (n = n5; n < n4; ++n) {
            object = list2.get(((Random)threadLocalRandom).nextInt(list2.size()));
            list = this.kits.getStringList("kit.items." + (String)object);
            if (list.isEmpty()) {
                --n;
                continue;
            }
            ItemStack itemStack = this.item((String)list.get(((Random)threadLocalRandom).nextInt(list.size())));
            if (itemStack == null) {
                --n;
                continue;
            }
            if (((Random)threadLocalRandom).nextDouble() < this.kits.getDouble("kit.enchant-chance", 0.3)) {
                this.enchant(itemStack, threadLocalRandom);
            }
            playerInventory.setItem(n, itemStack);
        }
        playerInventory.setItem(7, null);
        playerInventory.setItem(8, null);
        playerInventory.setHeldItemSlot(0);
        player.updateInventory();
    }

    private ItemStack[] setArmor(ItemStack[] itemStackArray, int n, ItemStack itemStack) {
        itemStackArray[n] = itemStack;
        return itemStackArray;
    }

    private ItemStack item(String string) {
        String[] stringArray = string.split(":", 2);
        Material material = Material.matchMaterial((String)stringArray[0]);
        if (material == null || !material.isItem()) {
            return null;
        }
        int n = stringArray.length == 2 ? this.parseInt(stringArray[1], 1) : 1;
        return new ItemStack(material, Math.max(1, Math.min(material.getMaxStackSize(), n)));
    }

    private void enchant(ItemStack itemStack, Random random) {
        List<Enchantment> list = Arrays.stream(Enchantment.values()).filter(enchantment -> enchantment.canEnchantItem(itemStack)).toList();
        if (list.isEmpty()) {
            return;
        }
        Enchantment enchantment2 = list.get(random.nextInt(list.size()));
        int n = 1 + random.nextInt(Math.max(1, Math.min(enchantment2.getMaxLevel(), this.kits.getInt("kit.enchant-max-level", 2))));
        itemStack.addUnsafeEnchantment(enchantment2, n);
    }

    private String choosePower(Random random) {
        ConfigurationSection configurationSection = this.powers.getConfigurationSection("powers");
        if (configurationSection == null) {
            return null;
        }
        List<String> list = configurationSection.getKeys(false).stream().filter(string -> this.powers.getBoolean("powers." + string + ".enabled", true)).toList();
        if (list.isEmpty()) {
            return null;
        }
        int n = list.stream().mapToInt(string -> Math.max(1, this.powers.getInt("powers." + string + ".weight", 1))).sum();
        int n2 = random.nextInt(n);
        for (String string2 : list) {
            if ((n2 -= Math.max(1, this.powers.getInt("powers." + string2 + ".weight", 1))) >= 0) continue;
            return string2;
        }
        return list.getFirst();
    }

    private ItemStack powerItem(String string) {
        Material material = Material.matchMaterial((String)this.powers.getString("powers." + string + ".item", "AMETHYST_SHARD"));
        ItemStack itemStack = new ItemStack(material == null ? Material.AMETHYST_SHARD : material);
        ItemMeta itemMeta = itemStack.getItemMeta();
        String string2 = string.replace('-', ' ');
        itemMeta.displayName((Component)Component.text((String)this.titleCase(string2), (TextColor)NamedTextColor.LIGHT_PURPLE));
        itemMeta.lore(List.of(Component.text((String)"Poder aleat\u00f3rio do RandomKits", (TextColor)NamedTextColor.GRAY), Component.text((String)"Clique direito para ativar", (TextColor)NamedTextColor.DARK_GRAY)));
        itemMeta.getPersistentDataContainer().set(this.powerKey, PersistentDataType.STRING, (Object)string);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private String titleCase(String string) {
        StringBuilder stringBuilder = new StringBuilder();
        for (String string2 : string.split(" ")) {
            if (stringBuilder.length() > 0) {
                stringBuilder.append(' ');
            }
            stringBuilder.append(Character.toUpperCase(string2.charAt(0))).append(string2.substring(1));
        }
        return stringBuilder.toString();
    }

    private int parseInt(String string, int n) {
        try {
            return Integer.parseInt(string);
        }
        catch (Exception exception) {
            return n;
        }
    }

    @EventHandler
    public void join(PlayerJoinEvent playerJoinEvent) {
        this.scheduleKitIfInMode(playerJoinEvent.getPlayer(), true);
    }

    @EventHandler
    public void changedWorld(PlayerChangedWorldEvent playerChangedWorldEvent) {
        this.scheduleKitIfInMode(playerChangedWorldEvent.getPlayer(), true);
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent playerRespawnEvent) {
        Player player = playerRespawnEvent.getPlayer();
        Arena arena = this.arena(playerRespawnEvent.getRespawnLocation());
        if (arena != null && arena.spawn != null) {
            playerRespawnEvent.setRespawnLocation(arena.spawn);
        }
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.scheduleKitIfInMode(player, false));
    }

    @EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        UUID uUID = playerQuitEvent.getPlayer().getUniqueId();
        this.lastCombat.remove(uUID);
        this.campingStage.remove(uUID);
        this.fallProtection.remove(uUID);
        this.cooldowns.remove(uUID);
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void death(PlayerDeathEvent playerDeathEvent) {
        if (!this.inMode(playerDeathEvent.getEntity())) {
            return;
        }
        playerDeathEvent.getDrops().removeIf(this::isPower);
        UUID uUID = playerDeathEvent.getEntity().getUniqueId();
        this.lastCombat.remove(uUID);
        this.campingStage.remove(uUID);
        this.fallProtection.remove(uUID);
        this.cooldowns.remove(uUID);
        playerDeathEvent.setKeepInventory(false);
        playerDeathEvent.setKeepLevel(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void place(BlockPlaceEvent blockPlaceEvent) {
        boolean bl;
        boolean bl2 = bl = blockPlaceEvent.getPlayer().hasPermission("randomkits.admin") || blockPlaceEvent.getPlayer().isOp();
        if (this.inMode(blockPlaceEvent.getPlayer()) && this.arena(blockPlaceEvent.getBlock().getLocation()) == null && !bl) {
            blockPlaceEvent.setCancelled(true);
            blockPlaceEvent.getPlayer().sendActionBar((Component)Component.text((String)"Voc\u00ea est\u00e1 fora dos limites da arena.", (TextColor)NamedTextColor.RED));
            return;
        }
        if (bl) {
            return;
        }
        this.record(blockPlaceEvent.getBlockReplacedState().getBlock());
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void breakBlock(BlockBreakEvent blockBreakEvent) {
        boolean bl;
        boolean bl2 = bl = blockBreakEvent.getPlayer().hasPermission("randomkits.admin") || blockBreakEvent.getPlayer().isOp();
        if (this.inMode(blockBreakEvent.getPlayer()) && this.arena(blockBreakEvent.getBlock().getLocation()) == null && !bl) {
            blockBreakEvent.setCancelled(true);
            return;
        }
        if (!bl && this.config.getBoolean("protect-tile-blocks", true) && blockBreakEvent.getBlock().getState() instanceof TileState && this.arena(blockBreakEvent.getBlock().getLocation()) != null) {
            blockBreakEvent.setCancelled(true);
            blockBreakEvent.getPlayer().sendActionBar((Component)Component.text((String)"Blocos com dados especiais est\u00e3o protegidos.", (TextColor)NamedTextColor.RED));
            return;
        }
        if (bl) {
            return;
        }
        this.record(blockBreakEvent.getBlock());
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void bucket(PlayerBucketEmptyEvent playerBucketEmptyEvent) {
        if (this.inMode(playerBucketEmptyEvent.getPlayer()) && this.arena(playerBucketEmptyEvent.getBlock().getLocation()) == null) {
            playerBucketEmptyEvent.setCancelled(true);
            return;
        }
        this.record(playerBucketEmptyEvent.getBlock());
        this.record(playerBucketEmptyEvent.getBlock().getRelative(playerBucketEmptyEvent.getBlockFace()));
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void flow(BlockFromToEvent blockFromToEvent) {
        this.record(blockFromToEvent.getToBlock());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void explode(EntityExplodeEvent entityExplodeEvent) {
        entityExplodeEvent.blockList().removeIf(block -> {
            if (block.getState() instanceof TileState) {
                return true;
            }
            this.record((Block)block);
            return false;
        });
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void blockExplode(BlockExplodeEvent blockExplodeEvent) {
        blockExplodeEvent.blockList().removeIf(block -> {
            if (block.getState() instanceof TileState) {
                return true;
            }
            this.record((Block)block);
            return false;
        });
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void combust(BlockBurnEvent blockBurnEvent) {
        this.record(blockBurnEvent.getBlock());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void spread(BlockSpreadEvent blockSpreadEvent) {
        this.record(blockSpreadEvent.getBlock());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void form(BlockFormEvent blockFormEvent) {
        this.record(blockFormEvent.getBlock());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void fade(BlockFadeEvent blockFadeEvent) {
        this.record(blockFadeEvent.getBlock());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void physics(BlockPhysicsEvent blockPhysicsEvent) {
        this.record(blockPhysicsEvent.getBlock());
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void inventoryOpen(InventoryOpenEvent inventoryOpenEvent) {
        Player player;
        HumanEntity humanEntity = inventoryOpenEvent.getPlayer();
        if (!(humanEntity instanceof Player && this.inMode(player = (Player)humanEntity) && this.config.getBoolean("protect-tile-blocks", true))) {
            return;
        }
        if (inventoryOpenEvent.getInventory().getHolder() instanceof Container && this.arena(player.getLocation()) != null) {
            inventoryOpenEvent.setCancelled(true);
        }
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void bucketFill(PlayerBucketFillEvent playerBucketFillEvent) {
        this.record(playerBucketFillEvent.getBlockClicked());
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void teleport(PlayerTeleportEvent playerTeleportEvent) {
        if (this.inMode(playerTeleportEvent.getPlayer()) && this.arena(playerTeleportEvent.getFrom()) != null && playerTeleportEvent.getTo() != null && this.arena(playerTeleportEvent.getTo()) != this.arena(playerTeleportEvent.getFrom()) && this.inModeAt(playerTeleportEvent.getTo().getWorld())) {
            playerTeleportEvent.setCancelled(true);
            playerTeleportEvent.getPlayer().sendActionBar((Component)Component.text((String)"Voc\u00ea n\u00e3o pode sair dos limites da arena.", (TextColor)NamedTextColor.RED));
        }
    }

    private boolean inModeAt(World world) {
        if (world == null) {
            return false;
        }
        return this.isModeWorld(world, this.lobbyConfig);
    }

    private boolean isModeWorld(World world, YamlConfiguration yamlConfiguration) {
        String string;
        String string2 = world.getName();
        HashSet<String> hashSet = new HashSet<String>();
        while (hashSet.add(string2) && (string = yamlConfiguration.getString("world-hierarchy." + string2 + ".parent")) != null && !string.isBlank()) {
            string2 = string;
        }
        return this.config.getString("mode-id", "randomkits").equalsIgnoreCase(yamlConfiguration.getString("world-game-modes." + string2, ""));
    }

    void refreshWorldModes() {
        this.lobbyConfig = YamlConfiguration.loadConfiguration((File)new File(this.plugin.getDataFolder(), "lobby.yml"));
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void move(PlayerMoveEvent playerMoveEvent) {
        Object object;
        Player player = playerMoveEvent.getPlayer();
        if (!this.inMode(player) || playerMoveEvent.getTo() == null || playerMoveEvent.getFrom().getBlockX() == playerMoveEvent.getTo().getBlockX() && playerMoveEvent.getFrom().getBlockY() == playerMoveEvent.getTo().getBlockY() && playerMoveEvent.getFrom().getBlockZ() == playerMoveEvent.getTo().getBlockZ()) {
            return;
        }
        Arena arena = this.arena(playerMoveEvent.getFrom());
        Arena arena2 = this.arena(playerMoveEvent.getTo());
        if (arena != null && arena2 == null) {
            object = playerMoveEvent.getFrom().clone();
            object.setYaw(playerMoveEvent.getTo().getYaw());
            object.setPitch(playerMoveEvent.getTo().getPitch());
            playerMoveEvent.setTo((Location)object);
            player.setVelocity(new Vector());
        }
        if ((object = this.fallProtection.get(player.getUniqueId())) != null && System.currentTimeMillis() > (Long)object) {
            this.fallProtection.remove(player.getUniqueId());
        } else if (object != null && player.isOnGround() && playerMoveEvent.getTo().getY() <= playerMoveEvent.getFrom().getY()) {
            this.fallProtection.remove(player.getUniqueId());
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void fall(EntityDamageEvent entityDamageEvent) {
        Object object = entityDamageEvent.getEntity();
        if (!(object instanceof Player)) {
            return;
        }
        Player player = (Player)object;
        object = this.fallProtection.get(player.getUniqueId());
        if (object != null && System.currentTimeMillis() <= (Long)object && entityDamageEvent.getCause() == EntityDamageEvent.DamageCause.FALL) {
            entityDamageEvent.setCancelled(true);
            this.fallProtection.remove(player.getUniqueId());
        }
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void combat(EntityDamageByEntityEvent entityDamageByEntityEvent) {
        Player player;
        Entity entity = entityDamageByEntityEvent.getEntity();
        if (!(entity instanceof Player) || this.systemDamage.contains((player = (Player)entity).getUniqueId()) || entityDamageByEntityEvent.getFinalDamage() <= 0.0) {
            return;
        }
        entity = this.attacker(entityDamageByEntityEvent.getDamager());
        if (entity == null || entity.equals((Object)player) || !this.inMode(player) || !this.inMode((Player)entity) || this.arena(player.getLocation()) == null || this.arena(player.getLocation()) != this.arena(entity.getLocation())) {
            return;
        }
        long l = System.currentTimeMillis();
        long l2 = this.config.getLong("anti-camping.combat-hit-cooldown-ms", 1500L);
        if (l - this.lastCombat.getOrDefault(entity.getUniqueId(), 0L) >= l2 || l - this.lastCombat.getOrDefault(player.getUniqueId(), 0L) >= l2) {
            this.resetCombat((Player)entity, l);
            this.resetCombat(player, l);
        }
    }

    private Player attacker(Entity entity) {
        Projectile projectile;
        ProjectileSource projectileSource;
        if (entity instanceof Player) {
            Player player = (Player)entity;
            return player;
        }
        if (entity instanceof Projectile && (projectileSource = (projectile = (Projectile)entity).getShooter()) instanceof Player) {
            Player player = (Player)projectileSource;
            return player;
        }
        return null;
    }

    private void resetCombat(Player player, long l) {
        this.lastCombat.put(player.getUniqueId(), l);
        this.campingStage.remove(player.getUniqueId());
        player.sendActionBar((Component)Component.text((String)"Combate retomado. Penalidade cancelada.", (TextColor)NamedTextColor.GREEN));
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void usePower(PlayerInteractEvent playerInteractEvent) {
        if (playerInteractEvent.getAction() != Action.RIGHT_CLICK_AIR && playerInteractEvent.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = playerInteractEvent.getPlayer();
        ItemStack itemStack = playerInteractEvent.getItem();
        if (!this.isPower(itemStack)) {
            return;
        }
        playerInteractEvent.setCancelled(true);
        if (!this.inMode(player) || this.arena(player.getLocation()) == null || player.isDead()) {
            player.sendActionBar((Component)Component.text((String)"Poder dispon\u00edvel somente na arena RandomKits.", (TextColor)NamedTextColor.RED));
            return;
        }
        String string = (String)itemStack.getItemMeta().getPersistentDataContainer().get(this.powerKey, PersistentDataType.STRING);
        this.activate(player, string);
    }

    private boolean isPower(ItemStack itemStack) {
        return itemStack != null && itemStack.hasItemMeta() && itemStack.getItemMeta().getPersistentDataContainer().has(this.powerKey, PersistentDataType.STRING);
    }

    private boolean ready(Player player, String string) {
        long l;
        long l2 = System.currentTimeMillis();
        if (l2 < (l = this.cooldowns.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(string, 0L).longValue())) {
            player.sendActionBar((Component)Component.text((String)("Poder recarregando: " + (l - l2 + 999L) / 1000L + "s"), (TextColor)NamedTextColor.YELLOW));
            return false;
        }
        int n = Math.max(1, this.powers.getInt("powers." + string + ".cooldown-seconds", 20));
        this.cooldowns.computeIfAbsent(player.getUniqueId(), uUID -> new HashMap()).put(string, l2 + (long)n * 1000L);
        return true;
    }

    private void activate(Player player, String string) {
        if (string == null || !this.powers.getBoolean("powers." + string + ".enabled", true) || !this.ready(player, string)) {
            return;
        }
        Location location = player.getLocation();
        World world = player.getWorld();
        switch (string) {
            case "reino-das-aranhas": {
                double d = this.powers.getDouble("powers." + string + ".radius", 2.0);
                int n = this.powers.getInt("powers." + string + ".duration-seconds", 6);
                Location location2 = player.getTargetBlockExact(16) == null ? location : player.getTargetBlockExact(16).getLocation();
                int n2 = -((int)d);
                while ((double)n2 <= d) {
                    int n3 = -((int)d);
                    while ((double)n3 <= d) {
                        for (int i = 0; i < 2; ++i) {
                            Block block = location2.clone().add((double)n2, (double)i, (double)n3).getBlock();
                            if (this.arena(block.getLocation()) == null || !block.isPassable() && block.getType() != Material.SHORT_GRASS) continue;
                            this.temporaryBlock(block, Material.COBWEB, n);
                        }
                        ++n3;
                    }
                    ++n2;
                }
                world.playSound(location, Sound.BLOCK_COBWEB_PLACE, 0.8f, 1.1f);
                player.sendActionBar((Component)Component.text((String)"Reino das Aranhas ativado!", (TextColor)NamedTextColor.LIGHT_PURPLE));
                break;
            }
            case "passos-do-espectro": {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, this.powers.getInt("powers." + string + ".duration-seconds", 4) * 20, Math.max(0, this.powers.getInt("powers." + string + ".speed-level", 2) - 1)));
                player.getWorld().spawnParticle(Particle.SOUL, location, 18, 0.4, 0.5, 0.4, 0.04);
                break;
            }
            case "eco-do-trovao": {
                double d = this.powers.getDouble("powers." + string + ".radius", 4.0);
                double d2 = this.powers.getDouble("powers." + string + ".damage", 4.0);
                world.playSound(location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.5f);
                world.spawnParticle(Particle.ELECTRIC_SPARK, location, 40, d / 2.0, 0.5, d / 2.0, 0.12);
                for (Player player2 : world.getPlayers()) {
                    if (player2.equals((Object)player) || !this.inMode(player2) || this.arena(player2.getLocation()) == null || !(player2.getLocation().distanceSquared(location) <= d * d)) continue;
                    player2.damage(d2, (Entity)player);
                    player2.setVelocity(player2.getVelocity().add(player2.getLocation().toVector().subtract(location.toVector()).normalize().multiply(0.65).setY(0.25)));
                }
                break;
            }
            case "veu-da-fumaca": {
                double d = this.powers.getDouble("powers." + string + ".radius", 5.0);
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, location, 90, d / 3.0, 1.0, d / 3.0, 0.02);
                for (Player player3 : world.getPlayers()) {
                    if (player3.equals((Object)player) || !this.inMode(player3) || !(player3.getLocation().distanceSquared(location) <= d * d)) continue;
                    player3.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, this.powers.getInt("powers." + string + ".duration-seconds", 5) * 20, 0));
                }
                break;
            }
            case "salto-do-cometa": {
                Vector vector = location.getDirection().setY(0).normalize().multiply(this.powers.getDouble("powers." + string + ".horizontal", 1.0));
                vector.setY(this.powers.getDouble("powers." + string + ".vertical", 0.8));
                player.setVelocity(vector);
                player.getWorld().spawnParticle(Particle.END_ROD, location, 18, 0.3, 0.3, 0.3, 0.08);
                break;
            }
            case "correntes-do-abismo": {
                Player player4 = this.targetPlayer(player, this.powers.getDouble("powers." + string + ".range", 16.0));
                if (player4 == null) {
                    player.sendActionBar((Component)Component.text((String)"Nenhum advers\u00e1rio no alcance.", (TextColor)NamedTextColor.YELLOW));
                    return;
                }
                Vector vector = location.toVector().subtract(player4.getLocation().toVector()).normalize().multiply(this.powers.getDouble("powers." + string + ".strength", 1.15));
                if (this.arena(player4.getLocation().add(vector)) == null) break;
                player4.setVelocity(vector);
                break;
            }
            case "coracao-da-fenix": {
                player.setHealth(Math.min(player.getAttribute(Attribute.MAX_HEALTH).getValue(), player.getHealth() + this.powers.getDouble("powers." + string + ".heal", 4.0)));
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, this.powers.getInt("powers." + string + ".regeneration-seconds", 3) * 20, 0));
                world.spawnParticle(Particle.FLAME, location, 16, 0.4, 0.5, 0.4, 0.02);
                break;
            }
            case "raizes-de-gaia": {
                double d = this.powers.getDouble("powers." + string + ".radius", 4.0);
                for (Player player5 : world.getPlayers()) {
                    if (player5.equals((Object)player) || !this.inMode(player5) || this.arena(player5.getLocation()) == null || !(player5.getLocation().distanceSquared(location) <= d * d)) continue;
                    player5.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, this.powers.getInt("powers." + string + ".duration-seconds", 4) * 20, 1));
                }
                world.spawnParticle(Particle.HAPPY_VILLAGER, location, 16, 1.0, 0.1, 1.0, 0.01);
                break;
            }
            case "muralha-instantanea": {
                Vector vector = location.getDirection().setY(0).normalize();
                Location location3 = location.clone().add(vector.multiply(2));
                int n = this.powers.getInt("powers." + string + ".width", 3);
                int n4 = this.powers.getInt("powers." + string + ".height", 2);
                Vector vector2 = new Vector(-vector.getZ(), 0.0, vector.getX());
                for (int i = -(n / 2); i <= n / 2; ++i) {
                    for (int j = 0; j < n4; ++j) {
                        Block block = location3.clone().add(vector2.clone().multiply(i)).add(0.0, (double)j, 0.0).getBlock();
                        if (this.arena(block.getLocation()) == null || !block.isPassable()) continue;
                        this.temporaryBlock(block, Material.BRICKS, this.powers.getInt("powers." + string + ".duration-seconds", 8));
                    }
                }
                break;
            }
            case "mordida-do-inverno": {
                Player player6 = this.targetPlayer(player, this.powers.getDouble("powers." + string + ".range", 18.0));
                if (player6 == null) {
                    player.sendActionBar((Component)Component.text((String)"Aponte para um advers\u00e1rio no alcance.", (TextColor)NamedTextColor.YELLOW));
                    return;
                }
                player6.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, this.powers.getInt("powers." + string + ".duration-seconds", 3) * 20, 3));
                player6.getWorld().spawnParticle(Particle.SNOWFLAKE, player6.getLocation().add(0.0, 1.0, 0.0), 20, 0.3, 0.5, 0.3, 0.02);
                break;
            }
            case "furia-do-berserker": {
                int n = this.powers.getInt("powers." + string + ".duration-seconds", 5);
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, n * 20, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, n * 20, 0));
                break;
            }
            case "troca-de-destino": {
                Player player7 = this.targetPlayer(player, this.powers.getDouble("powers." + string + ".range", 16.0));
                if (player7 == null) {
                    player.sendActionBar((Component)Component.text((String)"Aponte para um advers\u00e1rio no alcance.", (TextColor)NamedTextColor.YELLOW));
                    return;
                }
                Location location4 = player.getLocation().clone();
                Location location5 = player7.getLocation().clone();
                if (this.arena(location5) == null || this.arena(location4) == null || !location5.getBlock().isPassable() || !location5.clone().add(0.0, 1.0, 0.0).getBlock().isPassable() || !location4.getBlock().isPassable() || !location4.clone().add(0.0, 1.0, 0.0).getBlock().isPassable()) break;
                player.teleport(location5);
                player7.teleport(location4);
                break;
            }
            default: {
                return;
            }
        }
    }

    private Player targetPlayer(Player player, double d) {
        for (Entity entity : player.getNearbyEntities(d, d, d)) {
            Player player2;
            if (!(entity instanceof Player) || (player2 = (Player)entity).equals((Object)player) || !this.inMode(player2) || this.arena(player2.getLocation()) == null || !player.hasLineOfSight((Entity)player2)) continue;
            return player2;
        }
        return null;
    }

    private void temporaryBlock(Block block, Material material, int n) {
        this.record(block);
        block.setType(material, false);
        String string = this.blockKey(block);
        Arena arena = this.arena(block.getLocation());
        Bukkit.getScheduler().runTaskLater((Plugin)this.plugin, () -> {
            if (arena != null && arena.changed.containsKey(string) && block.getType() == material && !arena.resetting) {
                this.restoreEntry(arena, string);
            }
        }, (long)Math.max(1, n) * 20L);
    }

    private void restoreEntry(Arena arena, String string) {
        String[] stringArray = string.split(",");
        World world = Bukkit.getWorld((String)arena.world);
        if (world == null) {
            return;
        }
        try {
            Block block = world.getBlockAt(Integer.parseInt(stringArray[0]), Integer.parseInt(stringArray[1]), Integer.parseInt(stringArray[2]));
            String string2 = arena.changed.get(string);
            if (string2 != null) {
                block.setBlockData(Bukkit.createBlockData((String)string2), false);
            }
            arena.changed.remove(string);
            this.rewriteJournal(arena);
        }
        catch (Exception exception) {
            this.plugin.getLogger().warning("N\u00e3o restaurei bloco tempor\u00e1rio " + string + ": " + exception.getMessage());
        }
    }

    private void rewriteJournal(Arena arena) {
        try {
            File file = new File(this.folder, "journal-" + arena.id + ".tmp");
            try (BufferedWriter bufferedWriter = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8, new OpenOption[0]);){
                for (Map.Entry<String, String> entry : arena.changed.entrySet()) {
                    String[] stringArray = entry.getKey().split(",");
                    bufferedWriter.write(stringArray[0] + "\t" + stringArray[1] + "\t" + stringArray[2] + "\t" + Base64.getEncoder().encodeToString(entry.getValue().getBytes(StandardCharsets.UTF_8)) + "\t0\n");
                }
            }
            try {
                Files.move(file.toPath(), this.journal(arena).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (AtomicMoveNotSupportedException atomicMoveNotSupportedException) {
                Files.move(file.toPath(), this.journal(arena).toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        catch (Exception exception) {
            this.plugin.getLogger().severe("Falha atualizando journal " + arena.id + ": " + exception.getMessage());
        }
    }

    private void tick() {
        long l = System.currentTimeMillis();
        for (Arena arena : this.arenas.values()) {
            if (this.config.getBoolean("arena-reset.enabled", true) && !arena.paused && !arena.resetting && arena.nextReset <= l) {
                this.reset(arena, true);
                continue;
            }
            if (!this.config.getBoolean("arena-reset.enabled", true) || !this.config.getBoolean("arena-reset.warning.enabled", true) || arena.paused || arena.resetting || arena.nextReset - l > (long)this.config.getInt("arena-reset.warning.start-seconds", 10) * 1000L) continue;
            this.warn(arena, (int)Math.max(0L, (arena.nextReset - l + 999L) / 1000L));
        }
        if (!this.config.getBoolean("anti-camping.enabled", true)) {
            return;
        }
        long l2 = this.config.getLong("anti-camping.warning-seconds", 90L) * 1000L;
        long l3 = this.config.getLong("anti-camping.grace-seconds", 30L) * 1000L;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!this.inMode(player) || this.arena(player.getLocation()) == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) continue;
            long l4 = l - this.lastCombat.getOrDefault(player.getUniqueId(), l);
            if (l4 < l2) {
                this.campingStage.remove(player.getUniqueId());
                continue;
            }
            int n = (int)Math.max(0L, (l2 + l3 - l4 + 999L) / 1000L);
            int n2 = this.campingStage.getOrDefault(player.getUniqueId(), 0);
            if (n > 0) {
                if (n2 == 0) {
                    player.showTitle(Title.title((Component)Component.text((String)"VOC\u00ca EST\u00c1 H\u00c1 MUITO TEMPO FORA DE COMBATE!", (TextColor)NamedTextColor.RED), (Component)Component.text((String)"Volte ao combate ou ser\u00e1 penalizado!", (TextColor)NamedTextColor.YELLOW)));
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 0.8f);
                    this.campingStage.put(player.getUniqueId(), 1);
                }
                if (n % 5 != 0 && n > 5) continue;
                player.sendActionBar((Component)Component.text((String)("Penalidade anti-camping em " + n + "s"), (TextColor)NamedTextColor.YELLOW));
                continue;
            }
            this.campingStage.put(player.getUniqueId(), 2);
            int n3 = Math.max(1, this.config.getInt("anti-camping.damage-interval-seconds", 4));
            if (l4 % ((long)n3 * 1000L) >= 1000L) continue;
            int n4 = (int)Math.max(0L, (l4 - l2 - l3) / ((long)n3 * 1000L));
            double d = Math.min(this.config.getDouble("anti-camping.max-damage", 5.0), this.config.getDouble("anti-camping.initial-damage", 1.0) + (double)n4 * this.config.getDouble("anti-camping.damage-increase", 0.5));
            this.systemDamage.add(player.getUniqueId());
            player.damage(d);
            this.systemDamage.remove(player.getUniqueId());
            player.sendActionBar((Component)Component.text((String)("Dano anti-camping: " + d), (TextColor)NamedTextColor.RED));
        }
    }

    private void warn(Arena arena, int n) {
        if (n <= 0) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!this.inMode(player) || this.arena(player.getLocation()) != arena) continue;
            if (n == 10) {
                player.showTitle(Title.title((Component)Component.text((String)"LIMPEZA DA ARENA EM 10 SEGUNDOS!", (TextColor)NamedTextColor.LIGHT_PURPLE), (Component)Component.text((String)"TODAS AS CONSTRU\u00c7\u00d5ES SER\u00c3O REMOVIDAS!", (TextColor)NamedTextColor.YELLOW)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.2f);
            }
            player.sendActionBar((Component)Component.text((String)("Limpeza da arena em " + n + "..."), (TextColor)(n <= 5 ? NamedTextColor.RED : NamedTextColor.LIGHT_PURPLE)));
        }
    }

    private void reset(Arena arena, boolean bl) {
        if (arena.resetting && arena.restoreTask != null) {
            return;
        }
        World world = Bukkit.getWorld((String)arena.world);
        if (world == null) {
            this.plugin.getLogger().warning("Arena " + arena.id + " n\u00e3o carregada; reset pausado.");
            arena.paused = true;
            this.saveArenas();
            return;
        }
        arena.resetting = true;
        arena.restoreQueue.clear();
        arena.restoreQueue.addAll(arena.changed.keySet());
        if (!this.saveArenas()) {
            arena.resetting = false;
            arena.paused = true;
            return;
        }
        for (Player player : world.getPlayers()) {
            if (!arena.contains(player.getLocation())) continue;
            this.safePlayerForReset(player, arena);
        }
        int n = Math.max(10, this.config.getInt("block-restore-per-tick", 150));
        arena.restoreTask = Bukkit.getScheduler().runTaskTimer((Plugin)this.plugin, () -> {
            int n2 = 0;
            while (n2++ < n && !arena.restoreQueue.isEmpty()) {
                String string = arena.restoreQueue.removeFirst();
                String string2 = arena.changed.get(string);
                if (string2 == null) continue;
                try {
                    String[] stringArray = string.split(",");
                    Block block = world.getBlockAt(Integer.parseInt(stringArray[0]), Integer.parseInt(stringArray[1]), Integer.parseInt(stringArray[2]));
                    block.setBlockData(Bukkit.createBlockData((String)string2), false);
                }
                catch (Exception exception) {
                    this.plugin.getLogger().warning("Falha restaurando " + arena.id + " " + string + ": " + exception.getMessage());
                }
            }
            if (arena.restoreQueue.isEmpty()) {
                this.finishReset(arena, bl);
            }
        }, 1L, 1L);
    }

    private void safePlayerForReset(Player player, Arena arena) {
        boolean bl;
        Location location = player.getLocation();
        Block block = location.getBlock();
        Block block2 = block.getRelative(0, 1, 0);
        Block block3 = block.getRelative(0, -1, 0);
        boolean bl2 = bl = arena.changed.containsKey(this.blockKey(block)) || arena.changed.containsKey(this.blockKey(block2)) || arena.changed.containsKey(this.blockKey(block3));
        if (!bl && block.isPassable() && block2.isPassable() && block3.getType().isSolid()) {
            return;
        }
        Location location2 = arena.spawn != null ? arena.spawn.clone() : new Location(player.getWorld(), (double)(arena.minX + arena.maxX) / 2.0, (double)(arena.minY + arena.maxY) / 2.0, (double)(arena.minZ + arena.maxZ) / 2.0);
        for (int i = 0; i <= 8; ++i) {
            for (int j = -i; j <= i; ++j) {
                for (int k = -i; k <= i; ++k) {
                    for (int i2 = Math.max(arena.minY, location2.getBlockY() - 3); i2 <= Math.min(arena.maxY - 1, location2.getBlockY() + 3); ++i2) {
                        Location location3 = new Location(player.getWorld(), (double)(location2.getBlockX() + j) + 0.5, (double)i2, (double)(location2.getBlockZ() + k) + 0.5, location.getYaw(), location.getPitch());
                        Block block4 = location3.getBlock();
                        Block block5 = block4.getRelative(0, 1, 0);
                        Block block6 = block4.getRelative(0, -1, 0);
                        if (!arena.contains(location3) || !this.passableAfterRestore(arena, block4) || !this.passableAfterRestore(arena, block5) || !this.solidAfterRestore(arena, block6)) continue;
                        player.teleport(location3);
                        return;
                    }
                }
            }
        }
    }

    private boolean passableAfterRestore(Arena arena, Block block) {
        String string = arena.changed.get(this.blockKey(block));
        if (string == null) {
            return block.isPassable() && !block.isLiquid();
        }
        Material material = this.originalMaterial(string);
        return material != null && (!material.isSolid() || material.isAir());
    }

    private boolean solidAfterRestore(Arena arena, Block block) {
        String string = arena.changed.get(this.blockKey(block));
        if (string == null) {
            return block.getType().isSolid();
        }
        Material material = this.originalMaterial(string);
        return material != null && material.isSolid();
    }

    private Material originalMaterial(String string) {
        int n = string.indexOf(91);
        String string2 = n < 0 ? string : string.substring(0, n);
        return Material.matchMaterial((String)string2);
    }

    private void finishReset(Arena arena, boolean bl) {
        World world;
        if (arena.restoreTask != null) {
            arena.restoreTask.cancel();
            arena.restoreTask = null;
        }
        try {
            Files.deleteIfExists(this.journal(arena).toPath());
        }
        catch (IOException iOException) {
            this.plugin.getLogger().severe("N\u00e3o limpei journal ap\u00f3s reset " + arena.id + ": " + iOException.getMessage());
            arena.paused = true;
            this.saveArenas();
            return;
        }
        arena.changed.clear();
        arena.restoreQueue.clear();
        arena.resetting = false;
        arena.nextReset = System.currentTimeMillis() + (long)arena.intervalSeconds * 1000L;
        this.saveArenas();
        if (bl && this.config.getBoolean("arena-reset.completion.enabled", true) && (world = Bukkit.getWorld((String)arena.world)) != null) {
            for (Player player : world.getPlayers()) {
                if (!this.inMode(player) || !arena.contains(player.getLocation())) continue;
                player.showTitle(Title.title((Component)Component.text((String)"ARENA RESTAURADA!", (TextColor)NamedTextColor.GREEN), (Component)Component.text((String)"Um novo ciclo de combate come\u00e7ou!", (TextColor)NamedTextColor.WHITE)));
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
            }
        }
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (stringArray.length == 0 || stringArray[0].equalsIgnoreCase("help")) {
            this.help(commandSender);
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("power") && stringArray.length >= 2 && stringArray[1].equalsIgnoreCase("list")) {
            ConfigurationSection configurationSection = this.powers.getConfigurationSection("powers");
            if (configurationSection != null) {
                Iterator iterator = configurationSection.getKeys(false).iterator();
                while (iterator.hasNext()) {
                    String string2;
                    commandSender.sendMessage("\u00a7d" + string2 + " \u00a77\u2014 " + (this.powers.getBoolean("powers." + (string2 = (String)iterator.next()) + ".enabled", true) ? "ativo" : "desativado"));
                }
            }
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("status")) {
            commandSender.sendMessage("\u00a7dOrbit \u00bb \u00a7fRandomKits " + (this.config.getBoolean("enabled", true) ? "ativo" : "desativado") + "; arenas: " + this.arenas.size());
            for (Arena arena : this.arenas.values()) {
                commandSender.sendMessage("\u00a7d" + arena.id + " \u00a77\u2014 " + arena.world + "; blocos pendentes: " + arena.changed.size() + (arena.paused ? "; pausada" : ""));
            }
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("reload")) {
            if (!this.admin(commandSender)) {
                return true;
            }
            for (Arena arena : this.arenas.values()) {
                if (!arena.resetting) continue;
                commandSender.sendMessage("\u00a7cAguarde limpeza de arena terminar antes do reload.");
                return true;
            }
            this.load();
            commandSender.sendMessage("\u00a7aConfigura\u00e7\u00f5es do RandomKits recarregadas.");
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("kit") && stringArray.length >= 2 && stringArray[1].equalsIgnoreCase("preview")) {
            if (!this.admin(commandSender) || !(commandSender instanceof Player)) {
                return true;
            }
            Player player = (Player)commandSender;
            Arena arena = this.arena(player.getLocation());
            if (arena == null) {
                commandSender.sendMessage("\u00a7cFique dentro de arena configurada.");
                return true;
            }
            this.giveKit(player, arena);
            commandSender.sendMessage("\u00a7aKit aleat\u00f3rio gerado para pr\u00e9via.");
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("power") && stringArray.length >= 3 && stringArray[1].equalsIgnoreCase("test")) {
            if (!this.admin(commandSender) || !(commandSender instanceof Player)) {
                return true;
            }
            Player player = (Player)commandSender;
            String string3 = stringArray[2].toLowerCase(Locale.ROOT);
            if (!this.powers.contains("powers." + string3)) {
                commandSender.sendMessage("\u00a7cPoder desconhecido.");
                return true;
            }
            this.activate(player, string3);
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("pos1") || stringArray[0].equalsIgnoreCase("pos2")) {
            if (!this.admin(commandSender) || !(commandSender instanceof Player)) {
                return true;
            }
            Player player = (Player)commandSender;
            (stringArray[0].equalsIgnoreCase("pos1") ? this.firstSelections : this.secondSelections).put(player.getUniqueId(), player.getLocation().getBlock().getLocation());
            commandSender.sendMessage("\u00a7a" + stringArray[0] + " definida: " + player.getLocation().getBlockX() + ", " + player.getLocation().getBlockY() + ", " + player.getLocation().getBlockZ());
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("arena")) {
            return this.arenaCommand(commandSender, stringArray);
        }
        commandSender.sendMessage("\u00a7cSubcomando inv\u00e1lido. Use /randomkits help.");
        return true;
    }

    private boolean arenaCommand(CommandSender commandSender, String[] stringArray) {
        Object object;
        if (!this.admin(commandSender)) {
            return true;
        }
        if (stringArray.length < 2) {
            commandSender.sendMessage("\u00a7dArenas: create, setspawn, info, reset, resettime, setreset, resetpause, resetresume, snapshot, delete");
            return true;
        }
        String string = stringArray[1].toLowerCase(Locale.ROOT);
        if (string.equals("create") && commandSender instanceof Player) {
            object = (Player)commandSender;
            if (stringArray.length >= 3) {
                Location location = this.firstSelections.get(object.getUniqueId());
                Location location2 = this.secondSelections.get(object.getUniqueId());
                if (location == null || location2 == null) {
                    commandSender.sendMessage("\u00a7cDefina /randomkits pos1 e pos2 primeiro.");
                    return true;
                }
                if (!location.getWorld().equals((Object)location2.getWorld())) {
                    commandSender.sendMessage("\u00a7cAs posi\u00e7\u00f5es devem estar no mesmo mundo.");
                    return true;
                }
                if (!this.isModeWorld(location.getWorld(), this.lobbyConfig)) {
                    commandSender.sendMessage("\u00a7cAssocie mundo ao modo RandomKits com /mundo " + location.getWorld().getName() + " setarmodojogo randomkits.");
                    return true;
                }
                Arena arena = new Arena(stringArray[2].toLowerCase(Locale.ROOT));
                if (this.arenas.containsKey(arena.id)) {
                    commandSender.sendMessage("\u00a7cJ\u00e1 existe arena com esse nome.");
                    return true;
                }
                arena.world = location.getWorld().getName();
                arena.minX = Math.min(location.getBlockX(), location2.getBlockX());
                arena.maxX = Math.max(location.getBlockX(), location2.getBlockX());
                arena.minY = Math.min(location.getBlockY(), location2.getBlockY());
                arena.maxY = Math.max(location.getBlockY(), location2.getBlockY());
                arena.minZ = Math.min(location.getBlockZ(), location2.getBlockZ());
                arena.maxZ = Math.max(location.getBlockZ(), location2.getBlockZ());
                arena.intervalSeconds = this.config.getInt("arena-reset.interval-seconds", 600);
                arena.nextReset = System.currentTimeMillis() + (long)arena.intervalSeconds * 1000L;
                this.arenas.put(arena.id, arena);
                this.saveArenas();
                commandSender.sendMessage("\u00a7aArena " + arena.id + " criada em " + arena.world + ". Associa\u00e7\u00e3o de modo n\u00e3o foi alterada.");
                return true;
            }
        }
        if (stringArray.length < 3) {
            commandSender.sendMessage("\u00a7cInforme arena: /randomkits arena " + string + " <nome>.");
            return true;
        }
        object = this.arenas.get(stringArray[2]);
        if (object == null) {
            commandSender.sendMessage("\u00a7cArena n\u00e3o encontrada.");
            return true;
        }
        switch (string) {
            case "setspawn": {
                if (!(commandSender instanceof Player)) {
                    commandSender.sendMessage("\u00a7cUse no jogo.");
                    return true;
                }
                Player player = (Player)commandSender;
                if (!((Arena)object).contains(player.getLocation())) {
                    commandSender.sendMessage("\u00a7cV\u00e1 para dentro da arena.");
                    return true;
                }
                ((Arena)object).spawn = player.getLocation();
                this.saveArenas();
                commandSender.sendMessage("\u00a7aSpawn salvo.");
                break;
            }
            case "info": {
                commandSender.sendMessage("\u00a7d" + ((Arena)object).id + " \u00a77\u2014 mundo " + ((Arena)object).world + ", regi\u00e3o " + ((Arena)object).minX + "," + ((Arena)object).minY + "," + ((Arena)object).minZ + " at\u00e9 " + ((Arena)object).maxX + "," + ((Arena)object).maxY + "," + ((Arena)object).maxZ + "; pendentes " + ((Arena)object).changed.size() + "; reset em " + Math.max(0L, (((Arena)object).nextReset - System.currentTimeMillis()) / 1000L) + "s.");
                break;
            }
            case "reset": {
                this.reset((Arena)object, true);
                commandSender.sendMessage("\u00a7eReset seguro iniciado em lotes.");
                break;
            }
            case "resettime": {
                commandSender.sendMessage("\u00a7d" + ((Arena)object).id + " \u00a77\u2014 " + (String)(((Arena)object).paused ? "pausada" : "pr\u00f3ximo reset em " + Math.max(0L, (((Arena)object).nextReset - System.currentTimeMillis()) / 1000L) + " segundos"));
                break;
            }
            case "setreset": {
                if (stringArray.length < 4) {
                    commandSender.sendMessage("\u00a7cUse /randomkits arena setreset <arena> <segundos>.");
                    return true;
                }
                int n = this.parseInt(stringArray[3], -1);
                if (n < 60 || n > 86400) {
                    commandSender.sendMessage("\u00a7cIntervalo aceito: 60 a 86400 segundos.");
                    return true;
                }
                ((Arena)object).intervalSeconds = n;
                ((Arena)object).nextReset = System.currentTimeMillis() + (long)n * 1000L;
                this.saveArenas();
                commandSender.sendMessage("\u00a7aIntervalo definido: " + n + " segundos.");
                break;
            }
            case "resetpause": {
                ((Arena)object).paused = true;
                this.saveArenas();
                commandSender.sendMessage("\u00a7eTemporizador pausado. Reset manual continua dispon\u00edvel.");
                break;
            }
            case "resetresume": {
                ((Arena)object).paused = false;
                ((Arena)object).nextReset = System.currentTimeMillis() + (long)((Arena)object).intervalSeconds * 1000L;
                this.saveArenas();
                commandSender.sendMessage("\u00a7aTemporizador retomado.");
                break;
            }
            case "snapshot": {
                if (stringArray.length < 4 || !stringArray[3].equalsIgnoreCase("confirmar")) {
                    commandSender.sendMessage("\u00a7cIsso aceita o estado atual como novo original e descarta rollback pendente. Confirme: /randomkits arena snapshot " + ((Arena)object).id + " confirmar");
                    return true;
                }
                if (((Arena)object).resetting) {
                    commandSender.sendMessage("\u00a7cAguarde o reset terminar.");
                    return true;
                }
                ((Arena)object).changed.clear();
                try {
                    Files.deleteIfExists(this.journal((Arena)object).toPath());
                }
                catch (IOException iOException) {
                    commandSender.sendMessage("\u00a7cFalha removendo journal; snapshot n\u00e3o aplicado.");
                    return true;
                }
                this.saveArenas();
                commandSender.sendMessage("\u00a7aSnapshot atualizado explicitamente. Estado atual vira original.");
                break;
            }
            case "delete": {
                if (stringArray.length < 4 || !stringArray[3].equalsIgnoreCase("confirmar")) {
                    commandSender.sendMessage("\u00a7cConfirme com /randomkits arena delete " + ((Arena)object).id + " confirmar.");
                    return true;
                }
                if (((Arena)object).resetting) {
                    commandSender.sendMessage("\u00a7cAguarde reset terminar.");
                    return true;
                }
                this.arenas.remove(((Arena)object).id);
                try {
                    Files.deleteIfExists(this.journal((Arena)object).toPath());
                }
                catch (IOException iOException) {
                    // empty catch block
                }
                this.saveArenas();
                commandSender.sendMessage("\u00a7eConfigura\u00e7\u00e3o da arena removida; mundo n\u00e3o foi apagado.");
                break;
            }
            default: {
                commandSender.sendMessage("\u00a7cA\u00e7\u00e3o desconhecida. Use /randomkits arena.");
            }
        }
        return true;
    }

    private boolean admin(CommandSender commandSender) {
        if (commandSender.hasPermission("randomkits.admin") || commandSender.isOp()) {
            return true;
        }
        commandSender.sendMessage("\u00a7cVoc\u00ea n\u00e3o tem permiss\u00e3o.");
        return false;
    }

    private void help(CommandSender commandSender) {
        commandSender.sendMessage("\u00a7d\u00a7lRANDOMKITS \u00a77\u2014 \u00a7fmodo de PvP aleat\u00f3rio");
        commandSender.sendMessage("\u00a7fPoder: clique direito no item especial. Ao morrer, kit troca e drops ficam na arena.");
        if (this.admin(commandSender)) {
            commandSender.sendMessage("\u00a7d/randomkits pos1|pos2 \u00a77marca regi\u00e3o; \u00a7d/randomkits arena create <nome>");
            commandSender.sendMessage("\u00a7d/randomkits arena setspawn|info|reset|resettime <arena>");
            commandSender.sendMessage("\u00a7d/randomkits arena setreset <arena> <segundos> | resetpause|resetresume <arena>");
            commandSender.sendMessage("\u00a7d/randomkits arena snapshot <arena> confirmar \u00a77aceita constru\u00e7\u00e3o administrativa como baseline");
            commandSender.sendMessage("\u00a7d/randomkits status|reload|kit preview|power list|power test <id>");
        }
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (stringArray.length == 1) {
            return this.match(List.of("help", "status", "reload", "pos1", "pos2", "arena", "kit", "power"), stringArray[0]);
        }
        if (stringArray[0].equalsIgnoreCase("arena") && stringArray.length == 2) {
            return this.match(List.of("create", "setspawn", "info", "reset", "resettime", "setreset", "resetpause", "resetresume", "snapshot", "delete"), stringArray[1]);
        }
        if (stringArray[0].equalsIgnoreCase("arena") && stringArray.length == 3 && !stringArray[1].equalsIgnoreCase("create")) {
            return this.match(new ArrayList<String>(this.arenas.keySet()), stringArray[2]);
        }
        if (stringArray[0].equalsIgnoreCase("power") && stringArray.length == 2) {
            return this.match(List.of("list", "test"), stringArray[1]);
        }
        if (stringArray[0].equalsIgnoreCase("power") && stringArray.length == 3 && this.powers.getConfigurationSection("powers") != null) {
            return this.match(new ArrayList<String>(this.powers.getConfigurationSection("powers").getKeys(false)), stringArray[2]);
        }
        return List.of();
    }

    private List<String> match(List<String> list, String string) {
        return list.stream().filter(string2 -> string2.toLowerCase(Locale.ROOT).startsWith(string.toLowerCase(Locale.ROOT))).toList();
    }

    Location modeDestination(Location location) {
        if (location == null) {
            return null;
        }
        for (Arena arena : this.arenas.values()) {
            if (!arena.world.equalsIgnoreCase(location.getWorld().getName()) || arena.spawn == null) continue;
            return arena.spawn.clone();
        }
        return location;
    }

    void close() {
        if (this.ticker != null) {
            this.ticker.cancel();
        }
        for (Arena arena : this.arenas.values()) {
            if (arena.restoreTask != null) {
                arena.restoreTask.cancel();
            }
            this.saveArenas();
        }
    }

    private static final class Arena {
        String id;
        String world;
        int minX;
        int minY;
        int minZ;
        int maxX;
        int maxY;
        int maxZ;
        Location spawn;
        int intervalSeconds = 600;
        long nextReset;
        boolean paused;
        boolean resetting;
        final LinkedHashMap<String, String> changed = new LinkedHashMap();
        final ArrayDeque<String> restoreQueue = new ArrayDeque();
        BukkitTask restoreTask;

        Arena(String string) {
            this.id = string;
        }

        boolean contains(Location location) {
            return location != null && location.getWorld() != null && location.getWorld().getName().equalsIgnoreCase(this.world) && location.getBlockX() >= this.minX && location.getBlockX() <= this.maxX && location.getBlockY() >= this.minY && location.getBlockY() <= this.maxY && location.getBlockZ() >= this.minZ && location.getBlockZ() <= this.maxZ;
        }

        boolean contains(Block block) {
            return this.contains(block.getLocation());
        }
    }
}

