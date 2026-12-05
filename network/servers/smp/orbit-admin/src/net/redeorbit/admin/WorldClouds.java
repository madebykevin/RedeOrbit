package net.redeorbit.admin;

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
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.*;

/** Applies the transparent-cloud resource-pack overlay only while players are in selected worlds. */
final class WorldClouds implements Listener, CommandExecutor, TabCompleter {
    private final JavaPlugin plugin;
    private final ResourcePackDelivery packs;
    private final File file;
    private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    WorldClouds(JavaPlugin plugin, ResourcePackDelivery packs) {
        this.plugin = plugin;
        this.packs = packs;
        file = new File(plugin.getDataFolder(), "clouds.yml");
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskLater(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::apply), 20L);
    }

    private void load() {
        if (!file.isFile()) return;
        disabledWorlds.addAll(YamlConfiguration.loadConfiguration(file).getStringList("nuvens-desativadas"));
    }

    private boolean save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("nuvens-desativadas", new ArrayList<>(disabledWorlds));
        try { yaml.save(file); return true; }
        catch (Exception ex) { plugin.getLogger().warning("Não foi possível salvar clouds.yml: " + ex.getMessage()); return false; }
    }

    private void apply(Player player) {
        packs.setClouds(player, !disabledWorlds.contains(player.getWorld().getName()));
    }

    @EventHandler public void join(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (event.getPlayer().isOnline()) apply(event.getPlayer()); }, 40L);
    }

    @EventHandler public void changedWorld(PlayerChangedWorldEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (event.getPlayer().isOnline()) apply(event.getPlayer()); }, 10L);
    }

    @EventHandler public void quit(PlayerQuitEvent event) { packs.playerQuit(event.getPlayer()); }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("orbitlobby.manage")) { sender.sendMessage("§dOrbit §8» §cVocê não tem permissão para alterar as nuvens."); return true; }
        if (args.length < 1 || args.length > 2) { tell(sender, "Use /clouds <on|off|status> [mundo]."); return true; }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (!Set.of("on", "off", "status").contains(action)) { tell(sender, "Use /clouds <on|off|status> [mundo]."); return true; }
        World world;
        if (args.length == 2) world = Bukkit.getWorlds().stream().filter(w -> w.getName().equalsIgnoreCase(args[1])).findFirst().orElse(null);
        else world = sender instanceof Player player ? player.getWorld() : null;
        if (world == null) { tell(sender, "Informe um mundo carregado: /clouds <on|off|status> <mundo>."); return true; }
        boolean currentlyOn = !disabledWorlds.contains(world.getName());
        if (action.equals("status")) { tell(sender, "Nuvens em " + world.getName() + ": " + (currentlyOn ? "ligadas" : "desligadas") + "."); return true; }
        boolean enable = action.equals("on");
        boolean changed = enable ? disabledWorlds.remove(world.getName()) : disabledWorlds.add(world.getName());
        if (!save()) {
            if (enable) disabledWorlds.add(world.getName()); else disabledWorlds.remove(world.getName());
            tell(sender, "Não consegui salvar a configuração; alteração cancelada."); return true;
        }
        for (Player player : world.getPlayers()) packs.setClouds(player, enable);
        tell(sender, "Nuvens " + (enable ? "ligadas" : "desligadas") + " em " + world.getName() + (changed ? ". Pacote visual enviado aos jogadores presentes." : ".") );
        return true;
    }

    private void tell(CommandSender sender, String message) { sender.sendMessage("§dOrbit §8» §f" + message); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.testPermissionSilent(sender)) return List.of();
        if (args.length == 1) return List.of("on", "off", "status").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2) return Bukkit.getWorlds().stream().map(World::getName).filter(s -> s.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
}
