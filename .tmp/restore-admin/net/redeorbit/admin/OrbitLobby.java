/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.github.retrooper.packetevents.PacketEvents
 *  com.github.retrooper.packetevents.event.PacketListenerAbstract
 *  com.github.retrooper.packetevents.event.PacketListenerCommon
 *  com.github.retrooper.packetevents.event.PacketListenerPriority
 *  com.github.retrooper.packetevents.event.PacketSendEvent
 *  com.github.retrooper.packetevents.protocol.packettype.PacketType$Play$Server
 *  com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSoundEffect
 *  io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  net.kyori.adventure.text.format.TextDecoration
 *  org.bukkit.Bukkit
 *  org.bukkit.GameRule
 *  org.bukkit.Location
 *  org.bukkit.Material
 *  org.bukkit.NamespacedKey
 *  org.bukkit.World
 *  org.bukkit.World$Environment
 *  org.bukkit.WorldCreator
 *  org.bukkit.WorldType
 *  org.bukkit.attribute.Attribute
 *  org.bukkit.attribute.AttributeInstance
 *  org.bukkit.command.CommandSender
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.block.Action
 *  org.bukkit.event.entity.PlayerDeathEvent
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.event.inventory.InventoryDragEvent
 *  org.bukkit.event.player.PlayerChangedWorldEvent
 *  org.bukkit.event.player.PlayerDropItemEvent
 *  org.bukkit.event.player.PlayerInteractEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerPortalEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.event.player.PlayerRespawnEvent
 *  org.bukkit.event.player.PlayerSwapHandItemsEvent
 *  org.bukkit.event.player.PlayerTeleportEvent
 *  org.bukkit.event.player.PlayerTeleportEvent$TeleportCause
 *  org.bukkit.generator.ChunkGenerator
 *  org.bukkit.generator.ChunkGenerator$BiomeGrid
 *  org.bukkit.generator.ChunkGenerator$ChunkData
 *  org.bukkit.generator.WorldInfo
 *  org.bukkit.inventory.EquipmentSlot
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.InventoryHolder
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.BookMeta
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.persistence.PersistentDataType
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.scheduler.BukkitTask
 */
package net.redeorbit.admin;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSoundEffect;
import io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.FileVisitor;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.redeorbit.admin.OrbitAdmin;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

