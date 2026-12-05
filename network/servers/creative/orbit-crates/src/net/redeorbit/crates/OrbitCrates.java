/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.minimessage.MiniMessage
 *  org.bukkit.Bukkit
 *  org.bukkit.Location
 *  org.bukkit.Material
 *  org.bukkit.NamespacedKey
 *  org.bukkit.Particle
 *  org.bukkit.Registry
 *  org.bukkit.Sound
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.PluginCommand
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.enchantments.Enchantment
 *  org.bukkit.entity.Display$Billboard
 *  org.bukkit.entity.Entity
 *  org.bukkit.entity.EntityType
 *  org.bukkit.entity.ItemDisplay
 *  org.bukkit.entity.ItemDisplay$ItemDisplayTransform
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.entity.EntityDeathEvent
 *  org.bukkit.event.entity.PlayerDeathEvent
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.event.player.PlayerInteractEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.event.player.PlayerTeleportEvent
 *  org.bukkit.inventory.EquipmentSlot
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.inventory.meta.components.EquippableComponent
 *  org.bukkit.persistence.PersistentDataContainer
 *  org.bukkit.persistence.PersistentDataType
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.scheduler.BukkitTask
 *  org.bukkit.util.Transformation
 *  org.joml.Quaternionf
 *  org.joml.Vector3f
 */
package net.redeorbit.crates;

