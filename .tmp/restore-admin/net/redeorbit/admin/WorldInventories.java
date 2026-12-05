/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.World
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerChangedWorldEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.scheduler.BukkitTask
 */
package net.redeorbit.admin;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.redeorbit.admin.OrbitAdmin;
import net.redeorbit.admin.OrbitLobby;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

final class WorldInventories
implements Listener {
    private final JavaPlugin plugin;
    private final OrbitLobby lobby;
    private final File folder;
    private final Map<UUID, String> activeProfiles = new HashMap<UUID, String>();
    private BukkitTask saveTask;

    WorldInventories(JavaPlugin javaPlugin, OrbitLobby orbitLobby) {
        this.plugin = javaPlugin;
        this.lobby = orbitLobby;
        this.folder = new File(javaPlugin.getDataFolder(), "inventories");
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.initialize(player);
        }
        this.saveTask = Bukkit.getScheduler().runTaskTimer((Plugin)javaPlugin, this::saveOnline, 1200L, 1200L);
    }

    private String profile(Player player) {
        OrbitAdmin orbitAdmin;
        JavaPlugin javaPlugin = this.plugin;
        if (javaPlugin instanceof OrbitAdmin && (orbitAdmin = (OrbitAdmin)javaPlugin).isAdminInventoryMode(player)) {
            return "admin-mode";
        }
        return this.lobby.inventoryGroup(player.getWorld());
    }

    boolean switchAdminMode(Player player, boolean bl) {
        String string;
        UUID uUID = player.getUniqueId();
        String string2 = this.activeProfiles.getOrDefault(uUID, this.lobby.inventoryGroup(player.getWorld()));
        String string3 = string = bl ? "admin-mode" : this.lobby.inventoryGroup(player.getWorld());
        if (string2.equals(string)) {
            this.activeProfiles.put(uUID, string);
            return true;
        }
        if (!this.save(player, string2)) {
            player.sendMessage("\u00a7cN\u00e3o foi poss\u00edvel salvar seu invent\u00e1rio atual; modo administrativo n\u00e3o foi alternado.");
            return false;
        }
        File file = this.file(player);
        YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)file);
        boolean bl2 = yamlConfiguration.isConfigurationSection(this.path(string));
        if (bl && !bl2 && !this.save(player, string)) {
            player.sendMessage("\u00a7cN\u00e3o foi poss\u00edvel criar seu invent\u00e1rio administrativo; modo n\u00e3o foi alternado.");
            return false;
        }
        this.activeProfiles.put(uUID, string);
        if (bl2 || !bl) {
            this.loadIfPresent(player, string, true);
        }
        return true;
    }

    private File file(Player player) {
        return new File(this.folder, String.valueOf(player.getUniqueId()) + ".yml");
    }

    private String path(String string) {
        return "worlds." + string;
    }

    private void initialize(Player player) {
        String string = this.profile(player);
        this.activeProfiles.put(player.getUniqueId(), string);
        if (string.equals("admin-mode")) {
            YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)this.file(player));
            if (yamlConfiguration.isConfigurationSection(this.path(string))) {
                this.loadIfPresent(player, string, false);
            } else {
                String string2 = this.lobby.inventoryGroup(player.getWorld());
                this.loadIfPresent(player, string2, false);
                if (!this.save(player, string)) {
                    this.plugin.getLogger().severe("Falha criando invent\u00e1rio administrativo inicial para " + player.getName() + ".");
                }
            }
        } else {
            this.loadIfPresent(player, string, false);
        }
    }

    @EventHandler
    public void join(PlayerJoinEvent playerJoinEvent) {
        this.initialize(playerJoinEvent.getPlayer());
    }

    @EventHandler
    public void changedWorld(PlayerChangedWorldEvent playerChangedWorldEvent) {
        String string;
        Player player = playerChangedWorldEvent.getPlayer();
        UUID uUID = player.getUniqueId();
        String string2 = this.activeProfiles.getOrDefault(uUID, this.lobby.inventoryGroup(playerChangedWorldEvent.getFrom()));
        if (string2.equals(string = this.profile(player))) {
            this.activeProfiles.put(uUID, string);
            return;
        }
        if (!this.save(player, string2)) {
            player.sendMessage("\u00a7cN\u00e3o foi poss\u00edvel salvar seu invent\u00e1rio deste modo. Seus itens foram mantidos.");
            this.plugin.getLogger().severe("Falha salvando invent\u00e1rio de " + player.getName() + " no perfil " + string2 + ".");
            return;
        }
        this.activeProfiles.put(uUID, string);
        this.loadIfPresent(player, string, true);
    }

    @EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        Player player = playerQuitEvent.getPlayer();
        String string = this.activeProfiles.getOrDefault(player.getUniqueId(), this.profile(player));
        this.save(player, string);
        this.activeProfiles.remove(player.getUniqueId());
    }

    private void saveOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            String string = this.activeProfiles.getOrDefault(player.getUniqueId(), this.profile(player));
            this.save(player, string);
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private boolean save(Player player, String string) {
        try {
            Files.createDirectories(this.folder.toPath(), new FileAttribute[0]);
            File file = this.file(player);
            YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)file);
            String string2 = this.path(string);
            yamlConfiguration.set(string2 + ".storage", (Object)player.getInventory().getStorageContents());
            yamlConfiguration.set(string2 + ".armor", (Object)player.getInventory().getArmorContents());
            yamlConfiguration.set(string2 + ".offhand", (Object)player.getInventory().getItemInOffHand());
            yamlConfiguration.set(string2 + ".ender-chest", (Object)player.getEnderChest().getContents());
            Path path = file.toPath();
            Path path2 = Files.createTempFile(this.folder.toPath(), String.valueOf(player.getUniqueId()) + "-", ".tmp", new FileAttribute[0]);
            try {
                Files.writeString(path2, (CharSequence)yamlConfiguration.saveToString(), StandardCharsets.UTF_8, new OpenOption[0]);
                try {
                    Files.move(path2, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                }
                catch (AtomicMoveNotSupportedException atomicMoveNotSupportedException) {
                    Files.move(path2, path, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            finally {
                Files.deleteIfExists(path2);
            }
            return true;
        }
        catch (Exception exception) {
            this.plugin.getLogger().log(Level.SEVERE, "Falha ao gravar invent\u00e1rio de " + player.getName() + " (" + string + ").", exception);
            return false;
        }
    }

    boolean profilesChanged(List<World> list) {
        String string;
        Player player2;
        LinkedHashSet<UUID> linkedHashSet = new LinkedHashSet<UUID>();
        for (World object : list) {
            for (Player player2 : object.getPlayers()) {
                linkedHashSet.add(player2.getUniqueId());
            }
        }
        HashMap hashMap = new HashMap();
        for (UUID uUID : linkedHashSet) {
            player2 = Bukkit.getPlayer((UUID)uUID);
            if (player2 == null) continue;
            string = this.activeProfiles.getOrDefault(uUID, this.profile(player2));
            hashMap.put(uUID, string);
            String string2 = this.profile(player2);
            if (string.equals(string2) || this.save(player2, string)) continue;
            player2.sendMessage("\u00a7cAssocia\u00e7\u00e3o de modo cancelada: n\u00e3o foi poss\u00edvel salvar seu invent\u00e1rio atual.");
            return false;
        }
        for (Map.Entry entry : hashMap.entrySet()) {
            player2 = Bukkit.getPlayer((UUID)((UUID)entry.getKey()));
            if (player2 == null) continue;
            string = this.profile(player2);
            this.activeProfiles.put((UUID)entry.getKey(), string);
            if (((String)entry.getValue()).equals(string)) continue;
            this.loadIfPresent(player2, string, true);
        }
        return true;
    }

    private void loadIfPresent(Player player, String string, boolean bl) {
        String string2;
        File file = this.file(player);
        if (!file.isFile()) {
            if (bl) {
                this.clear(player);
            }
            return;
        }
        YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)file);
        if (!yamlConfiguration.isConfigurationSection(string2 = this.path(string))) {
            this.clear(player);
            return;
        }
        player.getInventory().setStorageContents(this.items((ConfigurationSection)yamlConfiguration, string2 + ".storage", 36));
        player.getInventory().setArmorContents(this.items((ConfigurationSection)yamlConfiguration, string2 + ".armor", 4));
        player.getInventory().setItemInOffHand(yamlConfiguration.getItemStack(string2 + ".offhand"));
        player.getEnderChest().setContents(this.items((ConfigurationSection)yamlConfiguration, string2 + ".ender-chest", 27));
        player.updateInventory();
    }

    private ItemStack[] items(ConfigurationSection configurationSection, String string, int n) {
        ItemStack[] itemStackArray = new ItemStack[n];
        List list = configurationSection.getList(string);
        if (list == null) {
            return itemStackArray;
        }
        for (int i = 0; i < Math.min(n, list.size()); ++i) {
            ItemStack itemStack;
            Object e = list.get(i);
            if (!(e instanceof ItemStack)) continue;
            itemStackArray[i] = itemStack = (ItemStack)e;
        }
        return itemStackArray;
    }

    private void clear(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        player.getEnderChest().setContents(new ItemStack[27]);
        player.updateInventory();
    }

    void close() {
        if (this.saveTask != null) {
            this.saveTask.cancel();
        }
        this.saveOnline();
    }
}

