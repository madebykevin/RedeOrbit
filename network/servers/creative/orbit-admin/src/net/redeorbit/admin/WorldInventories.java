package net.redeorbit.admin;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/** Keeps item storage separate per root mode, shared by that mode's subworlds. */
final class WorldInventories implements Listener {
    private final JavaPlugin plugin;
    private final OrbitLobby lobby;
    private final File folder;
    private final Map<UUID, String> activeProfiles = new HashMap<>();
    private BukkitTask saveTask;

    WorldInventories(JavaPlugin plugin, OrbitLobby lobby) {
        this.plugin = plugin;
        this.lobby = lobby;
        this.folder = new File(plugin.getDataFolder(), "inventories");
        Bukkit.getPluginManager().registerEvents(this, plugin);

        for (Player player : Bukkit.getOnlinePlayers()) initialize(player);
        saveTask = Bukkit.getScheduler().runTaskTimer(plugin, this::saveOnline, 1200L, 1200L);
    }

    private String profile(Player player) {
        if (plugin instanceof OrbitAdmin admin && admin.isAdminInventoryMode(player)) return "admin-mode";
        return lobby.inventoryGroup(player.getWorld());
    }

    boolean switchAdminMode(Player player, boolean enabled) {
        UUID id = player.getUniqueId();
        String current = activeProfiles.getOrDefault(id, lobby.inventoryGroup(player.getWorld()));
        String target = enabled ? "admin-mode" : lobby.inventoryGroup(player.getWorld());
        if (current.equals(target)) { activeProfiles.put(id, target); return true; }
        if (!save(player, current)) {
            player.sendMessage("§cNão foi possível salvar seu inventário atual; modo administrativo não foi alternado.");
            return false;
        }
        File targetFile = file(player);
        YamlConfiguration saved = YamlConfiguration.loadConfiguration(targetFile);
        boolean hasTarget = saved.isConfigurationSection(path(target));
        if (enabled && !hasTarget && !save(player, target)) {
            player.sendMessage("§cNão foi possível criar seu inventário administrativo; modo não foi alternado.");
            return false;
        }
        activeProfiles.put(id, target);
        if (hasTarget || !enabled) loadIfPresent(player, target, true);
        return true;
    }

    private File file(Player player) {
        return new File(folder, player.getUniqueId() + ".yml");
    }

    private String path(String profile) {
        return "worlds." + profile;
    }

    private void initialize(Player player) {
        String current = profile(player);
        activeProfiles.put(player.getUniqueId(), current);
        if (current.equals("admin-mode")) {
            YamlConfiguration data = YamlConfiguration.loadConfiguration(file(player));
            if (data.isConfigurationSection(path(current))) loadIfPresent(player, current, false);
            else {
                String worldProfile = lobby.inventoryGroup(player.getWorld());
                loadIfPresent(player, worldProfile, false);
                if (!save(player, current)) plugin.getLogger().severe("Falha criando inventário administrativo inicial para " + player.getName() + ".");
            }
        } else loadIfPresent(player, current, false);
    }

    @EventHandler
    public void join(PlayerJoinEvent event) {
        initialize(event.getPlayer());
    }

    @EventHandler
    public void changedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        String previous = activeProfiles.getOrDefault(id, lobby.inventoryGroup(event.getFrom()));
        String destination = profile(player);
        if (previous.equals(destination)) {
            activeProfiles.put(id, destination);
            return;
        }

        if (!save(player, previous)) {
            player.sendMessage("§cNão foi possível salvar seu inventário deste modo. Seus itens foram mantidos.");
            plugin.getLogger().severe("Falha salvando inventário de " + player.getName() + " no perfil " + previous + ".");
            return;
        }

        activeProfiles.put(id, destination);
        loadIfPresent(player, destination, true);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        String active = activeProfiles.getOrDefault(player.getUniqueId(), profile(player));
        save(player, active);
        activeProfiles.remove(player.getUniqueId());
    }

    private void saveOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            String active = activeProfiles.getOrDefault(player.getUniqueId(), profile(player));
            save(player, active);
        }
    }

    private boolean save(Player player, String profile) {
        try {
            Files.createDirectories(folder.toPath());
            File target = file(player);
            YamlConfiguration data = YamlConfiguration.loadConfiguration(target);
            String section = path(profile);
            data.set(section + ".storage", player.getInventory().getStorageContents());
            data.set(section + ".armor", player.getInventory().getArmorContents());
            data.set(section + ".offhand", player.getInventory().getItemInOffHand());
            data.set(section + ".ender-chest", player.getEnderChest().getContents());

            Path destination = target.toPath();
            Path temporary = Files.createTempFile(folder.toPath(), player.getUniqueId() + "-", ".tmp");
            try {
                Files.writeString(temporary, data.saveToString(), StandardCharsets.UTF_8);
                try {
                    Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
            return true;
        } catch (Exception error) {
            plugin.getLogger().log(Level.SEVERE, "Falha ao gravar inventário de " + player.getName() + " (" + profile + ").", error);
            return false;
        }
    }

    boolean profilesChanged(List<org.bukkit.World> worlds) {
        Set<UUID> affected = new LinkedHashSet<>();
        for (org.bukkit.World world : worlds) for (Player player : world.getPlayers()) affected.add(player.getUniqueId());
        Map<UUID, String> previous = new HashMap<>();
        for (UUID id : affected) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;
            String oldProfile = activeProfiles.getOrDefault(id, profile(player));
            previous.put(id, oldProfile);
            String newProfile = profile(player);
            if (!oldProfile.equals(newProfile) && !save(player, oldProfile)) {
                player.sendMessage("§cAssociação de modo cancelada: não foi possível salvar seu inventário atual.");
                return false;
            }
        }
        for (Map.Entry<UUID, String> entry : previous.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) continue;
            String newProfile = profile(player);
            activeProfiles.put(entry.getKey(), newProfile);
            if (!entry.getValue().equals(newProfile)) loadIfPresent(player, newProfile, true);
        }
        return true;
    }

    private void loadIfPresent(Player player, String profile, boolean clearWhenMissing) {
        File source = file(player);
        if (!source.isFile()) { if (clearWhenMissing) clear(player); return; }

        YamlConfiguration data = YamlConfiguration.loadConfiguration(source);
        String section = path(profile);
        if (!data.isConfigurationSection(section)) {
            clear(player);
            return;
        }

        player.getInventory().setStorageContents(items(data, section + ".storage", 36));
        player.getInventory().setArmorContents(items(data, section + ".armor", 4));
        player.getInventory().setItemInOffHand(data.getItemStack(section + ".offhand"));
        player.getEnderChest().setContents(items(data, section + ".ender-chest", 27));
        player.updateInventory();
    }

    private ItemStack[] items(ConfigurationSection data, String path, int size) {
        ItemStack[] result = new ItemStack[size];
        List<?> stored = data.getList(path);
        if (stored == null) return result;
        for (int i = 0; i < Math.min(size, stored.size()); i++) {
            Object value = stored.get(i);
            if (value instanceof ItemStack item) result[i] = item;
        }
        return result;
    }

    private void clear(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        player.getEnderChest().setContents(new ItemStack[27]);
        player.updateInventory();
    }

    void close() {
        if (saveTask != null) saveTask.cancel();
        saveOnline();
    }
}