import net.redeorbit.admin.EthersService;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class OrbitCrates
extends JavaPlugin
implements Listener,
CommandExecutor,
TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final Map<String, Crate> crates = new LinkedHashMap<String, Crate>();
    private final Map<UUID, String> pendingSeason = new HashMap<UUID, String>();
    private NamespacedKey keyType;
    private NamespacedKey cosmeticId;
    private Object customMenus;
    private Object economy;
    private EthersService ethers;
    private Object smpPlugin;
    private Class<?> menusType;
    private final Map<UUID, Opening> openings = new HashMap<UUID, Opening>();
    private final Map<UUID, String> adminInputContext = new HashMap<UUID, String>();
    private YamlConfiguration collectionData;
    private YamlConfiguration pendingData;
    private File collectionFile;
    private File pendingFile;
    private NamespacedKey transactionKey;
    private NamespacedKey transactionIndex;
    private NamespacedKey cosmeticDisplayMarker;
    private final Map<UUID, Map<String, UUID>> cosmeticDisplays = new HashMap<UUID, Map<String, UUID>>();
    private final Map<String, Long> gadgetCooldowns = new HashMap<String, Long>();
    private final Map<UUID, Location> trailLocations = new HashMap<UUID, Location>();
    private BukkitTask cosmeticTask;

    public void onEnable() {
        this.saveDefaultConfig();
        this.keyType = new NamespacedKey((Plugin)this, "crate_key");
        this.cosmeticId = new NamespacedKey((Plugin)this, "cosmetic_id");
        this.transactionKey = new NamespacedKey((Plugin)this, "crate_tx");
        this.transactionIndex = new NamespacedKey((Plugin)this, "crate_tx_index");
        this.cosmeticDisplayMarker = new NamespacedKey((Plugin)this, "cosmetic_display");
        Objects.requireNonNull(this.getCommand("caixas")).setExecutor((CommandExecutor)this);
        this.getCommand("caixas").setTabCompleter((TabCompleter)this);
        if (this.getCommand("cosmeticos") != null) {
            this.getCommand("cosmeticos").setExecutor((CommandExecutor)this);
            this.getCommand("cosmeticos").setTabCompleter((TabCompleter)this);
        }
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)this);
        this.reloadConfig();
        this.ensureUniversalDefaults();
        this.loadPersistentData();
        this.migrateLegacySeasonCollection();
        this.loadCrates();
        this.hookMenus();
        this.hookEconomy();
        this.hookKitCommand();
        Bukkit.getScheduler().runTaskTimer((Plugin)this, this::syncStoreVisibility, 20L, 20L);
        this.cosmeticTask = Bukkit.getScheduler().runTaskTimer((Plugin)this, this::tickCosmetics, 5L, 5L);
        Bukkit.getScheduler().runTask((Plugin)this, this::syncAllCosmetics);
        this.getLogger().info("OrbitCrates carregado: " + this.crates.size() + " caixas; compras usam Lumens via EconomyService do OrbitSMP.");
    }

    public void onDisable() {
        if (this.cosmeticTask != null) {
            this.cosmeticTask.cancel();
        }
        for (UUID object : new ArrayList<UUID>(this.cosmeticDisplays.keySet())) {
            this.removeCosmeticDisplays(object);
        }
        for (Opening opening : this.openings.values()) {
            if (opening.task == null) continue;
            opening.task.cancel();
        }
        if (this.pendingData != null && this.pendingFile != null) {
            this.savePending();
        }
    }

    private void ensureUniversalDefaults() {
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("crates");
        if (configurationSection == null) {
            return;
        }
        boolean bl = false;
        for (String string : configurationSection.getKeys(false)) {
            String string2 = "crates." + string;
            String string3 = string2 + ".collection";
            String string4 = string.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._/-]", "_");
            Object object = string.equalsIgnoreCase("sazonal") ? "orbit:christmas_2026" : "orbit:permanent/" + string4;
            bl |= this.setDefault(string3 + ".id", object);
            if (this.getConfig().getBoolean(string3 + ".prevent-duplicates", false)) {
                this.getConfig().set(string3 + ".prevent-duplicates", (Object)false);
                bl = true;
            }
            bl |= this.setDefault(string3 + ".prevent-duplicates", false);
            bl |= this.setDefault(string3 + ".duplicate-weight-multiplier", 0.15);
            bl |= this.setDefault(string2 + ".status", "ACTIVE");
            bl |= this.setDefault(string2 + ".theme", "orbit");
            bl |= this.setDefault(string2 + ".roulette.enabled", true);
            bl |= this.setDefault(string2 + ".roulette.duration-ticks", 120);
            bl |= this.setDefault(string2 + ".season.timezone", "America/Sao_Paulo");
            bl |= this.setDefault(string2 + ".season.start", "");
            bl |= this.setDefault(string2 + ".season.end", "");
        }
        bl |= this.setDefault("seasonal-crates.enabled", true);
        bl |= this.setDefault("seasonal-crates.defaults.opening-animation", "ORBIT_ROULETTE");
        if (bl |= this.setDefault("seasonal-crates.defaults.show-collection-progress", true)) {
            this.saveConfig();
        }
    }

    private boolean setDefault(String string, Object object) {
        if (this.getConfig().contains(string)) {
            return false;
        }
        this.getConfig().set(string, object);
        return true;
    }

    private void migrateLegacySeasonCollection() {
        String string = this.getConfig().getString("crates.sazonal.collection.id", "orbit:christmas_2026");
        if (!string.equalsIgnoreCase("orbit:christmas_2026")) {
            return;
        }
        boolean bl = false;
        for (String string2 : this.collectionData.getKeys(false)) {
            ConfigurationSection configurationSection = this.collectionData.getConfigurationSection(string2 + ".orbit:permanent/sazonal");
            if (configurationSection == null) continue;
            for (String string3 : configurationSection.getKeys(false)) {
                if (!configurationSection.getBoolean(string3)) continue;
                this.collectionData.set(string2 + ".orbit:christmas_2026." + string3, (Object)true);
                bl = true;
            }
        }
        if (bl) {
            this.saveYamlAtomic(this.collectionData, this.collectionFile);
        }
    }

    private void loadPersistentData() {
        this.collectionFile = new File(this.getDataFolder(), "collections.yml");
        this.pendingFile = new File(this.getDataFolder(), "pending.yml");
        if (!this.getDataFolder().exists()) {
            this.getDataFolder().mkdirs();
        }
        this.collectionData = YamlConfiguration.loadConfiguration((File)this.collectionFile);
        this.pendingData = YamlConfiguration.loadConfiguration((File)this.pendingFile);
        for (String string : this.pendingData.getKeys(false)) {
            try {
                UUID uUID = UUID.fromString(string);
                String string2 = this.pendingData.getString(string + ".crate", "");
                String string3 = this.pendingData.getString(string + ".reward", "");
                String string4 = this.pendingData.getString(string + ".transaction", "");
                String string5 = this.pendingData.getString(string + ".stage", "PREPARED");
                if (string2.isBlank() || string3.isBlank() || string4.isBlank()) continue;
                this.openings.put(uUID, new Opening(uUID, string2, string3, string4, string5));
            }
            catch (IllegalArgumentException illegalArgumentException) {}
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     * Loose catch block
     */
    private boolean saveYamlAtomic(YamlConfiguration yamlConfiguration, File file) {
        boolean bl;
        Path path;
        try {
        block13: {
            path = null;
            path = Files.createTempFile(file.toPath().getParent(), file.getName(), ".tmp", new FileAttribute[0]);
            yamlConfiguration.save(path.toFile());
            try {
                Files.move(path, file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (IOException iOException) {
                Files.move(path, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            bl = true;
            if (path == null) break block13;
            try {
                Files.deleteIfExists(path);
            }
            catch (IOException iOException) {
                // empty catch block
            }
        }
        return bl;
        }
        catch (IOException iOException) {
            boolean bl2;
            block14: {
                try {
                    this.getLogger().severe("Falha persistindo " + file.getName() + ": " + iOException.getMessage());
                    bl2 = false;
                    if (path == null) break block14;
                }
                catch (Throwable throwable) {
                    if (path != null) {
                        try {
                            Files.deleteIfExists(path);
                        }
                        catch (IOException iOException2) {
                            // empty catch block
                        }
                    }
                    throw throwable;
                }
                try {
                    Files.deleteIfExists(path);
                }
                catch (IOException iOException3) {
                    // empty catch block
                }
            }
            return bl2;
        }
    }

    private boolean savePending() {
        for (String object : this.pendingData.getKeys(false)) {
            this.pendingData.set(object, null);
        }
        for (Opening opening : this.openings.values()) {
            String string = opening.player.toString();
            this.pendingData.set(string + ".crate", (Object)opening.crate);
            this.pendingData.set(string + ".reward", (Object)opening.reward);
            this.pendingData.set(string + ".transaction", (Object)opening.transaction);
            this.pendingData.set(string + ".stage", (Object)opening.stage);
        }
        return this.saveYamlAtomic(this.pendingData, this.pendingFile);
    }

    private void hookKitCommand() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("OrbitSMP");
        if (!(plugin instanceof JavaPlugin)) {
            return;
        }
        JavaPlugin javaPlugin = (JavaPlugin)plugin;
        PluginCommand pluginCommand = javaPlugin.getCommand("kit");
        if (pluginCommand == null) {
            return;
        }
        CommandExecutor commandExecutor = pluginCommand.getExecutor();
        pluginCommand.setExecutor((commandSender, command, string, stringArray) -> {
            if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("sazonal")) {
                if (!(commandSender instanceof Player)) {
                    commandSender.sendMessage("Use este comando dentro do jogo.");
                    return true;
                }
                Player player = (Player)commandSender;
                if (!player.hasPermission("orbitcrates.kit")) {
                    this.tell((CommandSender)player, "<red>Sem permiss\u00e3o para acessar kits sazonais.");
                    return true;
                }
                if (!stringArray[1].matches("[A-Za-z0-9_-]{1,24}") || !stringArray[2].matches("[0-9]{4}")) {
                    this.tell((CommandSender)player, "<red>Use /kit sazonal <tema> <ano>.");
                    return true;
                }
                this.showSeasonalKit(player, "sazonal/" + stringArray[1] + "/" + stringArray[2]);
                return true;
            }
            return commandExecutor != null && commandExecutor.onCommand(commandSender, command, string, stringArray);
        });
    }

    private void hookMenus() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
        try {
            this.menusType = Class.forName("net.redeorbit.custommenus.api.CustomMenusAPI", true, plugin.getClass().getClassLoader());
            this.customMenus = Bukkit.getServicesManager().load(this.menusType);
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            this.getLogger().warning("CustomMenus API indispon\u00edvel: " + reflectiveOperationException.getMessage());
            return;
        }
        if (this.customMenus == null) {
            return;
        }
        this.registerAction("orbit.crates.open", (player, string) -> {
            this.openCrateWithKey(player, string);
            return true;
        });
        this.registerAction("orbit.crates.buy", (player, string) -> {
            this.buyKey(player, string);
            return true;
        });
        this.registerAction("orbit.crates.store", (player, string) -> {
            if (string.equalsIgnoreCase("back")) {
                this.open(player, "smp_orbit_crates_store");
            } else {
                this.openCrate(player, string);
            }
            return true;
        });
        this.registerAction("orbit.crates.kit", (player, string) -> {
            this.showSeasonalKit(player, string);
            return true;
        });
        this.registerAction("orbit.crates.reward", (player, string) -> true);
        this.registerAction("orbit.crates.catalog.page", (player, string) -> {
            String[] stringArray = string.split("/", 2);
            if (stringArray.length == 2) {
                this.openCrateCatalog(player, stringArray[0], this.parsePage(stringArray[1]));
            }
            return true;
        });
        this.registerAction("orbit.crates.cosmetics.category", (player, string) -> {
            this.openCosmeticCategory(player, string);
            return true;
        });
        this.registerAction("orbit.crates.cosmetics.toggle", (player, string) -> {
            this.toggleCosmetic(player, string);
            return true;
        });
        this.registerAction("orbit.crates.cosmetics.back", (player, string) -> {
            this.openCosmetics(player);
            return true;
        });
        this.registerRenderer("orbit.crates.cosmetics.toggle", (player, string) -> {
            Reward reward = this.cosmetic(string);
            if (reward == null) {
                return null;
            }
            ItemStack itemStack = reward.item();
            ItemMeta itemMeta = itemStack.getItemMeta();
            itemMeta.lore(null);
            itemStack.setItemMeta(itemMeta);
            return itemStack;
        });
        this.registerAction("orbit.crates.roulette.tile", (player, string) -> true);
        this.registerAction("orbit.crates.admin.open", (player, string) -> {
            this.openAdminCrate(player, string);
            return true;
        });
        this.registerAction("orbit.crates.admin.status", (player, string) -> {
            this.toggleCrateStatus(player, string);
            return true;
        });
        this.registerAction("orbit.crates.admin.clone", (player, string) -> {
            this.requestInput(player, "Digite o novo ID da c\u00f3pia (letras, n\u00fameros, _ ou -):", "orbit.crates.admin.clone-input", string);
            return true;
        });
        this.registerAction("orbit.crates.admin.clone-input", (player, string) -> {
            this.cloneCrate(player, string);
            return true;
        });
        this.registerAction("orbit.crates.admin.create", (player, string) -> {
            this.requestInput(player, "Digite id;nome;material_da_caixa;material_da_chave. A nova caixa ficar\u00e1 em RASCUNHO e sem pr\u00eamios.", "orbit.crates.admin.create-input", "");
            return true;
        });
        this.registerAction("orbit.crates.admin.create-input", (player, string) -> {
            this.createDraft(player, string);
            return true;
        });
        this.registerAction("orbit.crates.admin.archive", (player, string) -> {
            this.setCrateStatus(player, string, "ARCHIVED");
            return true;
        });
        this.registerAction("orbit.crates.admin.export", (player, string) -> {
            this.exportCrate(player, string);
            return true;
        });
        this.registerAction("orbit.crates.admin.import", (player, string) -> {
            this.requestInput(player, "Digite o nome do arquivo exportado (ex.: halloween.yml):", "orbit.crates.admin.import-input", "");
            return true;
        });
        this.registerAction("orbit.crates.admin.import-input", (player, string) -> {
            this.importCrate(player, string);
            return true;
        });
        this.registerRenderer("orbit.crates.key", (player, string) -> this.keyItem(string));
        this.registerRenderer("orbit.crates.reward", (player, string) -> {
            String[] stringArray = string.split("/", 2);
            Reward reward = stringArray.length == 2 ? this.reward(stringArray[0], stringArray[1]) : null;
            return reward == null ? new ItemStack(Material.BARRIER) : reward.item();
        });
        this.registerRenderer("orbit.crates.roulette.tile", (player, string) -> this.rouletteTile(player, string));
        this.registerClickHandler("smp_orbit_crate_roulette", (player, inventoryClickEvent) -> true);
        this.provisionMenus();
        this.provisionRouletteMenu();
        this.provisionAdminMenus();
        this.provisionCosmeticMenus();
    }

    private void provisionAdminMenus() {
        if (this.customMenus == null) {
            return;
        }
        if (!this.has("smp_orbit_crates_admin") && this.create("smp_orbit_crates_admin", "<gradient:#6b00b5:#d580ea><bold>Administra\u00e7\u00e3o de Caixas</bold></gradient>", 6)) {
            this.action("smp_orbit_crates_admin", 49, "left", "CUSTOM", "orbit.crates.admin.create|");
            this.set("smp_orbit_crates_admin", 49, "WRITABLE_BOOK", 1, "<green>Nova caixa (rascunho)", List.of("<gray>Cria uma defini\u00e7\u00e3o sem pr\u00eamios.", "<gray>Ela n\u00e3o aparece na loja at\u00e9 ser configurada."));
            this.set("smp_orbit_crates_admin", 47, "CHEST_MINECART", 1, "<aqua>Importar defini\u00e7\u00e3o", List.of("<gray>Importa arquivo da pasta exports/.", "<gray>N\u00e3o substitui caixas existentes."));
            this.action("smp_orbit_crates_admin", 47, "left", "CUSTOM", "orbit.crates.admin.import|");
        }
        if (this.has("smp_orbit_crates_admin")) {
            int n = 10;
            for (Crate crate : this.crates.values()) {
                if (n > 43) break;
                this.set("smp_orbit_crates_admin", n, crate.icon.name(), 1, crate.display, List.of("<gray>ID: <white>" + crate.id, "<gray>Status: <white>" + this.status(crate.id), "<yellow>Clique para gerenciar."));
                this.action("smp_orbit_crates_admin", n, "left", "CUSTOM", "orbit.crates.admin.open|" + crate.id);
                ++n;
            }
        }
        for (Crate crate : this.crates.values()) {
            String string = this.adminMenuId(crate.id);
            if (!this.has(string) && !this.create(string, "<dark_purple>Caixa: " + crate.id, 3)) continue;
            this.set(string, 11, crate.icon.name(), 1, crate.display, List.of("<gray>ID: <white>" + crate.id, "<gray>Cole\u00e7\u00e3o: <white>" + this.collectionId(crate)));
            this.set(string, 13, "COMPARATOR", 1, "<yellow>Status: " + this.status(crate.id), List.of("<gray>Clique para alternar entre RASCUNHO e ATIVA.", "<gray>Ativar exige ao menos um pr\u00eamio v\u00e1lido."));
            this.action(string, 13, "left", "CUSTOM", "orbit.crates.admin.status|" + crate.id);
            this.set(string, 15, "WRITABLE_BOOK", 1, "<aqua>Clonar defini\u00e7\u00e3o", List.of("<gray>Cria c\u00f3pia independente em rascunho."));
            this.action(string, 15, "left", "CUSTOM", "orbit.crates.admin.clone|" + crate.id);
            this.set(string, 22, "BARRIER", 1, "<red>Arquivar", List.of("<gray>Remove caixa da abertura p\u00fablica."));
            this.action(string, 22, "left", "CUSTOM", "orbit.crates.admin.archive|" + crate.id);
            this.set(string, 24, "PAPER", 1, "<aqua>Exportar defini\u00e7\u00e3o", List.of("<gray>Salva uma c\u00f3pia YAML em exports/.", "<gray>Arquivo existente n\u00e3o ser\u00e1 sobrescrito."));
            this.action(string, 24, "left", "CUSTOM", "orbit.crates.admin.export|" + crate.id);
            this.set(string, 26, "ARROW", 1, "<yellow>Voltar", List.of());
            this.action(string, 26, "left", "PLAYER_COMMAND", "caixas admin");
        }
    }

    private String adminMenuId(String string) {
        return "smp_orbit_crates_admin_" + string;
    }

    private String status(String string) {
        return this.getConfig().getString("crates." + string + ".status", "ACTIVE").toUpperCase(Locale.ROOT);
    }

    private void openAdminCrate(Player player, String string) {
        if (!player.hasPermission("orbitcrates.admin")) {
            this.tell((CommandSender)player, "<red>Sem permiss\u00e3o para administrar caixas.");
            return;
        }
        if (!this.crates.containsKey(string) || !this.open(player, this.adminMenuId(string))) {
            this.tell((CommandSender)player, "<red>Menu administrativo da caixa indispon\u00edvel.");
        }
    }

    private void toggleCrateStatus(Player player, String string) {
        String string2;
        String string3;
        if (!player.hasPermission("orbitcrates.admin")) {
            return;
        }
        if (!this.crates.containsKey(string)) {
            this.tell((CommandSender)player, "<red>Caixa n\u00e3o encontrada.");
            return;
        }
        String string4 = string3 = this.status(string).equals("ACTIVE") ? "DRAFT" : "ACTIVE";
        if (string3.equals("ACTIVE") && (string2 = this.validateCrateForActivation(string)) != null) {
            this.tell((CommandSender)player, "<red>N\u00e3o \u00e9 poss\u00edvel publicar: " + string2 + ".");
            return;
        }
        this.getConfig().set("crates." + string + ".status", (Object)string3);
        this.saveConfig();
        this.tell((CommandSender)player, "<green>Status de " + string + ": " + string3 + ".");
        this.provisionAdminMenus();
        this.syncStoreVisibility();
        this.open(player, this.adminMenuId(string));
    }

    private String validateCrateForActivation(String string) {
        String string2;
        String string3 = "crates." + string;
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection(string3);
        if (configurationSection == null) {
            return "defini\u00e7\u00e3o n\u00e3o encontrada";
        }
        if (configurationSection.getString("display", "").isBlank()) {
            return "nome de exibi\u00e7\u00e3o vazio";
        }
        if (Material.matchMaterial((String)configurationSection.getString("icon", "")) == null || !Material.matchMaterial((String)configurationSection.getString("icon", "")).isItem()) {
            return "\u00edcone inv\u00e1lido";
        }
        Material material = Material.matchMaterial((String)configurationSection.getString("key.material", ""));
        if (material == null || !material.isItem()) {
            return "material da chave inv\u00e1lido";
        }
        if (configurationSection.getString("collection.id", "").isBlank()) {
            return "ID da cole\u00e7\u00e3o vazio";
        }
        try {
            ZoneId.of(configurationSection.getString("season.timezone", "America/Sao_Paulo"));
        }
        catch (RuntimeException runtimeException) {
            return "fuso hor\u00e1rio inv\u00e1lido";
        }
        try {
            string2 = configurationSection.getString("season.start", "");
            String string4 = configurationSection.getString("season.end", "");
            if (!string2.isBlank()) {
                Instant.parse(string2);
            }
            if (!string4.isBlank()) {
                Instant.parse(string4);
            }
        }
        catch (RuntimeException runtimeException) {
            return "data de temporada inv\u00e1lida (use ISO-8601)";
        }
        string2 = configurationSection.getConfigurationSection("rewards");
        if (string2 == null || string2.getKeys(false).isEmpty()) {
            return "cat\u00e1logo vazio";
        }
        for (String string5 : string2.getKeys(false)) {
            ConfigurationSection configurationSection2 = string2.getConfigurationSection(string5);
            if (configurationSection2 == null || !Double.isFinite(configurationSection2.getDouble("weight", 0.0)) || configurationSection2.getDouble("weight", 0.0) <= 0.0) {
                return "peso inv\u00e1lido em " + string5;
            }
            ConfigurationSection configurationSection3 = configurationSection2.getConfigurationSection("items");
            if (configurationSection3 == null) {
                if (this.isValidConfiguredItem(configurationSection2)) continue;
                return "item inv\u00e1lido em " + string5;
            }
            if (configurationSection3.getKeys(false).isEmpty()) {
                return "conjunto vazio em " + string5;
            }
            for (String string6 : configurationSection3.getKeys(false)) {
                ConfigurationSection configurationSection4 = configurationSection3.getConfigurationSection(string6);
                if (configurationSection4 != null && this.isValidConfiguredItem(configurationSection4)) continue;
                return "item inv\u00e1lido em " + string5 + "/" + string6;
            }
        }
        return null;
    }

    private boolean isValidConfiguredItem(ConfigurationSection configurationSection) {
        Material material = Material.matchMaterial((String)configurationSection.getString("material", ""));
        int n = configurationSection.getInt("amount", 0);
        return material != null && material.isItem() && n > 0 && n <= material.getMaxStackSize();
    }

    private void setCrateStatus(Player player, String string, String string2) {
        if (!player.hasPermission("orbitcrates.admin")) {
            return;
        }
        if (!this.getConfig().isConfigurationSection("crates." + string)) {
            this.tell((CommandSender)player, "<red>Caixa n\u00e3o encontrada.");
            return;
        }
        this.getConfig().set("crates." + string + ".status", (Object)string2);
        this.saveConfig();
        this.provisionAdminMenus();
        this.syncStoreVisibility();
        this.tell((CommandSender)player, "<yellow>Caixa " + string + " arquivada.");
        this.open(player, "smp_orbit_crates_admin");
    }

    private void requestInput(Player player, String string, String string2, String string3) {
        if (!player.hasPermission("orbitcrates.admin")) {
            this.tell((CommandSender)player, "<red>Sem permiss\u00e3o para administrar caixas.");
            return;
        }
        try {
            this.adminInputContext.put(player.getUniqueId(), string3);
            this.menusType.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(this.customMenus, player, string, string2);
        }
        catch (Exception exception) {
            this.adminInputContext.remove(player.getUniqueId());
            this.tell((CommandSender)player, "<red>Entrada pelo chat indispon\u00edvel; use a configura\u00e7\u00e3o YAML.");
        }
    }

    private void cloneCrate(Player player, String string) {
        if (!player.hasPermission("orbitcrates.admin")) {
            return;
        }
        String string2 = this.adminInputContext.remove(player.getUniqueId());
        String string3 = string.trim().toLowerCase(Locale.ROOT);
        if (string2 == null || !string3.matches("[a-z0-9_-]{1,32}")) {
            this.tell((CommandSender)player, "<red>Use um ID novo com letras min\u00fasculas, n\u00fameros, _ ou -.");
            return;
        }
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("crates." + string2);
        if (configurationSection == null || this.getConfig().isConfigurationSection("crates." + string3)) {
            this.tell((CommandSender)player, "<red>Origem inv\u00e1lida ou ID j\u00e1 utilizado.");
            return;
        }
        this.copyConfigSection(configurationSection, "crates." + string3);
        this.getConfig().set("crates." + string3 + ".status", (Object)"DRAFT");
        this.getConfig().set("crates." + string3 + ".collection.id", (Object)("orbit:collection/" + string3));
        this.getConfig().set("crates." + string3 + ".key.item-model", (Object)"");
        this.getConfig().set("crates." + string3 + ".season.start", (Object)"");
        this.getConfig().set("crates." + string3 + ".season.end", (Object)"");
        this.saveConfig();
        this.loadCrates();
        this.provisionMenus();
        this.provisionAdminMenus();
        this.tell((CommandSender)player, "<green>Defini\u00e7\u00e3o clonada como " + string3 + " em RASCUNHO. Hist\u00f3rico e cole\u00e7\u00e3o ficaram separados.");
        this.open(player, "smp_orbit_crates_admin");
    }

    private void createDraft(Player player, String string) {
        if (!player.hasPermission("orbitcrates.admin")) {
            return;
        }
        String[] stringArray = string.split(";", 4);
        if (stringArray.length != 4 || !stringArray[0].matches("[a-z0-9_-]{1,32}") || this.getConfig().isConfigurationSection("crates." + stringArray[0])) {
            this.tell((CommandSender)player, "<red>Formato inv\u00e1lido ou ID j\u00e1 existe. Use id;nome;material_caixa;material_chave.");
            return;
        }
        Material material = Material.matchMaterial((String)stringArray[2].trim());
        Material material2 = Material.matchMaterial((String)stringArray[3].trim());
        if (material == null || !material.isItem() || material2 == null || !material2.isItem()) {
            this.tell((CommandSender)player, "<red>Material inv\u00e1lido.");
            return;
        }
        String string2 = "crates." + stringArray[0];
        this.getConfig().set(string2 + ".display", (Object)stringArray[1].trim());
        this.getConfig().set(string2 + ".icon", (Object)material.name());
        this.getConfig().set(string2 + ".key.display", (Object)("<gold>Chave " + stringArray[1].trim()));
        this.getConfig().set(string2 + ".key.material", (Object)material2.name());
        this.getConfig().set(string2 + ".key.lore", List.of("<gray>Chave da caixa " + stringArray[0] + "."));
        this.getConfig().set(string2 + ".purchase.enabled", (Object)false);
        this.getConfig().set(string2 + ".purchase.currency", (Object)"ETHER");
        this.getConfig().set(string2 + ".purchase.price", (Object)0);
        this.getConfig().set(string2 + ".status", (Object)"DRAFT");
        this.getConfig().set(string2 + ".collection.id", (Object)("orbit:collection/" + stringArray[0]));
        this.getConfig().set(string2 + ".collection.prevent-duplicates", (Object)false);
        this.getConfig().set(string2 + ".collection.duplicate-weight-multiplier", (Object)0.15);
        this.getConfig().set(string2 + ".rewards", Map.of());
        this.saveConfig();
        this.ensureUniversalDefaults();
        this.loadCrates();
        this.provisionMenus();
        this.provisionAdminMenus();
        this.tell((CommandSender)player, "<green>Caixa criada em RASCUNHO. Configure recompensas e valide antes de ativar.");
        this.open(player, "smp_orbit_crates_admin");
    }

    private void copyConfigSection(ConfigurationSection configurationSection, String string) {
        for (String string2 : configurationSection.getKeys(false)) {
            Object object = configurationSection.get(string2);
            if (object instanceof ConfigurationSection) {
                ConfigurationSection configurationSection2 = (ConfigurationSection)object;
                this.copyConfigSection(configurationSection2, string + "." + string2);
                continue;
            }
            this.getConfig().set(string + "." + string2, object);
        }
    }

    private void exportCrate(Player player, String string) {
        if (!player.hasPermission("orbitcrates.admin")) {
            return;
        }
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("crates." + string);
        if (configurationSection == null || !string.matches("[a-z0-9_-]{1,32}")) {
            this.tell((CommandSender)player, "<red>Caixa ou ID inv\u00e1lido.");
            return;
        }
        File file = new File(this.getDataFolder(), "exports");
        if (!file.exists() && !file.mkdirs()) {
            this.tell((CommandSender)player, "<red>N\u00e3o foi poss\u00edvel criar exports/.");
            return;
        }
        File file2 = new File(file, string + ".yml");
        if (file2.exists()) {
            this.tell((CommandSender)player, "<yellow>Arquivo j\u00e1 existe; n\u00e3o foi sobrescrito: exports/" + string + ".yml");
            return;
        }
        YamlConfiguration yamlConfiguration = new YamlConfiguration();
        yamlConfiguration.set("format-version", (Object)1);
        yamlConfiguration.set("id", (Object)string);
        this.copySectionTo(configurationSection, "crate", (ConfigurationSection)yamlConfiguration);
        try {
            yamlConfiguration.save(file2);
            this.tell((CommandSender)player, "<green>Defini\u00e7\u00e3o exportada: exports/" + string + ".yml");
        }
        catch (IOException iOException) {
            this.tell((CommandSender)player, "<red>Falha ao exportar defini\u00e7\u00e3o.");
            this.getLogger().warning("Falha exportando " + string + ": " + iOException.getMessage());
        }
    }

    private void importCrate(Player player, String string) {
        if (!player.hasPermission("orbitcrates.admin")) {
            return;
        }
        String string2 = string.trim().toLowerCase(Locale.ROOT);
        if (!string2.matches("[a-z0-9_-]{1,32}\\.yml")) {
            this.tell((CommandSender)player, "<red>Use somente o nome .yml dentro de exports/.");
            return;
        }
        File file = new File(new File(this.getDataFolder(), "exports"), string2);
        if (!file.isFile()) {
            this.tell((CommandSender)player, "<red>Arquivo n\u00e3o encontrado em exports/.");
            return;
        }
        YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)file);
        String string3 = yamlConfiguration.getString("id", "").toLowerCase(Locale.ROOT);
        ConfigurationSection configurationSection = yamlConfiguration.getConfigurationSection("crate");
        if (yamlConfiguration.getInt("format-version", 0) != 1 || !string3.matches("[a-z0-9_-]{1,32}") || configurationSection == null || this.getConfig().isConfigurationSection("crates." + string3)) {
            this.tell((CommandSender)player, "<red>Defini\u00e7\u00e3o inv\u00e1lida, incompat\u00edvel ou com ID j\u00e1 usado. Nada foi alterado.");
            return;
        }
        String string4 = this.validateImportedCrate(configurationSection);
        if (string4 != null) {
            this.tell((CommandSender)player, "<red>Defini\u00e7\u00e3o inv\u00e1lida: " + string4 + ". Nada foi importado.");
            return;
        }
        this.copySectionTo(configurationSection, "crates." + string3, (ConfigurationSection)this.getConfig());
        this.getConfig().set("crates." + string3 + ".status", (Object)"DRAFT");
        this.getConfig().set("crates." + string3 + ".collection.id", (Object)("orbit:collection/" + string3));
        this.saveConfig();
        this.ensureUniversalDefaults();
        this.loadCrates();
        this.provisionMenus();
        this.provisionAdminMenus();
        this.tell((CommandSender)player, "<green>Defini\u00e7\u00e3o importada em RASCUNHO. Revise assets, pr\u00eamios e janela antes de publicar.");
        this.open(player, "smp_orbit_crates_admin");
    }

    private String validateImportedCrate(ConfigurationSection configurationSection) {
        Material material = Material.matchMaterial((String)configurationSection.getString("icon", ""));
        Material material2 = Material.matchMaterial((String)configurationSection.getString("key.material", ""));
        if (material == null || !material.isItem() || material2 == null || !material2.isItem()) {
            return "material da caixa ou chave";
        }
        ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection("rewards");
        if (configurationSection2 == null || configurationSection2.getKeys(false).isEmpty()) {
            return "cat\u00e1logo vazio";
        }
        for (String string : configurationSection2.getKeys(false)) {
            ConfigurationSection configurationSection3 = configurationSection2.getConfigurationSection(string);
            if (configurationSection3 == null || configurationSection3.getDouble("weight", 0.0) <= 0.0) {
                return "peso inv\u00e1lido em " + string;
            }
            ConfigurationSection configurationSection4 = configurationSection3.getConfigurationSection("items");
            if (configurationSection4 == null) {
                Material material3 = Material.matchMaterial((String)configurationSection3.getString("material", ""));
                if (material3 != null && material3.isItem() && configurationSection3.getInt("amount", 0) >= 1 && configurationSection3.getInt("amount", 0) <= material3.getMaxStackSize()) continue;
                return "item inv\u00e1lido em " + string;
            }
            for (String string2 : configurationSection4.getKeys(false)) {
                Material material4;
                ConfigurationSection configurationSection5 = configurationSection4.getConfigurationSection(string2);
                Material material5 = material4 = configurationSection5 == null ? null : Material.matchMaterial((String)configurationSection5.getString("material", ""));
                if (material4 != null && material4.isItem() && configurationSection5.getInt("amount", 0) >= 1 && configurationSection5.getInt("amount", 0) <= material4.getMaxStackSize()) continue;
                return "conjunto inv\u00e1lido em " + string;
            }
        }
        return null;
    }

    private void copySectionTo(ConfigurationSection configurationSection, String string, ConfigurationSection configurationSection2) {
        for (String string2 : configurationSection.getKeys(false)) {
            Object object = configurationSection.get(string2);
            if (object instanceof ConfigurationSection) {
                ConfigurationSection configurationSection3 = (ConfigurationSection)object;
                this.copySectionTo(configurationSection3, string + "." + string2, configurationSection2);
                continue;
            }
            configurationSection2.set(string + "." + string2, object);
        }
    }

    private void provisionRouletteMenu() {
        String string = "smp_orbit_crate_roulette";
        if (!this.has(string) && !this.create(string, "<dark_purple><bold>Caixa Orbit</bold></dark_purple>", 3)) {
            return;
        }
        for (int i = 10; i <= 16; ++i) {
            this.set(string, i, "PAPER", 1, "<gray>Sorteando...", List.of());
            this.action(string, i, "left", "CUSTOM", "orbit.crates.roulette.tile|" + (i - 10));
        }
        this.set(string, 4, "GREEN_STAINED_GLASS_PANE", 1, "<green><bold>\u25bc PR\u00caMIO \u25bc</bold>", List.of("<gray>O item entre as setas ser\u00e1 seu pr\u00eamio."));
        this.set(string, 22, "GREEN_STAINED_GLASS_PANE", 1, "<green><bold>\u25b2 PR\u00caMIO \u25b2</bold>", List.of("<gray>O item entre as setas ser\u00e1 seu pr\u00eamio."));
    }

    private ItemStack rouletteTile(Player player, String string) {
        int n;
        Reward reward;
        Opening opening = this.openings.get(player.getUniqueId());
        Crate crate = opening == null ? null : this.crates.get(opening.crate);
        Reward reward2 = reward = crate == null ? null : crate.rewards.get(opening.reward);
        if (reward == null) {
            return new ItemStack(Material.AIR);
        }
        try {
            n = Integer.parseInt(string);
        }
        catch (NumberFormatException numberFormatException) {
            return new ItemStack(Material.AIR);
        }
        List<Reward> list = new ArrayList<Reward>(crate.rewards.values());
        if (list.isEmpty()) {
            list = List.of(reward);
        }
        Reward reward3 = opening.revealed && n == 3 ? reward : list.get(Math.floorMod(opening.frame + n, list.size()));
        return reward3.item();
    }

    private void provisionMenus() {
        if (this.customMenus == null) {
            return;
        }
        if (!this.has("smp_orbit_crates_store") && this.create("smp_orbit_crates_store", "<dark_purple><bold>Caixas Orbit</bold>", 3)) {
            Object object = new int[]{10, 12, 14, 16, 22};
            int n = 0;
            for (Crate crate : this.crates.values()) {
                if (n >= ((Object)object).length) break;
                Object object2 = object[n++];
                this.set("smp_orbit_crates_store", (int)object2, crate.icon.name(), 1, crate.display, List.of("<gray>Chave: <white>" + crate.keyName(), "<yellow>Clique para ver a caixa e comprar chaves."));
                this.action("smp_orbit_crates_store", (int)object2, "left", "CUSTOM", "orbit.crates.store|" + crate.id);
            }
        }
        for (Crate crate : this.crates.values()) {
            String string = "smp_orbit_crate_" + crate.id;
            if (!this.has(string) && !this.create(string, crate.display(), 3)) continue;
            this.set(string, 4, crate.icon.name(), 1, crate.display, List.of("<gray>Recompensas poss\u00edveis"));
            int n = 10;
            for (Reward reward : crate.rewards.values()) {
                if (n > 16) break;
                ArrayList<String> arrayList = new ArrayList<String>(reward.lore);
                if (!reward.rarity.isBlank()) {
                    arrayList.add("<dark_gray>Raridade: " + this.rarityColor(reward.rarity) + reward.rarity);
                }
                this.set(string, n, reward.material.name(), 1, reward.name, arrayList);
                this.action(string, n, "left", "CUSTOM", "orbit.crates.reward|" + crate.id + "/" + reward.id);
                ++n;
            }
            this.setStack(string, 22, this.keyItem(crate.id), "<green><bold>Abrir caixa</bold>", List.of("<gray>Consome uma chave " + crate.keyName() + "."), true);
            this.action(string, 22, "left", "CUSTOM", "orbit.crates.open|" + crate.id);
            if (crate.purchaseEnabled) {
                this.set(string, 18, "GOLD_INGOT", 1, "<gold>Comprar chave", List.of("<gray>Pre\u00e7o: <white>" + this.formatPrice(crate.priceCents) + " " + (crate.currency.equals("ETHER") ? "Éteres" : "Lumens")));
                this.action(string, 18, "left", "CUSTOM", "orbit.crates.buy|" + crate.id);
            }
            this.set(string, 26, "ARROW", 1, "<yellow>Voltar \u00e0s caixas", List.of());
            this.action(string, 26, "left", "CUSTOM", "orbit.crates.store|back");
            this.provisionCrateCatalog(crate);
        }
        this.syncStoreVisibility();
    }

    private void provisionCrateCatalog(Crate crate) {
        List<CatalogEntry> list = this.crateCatalogEntries(crate);
        int n = Math.max(1, (list.size() + 44) / 45);
        for (int i = 0; i < n; ++i) {
            int n2;
            String string = this.crateCatalogId(crate.id, i);
            if (!this.has(string)) {
                this.create(string, crate.display(), 6);
            }
            for (n2 = 0; n2 < 54; ++n2) {
                this.call("removeItem", new Class[]{String.class, Integer.TYPE}, string, n2);
            }
            n2 = i * 45;
            int n3 = Math.min(list.size(), n2 + 45);
            for (int j = n2; j < n3; ++j) {
                CatalogEntry catalogEntry = list.get(j);
                this.setStack(string, j - n2, catalogEntry.item(), "", List.of(), true);
                this.action(string, j - n2, "left", "CUSTOM", "orbit.crates.reward|" + crate.id + "/" + catalogEntry.rewardId());
            }
            this.set(string, 45, "ARROW", 1, "<yellow>Voltar \u00e0s caixas", List.of());
            this.action(string, 45, "left", "CUSTOM", "orbit.crates.store|back");
            this.setStack(string, 49, this.keyItem(crate.id), "<green><bold>Abrir caixa</bold>", List.of("<gray>Consome uma chave " + crate.keyName() + "."), true);
            this.action(string, 49, "left", "CUSTOM", "orbit.crates.open|" + crate.id);
            if (crate.purchaseEnabled) {
                this.set(string, 53, "GOLD_INGOT", 1, "<gold>Comprar chave", List.of("<gray>Pre\u00e7o: <white>" + this.formatPrice(crate.priceCents) + " " + (crate.currency.equals("ETHER") ? "Éteres" : "Lumens")));
                this.action(string, 53, "left", "CUSTOM", "orbit.crates.buy|" + crate.id);
            }
            if (i > 0) {
                this.set(string, 47, "ARROW", 1, "<aqua>P\u00e1gina anterior", List.of("<gray>" + i + "/" + n));
                this.action(string, 47, "left", "CUSTOM", "orbit.crates.catalog.page|" + crate.id + "/" + (i - 1));
            }
            if (i + 1 >= n) continue;
            this.set(string, 51, "ARROW", 1, "<aqua>Pr\u00f3xima p\u00e1gina", List.of("<gray>" + (i + 2) + "/" + n));
            this.action(string, 51, "left", "CUSTOM", "orbit.crates.catalog.page|" + crate.id + "/" + (i + 1));
        }
    }

    private List<CatalogEntry> crateCatalogEntries(Crate crate) {
        ArrayList<CatalogEntry> arrayList = new ArrayList<CatalogEntry>();
        String string = "crates." + crate.id + ".rewards.";
        for (Reward reward : crate.rewards.values()) {
            ConfigurationSection configurationSection;
            ConfigurationSection configurationSection2 = this.getConfig().getConfigurationSection(string + reward.id);
            ConfigurationSection configurationSection3 = configurationSection = configurationSection2 == null ? null : configurationSection2.getConfigurationSection("items");
            if (configurationSection == null || configurationSection.getKeys(false).isEmpty()) {
                arrayList.add(new CatalogEntry(reward.id, reward.item()));
                continue;
            }
            for (String string2 : configurationSection.getKeys(false)) {
                ConfigurationSection configurationSection4 = configurationSection.getConfigurationSection(string2);
                if (configurationSection4 == null) continue;
                Material material = Material.matchMaterial((String)configurationSection4.getString("material", ""));
                int n = configurationSection4.getInt("amount", 1);
                if (material == null || !material.isItem() || n < 1 || n > material.getMaxStackSize()) continue;
                ItemStack itemStack = this.configuredItem(configurationSection4, material, n);
                ItemMeta itemMeta = itemStack.getItemMeta();
                ArrayList<Component> arrayList2 = new ArrayList<Component>(itemMeta.lore() == null ? List.of() : itemMeta.lore());
                arrayList2.add(MM.deserialize((Object)("<dark_gray>Kit: <gray>" + reward.name)));
                if (!reward.rarity.isBlank()) {
                    arrayList2.add(MM.deserialize((Object)("<dark_gray>Raridade: " + this.rarityColor(reward.rarity) + reward.rarity)));
                }
                arrayList2.addAll(reward.lore.stream().map(arg_0 -> ((MiniMessage)MM).deserialize(arg_0)).toList());
                itemMeta.lore(arrayList2);
                itemStack.setItemMeta(itemMeta);
                arrayList.add(new CatalogEntry(reward.id, itemStack));
            }
        }
        return arrayList;
    }

    private List<String> rewardDisplayLore(Crate crate, Reward reward) {
        ConfigurationSection configurationSection;
        ArrayList<String> arrayList = new ArrayList<String>(reward.lore);
        if (!reward.rarity.isBlank()) {
            arrayList.add("<dark_gray>Raridade: " + this.rarityColor(reward.rarity) + reward.rarity);
        }
        if ((configurationSection = this.getConfig().getConfigurationSection("crates." + crate.id + ".rewards." + reward.id + ".items")) != null && !configurationSection.getKeys(false).isEmpty()) {
            arrayList.add("<gray>Conte\u00fado do kit:");
            for (String string : configurationSection.getKeys(false)) {
                ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection(string);
                if (configurationSection2 == null) continue;
                Material material = Material.matchMaterial((String)configurationSection2.getString("material", ""));
                int n = configurationSection2.getInt("amount", 1);
                String string2 = configurationSection2.getString("name", "");
                if (string2.isBlank()) {
                    string2 = material == null ? string : material.translationKey();
                }
                arrayList.add("<dark_gray>\u2022 <white>" + n + "x " + string2);
            }
        }
        return arrayList;
    }

    private String crateCatalogId(String string, int n) {
        return "smp_orbit_crate_" + string + "_catalog_" + (n + 1);
    }

    private int parsePage(String string) {
        try {
            return Math.max(0, Integer.parseInt(string));
        }
        catch (NumberFormatException numberFormatException) {
            return 0;
        }
    }

    private void openCrateCatalog(Player player, String string, int n) {
        Crate crate = this.crates.get(string.toLowerCase(Locale.ROOT));
        if (crate == null) {
            return;
        }
        int n2 = Math.max(0, (this.crateCatalogEntries(crate).size() - 1) / 45);
        this.open(player, this.crateCatalogId(crate.id, Math.min(n, n2)));
    }

    private void syncStoreVisibility() {
        int[] nArray = new int[]{10, 12, 14, 16, 22};
        int n = 0;
        for (Crate crate : this.crates.values()) {
            if (n >= nArray.length) break;
            this.setHidden("smp_orbit_crates_store", nArray[n++], !this.crateAvailable(crate));
        }
    }

    private void setHidden(String string, int n, boolean bl) {
        try {
            this.menusType.getMethod("setItemHidden", String.class, Integer.TYPE, Boolean.TYPE).invoke(this.customMenus, string, n, bl);
        }
        catch (Exception exception) {
            // empty catch block
        }
    }

    private void removeMenuItem(String string, int n) {
        try {
            this.menusType.getMethod("removeItem", String.class, Integer.TYPE).invoke(this.customMenus, string, n);
        }
        catch (Exception exception) {
            // empty catch block
        }
    }

    private void loadCrates() {
        this.crates.clear();
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("crates");
        if (configurationSection == null) {
            return;
        }
        for (String string : configurationSection.getKeys(false)) {
            ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection(string);
            if (configurationSection2 == null) continue;
            try {
                Material material = this.material(configurationSection2.getString("icon"), Material.CHEST);
                Material material2 = this.material(configurationSection2.getString("key.material"), Material.TRIPWIRE_HOOK);
                LinkedHashMap<String, Reward> linkedHashMap = new LinkedHashMap<String, Reward>();
                ConfigurationSection configurationSection3 = configurationSection2.getConfigurationSection("rewards");
                if (configurationSection3 != null) {
                    for (String string2 : configurationSection3.getKeys(false)) {
                        ConfigurationSection configurationSection4 = configurationSection3.getConfigurationSection(string2);
                        if (configurationSection4 == null) continue;
                        Material material3 = this.material(configurationSection4.getString("material"), Material.PAPER);
                        int n = Math.max(1, Math.min(material3.getMaxStackSize(), configurationSection4.getInt("amount", 1)));
                        double d = Math.max(0.0, configurationSection4.getDouble("weight", 1.0));
                        if (!(d > 0.0)) continue;
                        linkedHashMap.put(string2.toLowerCase(Locale.ROOT), new Reward(this, this, string2, material3, n, configurationSection4.getString("name", "<white>" + string2), configurationSection4.getStringList("lore"), configurationSection4.getString("item-model", ""), configurationSection4.getString("equipment-model", ""), configurationSection4.getString("equipment-slot", ""), configurationSection4.getString("cosmetic-id", ""), configurationSection4.getString("cosmetic-type", ""), configurationSection4.getString("cosmetic-slot", ""), configurationSection4.getString("rarity", ""), d, configurationSection4.getConfigurationSection("enchants")));
                    }
                }
                String string3 = configurationSection2.getString("status", "ACTIVE");
                if (linkedHashMap.isEmpty() && (string3.equalsIgnoreCase("ACTIVE") || string3.equalsIgnoreCase("SCHEDULED"))) {
                    this.getLogger().warning("Caixa sem recompensas ignorada: " + string);
                    continue;
                }
                String purchaseCurrency = configurationSection2.getString("purchase.currency", "ETHER").toUpperCase(Locale.ROOT);
                long l = purchaseCurrency.equals("ETHER") ? Math.max(0L, configurationSection2.getLong("purchase.price", 0L)) : BigDecimal.valueOf(configurationSection2.getDouble("purchase.price", 0.0)).movePointRight(2).longValue();
                    this.crates.put(string.toLowerCase(Locale.ROOT), new Crate(string.toLowerCase(Locale.ROOT), configurationSection2.getString("display", "<light_purple>" + string), material, configurationSection2.getString("key.display", "<gold>Chave " + string), material2, configurationSection2.getString("key.item-model", ""), configurationSection2.getStringList("key.lore"), configurationSection2.getBoolean("purchase.enabled", true), purchaseCurrency, Math.max(0L, l), linkedHashMap));
            }
            catch (RuntimeException runtimeException) {
                this.getLogger().warning("Caixa inv\u00e1lida " + string + ": " + runtimeException.getMessage());
            }
        }
    }

    private void hookEconomy() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("OrbitSMP");
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
        this.smpPlugin = plugin;
        this.ethers = Bukkit.getServicesManager().load(EthersService.class);
        try {
            Class<?> clazz = Class.forName("net.redeorbit.smp.economy.EconomyService", true, plugin.getClass().getClassLoader());
            this.economy = Bukkit.getServicesManager().load(clazz);
        }
        catch (Exception exception) {
            this.getLogger().warning("Economia SMP indispon\u00edvel para compras: " + exception.getMessage());
        }
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        Player player;
        if (command.getName().equalsIgnoreCase("cosmeticos")) {
            if (!(commandSender instanceof Player)) {
                this.tell(commandSender, "<red>Este comando s\u00f3 pode ser usado no jogo.");
                return true;
            }
            Player player2 = (Player)commandSender;
            if (!this.requireSmp(player2)) {
                return true;
            }
            if (stringArray.length == 0 || stringArray[0].equalsIgnoreCase("menu")) {
                this.openCosmetics(player2);
                return true;
            }
            String string2 = stringArray[0].toLowerCase(Locale.ROOT);
            if (string2.equals("equipar") && stringArray.length >= 2) {
                this.equipCosmetic(player2, stringArray[1]);
                return true;
            }
            if ((string2.equals("desequipar") || string2.equals("remover")) && stringArray.length >= 2) {
                this.unequipCosmetic(player2, stringArray[1]);
                return true;
            }
            if (string2.equals("usar") && stringArray.length >= 2) {
                this.useGadget(player2, stringArray[1]);
                return true;
            }
            this.tell((CommandSender)player2, "<light_purple>Use /cosmeticos, /cosmeticos equipar <id>, /cosmeticos desequipar <categoria> ou /cosmeticos usar <id>.");
            return true;
        }
        if (stringArray.length == 0 || stringArray[0].equalsIgnoreCase("loja")) {
            if (!(commandSender instanceof Player)) {
                return true;
            }
            Player player3 = (Player)commandSender;
            if (!this.requireSmp(player3)) {
                return true;
            }
            if (!this.open(player3, "smp_orbit_crates_store")) {
                this.tell((CommandSender)player3, "<red>Menu de caixas indispon\u00edvel; confira se o CustomMenus est\u00e1 ativo.");
            }
            return true;
        }
        String string3 = stringArray[0].toLowerCase(Locale.ROOT);
        if (string3.equals("admin") && commandSender instanceof Player) {
            Player player4 = (Player)commandSender;
            if (!player4.hasPermission("orbitcrates.admin")) {
                this.tell((CommandSender)player4, "<red>Sem permiss\u00e3o para administrar caixas.");
                return true;
            }
            if (!this.open(player4, "smp_orbit_crates_admin")) {
                this.tell((CommandSender)player4, "<red>Painel indispon\u00edvel; confira se CustomMenus est\u00e1 ativo.");
            }
            return true;
        }
        if (string3.equals("abrir") && stringArray.length == 2 && commandSender instanceof Player) {
            Player player5 = (Player)commandSender;
            this.openCrate(player5, stringArray[1]);
            return true;
        }
        if (string3.equals("reload") && commandSender.hasPermission("orbitcrates.admin")) {
            this.reloadConfig();
            this.ensureUniversalDefaults();
            this.loadCrates();
            this.hookMenus();
            this.provisionMenus();
            this.provisionAdminMenus();
            this.provisionCosmeticMenus();
            this.syncAllCosmetics();
            this.tell(commandSender, "<green>Caixas recarregadas: " + this.crates.size() + ".");
            return true;
        }
        if (string3.equals("chave") && stringArray.length >= 4 && stringArray[1].equalsIgnoreCase("dar") && commandSender.hasPermission("orbitcrates.admin")) {
            Player player6 = Bukkit.getPlayerExact((String)stringArray[2]);
            Crate crate = this.crates.get(stringArray[3].toLowerCase(Locale.ROOT));
            int n = 1;
            if (stringArray.length > 4) {
                try {
                    n = Integer.parseInt(stringArray[4]);
                }
                catch (NumberFormatException numberFormatException) {
                    n = 0;
                }
            }
            if (player6 == null) {
                this.tell(commandSender, "<red>Jogador precisa estar online.");
                return true;
            }
            if (crate == null) {
                this.tell(commandSender, "<red>Caixa n\u00e3o encontrada.");
                return true;
            }
            if (n < 1 || n > crate.keyMaterial.getMaxStackSize()) {
                this.tell(commandSender, "<red>Quantidade inv\u00e1lida. Use de 1 a " + crate.keyMaterial.getMaxStackSize() + ".");
                return true;
            }
            ItemStack itemStack = this.keyItem(crate.id);
            itemStack.setAmount(n);
            if (!this.fits((Inventory)player6.getInventory(), itemStack)) {
                this.tell(commandSender, "<red>Invent\u00e1rio de " + player6.getName() + " sem espa\u00e7o; nenhuma chave foi entregue.");
                return true;
            }
            player6.getInventory().addItem(new ItemStack[]{itemStack});
            this.tell(commandSender, "<green>Entregues " + n + " chave(s) de " + crate.id + " para " + player6.getName() + ".");
            return true;
        }
        if (string3.equals("recompensa") && stringArray.length >= 5 && stringArray[1].equalsIgnoreCase("dar") && commandSender.hasPermission("orbitcrates.admin")) {
            Player player7 = Bukkit.getPlayerExact((String)stringArray[2]);
            Crate crate = this.crates.get(stringArray[3].toLowerCase(Locale.ROOT));
            Reward reward = crate == null ? null : crate.rewards.get(stringArray[4].toLowerCase(Locale.ROOT));
            int n = 1;
            if (stringArray.length > 5) {
                try {
                    n = Integer.parseInt(stringArray[5]);
                }
                catch (NumberFormatException numberFormatException) {
                    n = 0;
                }
            }
            if (player7 == null) {
                this.tell(commandSender, "<red>O jogador precisa estar online.");
                return true;
            }
            if (crate == null || reward == null) {
                this.tell(commandSender, "<red>Caixa ou recompensa n\u00e3o encontrada.");
                return true;
            }
            if (n < 1 || n > 64) {
                this.tell(commandSender, "<red>Quantidade inv\u00e1lida. Use de 1 a 64.");
                return true;
            }
            String string4 = this.collectionId(crate);
            if (this.isUnlockReward(reward)) {
                if (n != 1) {
                    this.tell(commandSender, "<red>Cosm\u00e9ticos s\u00e3o desbloqueados individualmente; use quantidade 1.");
                    return true;
                }
                this.collectionData.set(String.valueOf(player7.getUniqueId()) + "." + string4 + "." + reward.id, (Object)true);
                this.collectionData.set(this.cosmeticUnlockPath(player7.getUniqueId(), reward.id), (Object)true);
                if (!this.saveYamlAtomic(this.collectionData, this.collectionFile)) {
                    this.tell(commandSender, "<red>N\u00e3o foi poss\u00edvel salvar o desbloqueio; nada foi entregue.");
                    return true;
                }
                this.tell(commandSender, "<green>Cosm\u00e9tico " + reward.name + " desbloqueado para " + player7.getName() + ".");
                this.tell((CommandSender)player7, "<light_purple>Voc\u00ea recebeu o cosm\u00e9tico " + reward.name + ". Use /cosmeticos para equip\u00e1-lo.");
                return true;
            }
            List<ItemStack> list = this.rewardItems(crate, reward);
            if (list.isEmpty()) {
                this.tell(commandSender, "<red>Esta recompensa n\u00e3o possui itens v\u00e1lidos para entrega.");
                return true;
            }
            ArrayList<ItemStack> arrayList = new ArrayList<ItemStack>();
            for (int i = 0; i < n; ++i) {
                for (ItemStack itemStack : list) {
                    arrayList.add(itemStack.clone());
                }
            }
            if (!this.fitsAll((Inventory)player7.getInventory(), arrayList)) {
                this.tell(commandSender, "<red>Invent\u00e1rio de " + player7.getName() + " sem espa\u00e7o para a recompensa completa; nada foi entregue.");
                return true;
            }
            for (ItemStack itemStack : arrayList) {
                player7.getInventory().addItem(new ItemStack[]{itemStack});
            }
            this.tell(commandSender, "<green>Entregue " + reward.name + " x" + n + " para " + player7.getName() + ".");
            this.tell((CommandSender)player7, "<light_purple>Voc\u00ea recebeu " + reward.name + ".");
            return true;
        }
        if (string3.equals("kit") && stringArray.length >= 4 && commandSender instanceof Player) {
            Player player8 = (Player)commandSender;
            if (!player8.hasPermission("orbitcrates.kit")) {
                this.tell((CommandSender)player8, "<red>Sem permiss\u00e3o para acessar kits sazonais.");
                return true;
            }
            String string5 = stringArray[1].toLowerCase(Locale.ROOT) + "/" + stringArray[2] + "/" + stringArray[3];
            this.showSeasonalKit(player8, string5);
            return true;
        }
        if (string3.equals("sazonal") && stringArray.length >= 4 && stringArray[3].equalsIgnoreCase("adicionar") && commandSender instanceof Player && (player = (Player)commandSender).hasPermission("orbitcrates.admin")) {
            this.saveSeasonalItem(player, stringArray[1], stringArray[2], (String)(stringArray.length > 4 ? stringArray[4] : "item" + (int)(Math.random() * 10000.0)));
            return true;
        }
        if (string3.equals("ajuda") || string3.equals("help")) {
            this.tell(commandSender, "<light_purple>/caixas loja <gray>\u2022 /caixas abrir <caixa> \u2022 /caixas reload \u2022 /caixas sazonal <tema> <ano> adicionar [id]");
            this.tell(commandSender, "<gray>Equipe: /caixas recompensa dar <jogador> <caixa> <recompensa> [quantidade] entrega um pr\u00c3\u00aamio espec\u00c3\u00adfico; kits v\u00c3\u00aam completos.");
            this.tell(commandSender, "<gray>/caixas admin abre painel de cria\u00e7\u00e3o, clonagem, publica\u00e7\u00e3o e arquivo (equipe).");
            this.tell(commandSender, "<gray>/kit sazonal <tema> <ano> abre a cole\u00e7\u00e3o sazonal (equipe). Exemplo: /kit sazonal natal 2026.");
            return true;
        }
        this.tell(commandSender, "<red>Comando inv\u00e1lido. Use /caixas ajuda.");
        return true;
    }

    private void openCrate(Player player, String string) {
        if (!this.requireSmp(player)) {
            return;
        }
        Crate crate = this.crates.get(string.toLowerCase(Locale.ROOT));
        if (crate == null) {
            this.tell((CommandSender)player, "<red>Caixa n\u00e3o encontrada.");
            return;
        }
        if (!this.crateAvailable(crate)) {
            this.tell((CommandSender)player, "<red>Esta caixa n\u00e3o est\u00e1 publicada agora.");
            return;
        }
        String string2 = this.crateCatalogId(crate.id, 0);
        if (!this.open(player, string2) && !this.open(player, "smp_orbit_crate_" + crate.id)) {
            this.tell((CommandSender)player, "<red>O menu desta caixa n\u00e3o foi carregado no CustomMenus.");
        }
    }

    private void buyKey(Player player, String string) {
        if (!this.requireSmp(player)) {
            return;
        }
        Crate crate = this.crates.get(string.toLowerCase(Locale.ROOT));
        if (crate == null || !crate.purchaseEnabled) {
            this.tell((CommandSender)player, "<red>Esta chave n\u00e3o est\u00e1 \u00e0 venda.");
            return;
        }
        if (crate.currency.equalsIgnoreCase("ETHER")) {
            this.buyEtherKey(player, crate);
            return;
        }
        if (!crate.currency.equalsIgnoreCase("LUMENS")) {
            this.tell((CommandSender)player, "<red>Moeda ainda n\u00e3o integrada \u00e0 economia do SMP: " + crate.currency);
            return;
        }
        if (this.economy == null || this.smpPlugin == null) {
            this.tell((CommandSender)player, "<red>Economia do SMP indispon\u00edvel no momento.");
            return;
        }
        if (!this.fits((Inventory)player.getInventory(), this.keyItem(crate.id))) {
            this.tell((CommandSender)player, "<yellow>Libere espa\u00e7o no invent\u00e1rio antes de comprar a chave.");
            return;
        }
        try {
            UUID uUID = (UUID)this.smpPlugin.getClass().getMethod("accountId", Player.class).invoke(this.smpPlugin, player);
            if (uUID == null) {
                this.tell((CommandSender)player, "<red>Entre na sua conta antes de comprar.");
                return;
            }
            Class<?> clazz = Class.forName("net.redeorbit.smp.economy.EconomyService", true, this.smpPlugin.getClass().getClassLoader());
            Method method = clazz.getMethod("adjust", UUID.class, String.class, Long.TYPE, String.class);
            Object object3 = method.invoke(this.economy, uUID, player.getName(), -crate.priceCents, "Compra de chave " + crate.id);
            ((CompletableFuture)object3).whenComplete((object, object2) -> Bukkit.getScheduler().runTask((Plugin)this, () -> {
                if (object2 != null) {
                    this.tell((CommandSender)player, "<red>Compra n\u00e3o conclu\u00edda; tente novamente.");
                    return;
                }
                try {
                    boolean bl = (Boolean)object.getClass().getMethod("applied", new Class[0]).invoke(object, new Object[0]);
                    if (!bl) {
                        this.tell((CommandSender)player, "<red>Saldo insuficiente para esta chave.");
                        return;
                    }
                    if (!player.isOnline()) {
                        method.invoke(this.economy, uUID, player.getName(), crate.priceCents, "Estorno de chave " + crate.id);
                        return;
                    }
                    player.getInventory().addItem(new ItemStack[]{this.keyItem(crate.id)});
                    this.tell((CommandSender)player, "<green>Voc\u00ea comprou uma " + crate.keyName() + "<green>.");
                }
                catch (Exception exception) {
                    this.tell((CommandSender)player, "<red>N\u00e3o foi poss\u00edvel concluir a compra.");
                    this.getLogger().warning("Falha aplicando compra de chave: " + exception.getMessage());
                }
            }));
        }
        catch (Exception exception) {
            this.tell((CommandSender)player, "<red>Economia do SMP indispon\u00edvel para esta compra.");
            this.getLogger().warning("Erro no servi\u00e7o econ\u00f4mico: " + exception.getMessage());
        }
    }

    private void buyEtherKey(Player player, Crate crate) {
        if (this.ethers == null) { this.tell((CommandSender)player, "<red>Éteres indisponíveis no momento."); return; }
        UUID account;
        try { account = (UUID)this.smpPlugin.getClass().getMethod("accountId", Player.class).invoke(this.smpPlugin, player); }
        catch (Exception ex) { this.tell((CommandSender)player, "<red>Não foi possível validar sua conta."); return; }
        if (account == null) { this.tell((CommandSender)player, "<red>Entre na sua conta antes de comprar."); return; }
        if (!this.ethers.withdraw(account, crate.priceCents)) { this.tell((CommandSender)player, "<red>Saldo insuficiente de Éteres para esta chave."); return; }
        if (!player.isOnline() || !this.fits((Inventory)player.getInventory(), this.keyItem(crate.id))) { this.ethers.deposit(account, crate.priceCents); this.tell((CommandSender)player, "<red>Compra estornada: inventário indisponível."); return; }
        player.getInventory().addItem(new ItemStack[]{this.keyItem(crate.id)});
        this.tell((CommandSender)player, "<green>Você comprou uma " + crate.keyName() + "<green> por <light_purple>" + crate.priceCents + " Éteres<green>.");
    }

    private void openCrateWithKey(final Player player, String string) {
        if (!this.requireSmp(player)) {
            return;
        }
        Crate crate = this.crates.get(string);
        if (crate == null) {
            return;
        }
        if (!this.crateAvailable(crate)) {
            this.tell((CommandSender)player, "<red>Esta caixa n\u00e3o est\u00e1 dispon\u00edvel para abertura agora.");
            return;
        }
        if (this.openings.containsKey(player.getUniqueId())) {
            this.tell((CommandSender)player, "<yellow>Voc\u00ea j\u00e1 tem uma abertura pendente.");
            return;
        }
        List<Reward> list = this.eligibleRewards(player, crate);
        if (list.isEmpty()) {
            this.tell((CommandSender)player, "<gold>Voc\u00ea j\u00e1 completou esta cole\u00e7\u00e3o. Sua chave foi preservada.");
            return;
        }
        int n = this.findKey(player, crate.id);
        if (n < 0) {
            this.tell((CommandSender)player, "<red>Voc\u00ea precisa de uma " + crate.keyName() + "<red> para abrir esta caixa.");
            return;
        }
        Reward reward = this.roll(player, crate, list);
        if (reward == null) {
            this.tell((CommandSender)player, "<red>Esta caixa est\u00e1 sem recompensa v\u00e1lida.");
            return;
        }
        boolean bl = this.isUnlockReward(reward);
        List<ItemStack> list2 = this.rewardItems(crate, reward);
        if (!bl && list2.isEmpty()) {
            this.tell((CommandSender)player, "<red>Recompensa inv\u00e1lida. A chave foi preservada.");
            return;
        }
        if (!bl && !this.fitsAll((Inventory)player.getInventory(), list2)) {
            this.tell((CommandSender)player, "<yellow>Libere espa\u00e7o suficiente para receber a recompensa completa.");
            return;
        }
        final Opening opening = new Opening(player.getUniqueId(), crate.id, reward.id, UUID.randomUUID().toString(), "PREPARED");
        this.openings.put(player.getUniqueId(), opening);
        if (!this.savePending()) {
            this.openings.remove(player.getUniqueId());
            this.savePending();
            this.tell((CommandSender)player, "<red>N\u00e3o foi poss\u00edvel registrar a abertura com seguran\u00e7a. Sua chave foi preservada.");
            return;
        }
        ItemStack itemStack = player.getInventory().getItem(n);
        ItemStack itemStack2 = itemStack.clone();
        if (itemStack.getAmount() <= 1) {
            player.getInventory().setItem(n, null);
        } else {
            itemStack.setAmount(itemStack.getAmount() - 1);
        }
        opening.stage = "CONSUMED";
        if (!this.savePending()) {
            player.getInventory().setItem(n, itemStack2);
            this.openings.remove(player.getUniqueId());
            this.savePending();
            this.tell((CommandSender)player, "<red>N\u00e3o foi poss\u00edvel confirmar a abertura. Sua chave foi devolvida.");
            return;
        }
        this.playConfiguredSound(player, player.getLocation(), "settings.open-sound", "BLOCK_CHEST_OPEN");
        if (this.customMenus != null && this.getConfig().getBoolean("crates." + crate.id + ".roulette.enabled", true) && this.open(player, "smp_orbit_crate_roulette")) {
            final int n2 = Math.max(20, this.getConfig().getInt("crates." + crate.id + ".roulette.duration-ticks", 120));
            opening.task = Bukkit.getScheduler().runTaskTimer((Plugin)this, new Runnable(){
                int tick;
                final /* synthetic */ OrbitCrates this$0;
                {
                    OrbitCrates orbitCrates2 = orbitCrates;
                    Objects.requireNonNull(orbitCrates2);
                    this.this$0 = orbitCrates2;
                }

                @Override
                public void run() {
                    if (!player.isOnline() || this.this$0.openings.get(player.getUniqueId()) != opening) {
                        if (opening.task != null) {
                            opening.task.cancel();
                        }
                        return;
                    }
                    ++this.tick;
                    ++opening.frame;
                    if (this.tick >= n2) {
                        opening.revealed = true;
                        this.this$0.refreshMenu(player);
                        if (opening.task != null) {
                            opening.task.cancel();
                        }
                        Bukkit.getScheduler().runTaskLater((Plugin)this.this$0, () -> this.this$0.finishOpening(player, opening), 30L);
                    } else if (this.tick % Math.min(12, Math.max(2, this.tick / 7 + 2)) == 0) {
                        this.this$0.refreshMenu(player);
                    }
                }
            }, 1L, 1L);
        } else {
            opening.revealed = true;
            this.finishOpening(player, opening);
        }
    }

    private Reward roll(Player player, Crate crate, List<Reward> list) {
        String string = this.collectionId(crate);
        double d = Math.max(0.01, Math.min(1.0, this.getConfig().getDouble("crates." + crate.id + ".collection.duplicate-weight-multiplier", 0.15)));
        LinkedHashMap<Reward, Double> linkedHashMap = new LinkedHashMap<Reward, Double>();
        for (Reward reward : list) {
            boolean bl = this.collectionData.getBoolean(String.valueOf(player.getUniqueId()) + "." + string + "." + reward.id, false);
            linkedHashMap.put(reward, reward.weight * (bl ? d : 1.0));
        }
        double d2 = linkedHashMap.values().stream().mapToDouble(Double::doubleValue).sum();
        double d3 = Math.random() * d2;
        for (Map.Entry entry : linkedHashMap.entrySet()) {
            if (!((d3 -= ((Double)entry.getValue()).doubleValue()) < 0.0)) continue;
            return (Reward)entry.getKey();
        }
        return list.stream().findFirst().orElse(null);
    }

    private List<Reward> eligibleRewards(Player player, Crate crate) {
        return List.copyOf(crate.rewards.values());
    }

    private String collectionId(Crate crate) {
        return this.getConfig().getString("crates." + crate.id + ".collection.id", "orbit:permanent/" + crate.id).toLowerCase(Locale.ROOT);
    }

    private boolean crateAvailable(Crate crate) {
        String string = "crates." + crate.id;
        String string2 = this.getConfig().getString(string + ".status", "ACTIVE");
        if (!string2.equalsIgnoreCase("ACTIVE") && !string2.equalsIgnoreCase("SCHEDULED")) {
            return false;
        }
        String string3 = this.getConfig().getString(string + ".season.start", "");
        String string4 = this.getConfig().getString(string + ".season.end", "");
        String string5 = this.getConfig().getString(string + ".season.timezone", "America/Sao_Paulo");
        if (string2.equalsIgnoreCase("SCHEDULED") && string3.isBlank()) {
            return false;
        }
        try {
            Instant instant = ZonedDateTime.now(ZoneId.of(string5)).toInstant();
            if (!string3.isBlank() && instant.isBefore(Instant.parse(string3))) {
                return false;
            }
            if (!string4.isBlank() && !instant.isBefore(Instant.parse(string4))) {
                return false;
            }
        }
        catch (RuntimeException runtimeException) {
            this.getLogger().warning("Janela sazonal inv\u00e1lida para " + crate.id + "; aberturas bloqueadas.");
            return false;
        }
        return true;
    }

    private List<ItemStack> rewardItems(Crate crate, Reward reward) {
        if (this.isUnlockReward(reward)) {
            return List.of();
        }
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("crates." + crate.id + ".rewards." + reward.id);
        ArrayList<ItemStack> arrayList = new ArrayList<ItemStack>();
        if (configurationSection == null) {
            return arrayList;
        }
        ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection("items");
        if (configurationSection2 == null || configurationSection2.getKeys(false).isEmpty()) {
            return List.of(reward.item());
        }
        for (String string : configurationSection2.getKeys(false)) {
            ConfigurationSection configurationSection3 = configurationSection2.getConfigurationSection(string);
            if (configurationSection3 == null) continue;
            Material material = Material.matchMaterial((String)configurationSection3.getString("material", ""));
            if (material == null || !material.isItem()) {
                return List.of();
            }
            int n = configurationSection3.getInt("amount", 1);
            if (n < 1 || n > material.getMaxStackSize()) {
                return List.of();
            }
            arrayList.add(this.configuredItem(configurationSection3, material, n));
        }
        return arrayList;
    }

    private boolean isUnlockReward(Reward reward) {
        return reward != null && !reward.cosmeticType.isBlank() && !reward.cosmeticType.equalsIgnoreCase("physical");
    }

    private ItemStack configuredItem(ConfigurationSection configurationSection, Material material, int n) {
        ConfigurationSection configurationSection2;
        String string;
        List list;
        ItemStack itemStack = new ItemStack(material, n);
        ItemMeta itemMeta = itemStack.getItemMeta();
        String string2 = configurationSection.getString("name", "");
        if (!string2.isBlank()) {
            itemMeta.displayName(MM.deserialize((Object)string2));
        }
        if (!(list = configurationSection.getStringList("lore")).isEmpty()) {
            itemMeta.lore(list.stream().map(arg_0 -> ((MiniMessage)MM).deserialize(arg_0)).toList());
        }
        if (!(string = configurationSection.getString("item-model", "")).isBlank()) {
            try {
                itemMeta.setItemModel(NamespacedKey.fromString((String)string));
            }
            catch (RuntimeException runtimeException) {
                // empty catch block
            }
        }
        this.applyEquipmentModel(itemMeta, configurationSection.getString("equipment-model", ""), configurationSection.getString("equipment-slot", ""));
        String string3 = configurationSection.getString("cosmetic-id", "");
        if (!string3.isBlank()) {
            itemMeta.getPersistentDataContainer().set(this.cosmeticId, PersistentDataType.STRING, (Object)string3);
        }
        if ((configurationSection2 = configurationSection.getConfigurationSection("enchants")) != null) {
            for (String string4 : configurationSection2.getKeys(false)) {
                Enchantment enchantment = (Enchantment)Registry.ENCHANTMENT.get(NamespacedKey.minecraft((String)string4.toLowerCase(Locale.ROOT)));
                if (enchantment == null) continue;
                itemMeta.addEnchant(enchantment, Math.max(1, configurationSection2.getInt(string4, 1)), true);
            }
        }
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private void applyEquipmentModel(ItemMeta itemMeta, String string, String string2) {
        if (string == null || string.isBlank() || string2 == null || string2.isBlank()) {
            return;
        }
        try {
            EquippableComponent equippableComponent = itemMeta.getEquippable();
            NamespacedKey namespacedKey = NamespacedKey.fromString((String)string);
            if (equippableComponent == null || namespacedKey == null) {
                return;
            }
            equippableComponent.setModel(namespacedKey);
            equippableComponent.setSlot(EquipmentSlot.valueOf((String)string2.toUpperCase(Locale.ROOT)));
            itemMeta.setEquippable(equippableComponent);
        }
        catch (RuntimeException runtimeException) {
            this.getLogger().warning("Modelo de equipamento inv\u00e1lido " + string + " (" + string2 + "): " + runtimeException.getMessage());
        }
    }

    private String rarityColor(String string) {
        return switch (string.toLowerCase(Locale.ROOT)) {
            case "comum" -> "<gray>";
            case "rara" -> "<aqua>";
            case "epica", "\u00e9pica" -> "<light_purple>";
            case "lendaria", "lend\u00e1ria" -> "<gold>";
            case "mitica", "m\u00edtica" -> "<red>";
            default -> "<white>";
        };
    }

    private boolean fitsAll(Inventory inventory, List<ItemStack> list) {
        ItemStack[] itemStackArray = inventory.getStorageContents();
        for (ItemStack itemStack : list) {
            int n = itemStack.getAmount();
            for (int i = 0; i < itemStackArray.length && n > 0; ++i) {
                int n2;
                ItemStack itemStack2 = itemStackArray[i];
                if (itemStack2 == null || itemStack2.getType().isAir()) {
                    n2 = Math.min(n, itemStack.getMaxStackSize());
                    itemStackArray[i] = itemStack.clone();
                    itemStackArray[i].setAmount(n2);
                    n -= n2;
                    continue;
                }
                if (!itemStack2.isSimilar(itemStack)) continue;
                n2 = Math.min(n, itemStack2.getMaxStackSize() - itemStack2.getAmount());
                itemStack2.setAmount(itemStack2.getAmount() + n2);
                n -= n2;
            }
            if (n <= 0) continue;
            return false;
        }
        return true;
    }

    private void finishOpening(Player player, Opening opening) {
        Reward reward;
        if (!player.isOnline() || this.openings.get(player.getUniqueId()) != opening) {
            return;
        }
        Crate crate = this.crates.get(opening.crate);
        Reward reward2 = reward = crate == null ? null : crate.rewards.get(opening.reward);
        if (reward == null) {
            this.tell((CommandSender)player, "<red>A recompensa pendente n\u00e3o existe mais. Avise a equipe; a abertura foi preservada.");
            return;
        }
        boolean bl = !reward.cosmeticType.isBlank() && !reward.cosmeticType.equalsIgnoreCase("physical");
        List<ItemStack> list = this.rewardItems(crate, reward);
        if (!bl && list.isEmpty()) {
            this.tell((CommandSender)player, "<red>Recompensa pendente inv\u00e1lida; a opera\u00e7\u00e3o foi preservada para recupera\u00e7\u00e3o.");
            return;
        }
        ArrayList<ItemStack> arrayList = new ArrayList<ItemStack>();
        for (int i = 0; i < list.size(); ++i) {
            if (this.hasTransactionItem(player, opening.transaction, i)) continue;
            arrayList.add(this.markTransaction(list.get(i), opening.transaction, i));
        }
        if (!bl && !this.fitsAll((Inventory)player.getInventory(), arrayList)) {
            this.tell((CommandSender)player, "<yellow>Recompensa pronta, mas seu invent\u00e1rio est\u00e1 cheio. Libere espa\u00e7o e reconecte para receber.");
            return;
        }
        for (ItemStack itemStack : arrayList) {
            player.getInventory().addItem(new ItemStack[]{itemStack});
        }
        String string = this.collectionId(crate);
        this.collectionData.set(String.valueOf(player.getUniqueId()) + "." + (String)string + "." + reward.id, (Object)true);
        if (bl) {
            this.collectionData.set(this.cosmeticUnlockPath(player.getUniqueId(), reward.id), (Object)true);
        }
        this.collectionData.set(String.valueOf(player.getUniqueId()) + ".history." + opening.transaction + ".crate", (Object)crate.id);
        this.collectionData.set(String.valueOf(player.getUniqueId()) + ".history." + opening.transaction + ".collection", (Object)string);
        this.collectionData.set(String.valueOf(player.getUniqueId()) + ".history." + opening.transaction + ".reward", (Object)reward.id);
        this.collectionData.set(String.valueOf(player.getUniqueId()) + ".history." + opening.transaction + ".time", (Object)System.currentTimeMillis());
        if (!this.saveYamlAtomic(this.collectionData, this.collectionFile)) {
            this.tell((CommandSender)player, "<red>Pr\u00eamio entregue, mas o registro da cole\u00e7\u00e3o ainda n\u00e3o foi salvo. N\u00e3o mova o item; reconecte para concluir a recupera\u00e7\u00e3o.");
            return;
        }
        this.openings.remove(player.getUniqueId());
        if (!this.savePending()) {
            this.openings.put(player.getUniqueId(), opening);
            this.tell((CommandSender)player, "<red>Pr\u00eamio entregue, mas a confirma\u00e7\u00e3o ainda n\u00e3o foi salva. N\u00e3o mova o item; reconecte para concluir a recupera\u00e7\u00e3o.");
            return;
        }
        this.cleanupTransaction(player, opening.transaction);
        this.playConfiguredSound(player, player.getLocation(), "settings.win-sound", "ENTITY_PLAYER_LEVELUP");
        this.tell((CommandSender)player, bl ? "<light_purple>Caixa aberta! Cosm\u00e9tico desbloqueado: " + reward.name + "<light_purple>. Use /cosmeticos para equipar." : "<light_purple>Caixa aberta! Voc\u00ea recebeu " + reward.name + "<light_purple>.");
        if (this.eligibleRewards(player, crate).isEmpty() && this.getConfig().getBoolean("crates." + crate.id + ".collection.prevent-duplicates", crate.id.equals("sazonal"))) {
            this.tell((CommandSender)player, "<gold>Cole\u00e7\u00e3o completa! Nenhuma chave ser\u00e1 consumida em novas tentativas.");
        }
    }

    private void playConfiguredSound(Player player, Location location, String string, String string2) {
        String string3 = this.getConfig().getString(string, string2);
        Sound sound = this.parseSound(string3);
        if (sound == null) {
            this.getLogger().warning("Som inv\u00e1lido em " + string + ": " + string3 + "; usando " + string2 + ".");
            sound = this.parseSound(string2);
        }
        if (sound == null) {
            return;
        }
        try {
            player.playSound(location, sound, 1.0f, 1.0f);
        }
        catch (RuntimeException runtimeException) {
            this.getLogger().warning("N\u00e3o foi poss\u00edvel tocar o som " + String.valueOf(sound) + ": " + runtimeException.getMessage());
        }
    }

    private Sound parseSound(String string) {
        if (string == null || string.isBlank()) {
            return null;
        }
        String string2 = string.trim().toLowerCase(Locale.ROOT).replace('_', '.');
        NamespacedKey namespacedKey = NamespacedKey.fromString((String)string2);
        return namespacedKey == null ? null : (Sound)Registry.SOUNDS.get(namespacedKey);
    }

    private ItemStack markTransaction(ItemStack itemStack, String string, int n) {
        ItemStack itemStack2 = itemStack.clone();
        ItemMeta itemMeta = itemStack2.getItemMeta();
        itemMeta.getPersistentDataContainer().set(this.transactionKey, PersistentDataType.STRING, (Object)string);
        itemMeta.getPersistentDataContainer().set(this.transactionIndex, PersistentDataType.INTEGER, (Object)n);
        itemStack2.setItemMeta(itemMeta);
        return itemStack2;
    }

    private boolean hasTransactionItem(Player player, String string, int n) {
        for (ItemStack itemStack : player.getInventory().getStorageContents()) {
            PersistentDataContainer persistentDataContainer;
            if (itemStack == null || !itemStack.hasItemMeta() || !string.equals((persistentDataContainer = itemStack.getItemMeta().getPersistentDataContainer()).get(this.transactionKey, PersistentDataType.STRING)) || !Integer.valueOf(n).equals(persistentDataContainer.get(this.transactionIndex, PersistentDataType.INTEGER))) continue;
            return true;
        }
        return false;
    }

    private void cleanupTransaction(Player player, String string) {
        for (int i = 0; i < player.getInventory().getSize(); ++i) {
            ItemMeta itemMeta;
            PersistentDataContainer persistentDataContainer;
            ItemStack itemStack = player.getInventory().getItem(i);
            if (itemStack == null || !itemStack.hasItemMeta() || !string.equals((persistentDataContainer = (itemMeta = itemStack.getItemMeta()).getPersistentDataContainer()).get(this.transactionKey, PersistentDataType.STRING))) continue;
            persistentDataContainer.remove(this.transactionKey);
            persistentDataContainer.remove(this.transactionIndex);
            itemStack.setItemMeta(itemMeta);
            player.getInventory().setItem(i, itemStack);
        }
    }

    @EventHandler
    public void recoverPending(PlayerJoinEvent playerJoinEvent) {
        Opening opening = this.openings.get(playerJoinEvent.getPlayer().getUniqueId());
        if (opening == null) {
            return;
        }
        Bukkit.getScheduler().runTask((Plugin)this, () -> {
            Player player = playerJoinEvent.getPlayer();
            if (opening.stage.equals("PREPARED")) {
                int n;
                Crate crate = this.crates.get(opening.crate);
                int n2 = -1;
                ItemStack itemStack = null;
                if (crate != null && (n = this.findKey(player, crate.id)) >= 0) {
                    n2 = n;
                    ItemStack itemStack2 = player.getInventory().getItem(n);
                    itemStack = itemStack2.clone();
                    if (itemStack2.getAmount() <= 1) {
                        player.getInventory().setItem(n, null);
                    } else {
                        itemStack2.setAmount(itemStack2.getAmount() - 1);
                    }
                }
                opening.stage = "CONSUMED";
                if (!this.savePending()) {
                    if (n2 >= 0) {
                        player.getInventory().setItem(n2, itemStack);
                    }
                    opening.stage = "PREPARED";
                    this.tell((CommandSender)player, "<red>A abertura ser\u00e1 retomada quando o registro puder ser salvo. Sua chave foi preservada.");
                    return;
                }
            }
            opening.revealed = true;
            this.finishOpening(player, opening);
        });
    }

    @EventHandler
    public void stopRouletteOnQuit(PlayerQuitEvent playerQuitEvent) {
        this.adminInputContext.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.removeCosmeticDisplays(playerQuitEvent.getPlayer().getUniqueId());
        this.trailLocations.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.gadgetCooldowns.keySet().removeIf(string -> string.startsWith(String.valueOf(playerQuitEvent.getPlayer().getUniqueId()) + ":"));
        Opening opening = this.openings.get(playerQuitEvent.getPlayer().getUniqueId());
        if (opening != null && opening.task != null) {
            opening.task.cancel();
        }
    }

    @EventHandler
    public void onCosmeticJoin(PlayerJoinEvent playerJoinEvent) {
        Bukkit.getScheduler().runTaskLater((Plugin)this, () -> this.syncPlayerCosmetics(playerJoinEvent.getPlayer()), 10L);
    }

    @EventHandler
    public void onCosmeticTeleport(PlayerTeleportEvent playerTeleportEvent) {
        this.trailLocations.remove(playerTeleportEvent.getPlayer().getUniqueId());
        if (playerTeleportEvent.getTo() == null) {
            return;
        }
        Bukkit.getScheduler().runTaskLater((Plugin)this, () -> {
            if (playerTeleportEvent.getPlayer().isOnline()) {
                this.syncPlayerCosmetics(playerTeleportEvent.getPlayer());
            }
        }, 2L);
        String string = this.equipped(playerTeleportEvent.getPlayer().getUniqueId(), "teleport_effect");
        if (string != null && playerTeleportEvent.getTo().getWorld() != null) {
            Bukkit.getScheduler().runTask((Plugin)this, () -> {
                if (!playerTeleportEvent.getPlayer().isOnline() || !this.isSmpWorld(playerTeleportEvent.getPlayer().getWorld().getName())) {
                    return;
                }
                Location location = playerTeleportEvent.getTo().clone().add(0.0, 0.5, 0.0);
                if (string.contains("teleporte_aurora")) {
                    location.getWorld().spawnParticle(Particle.END_ROD, location, 24, 0.28, 0.8, 0.28, 0.01);
                    location.getWorld().spawnParticle(Particle.SNOWFLAKE, location.clone().add(0.0, 0.5, 0.0), 14, 0.45, 0.75, 0.45, 0.01);
                    location.getWorld().spawnParticle(Particle.FIREWORK, location, 8, 0.4, 0.7, 0.4, 0.01);
                    location.getWorld().playSound(location, Sound.ENTITY_ENDERMAN_TELEPORT, 0.55f, 1.55f);
                }
            });
        }
    }

    @EventHandler
    public void onCosmeticKill(PlayerDeathEvent playerDeathEvent) {
        Player player = playerDeathEvent.getEntity().getKiller();
        if (player == null || !this.isSmpWorld(player.getWorld().getName())) {
            return;
        }
        String string = this.equipped(player.getUniqueId(), "kill_effect");
        if (string == null) {
            return;
        }
        Location location = playerDeathEvent.getEntity().getLocation().clone().add(0.0, 1.0, 0.0);
        if (string.contains("explosao_natalina")) {
            location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 36, 0.7, 0.8, 0.7, 0.02);
            location.getWorld().spawnParticle(Particle.FIREWORK, location, 14, 0.4, 0.5, 0.4, 0.01);
            location.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, location, 8, 0.45, 0.5, 0.45, 0.01);
            location.getWorld().playSound(location, Sound.BLOCK_BELL_USE, 0.6f, 1.5f);
        }
    }

    @EventHandler
    public void onCosmeticVictory(EntityDeathEvent entityDeathEvent) {
        if (entityDeathEvent.getEntityType() != EntityType.ENDER_DRAGON) {
            return;
        }
        for (Player player : entityDeathEvent.getEntity().getWorld().getPlayers()) {
            Reward reward;
            String string = this.equipped(player.getUniqueId(), "win_effect");
            if (string == null || !string.contains("nevasca_festiva") || (reward = this.cosmetic(string)) == null || !this.isUnlocked(player.getUniqueId(), reward) || !this.cosmeticAllowed(player, reward)) continue;
            Location location = player.getLocation().clone().add(0.0, 1.0, 0.0);
            location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 48, 0.8, 0.9, 0.8, 0.025);
            location.getWorld().spawnParticle(Particle.END_ROD, location, 18, 0.55, 0.7, 0.55, 0.015);
            location.getWorld().spawnParticle(Particle.FIREWORK, location, 12, 0.6, 0.65, 0.6, 0.02);
            location.getWorld().playSound(location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
        }
    }

    private ItemStack keyItem(String string2) {
        Crate crate = this.crates.get(string2.toLowerCase(Locale.ROOT));
        if (crate == null) {
            return new ItemStack(Material.BARRIER);
        }
        ItemStack itemStack = new ItemStack(crate.keyMaterial);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(MM.deserialize((Object)crate.keyName));
        if (!crate.keyItemModel.isBlank()) {
            try {
                NamespacedKey namespacedKey = NamespacedKey.fromString((String)crate.keyItemModel);
                if (namespacedKey != null) {
                    itemMeta.setItemModel(namespacedKey);
                }
            }
            catch (RuntimeException runtimeException) {
                this.getLogger().warning("Modelo inv\u00e1lido para chave " + crate.id + ": " + crate.keyItemModel);
            }
        }
        if (!crate.keyLore.isEmpty()) {
            itemMeta.lore(crate.keyLore.stream().map(string -> MM.deserialize(string)).toList());
        }
        itemMeta.getPersistentDataContainer().set(this.keyType, PersistentDataType.STRING, (Object)crate.id);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack findCosmetic(Reward reward) {
        ItemStack itemStack = new ItemStack(reward.material, reward.amount);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(MM.deserialize((Object)reward.name));
        if (!reward.lore.isEmpty()) {
            itemMeta.lore(reward.lore.stream().map(string -> MM.deserialize(string)).toList());
        }
        if (!reward.itemModel.isBlank()) {
            try {
                itemMeta.setItemModel(NamespacedKey.fromString((String)reward.itemModel));
            }
            catch (IllegalArgumentException illegalArgumentException) {
                // empty catch block
            }
        }
        this.applyEquipmentModel(itemMeta, reward.equipmentModel, reward.equipmentSlot);
        if (!reward.rarity.isBlank()) {
            ArrayList<Component> arrayList = new ArrayList<Component>(itemMeta.lore() == null ? List.of() : itemMeta.lore());
            arrayList.add(MM.deserialize((Object)("<dark_gray>Raridade: " + this.rarityColor(reward.rarity) + reward.rarity)));
            itemMeta.lore((List)arrayList);
        }
        if (!reward.cosmeticId.isBlank()) {
            itemMeta.getPersistentDataContainer().set(this.cosmeticId, PersistentDataType.STRING, (Object)reward.cosmeticId);
        }
        if (reward.enchants != null) {
            for (String string2 : reward.enchants.getKeys(false)) {
                try {
                    Enchantment enchantment = (Enchantment)Registry.ENCHANTMENT.get(NamespacedKey.minecraft((String)string2.toLowerCase(Locale.ROOT)));
                    if (enchantment == null) continue;
                    itemMeta.addEnchant(enchantment, Math.max(1, reward.enchants.getInt(string2, 1)), true);
                }
                catch (RuntimeException runtimeException) {}
            }
        }
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private boolean fits(Inventory inventory, ItemStack itemStack) {
        int n = itemStack.getAmount();
        for (int i = 0; i < inventory.getStorageContents().length; ++i) {
            ItemStack itemStack2 = inventory.getItem(i);
            if (itemStack2 == null || itemStack2.getType().isAir()) {
                return true;
            }
            if (itemStack2.isSimilar(itemStack)) {
                n -= Math.max(0, itemStack2.getMaxStackSize() - itemStack2.getAmount());
            }
            if (n > 0) continue;
            return true;
        }
        return false;
    }

    private int findKey(Player player, String string) {
        for (int i = 0; i < player.getInventory().getStorageContents().length; ++i) {
            String string2;
            ItemStack itemStack = player.getInventory().getItem(i);
            if (itemStack == null || !string.equals(string2 = (String)itemStack.getItemMeta().getPersistentDataContainer().get(this.keyType, PersistentDataType.STRING))) continue;
            return i;
        }
        return -1;
    }

    private void saveSeasonalItem(Player player, String string, String string2, String string3) {
        if (!this.requireSmp(player)) {
            return;
        }
        ItemStack itemStack = player.getInventory().getItemInMainHand();
        if (itemStack.getType().isAir()) {
            this.tell((CommandSender)player, "<red>Segure o item que deseja salvar na cole\u00e7\u00e3o.");
            return;
        }
        String string4 = "seasonal-kits." + string.toLowerCase(Locale.ROOT) + "." + string2 + ".items." + string3.toLowerCase(Locale.ROOT);
        this.getConfig().set(string4, (Object)itemStack.clone());
        this.saveConfig();
        this.tell((CommandSender)player, "<green>Item salvo em /kit sazonal " + string + " " + string2 + ".");
    }

    private void showSeasonalKit(Player player, String string) {
        boolean bl;
        Object object22;
        if (!this.requireSmp(player)) {
            return;
        }
        String[] stringArray = string.split("/");
        if (stringArray.length != 3) {
            this.tell((CommandSender)player, "<red>Use /kit sazonal <tema> <ano>.");
            return;
        }
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("seasonal-kits." + stringArray[1] + "." + stringArray[2]);
        if (configurationSection == null) {
            this.tell((CommandSender)player, "<red>Cole\u00e7\u00e3o sazonal n\u00e3o encontrada.");
            return;
        }
        LinkedHashMap<Object, ItemStack> linkedHashMap = new LinkedHashMap<Object, ItemStack>();
        ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection("items");
        if (configurationSection2 != null) {
            for (Object object22 : configurationSection2.getKeys(false)) {
                ItemStack object3 = configurationSection2.getItemStack((String)object22);
                if (object3 == null || object3.getType().isAir()) continue;
                linkedHashMap.put(object22, object3);
            }
        }
        String string2 = "sazonal." + stringArray[1] + "." + stringArray[2] + ".";
        for (Crate crate : this.crates.values()) {
            for (Reward reward : crate.rewards.values()) {
                if (!reward.cosmeticId.startsWith(string2)) continue;
                linkedHashMap.putIfAbsent(reward.id, reward.item());
            }
        }
        if (linkedHashMap.isEmpty()) {
            this.tell((CommandSender)player, "<yellow>Esta cole\u00e7\u00e3o sazonal ainda n\u00e3o tem itens.");
            return;
        }
        if (this.customMenus == null) {
            this.tell((CommandSender)player, "<red>CustomMenus precisa estar ativo para exibir a cole\u00e7\u00e3o.");
            return;
        }
        object22 = "smp_season_" + stringArray[1] + "_" + stringArray[2];
        boolean bl2 = bl = !this.has((String)object22);
        if (bl && !this.create((String)object22, configurationSection.getString("display", "<light_purple>Cole\u00e7\u00e3o sazonal"), 6)) {
            this.tell((CommandSender)player, "<red>N\u00e3o foi poss\u00edvel criar o menu sazonal.");
            return;
        }
        int n = 0;
        for (ItemStack itemStack : linkedHashMap.values()) {
            if (n >= 45) break;
            this.setStack((String)object22, n++, itemStack, "", List.of(), true);
        }
        while (n < 45) {
            this.call("removeItem", new Class[]{String.class, Integer.TYPE}, object22, n++);
        }
        this.set((String)object22, 49, "ARROW", 1, "<yellow>Voltar \u00e0s caixas", List.of());
        this.action((String)object22, 49, "left", "OPEN_MENU", "smp_orbit_crates_store");
        this.open(player, (String)object22);
    }

    @EventHandler(priority=EventPriority.HIGH, ignoreCancelled=true)
    public void useKey(PlayerInteractEvent playerInteractEvent) {
        if (playerInteractEvent.getItem() == null || !playerInteractEvent.getAction().isRightClick()) {
            return;
        }
        String string = (String)playerInteractEvent.getItem().getItemMeta().getPersistentDataContainer().get(this.keyType, PersistentDataType.STRING);
        if (string == null) {
            return;
        }
        playerInteractEvent.setCancelled(true);
        this.openCrate(playerInteractEvent.getPlayer(), string);
    }

    private boolean requireSmp(Player player) {
        if (this.smpPlugin == null) {
            this.tell((CommandSender)player, "<red>O OrbitSMP precisa estar ativo.");
            return false;
        }
        try {
            return (Boolean)this.smpPlugin.getClass().getMethod("isSmpWorld", String.class).invoke(this.smpPlugin, player.getWorld().getName()) != false || this.denyOutside(player);
        }
        catch (Exception exception) {
            return this.denyOutside(player);
        }
    }

    private boolean denyOutside(Player player) {
        this.tell((CommandSender)player, "<red>Caixas e cosm\u00e9ticos sazonais s\u00f3 funcionam nos mundos do SMP.");
        return false;
    }

    private Reward reward(String string, String string2) {
        Crate crate = this.crates.get(string.toLowerCase(Locale.ROOT));
        return crate == null ? null : crate.rewards.get(string2.toLowerCase(Locale.ROOT));
    }

    private Material material(String string, Material material) {
        Material material2 = string == null ? null : Material.matchMaterial((String)string);
        return material2 == null || !material2.isItem() ? material : material2;
    }

    private void tell(CommandSender commandSender, String string) {
        commandSender.sendMessage(MM.deserialize((Object)("<light_purple>Orbit Caixas \u00bb <reset>" + string)));
    }

    private String formatPrice(long l) {
        return BigDecimal.valueOf(l, 2).stripTrailingZeros().toPlainString();
    }

    private void registerAction(String string2, Handler handler) {
        try {
            BiFunction<Player, String, Boolean> biFunction = (player, string) -> handler.run((Player)player, (String)string);
            Object[] objectArray = new Object[]{string2, biFunction};
            this.menusType.getMethod("registerAction", String.class, BiFunction.class).invoke(this.customMenus, objectArray);
        }
        catch (Exception exception) {
            this.getLogger().warning("Falha registrando a\u00e7\u00e3o de menu " + string2 + ": " + exception.getMessage());
        }
    }

    private void registerRenderer(String string2, Renderer renderer) {
        try {
            BiFunction<Player, String, ItemStack> biFunction = (player, string) -> renderer.render((Player)player, (String)string);
            Object[] objectArray = new Object[]{string2, biFunction};
            this.menusType.getMethod("registerDynamicItem", String.class, BiFunction.class).invoke(this.customMenus, objectArray);
        }
        catch (Exception exception) {
            this.getLogger().warning("Falha registrando item din\u00e2mico " + string2 + ": " + exception.getMessage());
        }
    }

    private void registerClickHandler(String string, BiPredicate<Player, InventoryClickEvent> biPredicate) {
        try {
            this.menusType.getMethod("registerMenuClickHandler", String.class, BiPredicate.class).invoke(this.customMenus, string, biPredicate);
        }
        catch (Exception exception) {
            this.getLogger().warning("Falha registrando prote\u00e7\u00e3o do menu " + string + ": " + exception.getMessage());
        }
    }

    private String cosmeticUnlockPath(UUID uUID, String string) {
        return String.valueOf(uUID) + ".cosmetics.unlocked." + string.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
    }

    private String equipped(UUID uUID, String string) {
        return this.collectionData == null ? null : this.collectionData.getString(String.valueOf(uUID) + ".cosmetics.equipped." + string.toLowerCase(Locale.ROOT));
    }

    private boolean isSmpWorld(String string) {
        if (this.smpPlugin == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(this.smpPlugin.getClass().getMethod("isSmpWorld", String.class).invoke(this.smpPlugin, string));
        }
        catch (Exception exception) {
            return false;
        }
    }

    private Reward cosmetic(String string) {
        for (Crate crate : this.crates.values()) {
            Reward reward = crate.rewards.get(string.toLowerCase(Locale.ROOT));
            if (reward != null && !reward.cosmeticType.isBlank()) {
                return reward;
            }
            for (Reward reward2 : crate.rewards.values()) {
                if (reward2.cosmeticType.isBlank() || !reward2.cosmeticId.equalsIgnoreCase(string)) continue;
                return reward2;
            }
        }
        return null;
    }

    private boolean isUnlocked(UUID uUID, Reward reward) {
        return reward != null && this.collectionData.getBoolean(this.cosmeticUnlockPath(uUID, reward.id), false);
    }

    private boolean cosmeticAllowed(Player player, Reward reward) {
        List list = this.getConfig().getStringList("cosmetics.allowed-worlds");
        if (!list.isEmpty()) {
            return list.stream().anyMatch(string -> string.equalsIgnoreCase(player.getWorld().getName()));
        }
        return this.isSmpWorld(player.getWorld().getName());
    }

    private void provisionCosmeticMenus() {
        if (this.customMenus == null) {
            return;
        }
        if (!this.has("smp_orbit_cosmetics") && this.create("smp_orbit_cosmetics", "<gradient:#c62828:#e5b751><bold>Cosm\u00e9ticos de Natal</bold></gradient>", 4)) {
            String[][] stringArrayArray = new String[][]{{"PET", "<aqua>Pets e companheiros", "pet"}, {"SNOWFLAKE", "<light_purple>Auras", "aura"}, {"FEATHER", "<white>Rastros", "trail"}, {"LEATHER_HELMET", "<gold>Acess\u00f3rios", "accessory"}, {"FIREWORK_STAR", "<red>Efeitos", "effect"}, {"BELL", "<yellow>Gadgets", "gadget"}, {"NAME_TAG", "<green>T\u00edtulos", "title"}};
            int[] object = new int[]{10, 12, 14, 16, 20, 22, 24};
            for (int i = 0; i < stringArrayArray.length; ++i) {
                this.set("smp_orbit_cosmetics", object[i], stringArrayArray[i][0], 1, stringArrayArray[i][1], List.of("<gray>Veja os cosm\u00e9ticos desbloqueados."));
                this.action("smp_orbit_cosmetics", object[i], "left", "CUSTOM", "orbit.crates.cosmetics.category|" + stringArrayArray[i][2]);
            }
            this.set("smp_orbit_cosmetics", 31, "ARROW", 1, "<yellow>Fechar", List.of());
        }
        for (String string : List.of("pet", "aura", "trail", "accessory", "effect", "gadget", "title")) {
            String string2 = "smp_orbit_cosmetics_" + string;
            if (!this.has(string2)) {
                this.create(string2, "<gradient:#c62828:#e5b751>Cosm\u00e9ticos \u00b7 " + string + "</gradient>", 6);
            }
            int n = 0;
            HashSet<Integer> hashSet = new HashSet<Integer>();
            block2: for (Crate crate : this.crates.values()) {
                for (Reward reward : crate.rewards.values()) {
                    if (reward.cosmeticType.isBlank() || !this.cosmeticCategory(reward.cosmeticType).equals(string)) continue;
                    if (n >= 45) continue block2;
                    ArrayList<String> arrayList = new ArrayList<String>(reward.lore);
                    arrayList.add("<gray>Desbloqueio permanente ao obter na caixa.");
                    arrayList.add("<yellow>Clique para equipar ou remover.");
                    this.setStack(string2, n, reward.item(), "", arrayList, false);
                    this.action(string2, n, "left", "CUSTOM", "orbit.crates.cosmetics.toggle|" + reward.id);
                    this.setHidden(string2, n, false);
                    hashSet.add(n);
                    ++n;
                }
            }
            for (int i = 0; i < 54; ++i) {
                if (hashSet.contains(i) || i == 49) continue;
                this.removeMenuItem(string2, i);
            }
            this.set(string2, 49, "ARROW", 1, "<yellow>Voltar", List.of());
            this.action(string2, 49, "left", "CUSTOM", "orbit.crates.cosmetics.back|");
        }
    }

    private String cosmeticCategory(String string) {
        return switch (string.toLowerCase(Locale.ROOT)) {
            case "pet", "companion" -> "pet";
            case "aura", "set_aura" -> "aura";
            case "trail" -> "trail";
            case "accessory_head", "accessory_body", "accessory_hand" -> "accessory";
            case "gadget" -> "gadget";
            case "title" -> "title";
            case "kill_effect", "win_effect", "teleport_effect" -> "effect";
            default -> "effect";
        };
    }

    private void openCosmetics(Player player) {
        if (!this.requireSmp(player)) {
            return;
        }
        if (this.customMenus == null || !this.open(player, "smp_orbit_cosmetics")) {
            this.tell((CommandSender)player, "<red>Menu de cosm\u00e9ticos indispon\u00edvel; verifique o CustomMenus.");
        }
    }

    private void openCosmeticCategory(Player player, String string) {
        if (!this.requireSmp(player)) {
            return;
        }
        String string2 = "smp_orbit_cosmetics_" + string.toLowerCase(Locale.ROOT);
        if (!this.has(string2)) {
            this.provisionCosmeticMenus();
        }
        this.open(player, string2);
    }

    private void toggleCosmetic(Player player, String string) {
        String string2;
        Reward reward = this.cosmetic(string);
        if (reward == null) {
            this.tell((CommandSender)player, "<red>Cosm\u00e9tico n\u00e3o encontrado.");
            return;
        }
        if (!this.isUnlocked(player.getUniqueId(), reward)) {
            this.tell((CommandSender)player, "<red>Voc\u00ea ainda n\u00e3o desbloqueou esse cosm\u00e9tico.");
            return;
        }
        if (!this.cosmeticAllowed(player, reward)) {
            this.tell((CommandSender)player, "<red>Esse cosm\u00e9tico n\u00e3o pode ser usado neste mundo.");
            return;
        }
        String string3 = string2 = reward.cosmeticSlot.isBlank() ? reward.cosmeticType : reward.cosmeticSlot;
        if (reward.id.equalsIgnoreCase(this.equipped(player.getUniqueId(), string2))) {
            this.unequipCosmetic(player, string2);
        } else {
            this.collectionData.set(String.valueOf(player.getUniqueId()) + ".cosmetics.equipped." + string2, (Object)reward.id);
            this.saveYamlAtomic(this.collectionData, this.collectionFile);
            this.syncPlayerCosmetics(player);
            this.tell((CommandSender)player, "<green>Equipado: " + reward.name + "<green>.");
        }
        this.openCosmeticCategory(player, this.cosmeticCategory(reward.cosmeticType));
    }

    private void equipCosmetic(Player player, String string) {
        Reward reward = this.cosmetic(string);
        if (reward == null) {
            this.tell((CommandSender)player, "<red>Cosm\u00e9tico n\u00e3o encontrado.");
            return;
        }
        if (!this.isUnlocked(player.getUniqueId(), reward)) {
            this.tell((CommandSender)player, "<red>Voc\u00ea ainda n\u00e3o desbloqueou esse cosm\u00e9tico.");
            return;
        }
        if (!this.cosmeticAllowed(player, reward)) {
            this.tell((CommandSender)player, "<red>Esse cosm\u00e9tico n\u00e3o pode ser usado neste mundo.");
            return;
        }
        String string2 = reward.cosmeticSlot.isBlank() ? reward.cosmeticType : reward.cosmeticSlot;
        this.collectionData.set(String.valueOf(player.getUniqueId()) + ".cosmetics.equipped." + string2, (Object)reward.id);
        this.saveYamlAtomic(this.collectionData, this.collectionFile);
        this.syncPlayerCosmetics(player);
        this.tell((CommandSender)player, "<green>Equipado: " + reward.name + "<green>.");
    }

    private void unequipCosmetic(Player player, String string) {
        String string2 = string.toLowerCase(Locale.ROOT);
        if (this.collectionData.getConfigurationSection(String.valueOf(player.getUniqueId()) + ".cosmetics.equipped") == null || this.equipped(player.getUniqueId(), string2) == null) {
            this.tell((CommandSender)player, "<yellow>N\u00e3o h\u00e1 cosm\u00e9tico equipado nessa categoria.");
            return;
        }
        this.collectionData.set(String.valueOf(player.getUniqueId()) + ".cosmetics.equipped." + string2, null);
        this.saveYamlAtomic(this.collectionData, this.collectionFile);
        this.syncPlayerCosmetics(player);
        this.tell((CommandSender)player, "<green>Cosm\u00e9tico removido.");
    }

    private void useGadget(Player player, String string) {
        if (!this.requireSmp(player)) {
            return;
        }
        Reward reward = this.cosmetic(string);
        if (reward == null || !reward.cosmeticType.equalsIgnoreCase("gadget") || !this.isUnlocked(player.getUniqueId(), reward)) {
            this.tell((CommandSender)player, "<red>Gadget n\u00e3o encontrado ou ainda bloqueado.");
            return;
        }
        String string2 = String.valueOf(player.getUniqueId()) + ":" + reward.id;
        long l = System.currentTimeMillis();
        long l2 = this.getConfig().getLong("cosmetics.gadget-cooldown-ms", 15000L);
        long l3 = this.gadgetCooldowns.getOrDefault(string2, 0L);
        if (l3 > l) {
            this.tell((CommandSender)player, "<yellow>Aguarde " + Math.max(1L, (l3 - l + 999L) / 1000L) + "s para usar novamente.");
            return;
        }
        this.gadgetCooldowns.put(string2, l + l2);
        Location location = player.getLocation().add(0.0, 1.0, 0.0);
        if (reward.id.equalsIgnoreCase("sino_desejos")) {
            player.playSound(location, Sound.BLOCK_BELL_USE, 0.8f, 1.2f);
            location.getWorld().spawnParticle(Particle.NOTE, location, 10, 0.45, 0.45, 0.45, 0.01);
            location.getWorld().spawnParticle(Particle.END_ROD, location, 8, 0.35, 0.4, 0.35, 0.01);
        } else if (reward.id.equalsIgnoreCase("presente_misterioso")) {
            player.playSound(location, Sound.BLOCK_CHEST_OPEN, 0.7f, 1.2f);
            ItemStack itemStack = reward.item();
            ItemDisplay itemDisplay2 = (ItemDisplay)player.getWorld().spawn(location, ItemDisplay.class, itemDisplay -> {
                itemDisplay.setItemStack(itemStack);
                itemDisplay.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                itemDisplay.setBillboard(Display.Billboard.CENTER);
                itemDisplay.setGravity(false);
                itemDisplay.setInvulnerable(true);
                itemDisplay.setSilent(true);
                itemDisplay.setPersistent(false);
                itemDisplay.setTransformation(new Transformation(new Vector3f(-0.35f, -0.35f, -0.35f), new Quaternionf(), new Vector3f(0.7f, 0.7f, 0.7f), new Quaternionf()));
            });
            Bukkit.getScheduler().runTaskLater((Plugin)this, () -> {
                if (!itemDisplay2.isDead()) {
                    itemDisplay2.getWorld().spawnParticle(Particle.FIREWORK, itemDisplay2.getLocation(), 22, 0.5, 0.5, 0.5, 0.02);
                    itemDisplay2.getWorld().spawnParticle(Particle.SNOWFLAKE, itemDisplay2.getLocation(), 18, 0.4, 0.5, 0.4, 0.01);
                    itemDisplay2.remove();
                }
            }, 24L);
        } else {
            player.playSound(location, Sound.BLOCK_CHEST_OPEN, 0.7f, 1.3f);
            location.getWorld().spawnParticle(Particle.FIREWORK, location, 16, 0.5, 0.5, 0.5, 0.02);
            location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 14, 0.45, 0.5, 0.45, 0.01);
        }
    }

    private void tickCosmetics() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.syncPlayerCosmetics(player);
        }
    }

    private void syncAllCosmetics() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.syncPlayerCosmetics(player);
        }
    }

    private void syncPlayerCosmetics(Player player) {
        Object object2;
        Object object322;
        UUID uUID2 = player.getUniqueId();
        if (!player.isOnline() || !this.isSmpWorld(player.getWorld().getName())) {
            this.trailLocations.remove(uUID2);
            this.removeCosmeticDisplays(uUID2);
            return;
        }
        ConfigurationSection configurationSection = this.collectionData.getConfigurationSection(String.valueOf(uUID2) + ".cosmetics.equipped");
        HashMap hashMap = new HashMap();
        if (configurationSection != null) {
            for (Object object322 : configurationSection.getKeys(false)) {
                object2 = configurationSection.getString((String)object322, "");
                Reward object4 = this.cosmetic((String)object2);
                if (object4 == null || !this.isUnlocked(uUID2, object4) || !this.cosmeticAllowed(player, object4) || !List.of("pet", "companion", "accessory_head", "accessory_body", "accessory_hand").contains(object4.cosmeticType.toLowerCase(Locale.ROOT))) continue;
                hashMap.put(object322, object2);
            }
        }
        Map map = this.cosmeticDisplays.computeIfAbsent(uUID2, uUID -> new HashMap());
        object322 = map.entrySet().iterator();
        while (object322.hasNext()) {
            object2 = (Map.Entry)object322.next();
            if (hashMap.containsKey(object2.getKey())) continue;
            Entity entity = this.findEntity((UUID)object2.getValue());
            if (entity != null) {
                entity.remove();
            }
            object322.remove();
        }
        for (Map.Entry entry : hashMap.entrySet()) {
            ItemDisplay itemDisplay2;
            Reward reward = this.cosmetic((String)entry.getValue());
            Entity entity = this.findEntity((UUID)map.get(entry.getKey()));
            if (!(entity instanceof ItemDisplay) || (itemDisplay2 = (ItemDisplay)entity).isDead()) {
                if (entity != null) {
                    entity.remove();
                }
                ItemDisplay itemDisplay3 = (ItemDisplay)player.getWorld().spawn(player.getLocation(), ItemDisplay.class, itemDisplay -> {
                    itemDisplay.setItemStack(reward.item());
                    itemDisplay.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    itemDisplay.setBillboard(Display.Billboard.FIXED);
                    itemDisplay.setGravity(false);
                    itemDisplay.setInvulnerable(true);
                    itemDisplay.setSilent(true);
                    itemDisplay.setPersistent(false);
                    itemDisplay.getPersistentDataContainer().set(this.cosmeticDisplayMarker, PersistentDataType.STRING, (Object)player.getUniqueId().toString());
                    float f = reward.cosmeticType.equalsIgnoreCase("pet") || reward.cosmeticType.equalsIgnoreCase("companion") ? 0.55f : 0.7f;
                    itemDisplay.setTransformation(new Transformation(new Vector3f(-0.5f, -0.5f, -0.5f), new Quaternionf(), new Vector3f(f, f, f), new Quaternionf()));
                });
                map.put((String)entry.getKey(), itemDisplay3.getUniqueId());
                entity = itemDisplay3;
            }
            entity.teleport(this.cosmeticLocation(player, (String)entry.getKey(), reward));
        }
        this.tickParticles(player, configurationSection);
    }

    private Location cosmeticLocation(Player player, String string, Reward reward) {
        Location location = player.getLocation().clone();
        double d = Math.toRadians(location.getYaw());
        double d2 = -Math.sin(d);
        double d3 = Math.cos(d);
        double d4 = Math.cos(d);
        double d5 = Math.sin(d);
        double d6 = Math.sin((double)System.currentTimeMillis() / 330.0) * 0.045;
        String string2 = reward.cosmeticType.toLowerCase(Locale.ROOT);
        if (string2.equals("pet") || string2.equals("companion")) {
            location.add(-d2 * 0.85, -0.25 + d6, -d3 * 0.85);
        } else if (string2.equals("accessory_head")) {
            location.add(0.0, 2.12, 0.0);
        } else if (string2.equals("accessory_body")) {
            location.add(-d2 * 0.24, 1.22, -d3 * 0.24);
        } else {
            location.add(d4 * 0.55, 1.2, d5 * 0.55);
        }
        location.setPitch(0.0f);
        return location;
    }

    private void tickParticles(Player player, ConfigurationSection configurationSection) {
        String string;
        boolean bl;
        Location location;
        if (configurationSection == null) {
            return;
        }
        String string2 = configurationSection.getString("aura", "");
        String string3 = configurationSection.getString("trail", "");
        if (!string2.isBlank() && string2.contains("aurora_natal")) {
            location = player.getLocation().add(0.0, 0.9, 0.0);
            location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 2, 0.38, 0.55, 0.38, 0.005);
            location.getWorld().spawnParticle(Particle.END_ROD, location.clone().add(0.0, 0.55, 0.0), 1, 0.45, 0.3, 0.45, 0.005);
            location.getWorld().spawnParticle(Particle.FIREWORK, location, 1, 0.4, 0.45, 0.4, 0.005);
        }
        location = player.getLocation();
        Location location2 = this.trailLocations.put(player.getUniqueId(), location.clone());
        boolean bl2 = bl = location2 != null && location2.getWorld() != null && location2.getWorld().equals((Object)location.getWorld()) && location2.distanceSquared(location) < 64.0 && this.square(location2.getX() - location.getX()) + this.square(location2.getZ() - location.getZ()) >= 0.0036;
        if (!string3.isBlank() && bl) {
            string = player.getLocation().add(0.0, 0.08, 0.0);
            if (string3.contains("rastro_estrelas")) {
                player.getWorld().spawnParticle(Particle.FIREWORK, (Location)string, 1, 0.18, 0.04, 0.18, 0.005);
                player.getWorld().spawnParticle(Particle.END_ROD, (Location)string, 1, 0.15, 0.04, 0.15, 0.005);
            } else if (string3.contains("pegadas_polo_norte")) {
                player.getWorld().spawnParticle(Particle.SNOWFLAKE, (Location)string, 2, 0.18, 0.04, 0.18, 0.005);
            }
        }
        if (!(string = configurationSection.getString("set_aura", "")).isBlank() && this.wearingSet(player, string)) {
            player.getWorld().spawnParticle(string.equals("guardian_nevasca") ? Particle.SNOWFLAKE : Particle.FIREWORK, player.getLocation().add(0.0, 1.0, 0.0), 2, 0.4, 0.75, 0.4, 0.005);
        }
    }

    private double square(double d) {
        return d * d;
    }

    private boolean wearingSet(Player player, String string) {
        String string2 = string.equals("guardian_nevasca") ? "sazonal.natal.2026.guardian." : "sazonal.natal.2026.solstice.";
        int n = 0;
        for (ItemStack itemStack : player.getInventory().getArmorContents()) {
            String string3;
            if (itemStack == null || !itemStack.hasItemMeta() || (string3 = (String)itemStack.getItemMeta().getPersistentDataContainer().get(this.cosmeticId, PersistentDataType.STRING)) == null || !string3.startsWith(string2)) continue;
            ++n;
        }
        return n == 4;
    }

    private List<String> cosmeticIds() {
        return this.crates.values().stream().flatMap(crate -> crate.rewards.values().stream()).filter(reward -> !reward.cosmeticType.isBlank()).map(reward -> reward.id).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private void removeCosmeticDisplays(UUID uUID) {
        Map<String, UUID> map = this.cosmeticDisplays.remove(uUID);
        if (map == null) {
            return;
        }
        for (UUID uUID2 : map.values()) {
            Entity entity = this.findEntity(uUID2);
            if (entity == null) continue;
            entity.remove();
        }
    }

    private Entity findEntity(UUID uUID) {
        return uUID == null ? null : Bukkit.getEntity((UUID)uUID);
    }

    private void refreshMenu(Player player) {
        try {
            this.menusType.getMethod("refreshMenu", Player.class).invoke(this.customMenus, player);
        }
        catch (Exception exception) {
            this.getLogger().fine("Atualiza\u00e7\u00e3o da roleta indispon\u00edvel: " + exception.getMessage());
        }
    }

    private Object call(String string, Class<?>[] classArray, Object ... objectArray) {
        try {
            return this.menusType.getMethod(string, classArray).invoke(this.customMenus, objectArray);
        }
        catch (Exception exception) {
            return null;
        }
    }

    private boolean has(String string) {
        return Boolean.TRUE.equals(this.call("hasMenu", new Class[]{String.class}, string));
    }

    private boolean create(String string, String string2, int n) {
        return Boolean.TRUE.equals(this.call("createMenu", new Class[]{String.class, String.class, Integer.TYPE}, string, string2, n));
    }

    private void set(String string, int n, String string2, int n2, String string3, List<String> list) {
        this.call("setItem", new Class[]{String.class, Integer.TYPE, String.class, Integer.TYPE, String.class, List.class}, string, n, string2, n2, string3, list);
    }

    private void setStack(String string, int n, ItemStack itemStack, String string2, List<String> list, boolean bl) {
        this.call("setItemStack", new Class[]{String.class, Integer.TYPE, ItemStack.class, String.class, List.class, Boolean.TYPE}, string, n, itemStack, string2, list, bl);
    }

    private void action(String string, int n, String string2, String string3, String string4) {
        this.call("addItemAction", new Class[]{String.class, Integer.TYPE, String.class, String.class, String.class}, string, n, string2, string3, string4);
    }

    private boolean open(Player player, String string) {
        return Boolean.TRUE.equals(this.call("openMenu", new Class[]{Player.class, String.class}, player, string));
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string2, String[] stringArray) {
        if (command.getName().equalsIgnoreCase("cosmeticos")) {
            if (stringArray.length == 1) {
                return List.of("menu", "equipar", "desequipar", "usar").stream().filter(string -> string.startsWith(stringArray[0].toLowerCase(Locale.ROOT))).toList();
            }
            if (stringArray.length == 2 && (stringArray[0].equalsIgnoreCase("equipar") || stringArray[0].equalsIgnoreCase("usar"))) {
                return this.cosmeticIds().stream().toList();
            }
            if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("desequipar")) {
                return List.of("pet", "aura", "trail", "accessory_head", "accessory_body", "accessory_hand", "effect", "gadget", "title");
            }
            return List.of();
        }
        if (stringArray.length == 1) {
            return List.of("loja", "abrir", "kit", "sazonal", "chave", "recompensa", "reload", "admin", "ajuda").stream().filter(string -> string.startsWith(stringArray[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("abrir")) {
            return this.crates.keySet().stream().toList();
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("chave")) {
            return List.of("dar");
        }
        if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("chave") && stringArray[1].equalsIgnoreCase("dar")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        if (stringArray.length == 4 && stringArray[0].equalsIgnoreCase("chave") && stringArray[1].equalsIgnoreCase("dar")) {
            return this.crates.keySet().stream().toList();
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("recompensa")) {
            return List.of("dar");
        }
        if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("recompensa") && stringArray[1].equalsIgnoreCase("dar")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        if (stringArray.length == 4 && stringArray[0].equalsIgnoreCase("recompensa") && stringArray[1].equalsIgnoreCase("dar")) {
            return this.crates.keySet().stream().toList();
        }
        if (stringArray.length == 5 && stringArray[0].equalsIgnoreCase("recompensa") && stringArray[1].equalsIgnoreCase("dar")) {
            Crate crate = this.crates.get(stringArray[3].toLowerCase(Locale.ROOT));
            return crate == null ? List.of() : crate.rewards.keySet().stream().toList();
        }
        if (stringArray.length == 6 && stringArray[0].equalsIgnoreCase("recompensa") && stringArray[1].equalsIgnoreCase("dar")) {
            return List.of("1", "2", "5", "10");
        }
        return List.of();
    }

    private static final class Opening {
        final UUID player;
        final String crate;
        final String reward;
        final String transaction;
        String stage;
        int frame;
        boolean revealed;
        BukkitTask task;

        Opening(UUID uUID, String string, String string2, String string3, String string4) {
            this.player = uUID;
            this.crate = string;
            this.reward = string2;
            this.transaction = string3;
            this.stage = string4;
        }
    }

    private static interface Handler {
        public boolean run(Player var1, String var2);
    }

    private static interface Renderer {
        public ItemStack render(Player var1, String var2);
    }

    private record Crate(String id, String display, Material icon, String keyName, Material keyMaterial, String keyItemModel, List<String> keyLore, boolean purchaseEnabled, String currency, long priceCents, Map<String, Reward> rewards) {
    }

    private final class Reward {
        final String id;
        final String name;
        final String itemModel;
        final String equipmentModel;
        final String equipmentSlot;
        final String cosmeticId;
        final String cosmeticType;
        final String cosmeticSlot;
        final String rarity;
        final Material material;
        final int amount;
        final List<String> lore;
        final double weight;
        final ConfigurationSection enchants;
        final OrbitCrates this$0;

        Reward(OrbitCrates orbitCrates, OrbitCrates orbitCrates2, String string, Material material, int n, String string2, List<String> list, String string3, String string4, String string5, String string6, String string7, String string8, String string9, double d, ConfigurationSection configurationSection) {
            Objects.requireNonNull(orbitCrates);
            OrbitCrates orbitCrates3 = orbitCrates2;
            Objects.requireNonNull(orbitCrates3);
            this.this$0 = orbitCrates3;
            this.id = string;
            this.material = material;
            this.amount = n;
            this.name = string2;
            this.lore = List.copyOf(list);
            this.itemModel = string3;
            this.equipmentModel = string4 == null ? "" : string4;
            this.equipmentSlot = string5 == null ? "" : string5;
            this.cosmeticId = string6;
            this.cosmeticType = string7 == null ? "" : string7;
            this.cosmeticSlot = string8 == null ? "" : string8;
            this.rarity = string9;
            this.weight = d;
            this.enchants = configurationSection;
        }

        ItemStack item() {
            return this.this$0.findCosmetic(this);
        }
    }

    private record CatalogEntry(String rewardId, ItemStack item) {
    }
}
