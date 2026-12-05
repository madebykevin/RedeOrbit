/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.World
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerChangedWorldEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.generator.WorldInfo
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 */
package net.redeorbit.admin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import net.redeorbit.admin.ResourcePackDelivery;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

final class WorldClouds
implements Listener,
CommandExecutor,
TabCompleter {
    private final JavaPlugin plugin;
    private final ResourcePackDelivery packs;
    private final File file;
    private final Set<String> disabledWorlds = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);

    WorldClouds(JavaPlugin javaPlugin, ResourcePackDelivery resourcePackDelivery) {
        this.plugin = javaPlugin;
        this.packs = resourcePackDelivery;
        this.file = new File(javaPlugin.getDataFolder(), "clouds.yml");
        this.load();
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
        Bukkit.getScheduler().runTaskLater((Plugin)javaPlugin, () -> Bukkit.getOnlinePlayers().forEach(this::apply), 20L);
    }

    private void load() {
        if (!this.file.isFile()) {
            return;
        }
        this.disabledWorlds.addAll(YamlConfiguration.loadConfiguration((File)this.file).getStringList("nuvens-desativadas"));
    }

    private boolean save() {
        YamlConfiguration yamlConfiguration = new YamlConfiguration();
        yamlConfiguration.set("nuvens-desativadas", new ArrayList<String>(this.disabledWorlds));
        try {
            yamlConfiguration.save(this.file);
            return true;
        }
        catch (Exception exception) {
            this.plugin.getLogger().warning("N\u00e3o foi poss\u00edvel salvar clouds.yml: " + exception.getMessage());
            return false;
        }
    }

    private void apply(Player player) {
        this.packs.setClouds(player, !this.disabledWorlds.contains(player.getWorld().getName()));
    }

    @EventHandler
    public void join(PlayerJoinEvent playerJoinEvent) {
        Bukkit.getScheduler().runTaskLater((Plugin)this.plugin, () -> {
            if (playerJoinEvent.getPlayer().isOnline()) {
                this.apply(playerJoinEvent.getPlayer());
            }
        }, 40L);
    }

    @EventHandler
    public void changedWorld(PlayerChangedWorldEvent playerChangedWorldEvent) {
        Bukkit.getScheduler().runTaskLater((Plugin)this.plugin, () -> {
            if (playerChangedWorldEvent.getPlayer().isOnline()) {
                this.apply(playerChangedWorldEvent.getPlayer());
            }
        }, 10L);
    }

    @EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        this.packs.playerQuit(playerQuitEvent.getPlayer());
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        boolean bl;
        boolean bl2;
        World world2;
        if (!commandSender.hasPermission("orbitlobby.manage")) {
            commandSender.sendMessage("\u00a7dOrbit \u00a78\u00bb \u00a7cVoc\u00ea n\u00e3o tem permiss\u00e3o para alterar as nuvens.");
            return true;
        }
        if (stringArray.length < 1 || stringArray.length > 2) {
            this.tell(commandSender, "Use /clouds <on|off|status> [mundo].");
            return true;
        }
        String string2 = stringArray[0].toLowerCase(Locale.ROOT);
        if (!Set.of("on", "off", "status").contains(string2)) {
            this.tell(commandSender, "Use /clouds <on|off|status> [mundo].");
            return true;
        }
        if (stringArray.length == 2) {
            world2 = Bukkit.getWorlds().stream().filter(world -> world.getName().equalsIgnoreCase(stringArray[1])).findFirst().orElse(null);
        } else if (commandSender instanceof Player) {
            Player player = (Player)commandSender;
            v0 = player.getWorld();
        } else {
            v0 = world2 = null;
        }
        if (world2 == null) {
            this.tell(commandSender, "Informe um mundo carregado: /clouds <on|off|status> <mundo>.");
            return true;
        }
        boolean bl3 = bl2 = !this.disabledWorlds.contains(world2.getName());
        if (string2.equals("status")) {
            this.tell(commandSender, "Nuvens em " + world2.getName() + ": " + (bl2 ? "ligadas" : "desligadas") + ".");
            return true;
        }
        boolean bl4 = string2.equals("on");
        boolean bl5 = bl = bl4 ? this.disabledWorlds.remove(world2.getName()) : this.disabledWorlds.add(world2.getName());
        if (!this.save()) {
            if (bl4) {
                this.disabledWorlds.add(world2.getName());
            } else {
                this.disabledWorlds.remove(world2.getName());
            }
            this.tell(commandSender, "N\u00e3o consegui salvar a configura\u00e7\u00e3o; altera\u00e7\u00e3o cancelada.");
            return true;
        }
        for (Player player : world2.getPlayers()) {
            this.packs.setClouds(player, bl4);
        }
        this.tell(commandSender, "Nuvens " + (bl4 ? "ligadas" : "desligadas") + " em " + world2.getName() + (bl ? ". Pacote visual enviado aos jogadores presentes." : "."));
        return true;
    }

    private void tell(CommandSender commandSender, String string) {
        commandSender.sendMessage("\u00a7dOrbit \u00a78\u00bb \u00a7f" + string);
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string2, String[] stringArray) {
        if (!command.testPermissionSilent(commandSender)) {
            return List.of();
        }
        if (stringArray.length == 1) {
            return List.of("on", "off", "status").stream().filter(string -> string.startsWith(stringArray[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (stringArray.length == 2) {
            return Bukkit.getWorlds().stream().map(WorldInfo::getName).filter(string -> string.toLowerCase(Locale.ROOT).startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }
}

