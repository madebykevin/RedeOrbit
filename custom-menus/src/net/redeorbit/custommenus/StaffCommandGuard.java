package net.redeorbit.custommenus;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * /menus é ferramenta da equipe. Jogador comum não pode digitar o comando nem vê-lo no autocompletar, mas os menus
 * continuam abrindo por holograma, NPC, item e ações de outros menus: essas chamadas usam performCommand ou a API,
 * que não passam por PlayerCommandPreprocessEvent.
 */
final class StaffCommandGuard implements Listener {
    private static final Set<String> LABELS = Set.of("menus", "custommenus:menus");
    private static final List<String> STAFF_PERMISSIONS = List.of("custommenus.admin", "custommenus.edit", "custommenus.create",
            "custommenus.delete", "custommenus.reload", "custommenus.npc", "custommenus.open.other");

    static boolean isStaff(Player player) {
        for (String permission : STAFF_PERMISSIONS) if (player.hasPermission(permission)) return true;
        return false;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void blockTyped(PlayerCommandPreprocessEvent event) {
        String message = event.getMessage();
        int space = message.indexOf(' ');
        String label = (space < 0 ? message.substring(1) : message.substring(1, space)).toLowerCase(Locale.ROOT);
        if (!LABELS.contains(label) || isStaff(event.getPlayer())) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage("Comando desconhecido.");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void hideFromSuggestions(PlayerCommandSendEvent event) {
        if (!isStaff(event.getPlayer())) event.getCommands().removeAll(LABELS);
    }
}
