/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.destroystokyo.paper.profile.PlayerProfile
 *  io.papermc.paper.event.player.AsyncChatEvent
 *  me.neznamy.tab.api.TabAPI
 *  me.neznamy.tab.api.TabPlayer
 *  me.neznamy.tab.api.event.EventHandler
 *  me.neznamy.tab.api.event.plugin.TabLoadEvent
 *  me.neznamy.tab.api.placeholder.PlaceholderManager
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  net.kyori.adventure.text.format.TextDecoration
 *  org.bukkit.BanEntry
 *  org.bukkit.BanList$Type
 *  org.bukkit.Bukkit
 *  org.bukkit.ChatColor
 *  org.bukkit.GameMode
 *  org.bukkit.Location
 *  org.bukkit.Material
 *  org.bukkit.NamespacedKey
 *  org.bukkit.Statistic
 *  org.bukkit.World
 *  org.bukkit.ban.ProfileBanList
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.block.Action
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.event.inventory.InventoryDragEvent
 *  org.bukkit.event.player.PlayerChangedWorldEvent
 *  org.bukkit.event.player.PlayerCommandPreprocessEvent
 *  org.bukkit.event.player.PlayerInteractEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerMoveEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.event.server.ServerListPingEvent
 *  org.bukkit.generator.WorldInfo
 *  org.bukkit.inventory.EquipmentSlot
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.InventoryHolder
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.permissions.PermissionAttachment
 *  org.bukkit.persistence.PersistentDataType
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.ServicePriority
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.profile.PlayerProfile
 */
package net.redeorbit.admin;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import me.neznamy.tab.api.TabAPI;
import me.neznamy.tab.api.TabPlayer;
import me.neznamy.tab.api.event.EventHandler;
import me.neznamy.tab.api.event.plugin.TabLoadEvent;
import me.neznamy.tab.api.placeholder.PlaceholderManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.redeorbit.admin.AdminMode;
import net.redeorbit.admin.FloatingDisplays;
import net.redeorbit.admin.FloatingNameplates;
import net.redeorbit.admin.LobbyBuilder;
import net.redeorbit.admin.ModeStats;
import net.redeorbit.admin.OrbiesCommand;
import net.redeorbit.admin.OrbiesLedger;
import net.redeorbit.admin.OrbiesService;
import net.redeorbit.admin.OrbitCommands;
import net.redeorbit.admin.OrbitEntrances;
import net.redeorbit.admin.OrbitLobby;
import net.redeorbit.admin.OrbitPromotions;
import net.redeorbit.admin.OrbitVoiceExpansion;
import net.redeorbit.admin.PlayerInventoryViewer;
import net.redeorbit.admin.RankingHolograms;
import net.redeorbit.admin.ResourcePackDelivery;
import net.redeorbit.admin.WorldClouds;
import net.redeorbit.admin.WorldInventories;
import net.redeorbit.admin.WorldRules;
import org.bukkit.BanEntry;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.ban.ProfileBanList;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.generator.WorldInfo;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.profile.PlayerProfile;

