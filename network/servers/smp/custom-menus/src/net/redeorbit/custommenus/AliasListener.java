package net.redeorbit.custommenus;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.*;

final class AliasListener implements Listener {
    private final CustomMenusPlugin plugin;
    private final MenuController controller;
    private final Map<String, String> aliases = new HashMap<>();

    AliasListener(CustomMenusPlugin plugin, MenuController controller) { this.plugin = plugin; this.controller = controller; reload(); }

    void reload() {
        aliases.clear();
        for (String line : plugin.getConfig().getStringList("command-aliases")) {
            String[] parts = line.split("=", 2);
            if (parts.length != 2) continue;
            String alias = parts[0].toLowerCase(Locale.ROOT).replaceFirst("^/", "");
            String menu = parts[1].toLowerCase(Locale.ROOT);
            if (!alias.matches("[a-z0-9_-]{1,32}") || !MenuStore.validId(menu)) continue;
            if (Bukkit.getPluginCommand(alias) != null || alias.equals("menus")) {
                plugin.getLogger().warning("Alias /" + alias + " ignorado: já pertence a outro comando."); continue;
            }
            aliases.put(alias, menu);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String raw = event.getMessage();
        if (raw.indexOf(' ') >= 0) raw = raw.substring(0, raw.indexOf(' '));
        String alias = raw.startsWith("/") ? raw.substring(1).toLowerCase(Locale.ROOT) : raw.toLowerCase(Locale.ROOT);
        String menu = aliases.get(alias);
        if (menu == null) return;
        if (Bukkit.getPluginCommand(alias) != null) return;
        event.setCancelled(true);
        controller.openMenu(event.getPlayer(), menu, false);
    }
}
