package net.redeorbit.admin;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.*;

/** Hides and blocks commands owned by a game mode outside that mode. */
final class ModeCommandGuard implements Listener {
    private static final Set<String> MODE_SHORTCUTS = Set.of("smp", "random-kits", "randomkits", "criativo");
    private final OrbitAdmin admin;
    private final OrbitLobby lobby;
    private final Map<String, String> ownerByLabel = new HashMap<>();
    private final Map<String, String> ownerByNamespace = new HashMap<>();
    private final Map<String, Set<String>> labelsByPlugin = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    ModeCommandGuard(OrbitAdmin admin, OrbitLobby lobby) {
        this.admin = admin;
        this.lobby = lobby;
        Bukkit.getPluginManager().registerEvents(this, admin);
        refresh();
    }

    void refresh() {
        ownerByLabel.clear();
        ownerByNamespace.clear();
        labelsByPlugin.clear();
        Map<String, String> configured = new LinkedHashMap<>();
        configured.put("OrbitSMP", "smp");
        configured.put("RandomKits", "randomkits");
        configured.put("OrbitCreative", "creative");
        var overrides = admin.getConfig().getConfigurationSection("mode-command-guard.plugins");
        if (overrides != null) for (String pluginName : overrides.getKeys(false))
            configured.put(pluginName, overrides.getString(pluginName, ""));
        for (Map.Entry<String, String> ownerEntry : configured.entrySet()) {
            String pluginName = ownerEntry.getKey();
            String mode = ownerEntry.getValue().trim().toLowerCase(Locale.ROOT);
            Plugin owner = Bukkit.getPluginManager().getPlugin(pluginName);
            if (mode.isBlank() || owner == null) continue;
            ownerByNamespace.put(owner.getName().toLowerCase(Locale.ROOT), mode);
            Map<String, Map<String, Object>> declared = owner.getDescription().getCommands();
            if (declared == null) continue;
            Set<String> labels = new TreeSet<>();
            for (Map.Entry<String, Map<String, Object>> entry : declared.entrySet()) {
                String label = entry.getKey().toLowerCase(Locale.ROOT);
                ownerByLabel.putIfAbsent(label, mode);
                labels.add(label);
                Object aliases = entry.getValue().get("aliases");
                if (aliases instanceof Iterable<?> iterable) {
                    for (Object alias : iterable) if (alias != null) {
                        String normalized = alias.toString().toLowerCase(Locale.ROOT);
                        ownerByLabel.putIfAbsent(normalized, mode);
                        labels.add(normalized);
                    }
                }
            }
            labelsByPlugin.put(owner.getName() + " → " + mode, labels);
        }
    }

    List<String> auditSummary() {
        List<String> lines = new ArrayList<>();
        labelsByPlugin.forEach((plugin, labels) -> lines.add(plugin + ": " + labels.size() + " comandos/aliases protegidos"));
        Map<String, List<String>> owners = new TreeMap<>();
        labelsByPlugin.forEach((plugin, labels) -> labels.forEach(label -> owners.computeIfAbsent(label, ignored -> new ArrayList<>()).add(plugin)));
        List<String> conflicts = owners.entrySet().stream().filter(entry -> entry.getValue().size() > 1)
                .map(entry -> "/" + entry.getKey() + " (" + String.join(", ", entry.getValue()) + ")").toList();
        lines.add(conflicts.isEmpty() ? "Conflitos de aliases entre plugins de modo: nenhum" : "Conflitos de aliases: " + String.join("; ", conflicts));
        for (String shortcut : MODE_SHORTCUTS) lines.add("Atalho /" + shortcut + ": " + (shortcutOwnedByExpectedPlugin(shortcut) ? "sem conflito" : "CONFLITO ou comando ausente"));
        return lines;
    }

    private boolean shortcutOwnedByExpectedPlugin(String label) {
        String expected = switch (label) {
            case "smp" -> "OrbitSMP";
            case "random-kits" -> "RandomKits";
            case "criativo" -> "OrbitCreative";
            default -> "";
        };
        PluginCommand command = Bukkit.getPluginCommand(label);
        return command != null && command.getPlugin().getName().equalsIgnoreCase(expected);
    }