public final class OrbitAdmin
extends JavaPlugin
implements Listener,
TabCompleter {
    private NamespacedKey starKey;
    private NamespacedKey preferenceKey;
    private NamespacedKey starStoredKey;
    private OrbitLobby lobby;
    private ModeStats modeStats;
    private WorldInventories worldInventories;
    private WorldRules worldRules;
    private OrbitCommands orbitCommands;
    private FloatingNameplates nameplates;
    private OrbitEntrances entrances;
    private OrbitPromotions promotions;
    private AdminMode adminMode;
    private ResourcePackDelivery resourcePackDelivery;
    private WorldClouds worldClouds;
    private OrbitVoiceExpansion voiceExpansion;
    private FloatingDisplays floatingDisplays;
    private PlayerInventoryViewer inventoryViewer;
    private OrbiesLedger orbiesLedger;
    private File serverListFile;
    private YamlConfiguration serverListConfig;
    private PlaceholderManager tabPlaceholderManager;
    private final Set<String> modePlaceholders = new LinkedHashSet<String>();
    private EventHandler<TabLoadEvent> tabLoadHandler;
    private final Set<UUID> vanished = new HashSet<UUID>();
    private final Set<UUID> afkPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> chatGroups = new ConcurrentHashMap<UUID, String>();
    private final Map<UUID, Pending> pending = new HashMap<UUID, Pending>();
    private final Set<String> voicechatDisabledWorlds = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
    private final Map<UUID, PermissionAttachment> voicechatRestrictions = new HashMap<UUID, PermissionAttachment>();

    private static Component text(String string) {
        return Component.text((String)string, (TextColor)NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
    }

    void tell(Player player, String string) {
        player.sendMessage(Component.text((String)"Orbit \u00bb ", (TextColor)NamedTextColor.LIGHT_PURPLE).append(OrbitAdmin.text(string)));
    }

    public Location getModeSpawnPoint(String string) {
        return this.lobby == null ? null : this.lobby.modeSpawnPoint(string);
    }

    public boolean setModeSpawnPoint(String string, Location location) {
        return this.lobby != null && this.lobby.saveModeSpawnPoint(string, location);
    }

    public String resolveGameMode(World world) {
        return this.lobby == null ? null : this.lobby.gameMode(world);
    }

    public List<String> getGameModeIds() {
        return this.lobby == null ? List.of() : this.lobby.modeIds();
    }

    boolean queueAdminTeleport(Player player, Player player2) {
        return this.lobby != null && this.lobby.queueAdminTeleport(player, player2);
    }

    private boolean allowed(Player player, String string) {
        if (player.hasPermission("orbitadmin.open") && player.hasPermission("orbitadmin." + string)) {
            return true;
        }
        this.tell(player, "Voc\u00ea n\u00e3o tem permiss\u00e3o para esta a\u00e7\u00e3o.");
        return false;
    }

    public void onEnable() {
        this.saveDefaultConfig();
        this.serverListFile = new File(this.getDataFolder(), "server-list.yml");
        if (!this.serverListFile.exists()) {
            this.saveResource("server-list.yml", false);
        }
        this.reloadServerListConfig();
        this.orbiesLedger = new OrbiesLedger(this);
        this.getServer().getServicesManager().register(OrbiesService.class, (Object)this.orbiesLedger, (Plugin)this, ServicePriority.Normal);
        Objects.requireNonNull(this.getCommand("orbies")).setExecutor((CommandExecutor)new OrbiesCommand(this.orbiesLedger));
        this.voicechatDisabledWorlds.addAll(this.getConfig().getStringList("voicechat-disabled-worlds"));
        this.starKey = new NamespacedKey((Plugin)this, "admin_star");
        this.preferenceKey = new NamespacedKey((Plugin)this, "star_seen");
        this.starStoredKey = new NamespacedKey((Plugin)this, "admin_star_stored");
        this.getServer().getPluginManager().registerEvents((Listener)this, (Plugin)this);
        for (String string : List.of("admin", "gm", "kick", "ban", "tempban", "unban", "tp", "bring", "fly", "vanish", "spawn", "jogadores", "bans", "lobby", "setlobby", "modos", "mundo", "pvp", "build", "construirlobby", "textura", "operm", "adminmode", "god", "flutuante", "inventario", "clouds", "sb", "afk")) {
            Objects.requireNonNull(this.getCommand(string)).setTabCompleter((TabCompleter)this);
        }
        this.getServer().getScheduler().runTaskTimer((Plugin)this, () -> this.afkPlayers.removeIf(uUID -> {
            Player player = Bukkit.getPlayer((UUID)uUID);
            if (player == null) {
                return true;
            }
            player.resetIdleDuration();
            return false;
        }), 300L, 300L);
        this.adminMode = new AdminMode(this);
        this.resourcePackDelivery = new ResourcePackDelivery(this);
        this.resourcePackDelivery.start();
        this.worldClouds = new WorldClouds(this, this.resourcePackDelivery);
        Objects.requireNonNull(this.getCommand("clouds")).setExecutor((CommandExecutor)this.worldClouds);
        this.getCommand("clouds").setTabCompleter((TabCompleter)this.worldClouds);
        this.lobby = new OrbitLobby(this);
        this.getServer().getScheduler().runTaskTimer((Plugin)this, this::refreshChatGroups, 1L, 20L);
        this.modeStats = new ModeStats(this, this.lobby);
        Objects.requireNonNull(this.getCommand("rkstats")).setExecutor((CommandExecutor)this.modeStats);
        this.getCommand("rkstats").setTabCompleter((TabCompleter)this.modeStats);
        this.floatingDisplays = new FloatingDisplays(this);
        Objects.requireNonNull(this.getCommand("flutuante")).setExecutor((CommandExecutor)this.floatingDisplays);
        this.getCommand("flutuante").setTabCompleter((TabCompleter)this.floatingDisplays);
        this.inventoryViewer = new PlayerInventoryViewer(this);
        Objects.requireNonNull(this.getCommand("inventario")).setExecutor((CommandExecutor)this.inventoryViewer);
        this.getCommand("inventario").setTabCompleter((TabCompleter)this.inventoryViewer);
        this.worldInventories = new WorldInventories(this, this.lobby);
        this.worldRules = new WorldRules(this);
        this.orbitCommands = new OrbitCommands(this);
        for (String string : List.of("dar", "speed", "flyspeed", "gfly", "regra", "fome", "dano", "luz", "curar", "comida", "hora", "clima", "reparar", "bauender", "orbit")) {
            Objects.requireNonNull(this.getCommand(string)).setExecutor((CommandExecutor)this.orbitCommands);
            this.getCommand(string).setTabCompleter((TabCompleter)this.orbitCommands);
        }
        this.entrances = new OrbitEntrances(this);
        this.setupCustomMenuModeCounts();
        this.setupTabPlaceholders();
        if (Bukkit.getPluginManager().getPlugin("TAB") != null) {
            this.tabLoadHandler = tabLoadEvent -> this.setupTabPlaceholders();
            TabAPI.getInstance().getEventBus().register(TabLoadEvent.class, this.tabLoadHandler);
        }
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") != null) {
            this.promotions = new OrbitPromotions(this);
        }
        this.nameplates = new FloatingNameplates(this);
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            this.voiceExpansion = new OrbitVoiceExpansion(this);
            this.voiceExpansion.register();
        }
        this.getServer().getScheduler().runTask((Plugin)this, () -> {
            if (Bukkit.getPluginManager().isPluginEnabled("FancyHolograms") && RankingHolograms.seed(this)) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)"fancyholograms reload");
            }
            this.setupPermissions();
            this.setupStatsPermissions();
            this.setupRoleCommandsAndVoice();
            if (!this.getConfig().getBoolean("lobby-permissions-installed", false) && Bukkit.getPluginManager().getPlugin("LuckPerms") != null) {
                for (String object : List.of("dono", "admin")) {
                    Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group " + object + " permission set orbitlobby.manage true"));
                }
                this.getConfig().set("lobby-permissions-installed", (Object)true);
                this.saveConfig();
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                this.initialStar(player);
                this.updateVoicechatPermissions(player);
            }
        });
        Menu menu = this.menu(UUID.randomUUID(), "Orbit: valida\u00e7\u00e3o", 27);
        this.button(menu, 0, Material.NETHER_STAR, "Painel", "open", null, "Clique direito para abrir");
        if (!this.isStar(this.star())) {
            throw new IllegalStateException("Identificador da estrela inv\u00e1lido");
        }
        this.getLogger().info("Painel e estrela inicializados. Estrela remov\u00edvel; slot 9 protegido contra substitui\u00e7\u00e3o.");
    }

    WorldRules worldRules() {
        return this.worldRules;
    }

    ModeStats modeStats() {
        return this.modeStats;
    }

    boolean voicechatDisabledFor(Player player) {
        return this.voicechatDisabledWorlds.contains(player.getWorld().getName());
    }

    boolean worldModeProfilesChanged(List<World> list) {
        return this.worldInventories == null || this.worldInventories.profilesChanged(list);
    }

    boolean runGameRule(CommandSender commandSender, String[] stringArray) {
        return this.orbitCommands.gamerule(commandSender, stringArray);
    }

    private void setupPermissions() {
        if (!this.getConfig().getBoolean("setup-luckperms", true) || Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            return;
        }
        for (String string : List.of("dono", "admin", "suporte")) {
            ArrayList<String> arrayList = new ArrayList<String>(List.of("open", "kick", "protected"));
            if (!string.equals("suporte")) {
                arrayList.addAll(List.of("gamemode", "teleport", "ban", "unban", "fly", "vanish", "spawn"));
            }
            if (string.equals("dono")) {
                arrayList.addAll(List.of("override", "reload"));
            }
            for (String string2 : arrayList) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group " + string + " permission set orbitadmin." + string2 + " true"));
            }
        }
        this.getConfig().set("setup-luckperms", (Object)false);
        this.saveConfig();
    }

    private void setupStatsPermissions() {
        if (!this.getConfig().getBoolean("setup-rkstats-permission-v1", false) && Bukkit.getPluginManager().getPlugin("LuckPerms") != null) {
            for (String string : List.of("dono", "admin")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group " + string + " permission set orbitadmin.stats.reset true"));
            }
            this.getConfig().set("setup-rkstats-permission-v1", (Object)true);
            this.saveConfig();
        }
    }

    private void setupRoleCommandsAndVoice() {
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            return;
        }
        if (!this.getConfig().getBoolean("setup-staff-permissions-v2", false)) {
            for (String object : List.of("open", "kick", "protected", "gamemode", "teleport", "fly", "vanish", "ban", "unban")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group mod permission set orbitadmin." + object + " true"));
            }
            for (String string : List.of("open", "kick", "protected", "gamemode", "teleport")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group suporte permission set orbitadmin." + string + " true"));
            }
            for (String string : List.of("ban", "unban", "fly", "vanish", "override", "reload", "give", "worldrules", "inventory", "heal", "repair")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group suporte permission set orbitadmin." + string + " false"));
            }
            for (String string : List.of("orbitadmin.*", "orbitlobby.manage", "orbitdisplay.manage")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group suporte permission set " + string + " false"));
            }
            this.getConfig().set("setup-staff-permissions-v2", (Object)true);
            this.getLogger().info("Permissoes de suporte atualizadas: gamemode, teleporte e kick; sem ban, OP ou permissao ampla.");
        }
        if (!this.getConfig().getBoolean("setup-nametag-permissions", false)) {
            for (String string : List.of("dono", "admin", "mod", "suporte", "parceiro", "oblivion", "quasar", "astral", "eclipse")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group " + string + " permission set orbit.nametag." + string + " true"));
            }
            this.getConfig().set("setup-nametag-permissions", (Object)true);
        }
        if (!this.getConfig().getBoolean("setup-plugin-wildcard-admin-permissions", false)) {
            for (String string : List.of("dono", "admin")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group " + string + " permission set * true"));
            }
            Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)"lp group admin permission set orbitadmin.override false");
            this.getConfig().set("setup-plugin-wildcard-admin-permissions", (Object)true);
            this.getLogger().info("Permissoes de plugins atuais e futuros configuradas para dono e admin.");
        }
        if (!this.getConfig().getBoolean("setup-exclusive-nametag-ranks", false)) {
            Iterator<String> iterator = List.of("dono", "admin", "mod", "suporte", "parceiro", "oblivion", "quasar", "astral", "eclipse");
            for (String string : List.of("dono", "admin")) {
                Iterator iterator2 = iterator.iterator();
                while (iterator2.hasNext()) {
                    String string2 = (String)iterator2.next();
                    Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group " + string + " permission set orbit.nametag." + string2 + " " + string.equals(string2)));
                }
            }
            this.getConfig().set("setup-exclusive-nametag-ranks", (Object)true);
            this.getLogger().info("Permissoes de nametag exclusivas configuradas para dono e admin.");
        }
        if (!this.getConfig().getBoolean("setup-vanilla-admin-commands", false)) {
            for (String string : List.of("dono", "admin")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group " + string + " permission set minecraft.command.* true"));
            }
            this.getConfig().set("setup-vanilla-admin-commands", (Object)true);
            this.getLogger().info("Permiss\u00f5es de comandos vanilla configuradas para dono e admin.");
        }
        if (!this.getConfig().getBoolean("setup-default-voicechat-permissions", false)) {
            for (String string : List.of("voicechat.speak", "voicechat.listen", "voicechat.groups")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp group default permission set " + string + " true"));
            }
            this.getConfig().set("setup-default-voicechat-permissions", (Object)true);
            this.getLogger().info("Permiss\u00f5es de voz configuradas para o grupo default.");
        }
        this.saveConfig();
    }

    private void setupTabPlaceholders() {
        if (Bukkit.getPluginManager().getPlugin("TAB") == null) {
            return;
        }
        try {
            if (this.tabPlaceholderManager != null) {
                try {
                    for (String object2 : List.of("%orbit_kills%", "%orbit_deaths%", "%orbit_playtime%", "%orbit_kd%", "%orbit_killstreak%", "%orbit_rk_level%", "%orbit_rk_level_bar%", "%orbit_rk_level_progress%", "%orbit_orbies%")) {
                        this.tabPlaceholderManager.unregisterPlaceholder(object2);
                    }
                    for (String string : this.modePlaceholders) {
                        this.tabPlaceholderManager.unregisterPlaceholder(string);
                    }
                }
                catch (Throwable throwable) {
                    // empty catch block
                }
            }
            this.modePlaceholders.clear();
            this.tabPlaceholderManager = TabAPI.getInstance().getPlaceholderManager();
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_kills%", 1000, tabPlayer -> this.modeStat((TabPlayer)tabPlayer, "kills"));
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_deaths%", 1000, tabPlayer -> this.modeStat((TabPlayer)tabPlayer, "deaths"));
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_playtime%", 1000, this::playtime);
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_kd%", 1000, this::killDeathRatio);
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_killstreak%", 500, this::killStreak);
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_rk_level%", 1000, tabPlayer -> this.randomKitsStat((TabPlayer)tabPlayer, "getLevel"));
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_rk_level_bar%", 1000, tabPlayer -> this.randomKitsStat((TabPlayer)tabPlayer, "getLevelBar"));
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_rk_level_progress%", 1000, tabPlayer -> this.randomKitsStat((TabPlayer)tabPlayer, "getLevelProgress"));
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_orbies%", 1000, tabPlayer -> Long.toString(this.orbiesLedger.balance(tabPlayer.getUniqueId())));
            LinkedHashSet<String> linkedHashSet = new LinkedHashSet<String>(this.lobby.modeIds());
            linkedHashSet.addAll(List.of("skywars", "bedwars", "arenapvp", "randomkits"));
            Iterator iterator = linkedHashSet.iterator();
            while (iterator.hasNext()) {
                String string = (String)iterator.next();
                String string2 = "%orbit_mode_" + string + "%";
                this.tabPlaceholderManager.registerPlayerPlaceholder(string2, 1000, tabPlayer -> this.lobby.modeOnline(string));
                this.modePlaceholders.add(string2);
            }
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_current_mode%", 1000, this::currentMode);
            this.modePlaceholders.add("%orbit_current_mode%");
            this.tabPlaceholderManager.registerPlayerPlaceholder("%orbit_scoreboard_enabled%", 1000, this::scoreboardEnabled);
            this.modePlaceholders.add("%orbit_scoreboard_enabled%");
        }
        catch (Throwable throwable) {
            this.getLogger().log(Level.WARNING, "N\u00e3o foi poss\u00edvel registrar stats do scoreboard TAB", throwable);
            this.tabPlaceholderManager = null;
        }
    }

    private void reloadServerListConfig() {
        this.serverListConfig = YamlConfiguration.loadConfiguration((File)this.serverListFile);
    }

    @org.bukkit.event.EventHandler(priority=EventPriority.HIGHEST)
    public void customizeServerListPing(ServerListPingEvent serverListPingEvent) {
        if (this.serverListConfig == null || !this.serverListConfig.getBoolean("enabled", true)) {
            return;
        }
        long l = System.currentTimeMillis();
        long l2 = Math.max(50L, this.serverListConfig.getLong("animation.frame-ms", 180L));
        boolean bl = this.serverListConfig.getBoolean("animation.enabled", true);
        long l3 = bl ? l / l2 : 0L;
        String string = this.renderPingValue(this.serverListConfig.getString("title.text", "REDE ORBIT"), "title", l3, l, bl);
        String string2 = this.renderPingValue(this.serverListConfig.getString("subtitle.text", "SMP  \u2022  RANDOM KITS  \u2022  SANDBOX"), "subtitle", l3, l, bl);
        serverListPingEvent.setMotd(string + "\u00a7r\n" + string2 + "\u00a7r");
    }

    private String renderPingValue(String string, String string2, long l, long l2, boolean bl) {
        if (string != null && string.contains("%animation:")) {
            return this.resolvePingAnimations(string, l2, bl);
        }
        return this.renderPingGradient(string == null ? "" : string, this.serverListConfig.getStringList(string2 + ".colors"), l, this.serverListConfig.getBoolean(string2 + ".bold", true));
    }

    private String resolvePingAnimations(String string, long l, boolean bl) {
        Matcher matcher = Pattern.compile("%animation:([A-Za-z0-9_-]+)%").matcher(string);
        StringBuffer stringBuffer = new StringBuffer();
        while (matcher.find()) {
            String string2 = matcher.group(1);
            ConfigurationSection configurationSection = this.serverListConfig.getConfigurationSection(string2);
            List list = configurationSection == null ? List.of() : configurationSection.getStringList("texts");
            String string3 = matcher.group();
            if (!list.isEmpty()) {
                long l2 = Math.max(50L, configurationSection.getLong("change-interval", 1000L));
                int n = bl ? (int)(l / l2 % (long)list.size()) : 0;
                string3 = this.pingLegacyText((String)list.get(n));
            }
            matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(string3));
        }
        matcher.appendTail(stringBuffer);
        return stringBuffer.toString();
    }

    private String pingLegacyText(String string) {
        Matcher matcher = Pattern.compile("(?i)&#([0-9a-f]{6})").matcher(string);
        StringBuffer stringBuffer = new StringBuffer();
        while (matcher.find()) {
            String string2 = matcher.group(1);
            StringBuilder stringBuilder = new StringBuilder("\u00a7x");
            for (char c : string2.toCharArray()) {
                stringBuilder.append('\u00a7').append(c);
            }
            matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(stringBuilder.toString()));
        }
        matcher.appendTail(stringBuffer);
        return ChatColor.translateAlternateColorCodes((char)'&', (String)stringBuffer.toString());
    }

    private String renderPingGradient(String string, List<String> list, long l, boolean bl) {
        CharSequence charSequence;
        int[] nArray = string.codePoints().toArray();
        if (nArray.length == 0) {
            return "";
        }
        ArrayList<Integer> arrayList = new ArrayList<Integer>();
        for (String string2 : list) {
            try {
                charSequence = string2.startsWith("#") ? string2.substring(1) : string2;
                if (!((String)charSequence).matches("(?i)[0-9a-f]{6}")) continue;
                arrayList.add(Integer.parseInt((String)charSequence, 16));
            }
            catch (NumberFormatException numberFormatException) {}
        }
        if (arrayList.isEmpty()) {
            arrayList.add(0xFFFFFF);
        }
        if (arrayList.size() == 1) {
            arrayList.add((Integer)arrayList.getFirst());
        }
        double d = (double)(l % (long)Math.max(1, nArray.length)) / (double)Math.max(1, nArray.length);
        charSequence = new StringBuilder(nArray.length * 16);
        if (bl) {
            ((StringBuilder)charSequence).append('\u00a7').append('l');
        }
        for (int i = 0; i < nArray.length; ++i) {
            double d2 = ((nArray.length == 1 ? 0.0 : (double)i / (double)(nArray.length - 1)) + d) % 1.0;
            double d3 = d2 * (double)arrayList.size();
            int n = (int)d3;
            double d4 = d3 - (double)n;
            int n2 = (Integer)arrayList.get(n % arrayList.size());
            int n3 = (Integer)arrayList.get((n + 1) % arrayList.size());
            int n4 = (int)((double)(n2 >> 16 & 0xFF) * (1.0 - d4) + (double)(n3 >> 16 & 0xFF) * d4);
            int n5 = (int)((double)(n2 >> 8 & 0xFF) * (1.0 - d4) + (double)(n3 >> 8 & 0xFF) * d4);
            int n6 = (int)((double)(n2 & 0xFF) * (1.0 - d4) + (double)(n3 & 0xFF) * d4);
            String string3 = String.format(Locale.ROOT, "%06X", n4 << 16 | n5 << 8 | n6);
            ((StringBuilder)charSequence).append('\u00a7').append('x');
            for (char c : string3.toCharArray()) {
                ((StringBuilder)charSequence).append('\u00a7').append(c);
            }
            ((StringBuilder)charSequence).appendCodePoint(nArray[i]);
        }
        return ((StringBuilder)charSequence).append('\u00a7').append('r').toString();
    }

    private void setupCustomMenuModeCounts() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
        try {
            Method method = plugin.getClass().getMethod("registerPlaceholder", String.class, Function.class);
            LinkedHashSet<String> linkedHashSet = new LinkedHashSet<String>(this.lobby.modeIds());
            linkedHashSet.addAll(List.of("survival", "smp", "randomkits", "skywars", "bedwars", "arenapvp", "factions", "prisonop"));
            for (String string : linkedHashSet) {
                Function<Player, String> function = player -> this.lobby.modePlayerCount(string);
                method.invoke((Object)plugin, "orbit_mode_" + string, function);
            }
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            this.getLogger().log(Level.WARNING, "N\u00e3o foi poss\u00edvel disponibilizar contagem de jogadores nos menus.", exception);
        }
    }

    private String modeStat(TabPlayer tabPlayer, String string) {
        Player player = Bukkit.getPlayer((UUID)tabPlayer.getUniqueId());
        return player == null || this.modeStats == null ? "0" : Integer.toString(this.modeStats.total(player.getUniqueId(), string, player.getWorld()));
    }

    private String currentMode(TabPlayer tabPlayer) {
        Player player = Bukkit.getPlayer((UUID)tabPlayer.getUniqueId());
        if (player == null) {
            return "lobby";
        }
        String string = this.lobby.gameMode(player.getWorld());
        return string == null ? "lobby" : string;
    }

    private void refreshChatGroups() {
        if (this.lobby == null) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.chatGroups.put(player.getUniqueId(), this.lobby.chatGroup(player.getWorld()));
        }
    }

    @org.bukkit.event.EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void isolateModeChat(AsyncChatEvent asyncChatEvent) {
        String string = this.chatGroups.get(asyncChatEvent.getPlayer().getUniqueId());
        if (string == null) {
            return;
        }
        asyncChatEvent.viewers().removeIf(audience -> {
            Player player;
            return audience instanceof Player && !string.equals(this.chatGroups.get((player = (Player)audience).getUniqueId()));
        });
    }

    private String scoreboardEnabled(TabPlayer tabPlayer) {
        Player player = Bukkit.getPlayer((UUID)tabPlayer.getUniqueId());
        return player == null || this.scoreboardEnabled(player) ? "true" : "false";
    }

    private boolean scoreboardEnabled(Player player) {
        return !this.getConfig().getStringList("scoreboard-hidden." + String.valueOf(player.getUniqueId())).contains(player.getWorld().getName());
    }

    private boolean scoreboardCommand(CommandSender commandSender, String[] stringArray) {
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use este comando dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        if (stringArray.length > 1 || stringArray.length == 1 && !Set.of("on", "off", "toggle").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            this.tell(player, "Uso: /sb [on|off|toggle]. A prefer\u00eancia vale s\u00f3 neste mundo.");
            return true;
        }
        boolean bl = stringArray.length == 0 || stringArray[0].equalsIgnoreCase("toggle") ? !this.scoreboardEnabled(player) : stringArray[0].equalsIgnoreCase("on");
        String string = "scoreboard-hidden." + String.valueOf(player.getUniqueId());
        ArrayList<String> arrayList = new ArrayList<String>(this.getConfig().getStringList(string));
        String string2 = player.getWorld().getName();
        arrayList.removeIf(string2::equalsIgnoreCase);
        if (!bl) {
            arrayList.add(string2);
        }
        this.getConfig().set(string, arrayList);
        this.saveConfig();
        this.tell(player, "Scoreboard " + (bl ? "ativada" : "ocultada") + " neste mundo. Sua escolha nos outros mundos continua igual.");
        return true;
    }

    private boolean afkCommand(CommandSender commandSender) {
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use este comando dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        UUID uUID = player.getUniqueId();
        if (this.afkPlayers.remove(uUID)) {
            this.tell(player, "Voc\u00ea n\u00e3o est\u00e1 mais AFK.");
        } else {
            this.afkPlayers.add(uUID);
            this.tell(player, "Voc\u00ea est\u00e1 AFK. O servidor manter\u00e1 sua conex\u00e3o ativa; mova-se, converse ou use /afk para voltar.");
        }
        return true;
    }

    private void clearAfk(Player player) {
        if (this.afkPlayers.remove(player.getUniqueId())) {
            this.tell(player, "AFK desativado.");
        }
    }

    private String killDeathRatio(TabPlayer tabPlayer) {
        Player player = Bukkit.getPlayer((UUID)tabPlayer.getUniqueId());
        if (player == null || this.modeStats == null) {
            return "0.00";
        }
        int n = this.modeStats.total(player.getUniqueId(), "kills", player.getWorld());
        int n2 = this.modeStats.total(player.getUniqueId(), "deaths", player.getWorld());
        return String.format(Locale.ROOT, "%.2f", (double)n / (double)Math.max(1, n2));
    }

    public void recordRandomKitsKill(UUID uUID) {
        if (this.modeStats != null) {
            this.modeStats.recordRandomKitsKill(uUID);
        }
    }

    public void recordRandomKitsKill(UUID uUID, int n) {
        if (this.modeStats != null) {
            this.modeStats.recordRandomKitsKill(uUID, n);
        }
    }

    boolean isAdminInventoryMode(Player player) {
        return this.adminMode != null && this.adminMode.isActive(player);
    }

    boolean switchAdminModeInventory(Player player, boolean bl) {
        return this.worldInventories == null || this.worldInventories.switchAdminMode(player, bl);
    }

    void adminModeStarOn(Player player) {
        player.getPersistentDataContainer().remove(this.starStoredKey);
        this.giveStar(player);
    }

    void adminModeStarOff(Player player) {
        this.removeStar(player);
    }

    private String killStreak(TabPlayer tabPlayer) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("RandomKits");
        if (plugin == null || !plugin.isEnabled()) {
            return "0";
        }
        try {
            return String.valueOf(plugin.getClass().getMethod("getKillStreak", UUID.class).invoke((Object)plugin, tabPlayer.getUniqueId()));
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            return "0";
        }
    }

    private String randomKitsStat(TabPlayer tabPlayer, String string) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("RandomKits");
        if (plugin == null || !plugin.isEnabled()) {
            return string.equals("getLevel") ? "1" : (string.equals("getLevelProgress") ? "0/145 XP" : "\u00a78\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0");
        }
        try {
            return String.valueOf(plugin.getClass().getMethod(string, UUID.class).invoke((Object)plugin, tabPlayer.getUniqueId()));
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            return string.equals("getLevel") ? "1" : (string.equals("getLevelProgress") ? "0/145 XP" : "\u00a78\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0\u25a0");
        }
    }

    private String playtime(TabPlayer tabPlayer) {
        Player player = Bukkit.getPlayer((UUID)tabPlayer.getUniqueId());
        if (player == null) {
            return "00:00:00";
        }
        long l = Math.max(0L, (long)player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L);
        return String.format(Locale.ROOT, "%02d:%02d:%02d", l / 3600L, l / 60L % 60L, l % 60L);
    }

    private ItemStack star() {
        ItemStack itemStack = new ItemStack(Material.NETHER_STAR);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(Component.text((String)"Painel administrativo", (TextColor)NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
        itemMeta.lore(List.of(OrbitAdmin.text("Clique direito para abrir"), OrbitAdmin.text("/admin guardar \u2014 tirar para o x1"), OrbitAdmin.text("/admin item \u2014 recuperar")));
        itemMeta.getPersistentDataContainer().set(this.starKey, PersistentDataType.BYTE, (Object)1);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private boolean isStar(ItemStack itemStack) {
        return itemStack != null && itemStack.getType() == Material.NETHER_STAR && itemStack.hasItemMeta() && itemStack.getItemMeta().getPersistentDataContainer().has(this.starKey, PersistentDataType.BYTE);
    }

    private void initialStar(Player player) {
        if (!player.hasPermission("orbitadmin.open") || this.adminMode == null || this.adminMode.isDisabled(player.getUniqueId()) || !this.getConfig().getBoolean("give-star-on-first-join", true)) {
            this.removeStar(player);
            return;
        }
        if (!player.getPersistentDataContainer().has(this.starStoredKey, PersistentDataType.BYTE)) {
            this.giveStar(player);
        }
    }

    private void giveStar(Player player) {
        int n = -1;
        for (int i = 0; i < 36; ++i) {
            if (!this.isStar(player.getInventory().getItem(i))) continue;
            if (n < 0) {
                n = i;
                continue;
            }
            player.getInventory().setItem(i, null);
        }
        if (n == 8) {
            player.getInventory().setItem(8, this.star());
            return;
        }
        ItemStack itemStack = player.getInventory().getItem(8);
        if (itemStack != null && !itemStack.getType().isAir()) {
            int n2 = -1;
            for (int i = 0; i < 36; ++i) {
                if (i == 8 || player.getInventory().getItem(i) != null && !player.getInventory().getItem(i).getType().isAir()) continue;
                n2 = i;
                break;
            }
            if (n2 < 0) {
                this.tell(player, "Libere um espa\u00e7o no invent\u00e1rio para receber a estrela no slot 9.");
                return;
            }
            player.getInventory().setItem(n2, itemStack);
        }
        if (n >= 0) {
            player.getInventory().setItem(n, null);
        }
        player.getInventory().setItem(8, this.star());
        player.getPersistentDataContainer().set(this.preferenceKey, PersistentDataType.BYTE, (Object)1);
        this.tell(player, "Estrela no slot 9. Pode mover, guardar ou dropar; /admin continua dispon\u00edvel.");
    }

    private void removeStar(Player player) {
        for (int i = 0; i < player.getInventory().getSize(); ++i) {
            if (!this.isStar(player.getInventory().getItem(i))) continue;
            player.getInventory().setItem(i, null);
        }
        if (this.isStar(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private void storeStar(Player player) {
        this.removeStar(player);
        player.getPersistentDataContainer().set(this.preferenceKey, PersistentDataType.BYTE, (Object)1);
        player.getPersistentDataContainer().set(this.starStoredKey, PersistentDataType.BYTE, (Object)1);
        this.tell(player, "Estrela retirada. Ela n\u00e3o volta ao reconectar. Use /admin item quando quiser.");
    }

    @org.bukkit.event.EventHandler
    public void join(PlayerJoinEvent playerJoinEvent) {
        Player player = playerJoinEvent.getPlayer();
        this.chatGroups.put(player.getUniqueId(), this.lobby.chatGroup(player.getWorld()));
        for (UUID uUID : this.vanished) {
            Player player2 = Bukkit.getPlayer((UUID)uUID);
            if (player2 == null || playerJoinEvent.getPlayer().hasPermission("orbitadmin.vanish")) continue;
            playerJoinEvent.getPlayer().hidePlayer((Plugin)this, player2);
        }
        Bukkit.getScheduler().runTask((Plugin)this, () -> {
            if (playerJoinEvent.getPlayer().isOnline()) {
                this.initialStar(playerJoinEvent.getPlayer());
            }
        });
        Bukkit.getScheduler().runTaskLater((Plugin)this, () -> {
            if (player.isOnline() && this.resourcePackDelivery != null) {
                this.resourcePackDelivery.send(player);
            }
        }, 1L);
        this.updateVoicechatPermissions(playerJoinEvent.getPlayer());
    }

    @org.bukkit.event.EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        playerQuitEvent.quitMessage(null);
        this.chatGroups.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.afkPlayers.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.pending.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.removeVoicechatRestriction(playerQuitEvent.getPlayer());
        if (this.vanished.remove(playerQuitEvent.getPlayer().getUniqueId())) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.showPlayer((Plugin)this, playerQuitEvent.getPlayer());
            }
        }
    }

    @org.bukkit.event.EventHandler(ignoreCancelled=true)
    public void afkMovement(PlayerMoveEvent playerMoveEvent) {
        Location location = playerMoveEvent.getTo();
        if (location != null && (playerMoveEvent.getFrom().getWorld() != location.getWorld() || playerMoveEvent.getFrom().distanceSquared(location) > 0.0025)) {
            this.clearAfk(playerMoveEvent.getPlayer());
        }
    }

    @org.bukkit.event.EventHandler
    public void afkChat(AsyncChatEvent asyncChatEvent) {
        Player player = asyncChatEvent.getPlayer();
        if (this.afkPlayers.remove(player.getUniqueId())) {
            Bukkit.getScheduler().runTask((Plugin)this, () -> this.tell(player, "AFK desativado."));
        }
    }

    @org.bukkit.event.EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void afkCommandActivity(PlayerCommandPreprocessEvent playerCommandPreprocessEvent) {
        if (!playerCommandPreprocessEvent.getMessage().trim().split("\\s+")[0].equalsIgnoreCase("/afk")) {
            this.clearAfk(playerCommandPreprocessEvent.getPlayer());
        }
    }

    @org.bukkit.event.EventHandler
    public void changedWorld(PlayerChangedWorldEvent playerChangedWorldEvent) {
        this.chatGroups.put(playerChangedWorldEvent.getPlayer().getUniqueId(), this.lobby.chatGroup(playerChangedWorldEvent.getPlayer().getWorld()));
        this.updateVoicechatPermissions(playerChangedWorldEvent.getPlayer());
    }

    @org.bukkit.event.EventHandler(priority=EventPriority.HIGHEST)
    public void voicechatCommand(PlayerCommandPreprocessEvent playerCommandPreprocessEvent) {
        String[] stringArray = playerCommandPreprocessEvent.getMessage().trim().split("\\s+");
        String string = stringArray[0].toLowerCase(Locale.ROOT);
        if (!string.equals("/voicechat") && !string.equals("/voicechat:voicechat")) {
            return;
        }
        if (stringArray.length < 2) {
            return;
        }
        String string2 = stringArray[1].toLowerCase(Locale.ROOT);
        if (!Set.of("on", "off", "status").contains(string2)) {
            return;
        }
        playerCommandPreprocessEvent.setCancelled(true);
        Player player = playerCommandPreprocessEvent.getPlayer();
        if (!player.hasPermission("orbitlobby.manage")) {
            this.tell(player, "S\u00f3 Dono e Admin podem alterar voz por mundo.");
            return;
        }
        if (stringArray.length > 3) {
            this.tell(player, "Use /voicechat <on|off|status> [mundo].");
            return;
        }
        World world2 = player.getWorld();
        if (stringArray.length == 3) {
            world2 = Bukkit.getWorlds().stream().filter(world -> world.getName().equalsIgnoreCase(stringArray[2])).findFirst().orElse(null);
        }
        if (world2 == null) {
            this.tell(player, "Mundo n\u00e3o encontrado ou n\u00e3o carregado.");
            return;
        }
        String string3 = world2.getName();
        if (string2.equals("status")) {
            this.tell(player, "Voicechat em " + string3 + ": " + (this.voicechatDisabledWorlds.contains(string3) ? "desligado" : "ligado") + ".");
            return;
        }
        boolean bl = string2.equals("off");
        if (bl) {
            this.voicechatDisabledWorlds.add(string3);
        } else {
            this.voicechatDisabledWorlds.remove(string3);
        }
        this.getConfig().set("voicechat-disabled-worlds", this.voicechatDisabledWorlds.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList());
        this.saveConfig();
        for (Player player2 : world2.getPlayers()) {
            this.updateVoicechatPermissions(player2);
        }
        this.tell(player, "Voicechat " + (bl ? "desligado" : "ligado") + " no mundo " + string3 + ".");
    }

    @org.bukkit.event.EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void scoreboardAlias(PlayerCommandPreprocessEvent playerCommandPreprocessEvent) {
        String[] stringArray = playerCommandPreprocessEvent.getMessage().trim().split("\\s+");
        if (stringArray.length == 0 || !stringArray[0].equalsIgnoreCase("/scoreboard")) {
            return;
        }
        playerCommandPreprocessEvent.setCancelled(true);
        this.scoreboardCommand((CommandSender)playerCommandPreprocessEvent.getPlayer(), Arrays.copyOfRange(stringArray, 1, stringArray.length));
    }

    private void updateVoicechatPermissions(Player player) {
        this.removeVoicechatRestriction(player);
        PermissionAttachment permissionAttachment = player.addAttachment((Plugin)this);
        boolean bl = !this.voicechatDisabledWorlds.contains(player.getWorld().getName());
        permissionAttachment.setPermission("voicechat.speak", bl);
        permissionAttachment.setPermission("voicechat.listen", bl);
        permissionAttachment.setPermission("voicechat.groups", bl);
        this.voicechatRestrictions.put(player.getUniqueId(), permissionAttachment);
    }

    private void removeVoicechatRestriction(Player player) {
        PermissionAttachment permissionAttachment = this.voicechatRestrictions.remove(player.getUniqueId());
        if (permissionAttachment != null) {
            permissionAttachment.remove();
        }
    }

    @org.bukkit.event.EventHandler(priority=EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent playerInteractEvent) {
        if (playerInteractEvent.getAction() != Action.RIGHT_CLICK_AIR && playerInteractEvent.getAction() != Action.RIGHT_CLICK_BLOCK || !this.isStar(playerInteractEvent.getItem())) {
            return;
        }
        playerInteractEvent.setCancelled(true);
        if (playerInteractEvent.getHand() == EquipmentSlot.HAND && this.allowed(playerInteractEvent.getPlayer(), "open")) {
            this.main(playerInteractEvent.getPlayer());
        }
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (command.getName().equalsIgnoreCase("afk")) {
            return this.afkCommand(commandSender);
        }
        if (command.getName().equalsIgnoreCase("sb")) {
            return this.scoreboardCommand(commandSender, stringArray);
        }
        if (command.getName().equalsIgnoreCase("flutuante")) {
            return this.floatingDisplays.onCommand(commandSender, command, string, stringArray);
        }
        if (command.getName().equalsIgnoreCase("inventario")) {
            return this.inventoryViewer.onCommand(commandSender, command, string, stringArray);
        }
        if (command.getName().equalsIgnoreCase("adminmode") || command.getName().equalsIgnoreCase("god")) {
            return this.adminMode.handle(commandSender, command.getName(), stringArray);
        }
        if (List.of("dar", "speed", "flyspeed", "gfly", "regra", "fome", "dano", "luz", "curar", "comida", "hora", "clima", "worldbarrier", "reparar", "encantar", "bauender", "orbit").contains(command.getName().toLowerCase(Locale.ROOT))) {
            return this.orbitCommands.onCommand(commandSender, command, string, stringArray);
        }
        if (command.getName().equals("operm")) {
            String string2;
            if (commandSender instanceof Player) {
                commandSender.sendMessage("Use /operm no console do servidor.");
                return true;
            }
            if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
                commandSender.sendMessage("LuckPerms n\u00e3o est\u00e1 instalado ou carregado.");
                return true;
            }
            if (stringArray.length < 3 || stringArray.length > 4) {
                commandSender.sendMessage("Uso: operm <user|group> <nome> <permissao> [true|false]");
                return true;
            }
            String string3 = stringArray[0].toLowerCase(Locale.ROOT);
            String string4 = stringArray[1];
            String string5 = stringArray[2];
            String string6 = string2 = stringArray.length == 4 ? stringArray[3].toLowerCase(Locale.ROOT) : "true";
            if (!(Set.of("user", "group").contains(string3) && string4.matches("[A-Za-z0-9_-]{1,32}") && string5.matches("[A-Za-z0-9.*:_-]{1,160}") && Set.of("true", "false").contains(string2))) {
                commandSender.sendMessage("Argumentos inv\u00e1lidos. Tipo: user/group; valor: true/false; permiss\u00e3o: ex. minecraft.command.give ou worldedit.*");
                return true;
            }
            Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("lp " + string3 + " " + string4 + " permission set " + string5 + " " + string2));
            commandSender.sendMessage("Permiss\u00e3o " + string5 + " = " + string2 + " aplicada a " + string3 + " " + string4 + ".");
            return true;
        }
        if (command.getName().equals("textura")) {
            if (commandSender instanceof Player) {
                Player player = (Player)commandSender;
                this.resourcePackDelivery.send(player);
                player.sendMessage((Component)Component.text((String)"Solicitei o pacote de recursos da Rede Orbit.", (TextColor)NamedTextColor.LIGHT_PURPLE));
            } else {
                commandSender.sendMessage("Use /textura dentro do jogo.");
            }
            return true;
        }
        if (command.getName().equals("construirlobby")) {
            Player player;
            if (commandSender instanceof Player && !(player = (Player)commandSender).hasPermission("orbitlobby.manage")) {
                player.sendMessage("Sem permiss\u00e3o.");
                return true;
            }
            player = Bukkit.getWorld((String)"lobby");
            if (player == null) {
                commandSender.sendMessage("Mundo lobby n\u00e3o est\u00e1 carregado.");
                return true;
            }
            try {
                Location location = LobbyBuilder.build((World)player);
                this.lobby.setLobbyLocation(location);
                commandSender.sendMessage("Lobby Orbit constru\u00eddo em " + player.getName() + "; entrada atualizada para " + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ() + ".");
            }
            catch (Exception exception) {
                this.getLogger().log(Level.SEVERE, "Falha construindo lobby", exception);
                commandSender.sendMessage("Falha ao construir lobby. Consulte logs/latest.log.");
            }
            return true;
        }
        if (command.getName().equals("mundo")) {
            return this.lobby.worldCommand(commandSender, stringArray);
        }
        if (List.of("pvp", "build").contains(command.getName())) {
            return this.worldRules.command(commandSender, command.getName(), stringArray);
        }
        if (this.lobby.onCommand(commandSender, command.getName(), stringArray)) {
            return true;
        }
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use /admin dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        if (!this.allowed(player, "open")) {
            return true;
        }
        if (!command.getName().equalsIgnoreCase("admin")) {
            this.direct(player, command.getName(), string, stringArray);
            return true;
        }
        if (stringArray.length == 0) {
            this.main(player);
            return true;
        }
        switch (stringArray[0].toLowerCase(Locale.ROOT)) {
            case "item": {
                this.giveStar(player);
                break;
            }
            case "guardar": {
                this.storeStar(player);
                break;
            }
            case "confirmar": {
                this.confirm(player);
                break;
            }
            case "ajuda": 
            case "help": {
                this.help(player);
                break;
            }
            case "cancelar": {
                this.pending.remove(player.getUniqueId());
                player.closeInventory();
                this.tell(player, "A\u00e7\u00e3o cancelada.");
                break;
            }
            case "motivo": {
                Pending pending = this.pending.get(player.getUniqueId());
                if (pending == null || pending.expires < System.currentTimeMillis()) {
                    this.pending.remove(player.getUniqueId());
                    this.tell(player, "Selecione uma puni\u00e7\u00e3o no painel primeiro.");
                    break;
                }
                String string7 = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 1, stringArray.length)).trim();
                if (string7.isEmpty() || string7.length() > 160 || string7.chars().anyMatch(Character::isISOControl)) {
                    this.tell(player, "Informe um motivo de 1 a 160 caracteres.");
                    break;
                }
                Pending pending2 = new Pending(pending.action, pending.target, pending.name, string7, this.expires());
                this.pending.put(player.getUniqueId(), pending2);
                this.confirmation(player, pending2);
                break;
            }
            case "reload": {
                if (!this.allowed(player, "reload")) break;
                this.reloadConfig();
                this.reloadServerListConfig();
                this.entrances.reload();
                if (this.promotions != null) {
                    this.promotions.reload();
                }
                this.tell(player, "Configura\u00e7\u00e3o, lista do servidor, entradas e promo\u00e7\u00f5es recarregadas.");
                break;
            }
            default: {
                this.help(player);
            }
        }
        return true;
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string, String[] stringArray) {
        Player player;
        if (command.getName().equalsIgnoreCase("flutuante")) {
            return this.floatingDisplays.onTabComplete(commandSender, command, string, stringArray);
        }
        if (command.getName().equalsIgnoreCase("inventario")) {
            return this.inventoryViewer.onTabComplete(commandSender, command, string, stringArray);
        }
        if (List.of("modos", "lobby", "spawn", "setlobby", "mundo").contains(command.getName())) {
            return this.lobby.complete(commandSender, command.getName(), stringArray);
        }
        if (List.of("pvp", "build").contains(command.getName())) {
            return this.worldRules.complete(commandSender, command.getName(), stringArray);
        }
        if (!(commandSender instanceof Player && (player = (Player)commandSender).hasPermission("orbitadmin.open") && command.testPermissionSilent((CommandSender)player) && stringArray.length != 0)) {
            return List.of();
        }
        List<Object> list = List.of();
        if (stringArray.length == 1) {
            switch (command.getName()) {
                case "admin": {
                    List<Object> list2 = List.of("item", "guardar", "motivo", "confirmar", "cancelar", "ajuda", "reload");
                    break;
                }
                case "gm": {
                    List<Object> list2;
                    if (Set.of("gmc", "gms", "gma", "gmsp").contains(string.toLowerCase(Locale.ROOT).replaceFirst("^orbitadmin:", ""))) {
                        list2 = Bukkit.getOnlinePlayers().stream().filter(arg_0 -> ((Player)player).canSee(arg_0)).map(Player::getName).sorted().toList();
                        break;
                    }
                    list2 = List.of("survival", "criativo", "aventura", "espectador", "0", "1", "2", "3");
                    break;
                }
                case "tp": 
                case "bring": 
                case "kick": 
                case "ban": 
                case "tempban": {
                    List<Object> list2 = Bukkit.getOnlinePlayers().stream().filter(arg_0 -> ((Player)player).canSee(arg_0)).map(Player::getName).sorted().toList();
                    break;
                }
                case "unban": {
                    List<Object> list2 = this.banEntries().stream().filter(banEntry -> banEntry.getExpiration() == null || banEntry.getExpiration().after(new Date())).map(banEntry -> ((com.destroystokyo.paper.profile.PlayerProfile)banEntry.getBanTarget()).getName()).filter(Objects::nonNull).sorted().toList();
                    break;
                }
                default: {
                    List<Object> list2 = list = List.of();
                }
            }
        }
        if (command.getName().equals("gm") && stringArray.length == 2) {
            list = Bukkit.getOnlinePlayers().stream().filter(arg_0 -> ((Player)player).canSee(arg_0)).map(Player::getName).sorted().toList();
        }
        if (command.getName().equals("tp") && stringArray.length == 2) {
            list = Bukkit.getOnlinePlayers().stream().filter(arg_0 -> ((Player)player).canSee(arg_0)).map(Player::getName).sorted().toList();
        }
        if (command.getName().equals("fly") && stringArray.length == 1) {
            list = List.of("on", "off");
        }
        if (command.getName().equals("vanish") && stringArray.length == 1) {
            list = List.of("on", "off", "status");
        }
        if (command.getName().equals("voicechat") && stringArray.length == 1) {
            list = List.of("on", "off", "status");
        }
        if (command.getName().equals("voicechat") && stringArray.length == 2) {
            list = Bukkit.getWorlds().stream().map(WorldInfo::getName).sorted().toList();
        }
        if (command.getName().equals("tempban") && stringArray.length == 2) {
            list = List.of("1h", "1d");
        }
        if (command.getName().equals("admin") && stringArray.length == 2 && stringArray[0].equalsIgnoreCase("motivo")) {
            list = List.of("texto_do_motivo");
        }
        if (command.getName().equals("operm") && stringArray.length == 1) {
            list = List.of("user", "group");
        }
        if (command.getName().equals("operm") && stringArray.length == 2) {
            list = List.of();
        }
        if (command.getName().equals("operm") && stringArray.length == 4) {
            list = List.of("true", "false");
        }
        String string3 = stringArray[stringArray.length - 1].toLowerCase(Locale.ROOT);
        return list.stream().filter(string2 -> string2.toLowerCase(Locale.ROOT).startsWith(string3)).toList();
    }

    private void help(Player player) {
        this.tell(player, "Comandos da Rede Orbit (exigem a permiss\u00e3o correspondente):");
        this.tell(player, "/gm <modo> [nick] ou /gms|/gmc|/gma|/gmsp [nick] \u2014 altera seu modo ou o de outro jogador");
        this.tell(player, "/jogadores \u2022 /tp <nick> \u2022 /bring <nick> \u2022 /fly \u2022 /vanish \u2022 /spawn (mundo atual) \u2022 /lobby");
        this.tell(player, "/kick <nick> <motivo> \u2022 /ban <nick> <motivo> \u2022 /tempban <nick> <1h|1d> <motivo>");
        this.tell(player, "/bans \u2022 /unban <nick|UUID> \u2022 /admin confirmar \u2022 /admin cancelar");
        this.tell(player, "/voicechat <on|off|status> [mundo] \u2014 Dono/Admin controlam voz por mundo");
        this.tell(player, "/flutuante ajuda \u2014 displays de item clic\u00e1veis, edit\u00e1veis por Dono/Admin/OP");
        this.tell(player, "/admin item \u2022 /admin guardar \u2022 /admin reload");
    }

    private GameMode parseMode(String string) {
        return switch (string.toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival", "sobrevivencia", "sobreviv\u00eancia" -> GameMode.SURVIVAL;
            case "1", "c", "creative", "criativo" -> GameMode.CREATIVE;
            case "2", "a", "adventure", "aventura" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator", "espectador" -> GameMode.SPECTATOR;
            default -> null;
        };
    }

    private void direct(Player player, String string, String string2, String[] stringArray) {
        String string3;
        switch (string) {
            case "gm": {
                String string4 = "gamemode";
                break;
            }
            case "tp": 
            case "bring": {
                String string4 = "teleport";
                break;
            }
            case "tempban": {
                String string4 = "ban";
                break;
            }
            case "bans": {
                String string4 = "unban";
                break;
            }
            case "jogadores": {
                String string4 = "open";
                break;
            }
            default: {
                String string4 = string3 = string;
            }
        }
        if (!this.allowed(player, string3)) {
            return;
        }
        switch (string) {
            case "gm": {
                int n;
                String string5 = switch (string2.toLowerCase(Locale.ROOT).replaceFirst("^orbitadmin:", "")) {
                    case "gmc" -> "1";
                    case "gms" -> "0";
                    case "gma" -> "2";
                    case "gmsp" -> "3";
                    default -> null;
                };
                int n2 = n = string5 == null ? 1 : 0;
                if (stringArray.length < n || stringArray.length > n + 1) {
                    this.tell(player, "Use /gm <modo> [nick] ou /gms|/gmc|/gma|/gmsp [nick].");
                    return;
                }
                GameMode gameMode = this.parseMode(string5 == null ? stringArray[0] : string5);
                if (gameMode == null) {
                    this.tell(player, "Modo inv\u00e1lido. Use /gm 0, 1, 2 ou 3.");
                    return;
                }
                if (stringArray.length == n) {
                    this.handle(player, new Button("mode:" + gameMode.name(), null), false);
                    return;
                }
                Player player2 = Bukkit.getPlayerExact((String)stringArray[n]);
                if (player2 == null || !player.canSee(player2)) {
                    this.tell(player, "Jogador n\u00e3o encontrado online.");
                    return;
                }
                player2.setGameMode(gameMode);
                this.audit(player, "gamemode", player2.getName(), gameMode.name());
                this.tell(player, "Modo de " + player2.getName() + " alterado para " + gameMode.name() + ".");
                if (player2 == player) break;
                this.tell(player2, "Seu modo de jogo foi alterado para " + gameMode.name() + ".");
                break;
            }
            case "fly": {
                if (stringArray.length == 0) {
                    this.handle(player, new Button(string, null), false);
                    break;
                }
                this.orbitCommands.flyFromAdmin((CommandSender)player, stringArray);
                break;
            }
            case "vanish": 
            case "spawn": {
                if (stringArray.length != 0) {
                    this.tell(player, "Use /" + string + " sem argumentos.");
                    return;
                }
                this.handle(player, new Button(string, null), false);
                break;
            }
            case "tp": 
            case "bring": {
                if (string.equals("tp") && stringArray.length == 2) {
                    this.orbitCommands.teleport(player, stringArray);
                    return;
                }
                if (stringArray.length != 1) {
                    this.tell(player, "Use /" + string + " <nick exato>. Para teleporte por coordenadas, use /minecraft:tp.");
                    return;
                }
                Player player3 = Bukkit.getPlayerExact((String)stringArray[0]);
                if (player3 == null || !player.canSee(player3)) {
                    this.tell(player, "Jogador n\u00e3o encontrado online.");
                    return;
                }
                this.handle(player, new Button(string, player3.getUniqueId()), false);
                break;
            }
            case "kick": 
            case "ban": 
            case "tempban": 
            case "unban": {
                this.directPunishment(player, string, stringArray);
                break;
            }
            case "jogadores": {
                if (stringArray.length != 0) {
                    this.tell(player, "Use /jogadores sem argumentos.");
                    return;
                }
                this.tell(player, "Online: " + String.join((CharSequence)", ", Bukkit.getOnlinePlayers().stream().filter(arg_0 -> ((Player)player).canSee(arg_0)).map(Player::getName).sorted().toList()));
                break;
            }
            case "bans": {
                if (stringArray.length != 0) {
                    this.tell(player, "Use /bans sem argumentos.");
                    return;
                }
                List<BanEntry> list = this.banEntries().stream().filter(banEntry -> banEntry.getExpiration() == null || banEntry.getExpiration().after(new Date())).toList();
                this.tell(player, "Banimentos ativos: " + list.size());
                for (BanEntry banEntry2 : list) {
                    this.tell(player, Objects.toString(((com.destroystokyo.paper.profile.PlayerProfile)banEntry2.getBanTarget()).getName(), ((com.destroystokyo.paper.profile.PlayerProfile)banEntry2.getBanTarget()).getId().toString()) + " \u2014 " + banEntry2.getReason() + " \u2014 " + String.valueOf(banEntry2.getExpiration() == null ? "permanente" : banEntry2.getExpiration()));
                }
                break;
            }
        }
    }

    private void directPunishment(Player player, String string, String[] stringArray) {
        String string2;
        int n;
        this.pending.remove(player.getUniqueId());
        if (string.equals("unban")) {
            if (stringArray.length != 1) {
                this.tell(player, "Use /unban <nick exato|UUID>.");
                return;
            }
            for (BanEntry<com.destroystokyo.paper.profile.PlayerProfile> banEntry : this.banEntries()) {
                com.destroystokyo.paper.profile.PlayerProfile playerProfile = (com.destroystokyo.paper.profile.PlayerProfile)banEntry.getBanTarget();
                if (banEntry.getExpiration() != null && !banEntry.getExpiration().after(new Date()) || playerProfile.getId() == null || !stringArray[0].equalsIgnoreCase(playerProfile.getName()) && !stringArray[0].equalsIgnoreCase(playerProfile.getId().toString())) continue;
                Pending pending = new Pending("unban", playerProfile.getId(), Objects.toString(playerProfile.getName(), playerProfile.getId().toString()), "Desbanimento administrativo", this.expires());
                this.pending.put(player.getUniqueId(), pending);
                this.promptConfirmation(player, pending);
                return;
            }
            this.tell(player, "Banimento ativo n\u00e3o encontrado. Consulte /bans.");
            return;
        }
        int n2 = n = string.equals("tempban") ? 2 : 1;
        if (stringArray.length <= n) {
            this.tell(player, "Use /" + string + " <nick> " + (n == 2 ? "<1h|1d> " : "") + "<motivo>.");
            return;
        }
        String string3 = string;
        if (string.equals("tempban")) {
            switch (stringArray[1].toLowerCase(Locale.ROOT)) {
                case "1h": {
                    String string4 = "ban1h";
                    break;
                }
                case "1d": {
                    String string4 = "ban1d";
                    break;
                }
                default: {
                    String string4 = string3 = null;
                }
            }
            if (string3 == null) {
                this.tell(player, "Dura\u00e7\u00e3o inv\u00e1lida: use 1h ou 1d.");
                return;
            }
        }
        if ((string2 = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, n, stringArray.length)).trim()).isBlank() || string2.length() > 160 || string2.chars().anyMatch(Character::isISOControl)) {
            this.tell(player, "Informe um motivo de 1 a 160 caracteres.");
            return;
        }
        Player player2 = Bukkit.getPlayerExact((String)stringArray[0]);
        if (player2 == null || !player.canSee(player2)) {
            this.tell(player, "Jogador n\u00e3o encontrado online. Selecione um jogador conectado.");
            return;
        }
        if (!this.targetAllowed(player, player2)) {
            return;
        }
        Pending pending = new Pending(string3, player2.getUniqueId(), player2.getName(), string2, this.expires());
        this.pending.put(player.getUniqueId(), pending);
        this.promptConfirmation(player, pending);
    }

    private void promptConfirmation(Player player, Pending pending) {
        this.tell(player, "Confirmar " + pending.action + " em " + pending.name + ". Motivo: " + pending.reason);
        this.tell(player, "Digite /admin confirmar para aplicar ou /admin cancelar para desistir. Expira em " + Math.max(0L, (pending.expires - System.currentTimeMillis()) / 1000L) + "s.");
    }

    private Menu menu(UUID uUID, String string, int n) {
        Menu menu = new Menu(uUID);
        menu.inventory = Bukkit.createInventory((InventoryHolder)menu, (int)n, (Component)OrbitAdmin.text(string));
        return menu;
    }

    private void button(Menu menu, int n, Material material, String string, String string2, UUID uUID, String ... stringArray) {
        ItemStack itemStack = new ItemStack(material);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(OrbitAdmin.text(string));
        itemMeta.lore(Arrays.stream(stringArray).map(OrbitAdmin::text).toList());
        itemStack.setItemMeta(itemMeta);
        menu.inventory.setItem(n, itemStack);
        menu.buttons.put(n, new Button(string2, uUID));
    }

    private void main(Player player) {
        Menu menu = this.menu(player.getUniqueId(), "Rede Orbit \u2022 Administra\u00e7\u00e3o", 27);
        if (player.hasPermission("orbitadmin.gamemode")) {
            this.button(menu, 10, Material.GRASS_BLOCK, "Modo de jogo", "modes", null, new String[0]);
        }
        this.button(menu, 12, Material.PLAYER_HEAD, "Jogadores online", "players:0", null, new String[0]);
        if (player.hasPermission("orbitadmin.unban")) {
            this.button(menu, 14, Material.IRON_BARS, "Desbanir jogador", "bans:0", null, new String[0]);
        }
        if (player.hasPermission("orbitadmin.fly")) {
            this.button(menu, 16, Material.FEATHER, "Voar: " + (player.getAllowFlight() ? "ligado" : "desligado"), "fly", null, new String[0]);
        }
        if (player.hasPermission("orbitadmin.vanish")) {
            this.button(menu, 19, Material.ENDER_EYE, "Vanish: " + (this.vanished.contains(player.getUniqueId()) ? "ligado" : "desligado"), "vanish", null, new String[0]);
        }
        if (player.hasPermission("orbitlobby.use")) {
            this.button(menu, 21, Material.COMPASS, "Voltar ao lobby", "spawn", null, new String[0]);
        }
        this.button(menu, 23, Material.CHEST, "Guardar sua estrela", "store", null, "Pegue de novo com /admin item");
        this.button(menu, 26, Material.BARRIER, "Fechar", "close", null, new String[0]);
        player.openInventory(menu.inventory);
    }

    private void modes(Player player) {
        Menu menu = this.menu(player.getUniqueId(), "Seu modo de jogo", 27);
        int n = 10;
        for (GameMode gameMode : List.of(GameMode.SURVIVAL, GameMode.CREATIVE, GameMode.ADVENTURE, GameMode.SPECTATOR)) {
            Material material = switch (gameMode) {
                default -> throw new MatchException(null, null);
                case GameMode.SURVIVAL -> Material.IRON_SWORD;
                case GameMode.CREATIVE -> Material.GRASS_BLOCK;
                case GameMode.ADVENTURE -> Material.MAP;
                case GameMode.SPECTATOR -> Material.ENDER_EYE;
            };
            int n2 = n++;
            this.button(menu, n2, material, switch (gameMode) {
                default -> throw new MatchException(null, null);
                case GameMode.SURVIVAL -> "Survival";
                case GameMode.CREATIVE -> "Criativo";
                case GameMode.ADVENTURE -> "Aventura";
                case GameMode.SPECTATOR -> "Espectador";
            }, "mode:" + gameMode.name(), null, new String[0]);
        }
        this.button(menu, 22, Material.ARROW, "Voltar", "main", null, new String[0]);
        player.openInventory(menu.inventory);
    }

    private void players(Player player, int n) {
        List<Player> list = Bukkit.getOnlinePlayers().stream().filter(arg_0 -> ((Player)player).canSee(arg_0)).sorted(Comparator.comparing(Player::getName)).toList();
        n = Math.max(0, Math.min(n, Math.max(0, (list.size() - 1) / 45)));
        Menu menu = this.menu(player.getUniqueId(), "Jogadores \u2022 " + (n + 1), 54);
        for (int i = n * 45; i < Math.min(list.size(), n * 45 + 45); ++i) {
            Player player2 = list.get(i);
            this.button(menu, i % 45, Material.PLAYER_HEAD, player2.getName(), "target", player2.getUniqueId(), new String[0]);
        }
        this.navigation(menu, n, list.size(), "players");
        player.openInventory(menu.inventory);
    }

    private void navigation(Menu menu, int n, int n2, String string) {
        if (n > 0) {
            this.button(menu, 45, Material.ARROW, "Anterior", string + ":" + (n - 1), null, new String[0]);
        }
        this.button(menu, 49, Material.NETHER_STAR, "Painel principal", "main", null, new String[0]);
        if ((n + 1) * 45 < n2) {
            this.button(menu, 53, Material.ARROW, "Pr\u00f3xima", string + ":" + (n + 1), null, new String[0]);
        }
    }

    private ProfileBanList banList() {
        return (ProfileBanList)Bukkit.getBanList((BanList.Type)BanList.Type.PROFILE);
    }

    private Set<BanEntry<com.destroystokyo.paper.profile.PlayerProfile>> banEntries() {
        return this.banList().getEntries();
    }

    private void bans(Player player, int n) {
        ArrayList<BanEntry> arrayList = new ArrayList<BanEntry>(this.banList().getEntries());
        arrayList.removeIf(banEntry -> banEntry.getExpiration() != null && banEntry.getExpiration().before(new Date()));
        arrayList.sort(Comparator.comparing(banEntry -> String.valueOf(((com.destroystokyo.paper.profile.PlayerProfile)banEntry.getBanTarget()).getName())));
        n = Math.max(0, Math.min(n, Math.max(0, (arrayList.size() - 1) / 45)));
        Menu menu = this.menu(player.getUniqueId(), "Banimentos \u2022 " + (n + 1), 54);
        for (int i = n * 45; i < Math.min(arrayList.size(), n * 45 + 45); ++i) {
            BanEntry banEntry2 = (BanEntry)arrayList.get(i);
            com.destroystokyo.paper.profile.PlayerProfile playerProfile = (com.destroystokyo.paper.profile.PlayerProfile)banEntry2.getBanTarget();
            if (playerProfile.getId() == null) continue;
            this.button(menu, i % 45, Material.PAPER, String.valueOf(playerProfile.getName()), "unban", playerProfile.getId(), "Motivo: " + banEntry2.getReason(), "Clique para confirmar desbanimento");
        }
        this.navigation(menu, n, arrayList.size(), "bans");
        player.openInventory(menu.inventory);
    }

    private void target(Player player, UUID uUID) {
        Player player2 = Bukkit.getPlayer((UUID)uUID);
        if (player2 == null) {
            this.tell(player, "Jogador desconectou.");
            this.players(player, 0);
            return;
        }
        Menu menu = this.menu(player.getUniqueId(), "Jogador: " + player2.getName(), 27);
        if (player.hasPermission("orbitadmin.teleport")) {
            this.button(menu, 10, Material.ENDER_PEARL, "Ir at\u00e9 o jogador", "tp", uUID, new String[0]);
            this.button(menu, 11, Material.FISHING_ROD, "Trazer jogador", "bring", uUID, new String[0]);
        }
        if (player.hasPermission("orbitadmin.kick")) {
            this.button(menu, 13, Material.IRON_BOOTS, "Expulsar (kick)", "kick", uUID, "Pede motivo e confirma\u00e7\u00e3o");
        }
        if (player.hasPermission("orbitadmin.ban")) {
            this.button(menu, 14, Material.CLOCK, "Banir por 1 hora", "ban1h", uUID, new String[0]);
            this.button(menu, 15, Material.CLOCK, "Banir por 1 dia", "ban1d", uUID, new String[0]);
            this.button(menu, 16, Material.IRON_BARS, "Banir permanentemente", "ban", uUID, new String[0]);
        }
        this.button(menu, 22, Material.ARROW, "Voltar", "players:0", null, new String[0]);
        player.openInventory(menu.inventory);
    }

    private String permission(String string) {
        return switch (string) {
            case "ban1h", "ban1d" -> "ban";
            case "tp", "bring" -> "teleport";
            default -> string;
        };
    }

    private boolean targetAllowed(Player player, Player player2) {
        if (player2.getUniqueId().equals(player.getUniqueId())) {
            this.tell(player, "Voc\u00ea n\u00e3o pode aplicar esta a\u00e7\u00e3o em si mesmo.");
            return false;
        }
        if ((player2.isOp() || player2.hasPermission("orbitadmin.protected")) && !player.hasPermission("orbitadmin.override")) {
            this.tell(player, "Este jogador da equipe est\u00e1 protegido.");
            return false;
        }
        return true;
    }

    private long expires() {
        return System.currentTimeMillis() + (long)Math.clamp((long)this.getConfig().getInt("confirmation-seconds", 60), 10, 300) * 1000L;
    }

    private void prepare(Player player, String string, UUID uUID) {
        if (!this.allowed(player, this.permission(string))) {
            return;
        }
        Player player2 = Bukkit.getPlayer((UUID)uUID);
        if (!(string.equals("unban") || player2 != null && this.targetAllowed(player, player2))) {
            if (player2 == null) {
                this.tell(player, "Jogador desconectou; selecione novamente.");
            }
            return;
        }
        String string2 = player2 == null ? Objects.toString(Bukkit.getOfflinePlayer((UUID)uUID).getName(), uUID.toString()) : player2.getName();
        Pending pending = new Pending(string, uUID, string2, string.equals("unban") ? "Desbanimento administrativo" : "", this.expires());
        this.pending.put(player.getUniqueId(), pending);
        if (string.equals("unban")) {
            this.confirmation(player, pending);
        } else {
            player.closeInventory();
            this.tell(player, "Para " + string + " em " + string2 + ", digite /admin motivo <motivo>. Para desistir: /admin cancelar.");
        }
    }

    private void confirmation(Player player, Pending pending) {
        this.promptConfirmation(player, pending);
        Menu menu = this.menu(player.getUniqueId(), "Confirmar: " + pending.action + " \u2022 " + pending.name, 27);
        this.button(menu, 11, Material.LIME_CONCRETE, "Confirmar " + pending.action, "confirm", pending.target, "Jogador: " + pending.name, "Motivo: " + pending.reason);
        this.button(menu, 15, Material.RED_CONCRETE, "Cancelar", "cancel", null, new String[0]);
        player.openInventory(menu.inventory);
    }

    private void confirm(Player player) {
        Pending pending = this.pending.remove(player.getUniqueId());
        player.closeInventory();
        if (pending == null || pending.expires < System.currentTimeMillis()) {
            this.tell(player, "Confirma\u00e7\u00e3o expirou. Selecione novamente.");
            return;
        }
        if (!this.allowed(player, this.permission(pending.action))) {
            return;
        }
        Player player2 = Bukkit.getPlayer((UUID)pending.target);
        if (!(pending.action.equals("unban") || player2 != null && this.targetAllowed(player, player2))) {
            if (player2 == null) {
                this.tell(player, "Jogador desconectou. Nenhuma puni\u00e7\u00e3o aplicada.");
            }
            return;
        }
        if (pending.reason.isBlank()) {
            this.tell(player, "Informe um motivo primeiro.");
            return;
        }
        try {
            if (pending.action.equals("unban")) {
                PlayerProfile playerProfile = Bukkit.createPlayerProfile((UUID)pending.target, (String)pending.name);
                if (!this.banList().isBanned(playerProfile)) {
                    this.tell(player, "Este jogador n\u00e3o est\u00e1 banido.");
                    return;
                }
                this.banList().pardon(playerProfile);
            } else if (pending.action.equals("kick")) {
                player2.kick(OrbitAdmin.text("Expulso da Rede Orbit: " + pending.reason));
            } else {
                Date date = switch (pending.action) {
                    case "ban1h" -> new Date(System.currentTimeMillis() + 3600000L);
                    case "ban1d" -> new Date(System.currentTimeMillis() + 86400000L);
                    default -> null;
                };
                this.banList().addBan(player2.getPlayerProfile(), pending.reason, date, player.getName());
                player2.kick(OrbitAdmin.text("Banido da Rede Orbit" + (String)(date == null ? " permanentemente" : " at\u00e9 " + String.valueOf(date)) + ": " + pending.reason));
            }
            this.audit(player, pending.action, String.valueOf(pending.target) + "/" + pending.name, pending.reason);
            this.tell(player, "A\u00e7\u00e3o conclu\u00edda: " + pending.action + " em " + pending.name + ".");
        }
        catch (Exception exception) {
            this.getLogger().log(Level.SEVERE, "Falha ao aplicar puni\u00e7\u00e3o", exception);
            this.tell(player, "N\u00e3o foi poss\u00edvel concluir. Consulte o console.");
        }
    }

    @org.bukkit.event.EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent inventoryClickEvent) {
        InventoryHolder inventoryHolder = inventoryClickEvent.getView().getTopInventory().getHolder();
        if (!(inventoryHolder instanceof Menu)) {
            return;
        }
        Menu menu = (Menu)inventoryHolder;
        inventoryClickEvent.setCancelled(true);
        Object object = inventoryClickEvent.getWhoClicked();
        if (!(object instanceof Player && menu.owner.equals((inventoryHolder = (Player)object).getUniqueId()) && inventoryHolder.hasPermission("orbitadmin.open"))) {
            return;
        }
        object = menu.buttons.get(inventoryClickEvent.getRawSlot());
        if (object == null) {
            return;
        }
        Bukkit.getScheduler().runTask((Plugin)this, () -> this.lambda$click$0((Player)inventoryHolder, menu, (Button)object));
    }

    @org.bukkit.event.EventHandler
    public void drag(InventoryDragEvent inventoryDragEvent) {
        if (inventoryDragEvent.getView().getTopInventory().getHolder() instanceof Menu) {
            inventoryDragEvent.setCancelled(true);
        }
    }

    private void handle(Player player, Button button) {
        this.handle(player, button, true);
    }

    private void handle(Player player, Button button, boolean bl) {
        String string = button.action;
        if (string.startsWith("players:")) {
            this.players(player, Integer.parseInt(string.substring(8)));
            return;
        }
        if (string.startsWith("bans:")) {
            if (this.allowed(player, "unban")) {
                this.bans(player, Integer.parseInt(string.substring(5)));
            }
            return;
        }
        if (string.startsWith("mode:")) {
            if (this.allowed(player, "gamemode")) {
                player.setGameMode(GameMode.valueOf((String)string.substring(5)));
                this.audit(player, "gamemode", player.getName(), string.substring(5));
                this.tell(player, "Modo alterado: " + string.substring(5));
                player.closeInventory();
            }
            return;
        }
        switch (string) {
            case "main": {
                this.main(player);
                break;
            }
            case "modes": {
                if (!this.allowed(player, "gamemode")) break;
                this.modes(player);
                break;
            }
            case "target": {
                this.target(player, button.target);
                break;
            }
            case "kick": 
            case "ban": 
            case "ban1h": 
            case "ban1d": 
            case "unban": {
                this.prepare(player, string, button.target);
                break;
            }
            case "confirm": {
                this.confirm(player);
                break;
            }
            case "cancel": {
                this.pending.remove(player.getUniqueId());
                this.main(player);
                break;
            }
            case "close": {
                player.closeInventory();
                break;
            }
            case "store": {
                this.storeStar(player);
                player.closeInventory();
                break;
            }
            case "tp": 
            case "bring": {
                boolean bl2;
                if (!this.allowed(player, "teleport")) {
                    return;
                }
                Player player2 = Bukkit.getPlayer((UUID)button.target);
                if (player2 == null) {
                    this.tell(player, "Jogador desconectou.");
                    return;
                }
                if (string.equals("bring") && !this.targetAllowed(player, player2)) {
                    return;
                }
                boolean bl3 = bl2 = string.equals("tp") ? player.teleport(player2.getLocation()) : player2.teleport(player.getLocation());
                if (bl2) {
                    this.audit(player, string, player2.getName(), "");
                }
                this.tell(player, bl2 ? "Teleporte conclu\u00eddo." : "Teleporte cancelado.");
                player.closeInventory();
                break;
            }
            case "spawn": {
                this.lobby.goLobby(player);
                break;
            }
            case "fly": {
                boolean bl4;
                if (!this.allowed(player, "fly")) break;
                if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
                    this.tell(player, "Neste modo o voo \u00e9 controlado pelo Minecraft.");
                    return;
                }
                boolean bl5 = bl4 = !player.getAllowFlight();
                if (!bl4) {
                    player.setFlying(false);
                }
                player.setAllowFlight(bl4);
                this.audit(player, "fly", player.getName(), String.valueOf(bl4));
                this.tell(player, bl4 ? "Voo ligado." : "Voo desligado.");
                if (!bl) break;
                this.main(player);
                break;
            }
            case "vanish": {
                if (!this.allowed(player, "vanish")) break;
                boolean bl6 = this.vanished.add(player.getUniqueId());
                if (!bl6) {
                    this.vanished.remove(player.getUniqueId());
                }
                for (Player player3 : Bukkit.getOnlinePlayers()) {
                    if (bl6 && !player3.hasPermission("orbitadmin.vanish")) {
                        player3.hidePlayer((Plugin)this, player);
                        continue;
                    }
                    player3.showPlayer((Plugin)this, player);
                }
                this.lobby.refreshPlayerVisibility();
                this.audit(player, "vanish", player.getName(), String.valueOf(bl6));
                this.tell(player, bl6 ? "Vanish ligado. Equipe ainda pode ver voc\u00ea." : "Vanish desligado.");
                if (!bl) break;
                this.main(player);
            }
        }
    }

    void audit(Player player, String string, String string2, String string3) {
        String string4 = String.valueOf(Instant.now()) + " | " + String.valueOf(player.getUniqueId()) + "/" + player.getName() + " | " + string + " | " + string2 + " | " + string3.replace('\n', ' ').replace('\r', ' ') + System.lineSeparator();
        try {
            Files.writeString(this.getDataFolder().toPath().resolve("historico.log"), (CharSequence)string4, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (Exception exception) {
            this.getLogger().log(Level.SEVERE, "N\u00e3o foi poss\u00edvel gravar hist\u00f3rico: " + string4, exception);
        }
    }

    boolean isVanished(UUID uUID) {
        return this.vanished.contains(uUID);
    }

    void adminModeVanishOff(Player player) {
        if (this.vanished.remove(player.getUniqueId())) {
            for (Player player2 : Bukkit.getOnlinePlayers()) {
                player2.showPlayer((Plugin)this, player);
            }
            if (this.lobby != null) {
                this.lobby.refreshPlayerVisibility();
            }
        }
    }

    public void onDisable() {
        if (this.floatingDisplays != null) {
            this.floatingDisplays.shutdown();
        }
        if (this.voiceExpansion != null) {
            this.voiceExpansion.unregister();
        }
        if (this.nameplates != null) {
            this.nameplates.close();
        }
        try {
            if (this.tabLoadHandler != null && TabAPI.getInstance() != null) {
                TabAPI.getInstance().getEventBus().unregister(this.tabLoadHandler);
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        try {
            if (this.tabPlaceholderManager != null) {
                for (String string : List.of("%orbit_kills%", "%orbit_deaths%", "%orbit_playtime%", "%orbit_kd%", "%orbit_killstreak%", "%orbit_rk_level%", "%orbit_rk_level_bar%", "%orbit_rk_level_progress%")) {
                    this.tabPlaceholderManager.unregisterPlaceholder(string);
                }
                for (String string : this.modePlaceholders) {
                    this.tabPlaceholderManager.unregisterPlaceholder(string);
                }
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
        if (this.promotions != null) {
            this.promotions.close();
        }
        if (this.worldInventories != null) {
            this.worldInventories.close();
        }
        if (this.lobby != null) {
            this.lobby.close();
        }
        if (this.resourcePackDelivery != null) {
            this.resourcePackDelivery.stop();
        }
        for (String string : Bukkit.getOnlinePlayers()) {
            this.removeVoicechatRestriction((Player)string);
            if (string.getOpenInventory().getTopInventory().getHolder() instanceof Menu) {
                string.closeInventory();
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                string.showPlayer((Plugin)this, player);
            }
        }
        this.pending.clear();
        this.vanished.clear();
    }

    private /* synthetic */ void lambda$click$0(Player player, Menu menu, Button button) {
        if (player.isOnline() && player.getOpenInventory().getTopInventory() == menu.inventory && this.allowed(player, "open")) {
            this.handle(player, button);
        }
    }

    private static final class Menu
    implements InventoryHolder {
        Inventory inventory;
        final UUID owner;
        final Map<Integer, Button> buttons = new HashMap<Integer, Button>();

        Menu(UUID uUID) {
            this.owner = uUID;
        }

        public Inventory getInventory() {
            return this.inventory;
        }
    }

    private record Pending(String action, UUID target, String name, String reason, long expires) {
    }

    private record Button(String action, UUID target) {
    }
}