final class OrbitLobby
implements Listener {
    private final JavaPlugin plugin;
    private final NamespacedKey key;
    private final NamespacedKey visibilityKey;
    private final NamespacedKey rulesKey;
    private final NamespacedKey gravityKey;
    private final File file;
    private PacketListenerAbstract portalSoundListener;
    private YamlConfiguration config;
    private volatile Location initialLobbySpawn;
    private volatile boolean joinAtLobby = true;
    private final Map<UUID, Location> initialSmpSpawns = new ConcurrentHashMap<UUID, Location>();
    private final ArrayDeque<TeleportRequest> teleportQueue = new ArrayDeque();
    private final Map<UUID, TeleportRequest> queuedTeleports = new HashMap<UUID, TeleportRequest>();
    private final Map<UUID, Location> expectedTeleports = new HashMap<UUID, Location>();
    private BukkitTask teleportQueueTask;
    private boolean teleportInProgress;

    OrbitLobby(JavaPlugin javaPlugin) {
        boolean bl;
        this.plugin = javaPlugin;
        this.key = new NamespacedKey((Plugin)javaPlugin, "lobby_compass");
        this.visibilityKey = new NamespacedKey((Plugin)javaPlugin, "lobby_player_visibility");
        this.rulesKey = new NamespacedKey((Plugin)javaPlugin, "lobby_rules");
        this.gravityKey = new NamespacedKey((Plugin)javaPlugin, "lobby_original_gravity");
        this.file = new File(javaPlugin.getDataFolder(), "lobby.yml");
        this.config = YamlConfiguration.loadConfiguration((File)this.file);
        if (!this.config.contains("teleport-queue.interval-ticks")) {
            this.config.set("teleport-queue.interval-ticks", (Object)4);
            try {
                this.config.save(this.file);
            }
            catch (Exception exception) {
                // empty catch block
            }
        }
        boolean bl2 = bl = !this.file.exists();
        if (bl) {
            this.config.set("join-at-lobby", (Object)true);
            this.saveLocation("lobby", ((World)Bukkit.getWorlds().getFirst()).getSpawnLocation());
            this.config.set("modes.survival.name", (Object)"Survival");
            this.config.set("modes.survival.icon", (Object)"GRASS_BLOCK");
            this.config.set("modes.survival.enabled", (Object)false);
        }
        if (this.ensureBuiltinModes() || bl) {
            this.save();
        }
        this.loadConfiguredWorlds();
        if (this.migrateModeDestinations()) {
            this.save();
        }
        this.refreshInitialSpawnCache();
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
        this.registerPortalSoundFilter();
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.syncCompass(player, false);
        }
    }

    private void registerPortalSoundFilter() {
        if (Bukkit.getPluginManager().getPlugin("packetevents") == null) {
            return;
        }
        try {
            this.portalSoundListener = new PacketListenerAbstract(this, PacketListenerPriority.NORMAL){
                final /* synthetic */ OrbitLobby this$0;
                {
                    OrbitLobby orbitLobby2 = orbitLobby;
                    Objects.requireNonNull(orbitLobby2);
                    this.this$0 = orbitLobby2;
                    super(packetListenerPriority);
                }

                public void onPacketSend(PacketSendEvent packetSendEvent) {
                    Player player;
                    if (packetSendEvent.getPacketType() != PacketType.Play.Server.SOUND_EFFECT) {
                        return;
                    }
                    Object object = packetSendEvent.getPlayer();
                    if (!(object instanceof Player) || !this.this$0.isLobbyWorld((player = (Player)object).getWorld())) {
                        return;
                    }
                    WrapperPlayServerSoundEffect wrapperPlayServerSoundEffect = new WrapperPlayServerSoundEffect(packetSendEvent);
                    if (wrapperPlayServerSoundEffect.getSound() != null && wrapperPlayServerSoundEffect.getSound().getSoundId().toString().startsWith("minecraft:block.portal.")) {
                        packetSendEvent.setCancelled(true);
                    }
                }
            };
            PacketEvents.getAPI().getEventManager().registerListener((PacketListenerCommon)this.portalSoundListener);
            this.plugin.getLogger().info("Sons de portal desativados no mundo do lobby.");
        }
        catch (Throwable throwable) {
            this.portalSoundListener = null;
            this.plugin.getLogger().log(Level.WARNING, "N\u00e3o foi poss\u00edvel filtrar sons de portal no lobby.", throwable);
        }
    }

    private boolean isLobbyWorld(World world) {
        String string = this.config.getString("lobby.world-name");
        if (string != null && world.getName().equalsIgnoreCase(string)) {
            return true;
        }
        Location location = this.location("lobby");
        return location != null && world.getUID().equals(location.getWorld().getUID());
    }

    /*
     * WARNING - void declaration
     */
    private void loadConfiguredWorlds() {
        Object object;
        Object object222;
        Object object3;
        ConfigurationSection configurationSection;
        String string2;
        Object object4;
        LinkedHashSet<Object> linkedHashSet = new LinkedHashSet<Object>();
        TreeSet treeSet = new TreeSet(String.CASE_INSENSITIVE_ORDER);
        ConfigurationSection configurationSection2 = this.config.getConfigurationSection("world-dimensions");
        if (configurationSection2 != null) {
            object4 = configurationSection2.getKeys(false).iterator();
            while (object4.hasNext()) {
                string2 = (String)object4.next();
                configurationSection = List.of("nether", "end").iterator();
                while (configurationSection.hasNext()) {
                    object3 = (String)configurationSection.next();
                    object222 = this.config.getString("world-dimensions." + string2 + "." + object3);
                    if (object222 == null || ((String)object222).isBlank()) continue;
                    treeSet.add(object222);
                }
            }
        }
        if ((object4 = this.config.getString("lobby.world-name")) != null && !((String)object4).isBlank() && !treeSet.contains(object4)) {
            linkedHashSet.add(object4);
        }
        if ((string2 = this.config.getConfigurationSection("modes")) != null) {
            configurationSection = string2.getKeys(false).iterator();
            while (configurationSection.hasNext()) {
                object3 = (String)configurationSection.next();
                object222 = this.config.getString("modes." + object3 + ".destination.world-name");
                if (object222 == null || ((String)object222).isBlank() || treeSet.contains(object222)) continue;
                linkedHashSet.add(object222);
            }
        }
        if ((configurationSection = this.config.getConfigurationSection("world-hierarchy")) != null) {
            for (Object object222 : configurationSection.getKeys(false)) {
                String string3 = this.config.getString("world-hierarchy." + object222 + ".environment", "NORMAL");
                if (!string3.equalsIgnoreCase("NORMAL") || treeSet.contains(object222)) continue;
                linkedHashSet.add(object222);
            }
        }
        for (Object object222 : linkedHashSet) {
            if (this.config.getBoolean("external-world-generators." + (String)object222, false)) continue;
            try {
                void var9_14;
                NamespacedKey namespacedKey = NamespacedKey.fromString(object222);
                if (namespacedKey == null) {
                    NamespacedKey namespacedKey2 = NamespacedKey.minecraft((String)((String)object222).toLowerCase(Locale.ROOT));
                }
                if ((object = Bukkit.createWorld((WorldCreator)WorldCreator.ofKey((NamespacedKey)var9_14))) == null) {
                    this.plugin.getLogger().warning("N\u00e3o foi poss\u00edvel carregar o mundo configurado: " + object222);
                    continue;
                }
                this.plugin.getLogger().info("Mundo configurado carregado: " + object.getName() + " (" + String.valueOf(object.getKey()) + ")");
            }
            catch (Exception exception) {
                this.plugin.getLogger().log(Level.SEVERE, "Falha carregando mundo configurado: " + object222, exception);
            }
        }
        boolean bl = false;
        if (configurationSection2 != null) {
            for (String string : configurationSection2.getKeys(false)) {
                for (String string3 : List.of("nether", "end")) {
                    String string4 = this.config.getString("world-dimensions." + string + "." + string3);
                    if (string4 == null || string4.isBlank()) continue;
                    try {
                        NamespacedKey namespacedKey = NamespacedKey.fromString((String)string4);
                        if (namespacedKey == null) {
                            namespacedKey = NamespacedKey.minecraft((String)string4.toLowerCase(Locale.ROOT));
                        }
                        World.Environment environment = string3.equals("nether") ? World.Environment.NETHER : World.Environment.THE_END;
                        World world = Bukkit.createWorld((WorldCreator)WorldCreator.ofKey((NamespacedKey)namespacedKey).environment(environment));
                        if (world == null) {
                            this.plugin.getLogger().warning("N\u00e3o foi poss\u00edvel carregar dimens\u00e3o configurada: " + string4);
                            continue;
                        }
                        this.plugin.getLogger().info("Dimens\u00e3o carregada: " + world.getName() + " (" + String.valueOf(world.getEnvironment()) + ")");
                        if (this.config.getString("world-hierarchy." + world.getName() + ".parent") == null) {
                            this.config.set("world-hierarchy." + world.getName() + ".parent", (Object)string);
                            bl = true;
                        }
                        if (this.config.getString("world-hierarchy." + world.getName() + ".environment", "").equals(environment.name())) continue;
                        this.config.set("world-hierarchy." + world.getName() + ".environment", (Object)environment.name());
                        bl = true;
                    }
                    catch (Exception exception) {
                        this.plugin.getLogger().log(Level.SEVERE, "Falha carregando dimens\u00e3o: " + string4, exception);
                    }
                }
            }
        }
        for (String string : linkedHashSet) {
            object = Bukkit.getWorld((String)string);
            if (object == null || object.getEnvironment() != World.Environment.NORMAL || object.getKey().equals((Object)NamespacedKey.minecraft((String)"overworld")) || this.config.contains("world-dimensions." + object.getName() + ".managed")) continue;
            this.config.set("world-dimensions." + object.getName() + ".managed", (Object)true);
            bl = true;
        }
        if (bl) {
            this.save();
        }
    }

    private static Component text(String string) {
        return Component.text((String)string, (TextColor)NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
    }

    private void tell(Player player, String string) {
        player.sendMessage(Component.text((String)"Orbit \u00bb ", (TextColor)NamedTextColor.LIGHT_PURPLE).append(OrbitLobby.text(string)));
    }

    private boolean save() {
        try {
            this.config.save(this.file);
            return true;
        }
        catch (Exception exception) {
            this.plugin.getLogger().log(Level.SEVERE, "N\u00e3o foi poss\u00edvel salvar lobby.yml", exception);
            return false;
        }
    }

    private void saveLocation(String string, Location location) {
        this.config.set(string + ".world", (Object)location.getWorld().getUID().toString());
        this.config.set(string + ".world-name", (Object)location.getWorld().getName());
        this.config.set(string + ".x", (Object)location.getX());
        this.config.set(string + ".y", (Object)location.getY());
        this.config.set(string + ".z", (Object)location.getZ());
        this.config.set(string + ".yaw", (Object)Float.valueOf(location.getYaw()));
        this.config.set(string + ".pitch", (Object)Float.valueOf(location.getPitch()));
    }

    void setLobbyLocation(Location location) {
        this.saveLocation("lobby", location);
        if (!this.save()) {
            throw new IllegalStateException("N\u00e3o foi poss\u00edvel salvar plugins/OrbitAdmin/lobby.yml");
        }
        this.initialLobbySpawn = location.clone();
    }

    private void refreshInitialSpawnCache() {
        this.joinAtLobby = this.config.getBoolean("join-at-lobby", true);
        this.initialLobbySpawn = this.location("lobby");
        this.initialSmpSpawns.clear();
        ConfigurationSection configurationSection = this.config.getConfigurationSection("player-last-smp");
        if (configurationSection == null) {
            return;
        }
        for (String string : configurationSection.getKeys(false)) {
            try {
                UUID uUID = UUID.fromString(string);
                Location location = this.location("player-last-smp." + string);
                if (location == null || !"smp".equals(this.gameMode(location.getWorld()))) continue;
                this.initialSmpSpawns.put(uUID, location);
            }
            catch (IllegalArgumentException illegalArgumentException) {}
        }
    }

    private Location location(String string) {
        World world;
        String string2 = this.config.getString(string + ".world");
        if (string2 == null) {
            return null;
        }
        try {
            world = Bukkit.getWorld((UUID)UUID.fromString(string2));
        }
        catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }
        if (world == null) {
            return null;
        }
        return new Location(world, this.config.getDouble(string + ".x"), this.config.getDouble(string + ".y"), this.config.getDouble(string + ".z"), (float)this.config.getDouble(string + ".yaw"), (float)this.config.getDouble(string + ".pitch"));
    }

    Location modeSpawnPoint(String string) {
        if (string == null) {
            return null;
        }
        String string3 = this.modeIds().stream().filter(string2 -> string2.equalsIgnoreCase(string)).findFirst().orElse(null);
        if (string3 == null) {
            return null;
        }
        Location location = this.location("modes." + string3 + ".spawnpoint");
        return location == null ? null : location.clone();
    }

    private String resolveModeId(String string) {
        if (string == null) {
            return null;
        }
        return this.modeIds().stream().filter(string2 -> string2.equalsIgnoreCase(string) || this.foldMode(this.config.getString("modes." + string2 + ".name", string2)).equals(this.foldMode(string))).findFirst().orElse(null);
    }

    boolean saveModeSpawnPoint(String string, Location location) {
        String string2 = this.resolveModeId(string);
        if (string2 == null || location == null || location.getWorld() == null) {
            return false;
        }
        Location location2 = this.location("modes." + string2 + ".spawnpoint");
        this.saveLocation("modes." + string2 + ".spawnpoint", location);
        if (!this.save()) {
            if (location2 == null) {
                this.config.set("modes." + string2 + ".spawnpoint", null);
            } else {
                this.saveLocation("modes." + string2 + ".spawnpoint", location2);
            }
            return false;
        }
        return true;
    }

    private boolean setModeSpawnPoint(Player player, String string) {
        Object object;
        String string2 = this.resolveModeId(string);
        if (string2 == null && (object = Bukkit.getWorld((String)string)) != null) {
            string2 = this.gameMode((World)object);
        }
        if (string2 == null) {
            this.tell(player, "Modo n\u00e3o reconhecido. Op\u00e7\u00f5es: " + String.join((CharSequence)", ", this.modeIds()) + ".");
            return true;
        }
        object = this.gameMode(player.getWorld());
        if (!string2.equalsIgnoreCase(Objects.toString(object, ""))) {
            this.tell(player, "V\u00e1 para um mundo associado ao modo " + string2 + " para definir o ponto de retorno.");
            return true;
        }
        if (!this.saveModeSpawnPoint(string2, player.getLocation())) {
            this.tell(player, "N\u00e3o foi poss\u00edvel salvar o ponto de retorno; nada foi alterado.");
            return true;
        }
        this.tell(player, "Ponto de retorno do modo " + string2 + " definido em " + player.getWorld().getName() + ".");
        return true;
    }

    private boolean inLobby(Player player) {
        Location location = this.location("lobby");
        return location != null && player.getWorld().getUID().equals(location.getWorld().getUID());
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void queueCrossModeTeleport(PlayerTeleportEvent playerTeleportEvent) {
        String string;
        Player player = playerTeleportEvent.getPlayer();
        Location location = playerTeleportEvent.getTo();
        if (location == null || location.getWorld() == null) {
            return;
        }
        Location location2 = this.expectedTeleports.get(player.getUniqueId());
        if (location2 != null && this.sameLocation(location2, location)) {
            return;
        }
        if (playerTeleportEvent.getFrom().getWorld().equals((Object)location.getWorld())) {
            this.cancelQueuedTeleport(player);
            return;
        }
        String string2 = this.travelGroup(playerTeleportEvent.getFrom().getWorld());
        if (string2.equals(string = this.travelGroup(location.getWorld())) || !this.isManagedTravelGroup(string2) && !this.isManagedTravelGroup(string)) {
            this.cancelQueuedTeleport(player);
            return;
        }
        playerTeleportEvent.setCancelled(true);
        this.enqueueTeleport(player, location);
    }

    private boolean isManagedTravelGroup(String string) {
        return string.equals("lobby") || string.startsWith("mode:");
    }

    private String travelGroup(World world) {
        String string = this.hierarchyRoot(world.getName());
        Location location = this.location("lobby");
        if (location != null && string.equalsIgnoreCase(this.hierarchyRoot(location.getWorld().getName()))) {
            return "lobby";
        }
        String string2 = this.config.getString("world-game-modes." + string);
        if (string2 != null && !string2.isBlank()) {
            return "mode:" + string2.toLowerCase(Locale.ROOT);
        }
        return "world:" + string.toLowerCase(Locale.ROOT);
    }

    String chatGroup(World world) {
        return world == null ? "world:unknown" : this.travelGroup(world);
    }

    private boolean sameLocation(Location location, Location location2) {
        return location.getWorld() != null && location2.getWorld() != null && location.getWorld().getUID().equals(location2.getWorld().getUID()) && location.distanceSquared(location2) < 0.01;
    }

    private void enqueueTeleport(Player player, Location location) {
        if (location.getWorld() == null) {
            this.tell(player, "Destino indispon\u00edvel.");
            return;
        }
        player.closeInventory();
        TeleportRequest teleportRequest = this.queuedTeleports.get(player.getUniqueId());
        if (teleportRequest != null) {
            teleportRequest.destination = location.clone();
            this.tell(player, "Destino atualizado na fila. Posi\u00e7\u00e3o: " + (new ArrayList<TeleportRequest>(this.teleportQueue).indexOf(teleportRequest) + 1) + ".");
            return;
        }
        TeleportRequest teleportRequest2 = new TeleportRequest(player.getUniqueId(), location.clone());
        this.teleportQueue.addLast(teleportRequest2);
        this.queuedTeleports.put(teleportRequest2.player, teleportRequest2);
        this.tell(player, "Voc\u00ea entrou na fila de teleporte. Posi\u00e7\u00e3o: " + (this.teleportQueue.size() + (this.teleportInProgress ? 1 : 0)) + ".");
        this.scheduleTeleportPump(1L);
    }

    private void cancelQueuedTeleport(Player player) {
        TeleportRequest teleportRequest = this.queuedTeleports.remove(player.getUniqueId());
        if (teleportRequest != null) {
            this.teleportQueue.remove(teleportRequest);
            this.tell(player, "Fila de teleporte cancelada.");
        }
    }

    private void scheduleTeleportPump(long l) {
        if (this.teleportQueueTask == null && !this.teleportInProgress && !this.teleportQueue.isEmpty()) {
            this.teleportQueueTask = Bukkit.getScheduler().runTaskLater((Plugin)this.plugin, () -> {
                this.teleportQueueTask = null;
                this.pumpTeleportQueue();
            }, Math.max(1L, l));
        }
    }

    private void pumpTeleportQueue() {
        if (this.teleportInProgress) {
            return;
        }
        TeleportRequest teleportRequest = this.teleportQueue.pollFirst();
        if (teleportRequest == null) {
            return;
        }
        this.queuedTeleports.remove(teleportRequest.player);
        Player player = Bukkit.getPlayer((UUID)teleportRequest.player);
        if (player == null || !player.isOnline()) {
            this.scheduleTeleportPump(1L);
            return;
        }
        Location location = teleportRequest.destination.clone();
        this.expectedTeleports.put(teleportRequest.player, location);
        this.teleportInProgress = true;
        try {
            player.teleportAsync(location).whenComplete((bl, throwable) -> Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
                this.expectedTeleports.remove(teleportRequest.player);
                this.teleportInProgress = false;
                if (player.isOnline()) {
                    if (throwable == null && Boolean.TRUE.equals(bl)) {
                        this.syncCompass(player, true);
                        this.tell(player, "Voc\u00ea chegou ao destino.");
                    } else {
                        this.tell(player, "N\u00e3o foi poss\u00edvel concluir o teleporte. Tente novamente.");
                    }
                }
                this.scheduleTeleportPump(Math.max(1L, this.config.getLong("teleport-queue.interval-ticks", 4L)));
            }));
        }
        catch (Throwable throwable2) {
            this.expectedTeleports.remove(teleportRequest.player);
            this.teleportInProgress = false;
            this.plugin.getLogger().log(Level.WARNING, "Falha no teleporte enfileirado para " + player.getName(), throwable2);
            this.tell(player, "N\u00e3o foi poss\u00edvel iniciar o teleporte.");
            this.scheduleTeleportPump(Math.max(1L, this.config.getLong("teleport-queue.interval-ticks", 4L)));
        }
    }

    @EventHandler
    public void removeQueuedTeleportOnQuit(PlayerQuitEvent playerQuitEvent) {
        UUID uUID = playerQuitEvent.getPlayer().getUniqueId();
        TeleportRequest teleportRequest = this.queuedTeleports.remove(uUID);
        if (teleportRequest != null) {
            this.teleportQueue.remove(teleportRequest);
        }
    }

    private void updateGravity(Player player) {
        AttributeInstance attributeInstance = player.getAttribute(Attribute.GRAVITY);
        if (attributeInstance == null) {
            return;
        }
        if (this.inLobby(player) && player.hasPermission("orbitlobby.use")) {
            if (!player.getPersistentDataContainer().has(this.gravityKey, PersistentDataType.DOUBLE)) {
                player.getPersistentDataContainer().set(this.gravityKey, PersistentDataType.DOUBLE, (Object)attributeInstance.getBaseValue());
            }
            attributeInstance.setBaseValue(0.025);
        } else {
            this.restoreGravity(player);
        }
    }

    private void restoreGravity(Player player) {
        AttributeInstance attributeInstance = player.getAttribute(Attribute.GRAVITY);
        Double d = (Double)player.getPersistentDataContainer().get(this.gravityKey, PersistentDataType.DOUBLE);
        if (attributeInstance != null && d != null) {
            attributeInstance.setBaseValue(d.doubleValue());
        }
        player.getPersistentDataContainer().remove(this.gravityKey);
    }

    String inventoryGroup(World world) {
        String string;
        String string2 = this.hierarchyRoot(world.getName());
        String string3 = this.config.getString("world-game-modes." + string2);
        if (string3 != null && !string3.isBlank() && (string = this.config.getString("mode-inventory-profiles." + string3)) != null && !string.isBlank()) {
            return string;
        }
        return this.rawInventoryGroup(string2);
    }

    private String hierarchyRoot(String string) {
        String string2;
        String string3 = string;
        HashSet<String> hashSet = new HashSet<String>();
        while (hashSet.add(string3) && (string2 = this.config.getString("world-hierarchy." + string3 + ".parent")) != null && !string2.isBlank()) {
            string3 = string2;
        }
        return string3;
    }

    private String rawInventoryGroup(String string) {
        World world = Bukkit.getWorld((String)string);
        String string2 = world == null ? string : world.getKey().toString();
        return string2.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
    }

    private boolean ensureBuiltinModes() {
        LinkedHashMap<String, String> linkedHashMap = new LinkedHashMap<String, String>();
        linkedHashMap.put("survival", "Survival");
        linkedHashMap.put("smp", "SMP");
        linkedHashMap.put("skywars", "SkyWars");
        linkedHashMap.put("bedwars", "BedWars");
        linkedHashMap.put("arenapvp", "Arena PvP");
        linkedHashMap.put("randomkits", "Random Kits");
        boolean bl = false;
        for (Map.Entry entry : linkedHashMap.entrySet()) {
            String string = "modes." + (String)entry.getKey();
            if (this.config.isConfigurationSection(string)) continue;
            this.config.set(string + ".name", entry.getValue());
            String string2 = string + ".icon";
            this.config.set(string2, (Object)(switch ((String)entry.getKey()) {
                case "bedwars" -> "RED_BED";
                case "arenapvp" -> "DIAMOND_SWORD";
                case "randomkits" -> "IRON_SWORD";
                case "skywars" -> "FEATHER";
                default -> "GRASS_BLOCK";
            }));
            this.config.set(string + ".enabled", (Object)false);
            bl = true;
        }
        return bl;
    }

    private boolean migrateModeDestinations() {
        boolean bl = false;
        Location location = this.location("lobby");
        for (String string : this.modeIds()) {
            String string2;
            String string3;
            Location location2 = this.location("modes." + string + ".destination");
            if (location2 == null || location2.getWorld().getEnvironment() != World.Environment.NORMAL || location != null && location2.getWorld().equals((Object)location.getWorld()) || (string3 = this.config.getString("world-game-modes." + (string2 = this.hierarchyRoot(location2.getWorld().getName())))) != null && !string3.equalsIgnoreCase(string)) continue;
            if (!this.config.contains("mode-inventory-profiles." + string)) {
                this.config.set("mode-inventory-profiles." + string, (Object)this.rawInventoryGroup(string2));
                bl = true;
            }
            if (string3 != null) continue;
            this.config.set("world-game-modes." + string2, (Object)string);
            bl = true;
        }
        return bl;
    }

    private boolean ready(String string) {
        Location location = this.location("modes." + string + ".destination");
        Location location2 = this.location("lobby");
        if (this.config.getBoolean("modes." + string + ".destination.use-world-spawn", false)) {
            String string2 = this.config.getString("modes." + string + ".destination.world-name");
            World world = string2 == null ? null : Bukkit.getWorld((String)string2);
            return this.config.getBoolean("modes." + string + ".enabled") && world != null && location2 != null && !world.equals((Object)location2.getWorld());
        }
        return this.config.getBoolean("modes." + string + ".enabled") && location != null && location2 != null && !location.getWorld().getUID().equals(location2.getWorld().getUID());
    }

    private ItemStack compass() {
        ItemStack itemStack = new ItemStack(Material.CLOCK);
        ItemMeta itemMeta = itemStack.getItemMeta();
        NamespacedKey namespacedKey = NamespacedKey.fromString((String)"orbit:controller");
        if (namespacedKey != null) {
            itemMeta.setItemModel(namespacedKey);
        }
        itemMeta.displayName(Component.text((String)"Selecionar modo", (TextColor)NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
        itemMeta.lore(List.of(OrbitLobby.text("Clique direito para abrir"), OrbitLobby.text("Ou use /modos")));
        itemMeta.getPersistentDataContainer().set(this.key, PersistentDataType.BYTE, (Object)1);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private boolean playersHidden(Player player) {
        return this.config.getBoolean("player-visibility." + String.valueOf(player.getUniqueId()), true);
    }

    private ItemStack visibilityItem(Player player) {
        boolean bl = this.playersHidden(player);
        ItemStack itemStack = new ItemStack(bl ? Material.LIME_DYE : Material.GRAY_DYE);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(Component.text((String)(bl ? "Jogadores ocultos" : "Jogadores vis\u00edveis"), (TextColor)(bl ? NamedTextColor.GREEN : NamedTextColor.GRAY)).decoration(TextDecoration.ITALIC, false));
        itemMeta.lore(List.of(OrbitLobby.text("Clique para " + (bl ? "mostrar" : "esconder") + " os jogadores")));
        itemMeta.getPersistentDataContainer().set(this.visibilityKey, PersistentDataType.BYTE, (Object)1);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack rulesItem() {
        ItemStack itemStack = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta bookMeta = (BookMeta)itemStack.getItemMeta();
        bookMeta.setTitle("Regras da Rede Orbit");
        bookMeta.setAuthor("Rede Orbit");
        bookMeta.setPages(List.of("\u00a75\u00a7lREGRAS DA ORBIT\n\n\u00a70\u2022 Respeite jogadores e equipe.\n\n\u00a70\u2022 N\u00e3o use hacks ou vantagens externas.\n\n\u00a70\u2022 N\u00e3o abuse de bugs ou exploits.", "\u00a75\u00a7lBOA CONVIV\u00caNCIA\n\n\u00a70\u2022 Evite spam e ofensas no chat.\n\n\u00a70\u2022 Siga as regras espec\u00edficas de cada modo e as orienta\u00e7\u00f5es da equipe.\n\n\u00a70Divirta-se e bom jogo!"));
        bookMeta.displayName(Component.text((String)"Regras", (TextColor)NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
        bookMeta.lore(List.of(OrbitLobby.text("Clique para consultar as regras da rede")));
        bookMeta.getPersistentDataContainer().set(this.rulesKey, PersistentDataType.BYTE, (Object)1);
        itemStack.setItemMeta((ItemMeta)bookMeta);
        return itemStack;
    }

    private boolean isCompass(ItemStack itemStack) {
        return itemStack != null && itemStack.hasItemMeta() && itemStack.getItemMeta().getPersistentDataContainer().has(this.key, PersistentDataType.BYTE);
    }

    private boolean isVisibilityItem(ItemStack itemStack) {
        return itemStack != null && (itemStack.getType() == Material.LIME_DYE || itemStack.getType() == Material.GRAY_DYE) && itemStack.hasItemMeta() && itemStack.getItemMeta().getPersistentDataContainer().has(this.visibilityKey, PersistentDataType.BYTE);
    }

    private boolean isRulesItem(ItemStack itemStack) {
        return itemStack != null && itemStack.hasItemMeta() && itemStack.getItemMeta().getPersistentDataContainer().has(this.rulesKey, PersistentDataType.BYTE);
    }

    private boolean isReservedLobbySlot(int n) {
        return n == 2 || n == 4 || n == 6;
    }

    private int firstFreeLobbyInventorySlot(Player player) {
        for (int i = 0; i < 36; ++i) {
            ItemStack itemStack;
            if (this.isReservedLobbySlot(i) || (itemStack = player.getInventory().getItem(i)) != null && !itemStack.getType().isAir()) continue;
            return i;
        }
        return -1;
    }

    private boolean movePinnedSlotItem(Player player, int n, boolean bl) {
        ItemStack itemStack = player.getInventory().getItem(n);
        if (itemStack == null || itemStack.getType().isAir()) {
            return true;
        }
        int n2 = this.firstFreeLobbyInventorySlot(player);
        if (n2 < 0) {
            if (bl) {
                this.tell(player, "Libere um espa\u00e7o no invent\u00e1rio para organizar os itens do lobby.");
            }
            return false;
        }
        player.getInventory().setItem(n2, itemStack);
        return true;
    }

    private void removeCompass(Player player) {
        for (int i = 0; i < player.getInventory().getSize(); ++i) {
            if (!this.isCompass(player.getInventory().getItem(i))) continue;
            player.getInventory().setItem(i, null);
        }
        if (this.isCompass(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private void removeVisibilityItem(Player player) {
        for (int i = 0; i < player.getInventory().getSize(); ++i) {
            if (!this.isVisibilityItem(player.getInventory().getItem(i))) continue;
            player.getInventory().setItem(i, null);
        }
        if (this.isVisibilityItem(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private void removeRulesItem(Player player) {
        for (int i = 0; i < player.getInventory().getSize(); ++i) {
            if (!this.isRulesItem(player.getInventory().getItem(i))) continue;
            player.getInventory().setItem(i, null);
        }
        if (this.isRulesItem(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private void syncVisibilityItem(Player player, boolean bl) {
        if (!this.inLobby(player) || !player.hasPermission("orbitlobby.use")) {
            this.removeVisibilityItem(player);
            return;
        }
        int n = 6;
        int n2 = -1;
        for (int i = 0; i < 36; ++i) {
            if (!this.isVisibilityItem(player.getInventory().getItem(i))) continue;
            if (n2 < 0) {
                n2 = i;
                continue;
            }
            player.getInventory().setItem(i, null);
        }
        if (n2 != n && !this.movePinnedSlotItem(player, n, bl)) {
            return;
        }
        if (n2 >= 0 && n2 != n) {
            player.getInventory().setItem(n2, null);
        }
        player.getInventory().setItem(n, this.visibilityItem(player));
    }

    private void syncRulesItem(Player player, boolean bl) {
        if (!this.inLobby(player) || !player.hasPermission("orbitlobby.use")) {
            this.removeRulesItem(player);
            return;
        }
        int n = 2;
        int n2 = -1;
        for (int i = 0; i < 36; ++i) {
            if (!this.isRulesItem(player.getInventory().getItem(i))) continue;
            if (n2 < 0) {
                n2 = i;
                continue;
            }
            player.getInventory().setItem(i, null);
        }
        if (n2 != n && !this.movePinnedSlotItem(player, n, bl)) {
            return;
        }
        if (n2 >= 0 && n2 != n) {
            player.getInventory().setItem(n2, null);
        }
        player.getInventory().setItem(n, this.rulesItem());
    }

    private boolean targetVanished(Player player) {
        OrbitAdmin orbitAdmin;
        JavaPlugin javaPlugin = this.plugin;
        return javaPlugin instanceof OrbitAdmin && (orbitAdmin = (OrbitAdmin)javaPlugin).isVanished(player.getUniqueId());
    }

    private void applyVisibility(Player player, Player player2) {
        boolean bl;
        if (player.equals((Object)player2)) {
            return;
        }
        boolean bl2 = bl = this.inLobby(player) && this.playersHidden(player) || this.targetVanished(player2) && !player.hasPermission("orbitadmin.vanish");
        if (bl) {
            if (player.canSee(player2)) {
                player.hidePlayer((Plugin)this.plugin, player2);
            }
        } else if (!player.canSee(player2)) {
            player.showPlayer((Plugin)this.plugin, player2);
        }
    }

    void refreshPlayerVisibility() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            for (Player player2 : Bukkit.getOnlinePlayers()) {
                this.applyVisibility(player, player2);
            }
        }
    }

    private void refreshViewer(Player player) {
        for (Player player2 : Bukkit.getOnlinePlayers()) {
            this.applyVisibility(player, player2);
        }
    }

    private void toggleVisibility(Player player) {
        boolean bl = !this.playersHidden(player);
        this.config.set("player-visibility." + String.valueOf(player.getUniqueId()), (Object)bl);
        this.save();
        this.syncVisibilityItem(player, false);
        this.refreshViewer(player);
        this.tell(player, bl ? "Jogadores ocultos." : "Jogadores vis\u00edveis.");
    }

    private void syncCompass(Player player, boolean bl) {
        this.updateGravity(player);
        if (!this.inLobby(player) || !player.hasPermission("orbitlobby.use")) {
            this.removeCompass(player);
            this.removeVisibilityItem(player);
            this.removeRulesItem(player);
            this.refreshViewer(player);
            return;
        }
        int n = -1;
        for (int i = 0; i < player.getInventory().getSize(); ++i) {
            if (!this.isCompass(player.getInventory().getItem(i))) continue;
            if (n < 0) {
                n = i;
                continue;
            }
            player.getInventory().setItem(i, null);
        }
        this.syncVisibilityItem(player, bl);
        this.syncRulesItem(player, bl);
        this.refreshViewer(player);
        ItemStack itemStack = player.getInventory().getItem(4);
        if (itemStack != null && !itemStack.getType().isAir() && !this.isCompass(itemStack)) {
            int n2 = -1;
            for (int i = 0; i < player.getInventory().getSize(); ++i) {
                ItemStack itemStack2;
                if (this.isReservedLobbySlot(i) || (itemStack2 = player.getInventory().getItem(i)) != null && !itemStack2.getType().isAir()) continue;
                n2 = i;
                break;
            }
            if (n2 < 0) {
                if (bl) {
                    this.tell(player, "Libere um espa\u00e7o no invent\u00e1rio para mover o seletor ao centro da hotbar.");
                }
                return;
            }
            player.getInventory().setItem(n2, itemStack);
        }
        if (n >= 0 && n != 4) {
            player.getInventory().setItem(n, null);
        }
        player.getInventory().setItem(4, this.compass());
    }

    private boolean use(Player player) {
        return true;
    }

    private boolean manage(Player player) {
        if (player.hasPermission("orbitlobby.manage")) {
            return true;
        }
        this.tell(player, "Apenas a administra\u00e7\u00e3o pode configurar os destinos.");
        return false;
    }

    void goLobby(Player player) {
        if (!this.use(player)) {
            return;
        }
        Location location = this.location("lobby");
        if (location == null) {
            this.tell(player, "Lobby indispon\u00edvel: o mundo n\u00e3o est\u00e1 carregado. Avise a equipe.");
            return;
        }
        this.teleport(player, location);
    }

    private void teleport(Player player, Location location) {
        this.enqueueTeleport(player, location);
    }

    boolean queueAdminTeleport(Player player, Player player2) {
        if (player == null || !player.isOnline() || player2 == null || !player2.isOnline() || player2.getWorld() == null) {
            return false;
        }
        this.enqueueTeleport(player, player2.getLocation());
        return true;
    }

    private void goMode(Player player, String string) {
        Location location;
        if (!this.use(player)) {
            return;
        }
        if (!this.config.isConfigurationSection("modes." + string)) {
            this.tell(player, "Modo n\u00e3o encontrado. Use /modos listar.");
            return;
        }
        if (!this.ready(string)) {
            this.tell(player, this.config.getString("modes." + string + ".name", string) + ": Em breve. Destino ainda n\u00e3o dispon\u00edvel.");
            return;
        }
        Location location2 = location = string.equalsIgnoreCase("smp") ? this.initialSmpSpawns.get(player.getUniqueId()) : null;
        if (location == null) {
            location = this.modeSpawnPoint(string);
        }
        if (location == null && this.config.getBoolean("modes." + string + ".destination.use-world-spawn", false)) {
            World world;
            String string2 = this.config.getString("modes." + string + ".destination.world-name");
            World world2 = world = string2 == null ? null : Bukkit.getWorld((String)string2);
            if (world != null) {
                location = world.getSpawnLocation();
            }
        }
        if (location == null) {
            location = this.location("modes." + string + ".destination");
        }
        if (location == null) {
            this.tell(player, "Destino do modo indispon\u00edvel.");
            return;
        }
        this.teleport(player, location.clone());
    }

    List<String> modeIds() {
        ConfigurationSection configurationSection = this.config.getConfigurationSection("modes");
        return configurationSection == null ? List.of() : new ArrayList(configurationSection.getKeys(false));
    }

    String gameMode(World world) {
        if (world == null) {
            return null;
        }
        Location location = this.location("lobby");
        String string = this.hierarchyRoot(world.getName());
        if (location != null && string.equalsIgnoreCase(this.hierarchyRoot(location.getWorld().getName()))) {
            return null;
        }
        String string2 = this.config.getString("world-game-modes." + string);
        return string2 == null || string2.isBlank() ? null : string2.toLowerCase(Locale.ROOT);
    }

    String modeOnline(String string) {
        World world;
        String string2 = "modes." + string;
        if (!this.config.getBoolean(string2 + ".enabled", false)) {
            return "EM BREVE";
        }
        String string3 = this.config.getString(string2 + ".destination.world-name");
        World world2 = world = string3 == null ? null : Bukkit.getWorld((String)string3);
        if (world == null) {
            return "EM BREVE";
        }
        String string4 = this.inventoryGroup(world);
        long l = Bukkit.getOnlinePlayers().stream().filter(player -> !this.targetVanished((Player)player) && this.inventoryGroup(player.getWorld()).equals(string4)).count();
        return Long.toString(l);
    }

    String modePlayerCount(String string) {
        World world;
        String string2 = this.config.getString("modes." + string + ".destination.world-name");
        World world2 = world = string2 == null ? null : Bukkit.getWorld((String)string2);
        if (world == null) {
            for (World world3 : Bukkit.getWorlds()) {
                if (!string.equalsIgnoreCase(Objects.toString(this.gameMode(world3), ""))) continue;
                world = world3;
                break;
            }
        }
        if (world == null) {
            return "0";
        }
        String string3 = this.inventoryGroup(world);
        long l = Bukkit.getOnlinePlayers().stream().filter(player -> !this.targetVanished((Player)player) && this.inventoryGroup(player.getWorld()).equals(string3)).count();
        return Long.toString(l);
    }

    private void open(Player player) {
        String string2;
        Selector selector = new Selector(player.getUniqueId());
        selector.inventory = Bukkit.createInventory((InventoryHolder)selector, (int)54, (Component)OrbitLobby.text("Rede Orbit \u2022 Modos"));
        int n = 0;
        for (String string2 : this.modeIds()) {
            if (n >= 45) break;
            Material material = Material.matchMaterial((String)this.config.getString("modes." + string2 + ".icon", "GRASS_BLOCK"));
            if (material == null || !material.isItem() || material.isAir()) {
                material = Material.GRASS_BLOCK;
            }
            ItemStack itemStack = new ItemStack(material);
            ItemMeta itemMeta = itemStack.getItemMeta();
            itemMeta.displayName(OrbitLobby.text(this.config.getString("modes." + string2 + ".name", string2)));
            itemMeta.lore(List.of(Component.text((String)("Jogando agora: " + this.modePlayerCount(string2)), (TextColor)NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false), Component.text((String)(this.ready(string2) ? "Clique para entrar" : "Em breve"), (TextColor)(this.ready(string2) ? NamedTextColor.GREEN : NamedTextColor.GRAY)).decoration(TextDecoration.ITALIC, false), OrbitLobby.text("/modos ir " + string2)));
            itemStack.setItemMeta(itemMeta);
            selector.inventory.setItem(n, itemStack);
            selector.destinations.put(n++, string2);
        }
        ItemStack itemStack = new ItemStack(Material.BARRIER);
        string2 = itemStack.getItemMeta();
        string2.displayName(OrbitLobby.text("Fechar"));
        itemStack.setItemMeta((ItemMeta)string2);
        selector.inventory.setItem(49, itemStack);
        player.openInventory(selector.inventory);
    }

    private boolean openCustomModeMenu(Player player) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (plugin == null || !plugin.isEnabled()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(plugin.getClass().getMethod("openMenu", Player.class, String.class).invoke((Object)plugin, player, "modos"));
        }
        catch (LinkageError | ReflectiveOperationException throwable) {
            this.plugin.getLogger().warning("CustomMenus indisponivel; usando seletor antigo: " + throwable.getMessage());
            return false;
        }
    }

    boolean onCommand(CommandSender commandSender, String string, String[] stringArray) {
        if (!List.of("lobby", "spawn", "setlobby", "modos").contains(string)) {
            return false;
        }
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use este comando dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        if (!this.use(player)) {
            return true;
        }
        if (string.equals("spawn")) {
            if (stringArray.length != 0) {
                this.tell(player, "Use /spawn sem argumentos.");
            } else {
                String string2 = this.gameMode(player.getWorld());
                Location location = this.modeSpawnPoint(string2);
                if (location == null) {
                    location = player.getWorld().getSpawnLocation();
                }
                this.teleport(player, location);
            }
            return true;
        }
        if (string.equals("lobby")) {
            if (stringArray.length != 0) {
                this.tell(player, "Use /lobby sem argumentos.");
            } else {
                this.goLobby(player);
            }
            return true;
        }
        if (string.equals("setlobby")) {
            if (!this.manage(player)) {
                return true;
            }
            if (stringArray.length != 0) {
                this.tell(player, "Use /setlobby no ponto de chegada.");
                return true;
            }
            for (String string3 : this.modeIds()) {
                Location location = this.location("modes." + string3 + ".destination");
                if (location == null || !location.getWorld().equals((Object)player.getWorld())) continue;
                this.tell(player, "Este mundo j\u00e1 \u00e9 destino de um modo. Escolha um mundo exclusivo para o lobby.");
                return true;
            }
            this.saveLocation("lobby", player.getLocation());
            if (this.save()) {
                this.tell(player, "Lobby salvo neste mundo e posi\u00e7\u00e3o.");
                for (String string3 : Bukkit.getOnlinePlayers()) {
                    this.syncCompass((Player)string3, true);
                }
            }
            return true;
        }
        if (stringArray.length == 0) {
            this.open(player);
            return true;
        }
        String string4 = stringArray[0].toLowerCase(Locale.ROOT);
        if (string4.equals("ir") && stringArray.length == 2) {
            if (this.validId(stringArray[1])) {
                this.goMode(player, stringArray[1]);
            } else {
                this.tell(player, "ID de modo inv\u00e1lido.");
            }
            return true;
        }
        if (string4.equals("bussola") && stringArray.length == 1) {
            if (!this.inLobby(player)) {
                this.tell(player, "A b\u00fassola \u00e9 entregue apenas no lobby. Use /lobby.");
            } else {
                this.syncCompass(player, true);
            }
            return true;
        }
        if (string4.equals("listar") && stringArray.length == 1) {
            for (String string5 : this.modeIds()) {
                this.tell(player, string5 + " \u2014 " + this.config.getString("modes." + string5 + ".name", string5) + " \u2014 " + (this.ready(string5) ? "Dispon\u00edvel" : "Em breve"));
            }
            return true;
        }
        if (!List.of("set", "adicionar", "desativar", "reload").contains(string4)) {
            this.help(player);
            return true;
        }
        if (!this.manage(player)) {
            return true;
        }
        if (string4.equals("reload") && stringArray.length == 1) {
            this.config = YamlConfiguration.loadConfiguration((File)this.file);
            for (Player player2 : Bukkit.getOnlinePlayers()) {
                this.syncCompass(player2, true);
            }
            this.tell(player, "Configura\u00e7\u00e3o do lobby recarregada.");
            return true;
        }
        if (stringArray.length < 2 || !this.validId(stringArray[1])) {
            this.help(player);
            return true;
        }
        String string6 = stringArray[1];
        String string7 = "modes." + string6;
        if (string4.equals("adicionar") && stringArray.length >= 3) {
            if (this.config.isConfigurationSection(string7)) {
                this.tell(player, "Esse modo j\u00e1 existe.");
                return true;
            }
            if (this.modeIds().size() >= 45) {
                this.tell(player, "O seletor aceita at\u00e9 45 modos.");
                return true;
            }
            String string8 = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 2, stringArray.length));
            if (string8.length() > 40) {
                this.tell(player, "Use um nome com at\u00e9 40 caracteres.");
                return true;
            }
            this.config.set(string7 + ".name", (Object)string8);
            this.config.set(string7 + ".icon", (Object)"GRASS_BLOCK");
            this.config.set(string7 + ".enabled", (Object)false);
            if (this.save()) {
                this.tell(player, "Modo adicionado como Em breve.");
            }
            return true;
        }
        if (!this.config.isConfigurationSection(string7)) {
            this.tell(player, "Modo n\u00e3o existe. Use /modos adicionar <id> <nome>.");
            return true;
        }
        if (string4.equals("set") && stringArray.length == 2) {
            if (this.inLobby(player)) {
                this.tell(player, "O modo precisa ficar em outro mundo, separado do lobby.");
                return true;
            }
            String string9 = this.hierarchyRoot(player.getWorld().getName());
            if (!this.config.getString("world-game-modes." + string9, "").equalsIgnoreCase(string6)) {
                this.setWorldGameMode(player, new String[]{string9, "setarmodojogo", string6});
                if (!this.config.getString("world-game-modes." + string9, "").equalsIgnoreCase(string6)) {
                    return true;
                }
            }
            this.saveLocation(string7 + ".destination", player.getLocation());
            this.config.set(string7 + ".enabled", (Object)true);
            if (this.save()) {
                this.tell(player, "Destino de " + string6 + " salvo e ativado.");
            }
            return true;
        }
        if (string4.equals("desativar") && stringArray.length == 2) {
            this.config.set(string7 + ".enabled", (Object)false);
            if (this.save()) {
                this.tell(player, "Modo marcado como Em breve.");
            }
            return true;
        }
        this.help(player);
        return true;
    }

    private boolean validId(String string) {
        return string.matches("[a-z0-9_-]{1,32}");
    }

    private void help(Player player) {
        this.tell(player, "/modos \u2022 /modos ir <id> \u2022 /modos listar \u2022 /modos bussola \u2022 /lobby");
        if (player.hasPermission("orbitlobby.manage")) {
            this.tell(player, "/setlobby \u2022 /modos adicionar <id> <nome> \u2022 /modos set <id> \u2022 /modos desativar <id> \u2022 /modos reload \u2022 /mundo <mundo> setarmodojogo <modo> \u2022 /mundo <modo> spawnpoint");
        }
    }

    boolean worldCommand(CommandSender commandSender, String[] stringArray) {
        Object object;
        String string;
        WorldType worldType;
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use este comando dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        if (!this.manage(player)) {
            return true;
        }
        if (stringArray.length == 2 && stringArray[1].equalsIgnoreCase("spawnpoint")) {
            return this.setModeSpawnPoint(player, stringArray[0]);
        }
        if (stringArray.length >= 3 && List.of("regra", "gamerule").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            return ((OrbitAdmin)this.plugin).runGameRule(commandSender, Arrays.copyOfRange(stringArray, 1, stringArray.length));
        }
        if (stringArray.length == 4 && Bukkit.getWorld((String)stringArray[0]) != null && List.of("regra", "gamerule").contains(stringArray[1].toLowerCase(Locale.ROOT))) {
            return ((OrbitAdmin)this.plugin).runGameRule(commandSender, new String[]{stringArray[2], stringArray[3], stringArray[0]});
        }
        if (stringArray.length == 3 && Bukkit.getWorld((String)stringArray[0]) != null && stringArray[1].equalsIgnoreCase("luz")) {
            return ((OrbitAdmin)this.plugin).worldRules().command(commandSender, "luz", new String[]{stringArray[2], stringArray[0]});
        }
        if (stringArray.length >= 3 && stringArray[1].equalsIgnoreCase("setarmodojogo")) {
            return this.setWorldGameMode(player, stringArray);
        }
        if (stringArray.length >= 1 && stringArray[0].equalsIgnoreCase("listar")) {
            return this.listWorlds(player, stringArray);
        }
        if (stringArray.length >= 2 && stringArray[0].equalsIgnoreCase("deletar")) {
            return this.deleteWorld(player, stringArray);
        }
        if (stringArray.length >= 2 && stringArray[0].equalsIgnoreCase("dimensao")) {
            return this.deleteDimension(player, stringArray);
        }
        if (stringArray.length >= 2 && stringArray[0].equalsIgnoreCase("sub")) {
            return this.createSubworld(player, stringArray);
        }
        if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("vincular")) {
            return this.linkWorld(player, stringArray[1], stringArray[2]);
        }
        if (stringArray.length >= 3 && stringArray[0].equalsIgnoreCase("dimensoes")) {
            return this.addDimensions(player, stringArray);
        }
        String string2 = null;
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("tp")) {
            string2 = stringArray[1];
        } else if (stringArray.length == 2 && stringArray[1].equalsIgnoreCase("tp")) {
            string2 = stringArray[0];
        } else if (stringArray.length == 1 && !List.of("listar", "criarnovo", "dimensoes", "deletar", "sub", "vincular").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            string2 = stringArray[0];
        }
        if (string2 != null) {
            World world = Bukkit.getWorld((String)string2);
            if (world == null) {
                this.tell(player, "Mundo n\u00e3o carregado. Consulte /mundo listar.");
                return true;
            }
            this.teleport(player, world.getSpawnLocation());
            return true;
        }
        if (stringArray.length < 3 || !stringArray[0].equalsIgnoreCase("criarnovo")) {
            this.tell(player, "Use /mundo listar, /mundo <modo> spawnpoint, /mundo <mundo> setarmodojogo <modo>, /mundo <mundo> luz <on|off|status>, /mundo gamerule <regra> <valor> [mundo], /mundo sub criar <pai> <nome> <tipo>, /mundo vincular <pai> <filho> ou /mundo deletar <mundo>.");
            return true;
        }
        String string3 = stringArray[1].toLowerCase(Locale.ROOT);
        String string4 = stringArray[2].toLowerCase(Locale.ROOT);
        if (!this.validId(string3)) {
            this.tell(player, "Nome inv\u00e1lido. Use letras min\u00fasculas, n\u00fameros, _ ou -; m\u00e1ximo 32 caracteres.");
            return true;
        }
        File file = new File(this.plugin.getDataFolder().getParentFile().getParentFile(), string3);
        if (Bukkit.getWorld((String)string3) != null || file.exists()) {
            this.tell(player, "J\u00e1 existe mundo ou pasta com esse nome. Nada foi sobrescrito.");
            return true;
        }
        Object object2 = string4;
        int n = -1;
        switch (((String)object2).hashCode()) {
            case -1039745817: {
                if (!((String)object2).equals("normal")) break;
                n = 0;
                break;
            }
            case 1271599715: {
                if (!((String)object2).equals("amplified")) break;
                n = 1;
                break;
            }
            case -2058412499: {
                if (!((String)object2).equals("amplificado")) break;
                n = 2;
                break;
            }
            case 3145593: {
                if (!((String)object2).equals("flat")) break;
                n = 3;
                break;
            }
            case 106748518: {
                if (!((String)object2).equals("plano")) break;
                n = 4;
                break;
            }
            case 111985813: {
                if (!((String)object2).equals("vazio")) break;
                n = 5;
                break;
            }
            case 3625364: {
                if (!((String)object2).equals("void")) break;
                n = 6;
            }
        }
        switch (n) {
            case 0: {
                WorldType worldType2 = WorldType.NORMAL;
                break;
            }
            case 1: 
            case 2: {
                WorldType worldType2 = WorldType.AMPLIFIED;
                break;
            }
            case 3: 
            case 4: {
                WorldType worldType2 = WorldType.FLAT;
                break;
            }
            case 5: 
            case 6: {
                WorldType worldType2 = WorldType.NORMAL;
                break;
            }
            default: {
                WorldType worldType2 = worldType = null;
            }
        }
        if (worldType == null) {
            this.tell(player, "Tipo aceito: normal, amplified, flat ou vazio.");
            return true;
        }
        object2 = new LinkedHashSet();
        for (n = 3; n < stringArray.length; ++n) {
            string = stringArray[n].toLowerCase(Locale.ROOT);
            if (!List.of("nether", "end").contains(string)) {
                this.tell(player, "Dimens\u00f5es aceitas: nether e end. Exemplo: /mundo criarnovo survival normal nether end.");
                return true;
            }
            if (object2.add(string)) continue;
            this.tell(player, "Par\u00e2metro repetido: " + string + ".");
            return true;
        }
        if (this.dimensionExists(string3)) {
            this.tell(player, "J\u00e1 existe mundo ou pasta com esse nome. Nada foi sobrescrito.");
            return true;
        }
        WorldCreator worldCreator = object2.iterator();
        while (worldCreator.hasNext()) {
            string = (String)worldCreator.next();
            object = this.dimensionName(string3, string);
            if (!this.dimensionExists((String)object)) continue;
            this.tell(player, "J\u00e1 existe mundo ou pasta para a dimens\u00e3o " + (String)object + ". Nada foi sobrescrito.");
            return true;
        }
        this.tell(player, "Criando mundo " + string3 + " (" + string4 + "). A cria\u00e7\u00e3o pode levar alguns minutos.");
        try {
            worldCreator = WorldCreator.ofKey((NamespacedKey)NamespacedKey.minecraft((String)string3)).type(worldType).generateStructures(true);
            if (string4.equals("vazio") || string4.equals("void")) {
                worldCreator.generator((ChunkGenerator)new EmptyGenerator());
            }
            if ((string = Bukkit.createWorld((WorldCreator)worldCreator)) == null) {
                this.tell(player, "Paper n\u00e3o conseguiu criar o mundo. Consulte o console.");
                return true;
            }
            this.config.set("world-dimensions." + string3 + ".managed", (Object)true);
            this.config.set("world-hierarchy." + string3 + ".environment", (Object)World.Environment.NORMAL.name());
            object = object2.iterator();
            while (object.hasNext()) {
                String string5 = (String)object.next();
                World world = this.createDimension(string3, string5);
                if (world == null) {
                    this.tell(player, "Mundo principal criado, mas dimens\u00e3o " + string5 + " falhou. Consulte o console; o mundo n\u00e3o foi apagado.");
                    this.save();
                    return true;
                }
                this.config.set("world-dimensions." + string3 + "." + string5, (Object)world.getName());
                this.registerChild(string3, world);
            }
            if (string3.equals("lobby")) {
                this.saveLocation("lobby", string.getSpawnLocation());
                this.config.set("join-at-lobby", (Object)true);
                this.initialLobbySpawn = string.getSpawnLocation().clone();
                this.joinAtLobby = true;
                this.tell(player, "Mundo lobby criado e definido como entrada do servidor.");
            } else if (string3.equals("survival")) {
                this.config.set("modes.survival.name", (Object)"Survival");
                this.config.set("modes.survival.icon", (Object)"GRASS_BLOCK");
                if (!this.config.contains("mode-inventory-profiles.survival")) {
                    this.config.set("mode-inventory-profiles.survival", (Object)this.initialModeProfile("survival", (World)string));
                }
                this.config.set("world-game-modes." + string3, (Object)"survival");
                this.saveLocation("modes.survival.destination", string.getSpawnLocation());
                this.config.set("modes.survival.enabled", (Object)true);
                this.tell(player, "Mundo Survival criado e ativado no seletor.");
            } else {
                this.tell(player, "Mundo criado sem modo associado. Vincule com /mundo " + string3 + " setarmodojogo <modo>.");
            }
            if (!this.save()) {
                this.tell(player, "Erro ao salvar lobby.yml. Consulte o console antes de reiniciar.");
            } else {
                this.tell(player, (String)(object2.isEmpty() ? "Portais do mundo ficar\u00e3o desativados." : "Dimens\u00f5es vinculadas: " + String.join((CharSequence)", ", (Iterable<? extends CharSequence>)object2) + "."));
            }
            this.teleport(player, string.getSpawnLocation());
            return true;
        }
        catch (Exception exception) {
            this.plugin.getLogger().log(Level.SEVERE, "Falha criando mundo " + string3, exception);
            this.tell(player, "Falha criando mundo. Consulte o console.");
            return true;
        }
    }

    private boolean setWorldGameMode(Player player, String[] stringArray) {
        if (stringArray.length < 3) {
            this.tell(player, "Use /mundo <mundo> setarmodojogo <modo>.");
            return true;
        }
        World world2 = Bukkit.getWorld((String)stringArray[0]);
        if (world2 == null) {
            this.tell(player, "Mundo n\u00e3o carregado: " + stringArray[0] + ".");
            return true;
        }
        if (world2.getEnvironment() != World.Environment.NORMAL) {
            this.tell(player, "Associe o modo ao mundo principal Overworld; Nether e End herdam o modo dele.");
            return true;
        }
        String string = this.hierarchyRoot(world2.getName());
        if (!string.equalsIgnoreCase(world2.getName())) {
            this.tell(player, "Esse mundo j\u00e1 \u00e9 submundo de " + string + ". Associe o modo ao mundo principal.");
            return true;
        }
        Location location = this.location("lobby");
        if (this.isLobbyWorld(world2) || location != null && location.getWorld().equals((Object)world2)) {
            this.tell(player, "O mundo do lobby n\u00e3o pode receber um modo de jogo.");
            return true;
        }
        String string3 = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 2, stringArray.length)).trim();
        String string4 = this.modeIds().stream().filter(string2 -> string2.equalsIgnoreCase(string3) || this.foldMode(this.config.getString("modes." + string2 + ".name", string2)).equals(this.foldMode(string3))).findFirst().orElse(null);
        if (string4 == null) {
            this.tell(player, "Modo n\u00e3o reconhecido. Op\u00e7\u00f5es: " + String.join((CharSequence)", ", this.modeIds()) + ".");
            return true;
        }
        String string5 = "world-game-modes." + world2.getName();
        String string6 = "mode-inventory-profiles." + string4;
        String string7 = "modes." + string4;
        Object object = this.config.get(string5);
        Object object2 = this.config.get(string6);
        Object object3 = this.config.get(string7 + ".enabled");
        boolean bl = this.config.contains(string7 + ".enabled");
        Location location2 = this.location(string7 + ".destination");
        String string8 = location2 == null ? null : this.hierarchyRoot(location2.getWorld().getName());
        String string9 = string8 == null ? null : this.config.getString("world-game-modes." + string8);
        boolean bl2 = string9 != null && !string9.equalsIgnoreCase(string4);
        boolean bl3 = !this.ready(string4) || bl2;
        String string10 = (String)object2;
        if (string10 == null || string10.isBlank()) {
            string10 = this.initialModeProfile(string4, world2);
        }
        this.config.set(string5, (Object)string4);
        if (object2 == null || String.valueOf(object2).isBlank()) {
            this.config.set(string6, (Object)string10);
        }
        if (bl3) {
            this.saveLocation(string7 + ".destination", world2.getSpawnLocation());
            this.config.set(string7 + ".enabled", (Object)true);
        }
        if (!this.save()) {
            this.restoreWorldModeConfig(string5, object, string6, object2, string7, location2, object3, bl, bl3);
            this.tell(player, "N\u00e3o foi poss\u00edvel salvar a associa\u00e7\u00e3o. Nenhuma altera\u00e7\u00e3o foi aplicada.");
            return true;
        }
        List<World> list = Bukkit.getWorlds().stream().filter(world -> this.hierarchyRoot(world.getName()).equalsIgnoreCase(string)).toList();
        if (!((OrbitAdmin)this.plugin).worldModeProfilesChanged(list)) {
            this.restoreWorldModeConfig(string5, object, string6, object2, string7, location2, object3, bl, bl3);
            if (!this.save()) {
                this.plugin.getLogger().severe("Falha revertendo associa\u00e7\u00e3o de modo para " + world2.getName() + "; verifique lobby.yml.");
            }
            this.tell(player, "Associa\u00e7\u00e3o cancelada: n\u00e3o foi poss\u00edvel salvar todos os invent\u00e1rios online. Itens foram mantidos.");
            return true;
        }
        this.tell(player, "Mundo " + world2.getName() + " associado ao modo " + this.config.getString(string7 + ".name", string4) + ". Invent\u00e1rios ser\u00e3o compartilhados entre os mundos desse modo.");
        if (bl3) {
            this.tell(player, "Esse mundo tamb\u00e9m virou a entrada do modo no seletor.");
        } else {
            Location location3 = this.location(string7 + ".destination");
            if (location3 != null && !location3.getWorld().equals((Object)world2)) {
                this.tell(player, "Entrada do seletor continua em " + location3.getWorld().getName() + ". Para trocar, v\u00e1 ao novo ponto e use /modos set " + string4 + ".");
            }
        }
        return true;
    }

    private String initialModeProfile(String string, World world) {
        String string2;
        Object object2;
        for (Object object2 : Bukkit.getWorlds()) {
            string2 = this.hierarchyRoot(object2.getName());
            if (!this.config.getString("world-game-modes." + string2, "").equalsIgnoreCase(string)) continue;
            return this.inventoryGroup((World)object2);
        }
        Location location = this.location("modes." + string + ".destination");
        if (location != null && ((string2 = this.config.getString("world-game-modes." + (String)(object2 = this.hierarchyRoot(location.getWorld().getName())))) == null || string2.equalsIgnoreCase(string))) {
            return this.inventoryGroup(location.getWorld());
        }
        return this.rawInventoryGroup(this.hierarchyRoot(world.getName()));
    }

    private void restoreWorldModeConfig(String string, Object object, String string2, Object object2, String string3, Location location, Object object3, boolean bl, boolean bl2) {
        this.config.set(string, object);
        this.config.set(string2, object2);
        if (bl2) {
            this.config.set(string3 + ".destination", null);
            if (location != null) {
                this.saveLocation(string3 + ".destination", location);
            }
            this.config.set(string3 + ".enabled", bl ? object3 : null);
        }
    }

    private String foldMode(String string) {
        return string.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_-]+", "");
    }

    private void registerChild(String string, World world) {
        this.config.set("world-hierarchy." + world.getName() + ".parent", (Object)string);
        this.config.set("world-hierarchy." + world.getName() + ".environment", (Object)world.getEnvironment().name());
        if (world.getEnvironment() == World.Environment.NORMAL) {
            this.config.set("world-dimensions." + world.getName() + ".managed", (Object)true);
        }
    }

    private String parentOf(String string) {
        String string2 = this.config.getString("world-hierarchy." + string + ".parent");
        if (string2 != null) {
            return string2;
        }
        for (String string3 : List.of("nether", "end")) {
            string2 = this.parentForDimension(string, string3);
            if (string2 == null) continue;
            return string2;
        }
        return null;
    }

    private List<String> childrenOf(String string) {
        ConfigurationSection configurationSection = this.config.getConfigurationSection("world-hierarchy");
        if (configurationSection == null) {
            return List.of();
        }
        ArrayList<String> arrayList = new ArrayList<String>();
        for (String string2 : configurationSection.getKeys(false)) {
            if (!string.equals(this.config.getString("world-hierarchy." + string2 + ".parent"))) continue;
            arrayList.add(string2);
        }
        arrayList.sort(String.CASE_INSENSITIVE_ORDER);
        return arrayList;
    }

    private boolean listWorlds(Player player, String[] stringArray) {
        if (stringArray.length == 1) {
            List<World> list = Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == World.Environment.NORMAL && this.parentOf(world.getName()) == null).sorted(Comparator.comparing(WorldInfo::getName, String.CASE_INSENSITIVE_ORDER)).toList();
            if (list.isEmpty()) {
                this.tell(player, "Nenhum mundo principal carregado.");
                return true;
            }
            this.tell(player, "Mundos principais:");
            for (World world2 : list) {
                this.tell(player, "\u2022 " + world2.getName() + " (" + String.valueOf(world2.getEnvironment()) + ")");
            }
            this.tell(player, "Use /mundo listar <mundo> para ver submundos.");
            return true;
        }
        if (stringArray.length != 2) {
            this.tell(player, "Use /mundo listar [mundo].");
            return true;
        }
        World world3 = Bukkit.getWorld((String)stringArray[1]);
        if (world3 == null) {
            this.tell(player, "Mundo n\u00e3o carregado: " + stringArray[1] + ".");
            return true;
        }
        HashSet<String> hashSet = new HashSet<String>();
        this.tell(player, "Grupo de mundos: " + world3.getName());
        this.listWorldTree(player, world3.getName(), 0, hashSet);
        return true;
    }

    private void listWorldTree(Player player, String string, int n, Set<String> set) {
        if (!set.add(string)) {
            return;
        }
        World world = Bukkit.getWorld((String)string);
        String string2 = world == null ? "descarregado" : world.getEnvironment().name();
        this.tell(player, "  ".repeat(n) + "- " + string + " (" + string2 + ")");
        for (String string3 : this.childrenOf(string)) {
            this.listWorldTree(player, string3, n + 1, set);
        }
    }

    private boolean createSubworld(Player player, String[] stringArray) {
        String string;
        WorldType worldType;
        if (stringArray.length < 5 || !stringArray[1].equalsIgnoreCase("criar")) {
            this.tell(player, "Use /mundo sub criar <pai> <nome> <tipo> [nether] [end].");
            return true;
        }
        String string2 = stringArray[2].toLowerCase(Locale.ROOT);
        String string3 = stringArray[3].toLowerCase(Locale.ROOT);
        String string4 = stringArray[4].toLowerCase(Locale.ROOT);
        World world = Bukkit.getWorld((String)string2);
        if (world == null || world.getEnvironment() != World.Environment.NORMAL) {
            this.tell(player, "Mundo pai precisa estar carregado e ser um Overworld.");
            return true;
        }
        if (!this.validId(string3)) {
            this.tell(player, "Nome inv\u00e1lido. Use letras min\u00fasculas, n\u00fameros, _ ou -; m\u00e1ximo 32 caracteres.");
            return true;
        }
        if (this.dimensionExists(string3)) {
            this.tell(player, "J\u00e1 existe mundo ou pasta com esse nome. Nada foi sobrescrito.");
            return true;
        }
        Object object = string4;
        int n = -1;
        switch (((String)object).hashCode()) {
            case -1039745817: {
                if (!((String)object).equals("normal")) break;
                n = 0;
                break;
            }
            case 1271599715: {
                if (!((String)object).equals("amplified")) break;
                n = 1;
                break;
            }
            case -2058412499: {
                if (!((String)object).equals("amplificado")) break;
                n = 2;
                break;
            }
            case 3145593: {
                if (!((String)object).equals("flat")) break;
                n = 3;
                break;
            }
            case 106748518: {
                if (!((String)object).equals("plano")) break;
                n = 4;
                break;
            }
            case 111985813: {
                if (!((String)object).equals("vazio")) break;
                n = 5;
                break;
            }
            case 3625364: {
                if (!((String)object).equals("void")) break;
                n = 6;
            }
        }
        switch (n) {
            case 0: {
                WorldType worldType2 = WorldType.NORMAL;
                break;
            }
            case 1: 
            case 2: {
                WorldType worldType2 = WorldType.AMPLIFIED;
                break;
            }
            case 3: 
            case 4: {
                WorldType worldType2 = WorldType.FLAT;
                break;
            }
            case 5: 
            case 6: {
                WorldType worldType2 = WorldType.NORMAL;
                break;
            }
            default: {
                WorldType worldType2 = worldType = null;
            }
        }
        if (worldType == null) {
            this.tell(player, "Tipo aceito: normal, amplified, flat ou vazio.");
            return true;
        }
        object = new LinkedHashSet();
        for (n = 5; n < stringArray.length; ++n) {
            string = stringArray[n].toLowerCase(Locale.ROOT);
            if (!List.of("nether", "end").contains(string)) {
                this.tell(player, "Dimens\u00f5es aceitas: nether e end.");
                return true;
            }
            if (object.add(string)) continue;
            this.tell(player, "Par\u00e2metro repetido: " + string + ".");
            return true;
        }
        WorldCreator worldCreator = object.iterator();
        while (worldCreator.hasNext()) {
            string = (String)worldCreator.next();
            if (!this.dimensionExists(this.dimensionName(string3, string))) continue;
            this.tell(player, "J\u00e1 existe mundo ou pasta para " + this.dimensionName(string3, string) + ".");
            return true;
        }
        try {
            worldCreator = WorldCreator.ofKey((NamespacedKey)NamespacedKey.minecraft((String)string3)).type(worldType).generateStructures(true);
            if (string4.equals("vazio") || string4.equals("void")) {
                worldCreator.generator((ChunkGenerator)new EmptyGenerator());
            }
            if ((string = Bukkit.createWorld((WorldCreator)worldCreator)) == null) {
                this.tell(player, "Paper n\u00e3o conseguiu criar submundo. Consulte o console.");
                return true;
            }
            this.config.set("world-dimensions." + string3 + ".managed", (Object)true);
            this.config.set("world-hierarchy." + string3 + ".parent", (Object)string2);
            this.config.set("world-hierarchy." + string3 + ".environment", (Object)World.Environment.NORMAL.name());
            Iterator iterator = object.iterator();
            while (iterator.hasNext()) {
                String string5 = (String)iterator.next();
                World world2 = this.createDimension(string3, string5);
                if (world2 == null) {
                    this.save();
                    this.tell(player, "Submundo criado, mas dimens\u00e3o " + string5 + " falhou. Consulte o console.");
                    return true;
                }
                this.config.set("world-dimensions." + string3 + "." + string5, (Object)world2.getName());
                this.registerChild(string3, world2);
            }
            if (this.save()) {
                this.tell(player, "Submundo " + string3 + " vinculado a " + string2 + ".");
                if (!object.isEmpty()) {
                    this.tell(player, "Dimens\u00f5es: " + String.join((CharSequence)", ", (Iterable<? extends CharSequence>)object) + ".");
                }
                this.teleport(player, string.getSpawnLocation());
            } else {
                this.tell(player, "Submundo criado, mas configura\u00e7\u00e3o n\u00e3o salvou. Consulte o console.");
            }
        }
        catch (Exception exception) {
            this.plugin.getLogger().log(Level.SEVERE, "Falha criando submundo " + string3, exception);
            this.tell(player, "Falha criando submundo. Consulte o console.");
        }
        return true;
    }

    private boolean linkWorld(Player player, String string, String string2) {
        string = string.toLowerCase(Locale.ROOT);
        string2 = string2.toLowerCase(Locale.ROOT);
        World world = Bukkit.getWorld((String)string);
        World world2 = Bukkit.getWorld((String)string2);
        if (world == null || world2 == null || world.getEnvironment() != World.Environment.NORMAL || world2.getEnvironment() != World.Environment.NORMAL) {
            this.tell(player, "Pai e submundo precisam estar carregados e ser Overworlds.");
            return true;
        }
        if (string.equals(string2)) {
            this.tell(player, "Um mundo n\u00e3o pode ser submundo dele mesmo.");
            return true;
        }
        String string3 = this.parentOf(string2);
        if (string3 != null && !string3.equals(string)) {
            this.tell(player, "Esse mundo j\u00e1 pertence ao grupo " + string3 + ". Desvincule antes de mover.");
            return true;
        }
        String string4 = string;
        HashSet<String> hashSet = new HashSet<String>();
        while (string4 != null && hashSet.add(string4)) {
            if (string4.equals(string2)) {
                this.tell(player, "V\u00ednculo criaria um ciclo. Opera\u00e7\u00e3o cancelada.");
                return true;
            }
            string4 = this.parentOf(string4);
        }
        this.config.set("world-hierarchy." + string2 + ".parent", (Object)string);
        this.config.set("world-hierarchy." + string2 + ".environment", (Object)World.Environment.NORMAL.name());
        this.config.set("world-dimensions." + string2 + ".managed", (Object)true);
        if (this.save()) {
            this.tell(player, string2 + " agora \u00e9 submundo de " + string + ".");
        }
        return true;
    }

    private Set<String> groupNames(String string) {
        LinkedHashSet<String> linkedHashSet = new LinkedHashSet<String>();
        this.collectGroup(string, linkedHashSet);
        return linkedHashSet;
    }

    private void collectGroup(String string, Set<String> set) {
        if (!set.add(string)) {
            return;
        }
        for (String string2 : this.childrenOf(string)) {
            this.collectGroup(string2, set);
        }
    }

    private boolean deleteWorld(Player player, String[] stringArray) {
        Object object;
        World world;
        String string = stringArray[1].toLowerCase(Locale.ROOT);
        World world2 = Bukkit.getWorld((String)string);
        if (world2 == null) {
            this.tell(player, "Mundo n\u00e3o carregado: " + string + ".");
            return true;
        }
        if (stringArray.length == 2) {
            Set<String> set = this.groupNames(string);
            this.tell(player, "Grupo que ser\u00e1 apagado: " + String.join((CharSequence)", ", set));
            this.tell(player, "Isso apaga os mapas e dados listados. Confirme com /mundo deletar " + string + " confirmar.");
            return true;
        }
        if (stringArray.length != 3 || !stringArray[2].equalsIgnoreCase("confirmar")) {
            this.tell(player, "Use /mundo deletar <mundo> e depois /mundo deletar <mundo> confirmar.");
            return true;
        }
        Set<String> set = this.groupNames(string);
        String string2 = this.config.getString("lobby.world");
        ArrayList<World> arrayList = new ArrayList<World>();
        for (String string3 : set) {
            world = Bukkit.getWorld((String)string3);
            if (world == null) {
                this.tell(player, "Grupo cont\u00e9m mundo descarregado: " + string3 + ". Nada foi apagado.");
                return true;
            }
            if (world.getKey().equals((Object)NamespacedKey.minecraft((String)"overworld")) || world.getKey().equals((Object)NamespacedKey.minecraft((String)"the_nether")) || world.getKey().equals((Object)NamespacedKey.minecraft((String)"the_end"))) {
                this.tell(player, "Mundos padr\u00e3o do servidor s\u00e3o protegidos.");
                return true;
            }
            if (string2 != null && world.getUID().toString().equals(string2)) {
                this.tell(player, "Lobby atual \u00e9 protegido. Mude o lobby antes de apagar esse grupo.");
                return true;
            }
            if (!world.getPlayers().isEmpty() || player.getWorld().equals((Object)world)) {
                this.tell(player, "Mova todos os jogadores para fora de " + string3 + " antes de apagar.");
                return true;
            }
            object = this.dimensionFolder(world);
            if (object == null || Files.isSymbolicLink((Path)object)) {
                this.tell(player, "Caminho do mundo fora da pasta segura. Nada foi apagado.");
                return true;
            }
            arrayList.add(world);
        }
        Collections.reverse(arrayList);
        for (World world3 : arrayList) {
            if (Bukkit.unloadWorld((World)world3, (boolean)true)) continue;
            this.tell(player, "Paper n\u00e3o conseguiu descarregar " + world3.getName() + ". Nenhum arquivo foi removido.");
            return true;
        }
        try {
            for (World world4 : arrayList) {
                this.deleteWorldFolder(this.dimensionFolder(world4));
            }
        }
        catch (IOException iOException) {
            this.plugin.getLogger().log(Level.SEVERE, "Falha apagando grupo de mundos " + string, iOException);
            this.tell(player, "Falha ao apagar arquivos; consulte o console antes de reiniciar.");
            return true;
        }
        for (String string3 : set) {
            Object object22;
            world = this.config.getConfigurationSection("world-dimensions");
            if (world != null) {
                for (Object object22 : new ArrayList(world.getKeys(false))) {
                    for (String string4 : List.of("nether", "end")) {
                        if (!string3.equals(this.config.getString("world-dimensions." + (String)object22 + "." + string4))) continue;
                        this.config.set("world-dimensions." + (String)object22 + "." + string4, null);
                    }
                }
            }
            this.config.set("world-hierarchy." + string3, null);
            this.config.set("world-dimensions." + string3, null);
            this.config.set("world-game-modes." + string3, null);
            object = this.config.getConfigurationSection("modes");
            if (object == null) continue;
            object22 = object.getKeys(false).iterator();
            while (object22.hasNext()) {
                String string5 = (String)object22.next();
                if (!string3.equals(this.config.getString("modes." + (String)string5 + ".destination.world-name"))) continue;
                this.config.set("modes." + (String)string5 + ".enabled", (Object)false);
                this.config.set("modes." + (String)string5 + ".destination", null);
            }
        }
        if (this.save()) {
            this.tell(player, "Grupo " + string + " e seus submundos foram apagados.");
        } else {
            this.tell(player, "Mundos apagados, mas configura\u00e7\u00e3o n\u00e3o salvou. Consulte o console.");
        }
        return true;
    }

    private Path dimensionFolder(World world) {
        NamespacedKey namespacedKey;
        Path path = this.dimensionsRoot();
        Path path2 = path.resolve((namespacedKey = world.getKey()).getNamespace()).resolve(namespacedKey.getKey()).normalize();
        if (!path2.startsWith(path) || path2.equals(path) || path2.getParent() == null || !path2.getParent().getParent().equals(path)) {
            return null;
        }
        return path2;
    }

    private Path dimensionsRoot() {
        Properties properties = new Properties();
        File file = Bukkit.getWorldContainer();
        try (FileInputStream fileInputStream = new FileInputStream(new File(file, "server.properties"));){
            properties.load(fileInputStream);
        }
        catch (Exception exception) {
            // empty catch block
        }
        return new File(new File(file, properties.getProperty("level-name", "world")), "dimensions").toPath().toAbsolutePath().normalize();
    }

    private void deleteWorldFolder(Path path) throws IOException {
        Path path2;
        if (path == null) {
            throw new IOException("Caminho de mundo recusado.");
        }
        Path path3 = path.toAbsolutePath().normalize();
        if (!path3.startsWith(path2 = this.dimensionsRoot()) || path3.equals(path2) || path3.getParent() == null || !path3.getParent().getParent().equals(path2) || Files.isSymbolicLink(path3)) {
            throw new IOException("Caminho recusado: " + String.valueOf(path3));
        }
        if (!Files.exists(path3, new LinkOption[0])) {
            return;
        }
        Files.walkFileTree(path3, (FileVisitor<? super Path>)new SimpleFileVisitor<Path>(this){
            {
                Objects.requireNonNull(orbitLobby);
            }

            @Override
            public FileVisitResult visitFile(Path path, BasicFileAttributes basicFileAttributes) throws IOException {
                Files.delete(path);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path path, IOException iOException) throws IOException {
                if (iOException != null) {
                    throw iOException;
                }
                Files.delete(path);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private boolean deleteDimension(Player player, String[] stringArray) {
        World.Environment environment;
        if (stringArray.length < 4 || stringArray.length > 5 || !stringArray[1].equalsIgnoreCase("deletar")) {
            this.tell(player, "Use /mundo dimensao deletar <mundo> <nether|end>.");
            return true;
        }
        String string = stringArray[2].toLowerCase(Locale.ROOT);
        String string2 = stringArray[3].toLowerCase(Locale.ROOT);
        if (!this.validId(string) || !List.of("nether", "end").contains(string2)) {
            this.tell(player, "Informe um mundo v\u00e1lido e a dimens\u00e3o nether ou end.");
            return true;
        }
        World world = Bukkit.getWorld((String)string);
        if (world == null || world.getEnvironment() != World.Environment.NORMAL) {
            this.tell(player, "O mundo principal precisa estar carregado e ser Overworld.");
            return true;
        }
        String string3 = this.config.getString("world-dimensions." + string + "." + string2);
        if (string3 == null || string3.isBlank()) {
            this.tell(player, "Esse mundo n\u00e3o tem dimens\u00e3o " + string2 + " vinculada.");
            return true;
        }
        World world2 = Bukkit.getWorld((String)string3);
        if (world2 == null) {
            this.tell(player, "A dimens\u00e3o " + string3 + " n\u00e3o est\u00e1 carregada. Nada foi apagado.");
            return true;
        }
        World.Environment environment2 = environment = string2.equals("nether") ? World.Environment.NETHER : World.Environment.THE_END;
        if (world2.getEnvironment() != environment || world2.getKey().equals((Object)NamespacedKey.minecraft((String)"overworld")) || world2.getKey().equals((Object)NamespacedKey.minecraft((String)"the_nether")) || world2.getKey().equals((Object)NamespacedKey.minecraft((String)"the_end"))) {
            this.tell(player, "Essa dimens\u00e3o n\u00e3o corresponde ao v\u00ednculo ou \u00e9 protegida.");
            return true;
        }
        if (!this.childrenOf(string3).isEmpty()) {
            this.tell(player, "A dimens\u00e3o tem submundos vinculados: " + String.join((CharSequence)", ", this.childrenOf(string3)) + ". Remova esses v\u00ednculos primeiro.");
            return true;
        }
        String string4 = this.config.getString("lobby.world");
        if (string4 != null && world2.getUID().toString().equals(string4)) {
            this.tell(player, "Essa dimens\u00e3o cont\u00e9m o lobby atual. Mude o lobby antes de apag\u00e1-la.");
            return true;
        }
        ConfigurationSection configurationSection = this.config.getConfigurationSection("modes");
        if (configurationSection != null) {
            for (String string5 : configurationSection.getKeys(false)) {
                if (!string3.equals(this.config.getString("modes." + string5 + ".destination.world-name"))) continue;
                this.tell(player, "A dimens\u00e3o \u00e9 destino do modo " + string5 + ". Atualize esse destino antes de apag\u00e1-la.");
                return true;
            }
        }
        if (!world2.getPlayers().isEmpty()) {
            this.tell(player, "Mova todos os jogadores para fora de " + string3 + " antes de apag\u00e1-la.");
            return true;
        }
        Path path = this.dimensionFolder(world2);
        if (path == null || Files.isSymbolicLink(path)) {
            this.tell(player, "Caminho da dimens\u00e3o fora da pasta segura. Nada foi apagado.");
            return true;
        }
        if (stringArray.length == 4) {
            this.tell(player, "Dimens\u00e3o que ser\u00e1 apagada: " + string3 + " (" + String.valueOf(path) + "). Isso remove o mapa e os dados dela.");
            this.tell(player, "Confirme com /mundo dimensao deletar " + string + " " + string2 + " confirmar.");
            return true;
        }
        if (!stringArray[4].equalsIgnoreCase("confirmar")) {
            this.tell(player, "Confirme com /mundo dimensao deletar " + string + " " + string2 + " confirmar.");
            return true;
        }
        if (!Bukkit.unloadWorld((World)world2, (boolean)true)) {
            this.tell(player, "O servidor n\u00e3o conseguiu descarregar " + string3 + ". Nada foi apagado.");
            return true;
        }
        try {
            this.deleteWorldFolder(path);
        }
        catch (IOException iOException) {
            this.plugin.getLogger().log(Level.SEVERE, "Falha apagando dimens\u00e3o " + string3, iOException);
            this.tell(player, "Falha ao apagar os arquivos da dimens\u00e3o; consulte o console antes de recri\u00e1-la.");
            return true;
        }
        this.config.set("world-dimensions." + string + "." + string2, null);
        this.config.set("world-hierarchy." + string3, null);
        this.config.set("world-dimensions." + string3, null);
        if (this.save()) {
            this.tell(player, "Dimens\u00e3o " + string3 + " apagada. Para recri\u00e1-la, use /mundo dimensoes " + string + " " + string2 + ".");
        } else {
            this.tell(player, "Mapa apagado, mas a configura\u00e7\u00e3o n\u00e3o salvou. Consulte o console antes de reiniciar.");
        }
        return true;
    }

    private String dimensionName(String string, String string2) {
        return string + (string2.equals("nether") ? "_nether" : "_the_end");
    }

    private boolean dimensionExists(String string) {
        Object object;
        if (Bukkit.getWorld((String)string) != null) {
            return true;
        }
        File file = Bukkit.getWorldContainer();
        if (new File(file, string).exists()) {
            return true;
        }
        Properties properties = new Properties();
        try {
            object = new FileInputStream(new File(file, "server.properties"));
            try {
                properties.load((InputStream)object);
            }
            finally {
                ((FileInputStream)object).close();
            }
        }
        catch (Exception exception) {
            // empty catch block
        }
        object = properties.getProperty("level-name", "world");
        return new File(new File(new File(new File(file, (String)object), "dimensions"), "minecraft"), string).exists();
    }

    private World createDimension(String string, String string2) {
        String string3 = this.dimensionName(string, string2);
        World.Environment environment = string2.equals("nether") ? World.Environment.NETHER : World.Environment.THE_END;
        try {
            return Bukkit.createWorld((WorldCreator)WorldCreator.ofKey((NamespacedKey)NamespacedKey.minecraft((String)string3)).environment(environment).type(WorldType.NORMAL));
        }
        catch (Exception exception) {
            this.plugin.getLogger().log(Level.SEVERE, "Falha criando dimens\u00e3o " + string3, exception);
            return null;
        }
    }

    private boolean addDimensions(Player player, String[] stringArray) {
        String string;
        if (stringArray.length < 3) {
            this.tell(player, "Use /mundo dimensoes <mundo> [nether] [end].");
            return true;
        }
        String string2 = stringArray[1].toLowerCase(Locale.ROOT);
        World world = Bukkit.getWorld((String)string2);
        if (world == null || world.getEnvironment() != World.Environment.NORMAL) {
            this.tell(player, "Mundo principal n\u00e3o carregado ou n\u00e3o \u00e9 Overworld: " + string2 + ".");
            return true;
        }
        LinkedHashSet<String> linkedHashSet = new LinkedHashSet<String>();
        for (int i = 2; i < stringArray.length; ++i) {
            String string3 = stringArray[i].toLowerCase(Locale.ROOT);
            if (!List.of("nether", "end").contains(string3)) {
                this.tell(player, "Dimens\u00f5es aceitas: nether e end.");
                return true;
            }
            if (linkedHashSet.add(string3)) continue;
            this.tell(player, "Par\u00e2metro repetido: " + string3 + ".");
            return true;
        }
        for (String string3 : linkedHashSet) {
            string = this.config.getString("world-dimensions." + string2 + "." + string3);
            if (string != null) {
                this.tell(player, "Essa dimens\u00e3o j\u00e1 est\u00e1 vinculada: " + string + ".");
                return true;
            }
            String string4 = this.dimensionName(string2, string3);
            if (!this.dimensionExists(string4)) continue;
            this.tell(player, "J\u00e1 existe mundo ou pasta para " + string4 + ". Nada foi sobrescrito.");
            return true;
        }
        this.config.set("world-dimensions." + string2 + ".managed", (Object)true);
        for (String string3 : linkedHashSet) {
            string = this.createDimension(string2, string3);
            if (string == null) {
                this.save();
                this.tell(player, "Falha criando " + string3 + ". Consulte o console; dimens\u00f5es j\u00e1 criadas foram preservadas.");
                return true;
            }
            this.config.set("world-dimensions." + string2 + "." + string3, (Object)string.getName());
            this.registerChild(string2, (World)string);
        }
        if (this.save()) {
            this.tell(player, "Dimens\u00f5es criadas e vinculadas a " + string2 + ": " + String.join((CharSequence)", ", linkedHashSet) + ".");
        } else {
            this.tell(player, "Dimens\u00f5es carregadas, mas falhou ao salvar lobby.yml. Consulte o console.");
        }
        return true;
    }

    private String parentForDimension(String string, String string2) {
        ConfigurationSection configurationSection = this.config.getConfigurationSection("world-dimensions");
        if (configurationSection == null) {
            return null;
        }
        for (String string3 : configurationSection.getKeys(false)) {
            if (!string.equals(this.config.getString("world-dimensions." + string3 + "." + string2))) continue;
            return string3;
        }
        return null;
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void routeDimensionPortal(PlayerPortalEvent playerPortalEvent) {
        String string;
        String string2;
        if (this.isLobbyWorld(playerPortalEvent.getFrom().getWorld())) {
            playerPortalEvent.setCancelled(true);
            return;
        }
        PlayerTeleportEvent.TeleportCause teleportCause = playerPortalEvent.getCause();
        String string3 = teleportCause == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL ? "nether" : (string2 = teleportCause == PlayerTeleportEvent.TeleportCause.END_PORTAL ? "end" : null);
        if (string2 == null) {
            return;
        }
        World world = playerPortalEvent.getFrom().getWorld();
        String string4 = world.getName();
        String string5 = this.parentForDimension(string4, string2);
        if (string5 != null) {
            string = string5;
        } else if (this.config.getBoolean("world-dimensions." + string4 + ".managed", false)) {
            string = this.config.getString("world-dimensions." + string4 + "." + string2);
        } else {
            return;
        }
        if (string == null) {
            playerPortalEvent.setCancelled(true);
            this.tell(playerPortalEvent.getPlayer(), "Este mundo n\u00e3o possui " + (string2.equals("nether") ? "Nether" : "End") + ".");
            return;
        }
        World world2 = Bukkit.getWorld((String)string);
        Location location = playerPortalEvent.getTo();
        if (world2 == null || location == null) {
            playerPortalEvent.setCancelled(true);
            this.plugin.getLogger().warning("Destino de portal n\u00e3o carregado: " + string);
            return;
        }
        playerPortalEvent.setTo(new Location(world2, location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch()));
    }

    List<String> complete(CommandSender commandSender, String string2, String[] stringArray) {
        Player player;
        block41: {
            block40: {
                if (string2.equals("mundo")) {
                    Player player2;
                    if (!(commandSender instanceof Player) || !(player2 = (Player)commandSender).hasPermission("orbitlobby.manage")) {
                        return List.of();
                    }
                    if (stringArray.length == 1) {
                        ArrayList<String> arrayList = new ArrayList<String>(List.of("listar", "criarnovo", "dimensoes", "dimensao", "sub", "vincular", "deletar", "tp", "gamerule", "regra"));
                        arrayList.addAll(this.modeIds());
                        for (World world2 : Bukkit.getWorlds()) {
                            arrayList.add(world2.getName());
                        }
                        return arrayList.stream().filter(string -> string.startsWith(stringArray[0].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && List.of("gamerule", "regra").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
                        return Arrays.stream(GameRule.values()).map(GameRule::getName).filter(string -> string.toLowerCase(Locale.ROOT).startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 3 && List.of("gamerule", "regra").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
                        return List.of("true", "false", "on", "off", "sim", "n\u00e3o").stream().filter(string -> string.startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 4 && List.of("gamerule", "regra").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
                        return Bukkit.getWorlds().stream().map(WorldInfo::getName).filter(string -> string.toLowerCase(Locale.ROOT).startsWith(stringArray[3].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && this.resolveModeId(stringArray[0]) != null) {
                        return List.of("spawnpoint").stream().filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && Bukkit.getWorld((String)stringArray[0]) != null) {
                        return List.of("gamerule", "regra", "setarmodojogo", "luz").stream().filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 3 && Bukkit.getWorld((String)stringArray[0]) != null && stringArray[1].equalsIgnoreCase("luz")) {
                        return List.of("on", "off", "status").stream().filter(string -> string.startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 3 && Bukkit.getWorld((String)stringArray[0]) != null && stringArray[1].equalsIgnoreCase("setarmodojogo")) {
                        return this.modeIds().stream().filter(string -> string.startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 3 && Bukkit.getWorld((String)stringArray[0]) != null && List.of("gamerule", "regra").contains(stringArray[1].toLowerCase(Locale.ROOT))) {
                        return Arrays.stream(GameRule.values()).map(GameRule::getName).filter(string -> string.toLowerCase(Locale.ROOT).startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 4 && Bukkit.getWorld((String)stringArray[0]) != null && List.of("gamerule", "regra").contains(stringArray[1].toLowerCase(Locale.ROOT))) {
                        return List.of("true", "false", "on", "off", "sim", "n\u00e3o").stream().filter(string -> string.startsWith(stringArray[3].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("listar")) {
                        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == World.Environment.NORMAL).map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("deletar")) {
                        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == World.Environment.NORMAL).map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("deletar")) {
                        return List.of("confirmar");
                    }
                    if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("dimensao")) {
                        return List.of("deletar");
                    }
                    if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("dimensao") && stringArray[1].equalsIgnoreCase("deletar")) {
                        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == World.Environment.NORMAL).map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 4 && stringArray[0].equalsIgnoreCase("dimensao") && stringArray[1].equalsIgnoreCase("deletar")) {
                        return List.of("nether", "end").stream().filter(string -> string.startsWith(stringArray[3].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 5 && stringArray[0].equalsIgnoreCase("dimensao") && stringArray[1].equalsIgnoreCase("deletar")) {
                        return List.of("confirmar");
                    }
                    if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("sub")) {
                        return List.of("criar");
                    }
                    if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("sub") && stringArray[1].equalsIgnoreCase("criar")) {
                        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == World.Environment.NORMAL).map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 4 && stringArray[0].equalsIgnoreCase("sub") && stringArray[1].equalsIgnoreCase("criar")) {
                        return List.of("prisma", "ilha", "arena").stream().filter(string -> string.startsWith(stringArray[3].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 5 && stringArray[0].equalsIgnoreCase("sub") && stringArray[1].equalsIgnoreCase("criar")) {
                        return List.of("normal", "amplified", "flat", "vazio").stream().filter(string -> string.startsWith(stringArray[4].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 6 && stringArray[0].equalsIgnoreCase("sub") && stringArray[1].equalsIgnoreCase("criar")) {
                        return List.of("nether", "end").stream().filter(string -> string.startsWith(stringArray[5].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("vincular")) {
                        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == World.Environment.NORMAL).map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("vincular")) {
                        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == World.Environment.NORMAL).map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("criarnovo")) {
                        return List.of("lobby", "survival", "skywars").stream().filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("tp")) {
                        return Bukkit.getWorlds().stream().map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && stringArray[1].equalsIgnoreCase("tp")) {
                        return Bukkit.getWorlds().stream().map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[0].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("criarnovo")) {
                        return List.of("normal", "amplified", "flat", "vazio").stream().filter(string -> string.startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length >= 4 && stringArray[0].equalsIgnoreCase("criarnovo")) {
                        return List.of("nether", "end").stream().filter(string -> string.startsWith(stringArray[stringArray.length - 1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("dimensoes")) {
                        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == World.Environment.NORMAL).map(WorldInfo::getName).filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
                    }
                    if (stringArray.length >= 3 && stringArray[0].equalsIgnoreCase("dimensoes")) {
                        return List.of("nether", "end").stream().filter(string -> string.startsWith(stringArray[stringArray.length - 1].toLowerCase(Locale.ROOT))).toList();
                    }
                    return List.of();
                }
                if (!(commandSender instanceof Player)) break block40;
                player = (Player)commandSender;
                if (string2.equals("modos") && stringArray.length != 0) break block41;
            }
            return List.of();
        }
        ArrayList<String> arrayList = new ArrayList<String>();
        if (stringArray.length == 1) {
            arrayList.addAll(List.of("ir", "listar", "bussola"));
            if (player.hasPermission("orbitlobby.manage")) {
                arrayList.addAll(List.of("set", "adicionar", "desativar", "reload"));
            }
        }
        if (stringArray.length == 2 && (stringArray[0].equals("ir") || player.hasPermission("orbitlobby.manage") && List.of("set", "desativar").contains(stringArray[0]))) {
            arrayList.addAll(this.modeIds());
        }
        return arrayList.stream().filter(string -> string.startsWith(stringArray[stringArray.length - 1].toLowerCase(Locale.ROOT))).toList();
    }

    @EventHandler
    public void initialSpawn(AsyncPlayerSpawnLocationEvent asyncPlayerSpawnLocationEvent) {
        if (!this.joinAtLobby) {
            return;
        }
        if (this.initialLobbySpawn != null) {
            asyncPlayerSpawnLocationEvent.setSpawnLocation(this.initialLobbySpawn.clone());
        }
    }

    @EventHandler
    public void join(PlayerJoinEvent playerJoinEvent) {
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            Player player = playerJoinEvent.getPlayer();
            if (player.isOnline()) {
                this.syncCompass(player, true);
            }
        });
    }

    @EventHandler
    public void saveLastSmpOnQuit(PlayerQuitEvent playerQuitEvent) {
        this.saveLastSmpLocation(playerQuitEvent.getPlayer());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void rememberSmpExit(PlayerTeleportEvent playerTeleportEvent) {
        Location location = playerTeleportEvent.getFrom();
        Location location2 = playerTeleportEvent.getTo();
        if (location2 != null && location2.getWorld() != null && "smp".equals(this.gameMode(location.getWorld())) && !"smp".equals(this.gameMode(location2.getWorld()))) {
            this.saveSmpLocation(playerTeleportEvent.getPlayer().getUniqueId(), location);
        }
    }

    private void saveLastSmpLocation(Player player) {
        if ("smp".equals(this.gameMode(player.getWorld()))) {
            this.saveSmpLocation(player.getUniqueId(), player.getLocation());
        }
    }

    private void saveSmpLocation(UUID uUID, Location location) {
        if (location == null || location.getWorld() == null || !"smp".equals(this.gameMode(location.getWorld()))) {
            return;
        }
        String string = uUID.toString();
        this.saveLocation("player-last-smp." + string, location);
        this.config.set("player-last-mode." + string, (Object)"smp");
        this.initialSmpSpawns.put(uUID, location.clone());
        this.save();
    }

    @EventHandler
    public void changed(PlayerChangedWorldEvent playerChangedWorldEvent) {
        this.syncCompass(playerChangedWorldEvent.getPlayer(), true);
        this.refreshPlayerVisibility();
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void respawn(PlayerRespawnEvent playerRespawnEvent) {
        Player player = playerRespawnEvent.getPlayer();
        Location location = this.modeSpawnPoint(this.gameMode(player.getWorld()));
        if (location != null && location.getWorld() != null) {
            playerRespawnEvent.setRespawnLocation(location);
        }
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            if (player.isOnline()) {
                this.syncCompass(player, true);
            }
        });
    }

    @EventHandler
    public void death(PlayerDeathEvent playerDeathEvent) {
        playerDeathEvent.getDrops().removeIf(itemStack -> this.isCompass((ItemStack)itemStack) || this.isVisibilityItem((ItemStack)itemStack) || this.isRulesItem((ItemStack)itemStack));
    }

    @EventHandler
    public void drop(PlayerDropItemEvent playerDropItemEvent) {
        if (this.isCompass(playerDropItemEvent.getItemDrop().getItemStack()) || this.isVisibilityItem(playerDropItemEvent.getItemDrop().getItemStack()) || this.isRulesItem(playerDropItemEvent.getItemDrop().getItemStack())) {
            playerDropItemEvent.setCancelled(true);
        }
    }

    @EventHandler
    public void swap(PlayerSwapHandItemsEvent playerSwapHandItemsEvent) {
        if (this.isCompass(playerSwapHandItemsEvent.getMainHandItem()) || this.isCompass(playerSwapHandItemsEvent.getOffHandItem()) || this.isVisibilityItem(playerSwapHandItemsEvent.getMainHandItem()) || this.isVisibilityItem(playerSwapHandItemsEvent.getOffHandItem()) || this.isRulesItem(playerSwapHandItemsEvent.getMainHandItem()) || this.isRulesItem(playerSwapHandItemsEvent.getOffHandItem())) {
            playerSwapHandItemsEvent.setCancelled(true);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent playerInteractEvent) {
        if (this.isVisibilityItem(playerInteractEvent.getItem()) && (playerInteractEvent.getAction() == Action.RIGHT_CLICK_AIR || playerInteractEvent.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            playerInteractEvent.setCancelled(true);
            if (playerInteractEvent.getHand() == EquipmentSlot.HAND && this.inLobby(playerInteractEvent.getPlayer())) {
                this.toggleVisibility(playerInteractEvent.getPlayer());
            }
            return;
        }
        if (this.isRulesItem(playerInteractEvent.getItem())) {
            if (playerInteractEvent.getAction() == Action.RIGHT_CLICK_AIR || playerInteractEvent.getAction() == Action.RIGHT_CLICK_BLOCK) {
                playerInteractEvent.setCancelled(true);
                if (playerInteractEvent.getHand() == EquipmentSlot.HAND) {
                    playerInteractEvent.getPlayer().openBook(playerInteractEvent.getItem());
                }
            }
            return;
        }
        if (!this.isCompass(playerInteractEvent.getItem()) || playerInteractEvent.getAction() != Action.RIGHT_CLICK_AIR && playerInteractEvent.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        playerInteractEvent.setCancelled(true);
        if (playerInteractEvent.getHand() == EquipmentSlot.HAND && this.use(playerInteractEvent.getPlayer())) {
            if (this.inLobby(playerInteractEvent.getPlayer())) {
                if (!this.openCustomModeMenu(playerInteractEvent.getPlayer())) {
                    this.open(playerInteractEvent.getPlayer());
                }
            } else {
                this.removeCompass(playerInteractEvent.getPlayer());
            }
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent inventoryClickEvent) {
        boolean bl;
        Object object = inventoryClickEvent.getWhoClicked();
        if (!(object instanceof Player)) {
            return;
        }
        Player player = (Player)object;
        InventoryHolder inventoryHolder = inventoryClickEvent.getView().getTopInventory().getHolder();
        if (inventoryHolder instanceof Selector) {
            object = (Selector)inventoryHolder;
            inventoryClickEvent.setCancelled(true);
            if (!object.owner.equals(player.getUniqueId())) {
                return;
            }
            int n = inventoryClickEvent.getRawSlot();
            String string = object.destinations.get(n);
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.lambda$click$0(player, (Selector)object, n, string));
            return;
        }
        boolean bl2 = bl = this.isCompass(inventoryClickEvent.getCurrentItem()) || this.isCompass(inventoryClickEvent.getCursor()) || this.isVisibilityItem(inventoryClickEvent.getCurrentItem()) || this.isVisibilityItem(inventoryClickEvent.getCursor()) || this.isRulesItem(inventoryClickEvent.getCurrentItem()) || this.isRulesItem(inventoryClickEvent.getCursor());
        if (inventoryClickEvent.getHotbarButton() >= 0) {
            inventoryHolder = player.getInventory().getItem(inventoryClickEvent.getHotbarButton());
            bl |= this.isCompass((ItemStack)inventoryHolder) || this.isVisibilityItem((ItemStack)inventoryHolder) || this.isRulesItem((ItemStack)inventoryHolder);
        }
        if (bl) {
            inventoryClickEvent.setCancelled(true);
        }
    }

    @EventHandler
    public void drag(InventoryDragEvent inventoryDragEvent) {
        if (inventoryDragEvent.getView().getTopInventory().getHolder() instanceof Selector || this.isCompass(inventoryDragEvent.getOldCursor()) || this.isVisibilityItem(inventoryDragEvent.getOldCursor()) || this.isRulesItem(inventoryDragEvent.getOldCursor())) {
            inventoryDragEvent.setCancelled(true);
        }
    }

    void close() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.saveLastSmpLocation(player);
        }
        if (this.portalSoundListener != null && PacketEvents.getAPI() != null) {
            try {
                PacketEvents.getAPI().getEventManager().unregisterListener((PacketListenerCommon)this.portalSoundListener);
            }
            catch (Throwable throwable) {
                // empty catch block
            }
            this.portalSoundListener = null;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.restoreGravity(player);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof Selector)) continue;
            player.closeInventory();
        }
    }

    private /* synthetic */ void lambda$click$0(Player player, Selector selector, int n, String string) {
        if (!player.isOnline() || player.getOpenInventory().getTopInventory() != selector.inventory) {
            return;
        }
        if (n == 49) {
            player.closeInventory();
        } else if (string != null) {
            this.goMode(player, string);
        }
    }

    private static final class TeleportRequest {
        final UUID player;
        Location destination;

        TeleportRequest(UUID uUID, Location location) {
            this.player = uUID;
            this.destination = location;
        }
    }

    private static final class Selector
    implements InventoryHolder {
        final UUID owner;
        final Map<Integer, String> destinations = new HashMap<Integer, String>();
        Inventory inventory;

        Selector(UUID uUID) {
            this.owner = uUID;
        }

        public Inventory getInventory() {
            return this.inventory;
        }
    }

    private static final class EmptyGenerator
    extends ChunkGenerator {
        private EmptyGenerator() {
        }

        public ChunkGenerator.ChunkData generateChunkData(World world, Random random, int n, int n2, ChunkGenerator.BiomeGrid biomeGrid) {
            ChunkGenerator.ChunkData chunkData = this.createChunkData(world);
            if (n == 0 && n2 == 0) {
                for (int i = 5; i <= 10; ++i) {
                    for (int j = 5; j <= 10; ++j) {
                        chunkData.setBlock(i, 79, j, Material.STONE);
                    }
                }
            }
            return chunkData;
        }

        public Location getFixedSpawnLocation(World world, Random random) {
            return new Location(world, 8.5, 80.0, 8.5);
        }
    }
}