    private void refreshCommands(Player player) {
        if (player == null || !player.isOnline()) return;
        player.updateCommands();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void refreshAfterWorldChange(PlayerChangedWorldEvent event) {
        Bukkit.getScheduler().runTask(admin, () -> refreshCommands(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void refreshOnJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(admin, () -> refreshCommands(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void pluginEnabled(PluginEnableEvent event) {
        refresh();
        for (Player player : Bukkit.getOnlinePlayers()) refreshCommands(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void filterSuggestions(PlayerCommandSendEvent event) {
        if (!admin.getConfig().getBoolean("mode-command-guard.enabled", true)) return;
        String currentMode = currentMode(event.getPlayer());
        Iterator<String> iterator = event.getCommands().iterator();
        while (iterator.hasNext()) {
            String command = iterator.next().toLowerCase(Locale.ROOT);
            String namespace = namespace(command);
            String label = root(command);
            String ownerMode = namespace == null ? ownerByLabel.get(label) : ownerByNamespace.get(namespace);
            if (ownerMode != null && !ownerMode.equals(currentMode) && !(MODE_SHORTCUTS.contains(label) && shortcutOwnedByExpectedPlugin(label))) iterator.remove();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void blockForeignModeCommands(PlayerCommandPreprocessEvent event) {
        if (!admin.getConfig().getBoolean("mode-command-guard.enabled", true)) return;
        String message = event.getMessage();
        if (message.startsWith("//")) return; // WorldEdit's double-slash commands.
        String body = message.startsWith("/") ? message.substring(1) : message;
        String[] parts = body.split("\\s+", 2);
        if (parts.length == 0 || parts[0].isBlank()) return;
        String entered = parts[0].toLowerCase(Locale.ROOT);
        String namespace = namespace(entered);
        String label = root(entered);
        if (MODE_SHORTCUTS.contains(label) && namespace == null && shortcutOwnedByExpectedPlugin(label) && (parts.length == 1 || parts[1].isBlank())) {
            String server = shortcutServer(label);
            if (server != null && !serverOnline(server)) {
                event.setCancelled(true);
                sendMaintenance(event.getPlayer());
            }
            return;
        }
        String ownerMode = namespace == null ? ownerByLabel.get(label) : ownerByNamespace.get(namespace);
        if (ownerMode == null || ownerMode.equals(currentMode(event.getPlayer()))) return;
        event.setCancelled(true);
        // Do not disclose commands belonging to another mode.
        event.getPlayer().sendMessage("Comando desconhecido.");
    }

    private String currentMode(Player player) {
        String mode = lobby.gameMode(player.getWorld());
        if (mode != null && !mode.isBlank()) return mode.toLowerCase(Locale.ROOT);
        return lobby.chatGroup(player.getWorld()).equals("lobby") ? "lobby" : "";
    }

    private String shortcutServer(String label) {
        return switch (label) {
            case "smp" -> "smp";
            case "random-kits", "randomkits" -> "randomkits";
            case "criativo" -> "creative";
            default -> null;
        };
    }

    private boolean serverOnline(String server) {
        int port = switch (server) {
            case "smp" -> 25567;
            case "randomkits" -> 25569;
            case "creative" -> 25568;
            default -> -1;
        };
        if (port < 0) return true;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 100);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void sendMaintenance(Player player) {
        player.sendMessage(Component.text("SERVIDOR EM MANUTENÇÃO", NamedTextColor.RED)
                .decorate(TextDecoration.BOLD)
                .append(Component.newline())
                .append(Component.text("Tente novamente mais tarde.", NamedTextColor.GRAY)));
    }

    private static String namespace(String value) {
        int separator = value.indexOf(':');
        return separator <= 0 ? null : value.substring(0, separator);
    }

    private static String root(String value) {
        int separator = value.indexOf(':');
        return separator < 0 ? value : value.substring(separator + 1);
    }
}
