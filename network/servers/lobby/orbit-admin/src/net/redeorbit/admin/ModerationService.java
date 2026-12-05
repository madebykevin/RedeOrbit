package net.redeorbit.admin;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

final class ModerationService implements Listener {
    private final OrbitAdmin plugin;
    private final StaffHierarchy hierarchy;
    private final File file;
    private final ConcurrentMap<UUID, Mute> mutes = new ConcurrentHashMap<>();
    private YamlConfiguration data;

    private record Mute(long until, String reason) {}

    ModerationService(OrbitAdmin plugin, StaffHierarchy hierarchy) {
        this.plugin = plugin;
        this.hierarchy = hierarchy;
        file = new File(plugin.getDataFolder(), "moderacao.yml");
        data = YamlConfiguration.loadConfiguration(file);
        data.addDefault("limits.suporte-mute-minutes", 30);
        data.addDefault("limits.moderador-mute-hours", 24);
        data.addDefault("limits.admin-mute-days", 30);
        data.options().copyDefaults(true);
        var section = data.getConfigurationSection("mutes");
        if (section != null) for (String key : section.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                String path = "mutes." + key;
                long until = data.getLong(path + ".until", 0L);
                if (until > System.currentTimeMillis()) mutes.put(id, new Mute(until, data.getString(path + ".reason", "sem motivo")));
                else data.set(path, null);
            } catch (IllegalArgumentException invalidId) { data.set("mutes." + key, null); }
        }
        save();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    boolean isMuted(UUID id) {
        Mute mute = mutes.get(id);
        if (mute == null) return false;
        if (mute.until() > System.currentTimeMillis()) return true;
        if (mutes.remove(id, mute)) {
            data.set("mutes." + id, null);
            save();
        }
        return false;
    }

    boolean command(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player actor)) { sender.sendMessage("Use dentro do jogo."); return true; }
        String action = label.equalsIgnoreCase("warn") || label.equalsIgnoreCase("advertir") ? "warn"
            : label.equalsIgnoreCase("mute") || label.equalsIgnoreCase("silenciar") ? "mute" : "unmute";
        String permission = action.equals("warn") ? "warn" : "mute";
        if (!plugin.staffModeActive(actor) || !actor.hasPermission("orbitadmin." + permission)) {
            plugin.tell(actor, "Admin Mode ativo e permissão de moderação são necessários."); return true;
        }
        if (action.equals("unmute")) {
            if (args.length != 1) { plugin.tell(actor, "Use /unmute <jogador>."); return true; }
        } else if (action.equals("warn")) {
            if (args.length < 2) { plugin.tell(actor, "Use /warn <jogador> <motivo>."); return true; }
        } else if (args.length < 3) { plugin.tell(actor, "Use /mute <jogador> <duração> <motivo>."); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { plugin.tell(actor, "Jogador não encontrado online."); return true; }
        if (!hierarchy.canPunish(actor, target, action)) return true;
        if (action.equals("unmute")) {
            mutes.remove(target.getUniqueId()); data.set("mutes." + target.getUniqueId(), null); save();
            plugin.audit(actor, "unmute", target.getName(), "");
            plugin.tell(actor, target.getName() + " não está mais silenciado.");
            target.sendMessage(Component.text("Seu silêncio foi removido.", NamedTextColor.GREEN));
            return true;
        }
        String reason = String.join(" ", Arrays.copyOfRange(args, action.equals("warn") ? 1 : 2, args.length)).trim();
        if (!validReason(reason)) { plugin.tell(actor, "Informe motivo de 1 a 160 caracteres."); return true; }
        if (action.equals("warn")) {
            target.sendMessage(Component.text("Advertência da equipe: " + reason, NamedTextColor.RED));
            plugin.audit(actor, "warn", target.getName(), reason);
            plugin.tell(actor, "Advertência registrada para " + target.getName() + ".");
            return true;
        }
        long duration = parseDuration(args[1]);
        long max = maxMuteMillis(actor);
        if (duration <= 0 || duration > max) {
            plugin.tell(actor, "Duração inválida ou acima do limite do seu cargo (" + format(max) + ")."); return true;
        }
        long until = System.currentTimeMillis() + duration;
        String path = "mutes." + target.getUniqueId();
        data.set(path + ".name", target.getName()); data.set(path + ".until", until);
        data.set(path + ".reason", reason); data.set(path + ".by", actor.getName()); save();
        mutes.put(target.getUniqueId(), new Mute(until, reason));
        target.sendMessage(Component.text("Você foi silenciado por " + format(duration) + ": " + reason, NamedTextColor.RED));
        plugin.audit(actor, "mute", target.getName(), format(duration) + " | " + reason);
        plugin.tell(actor, target.getName() + " silenciado por " + format(duration) + ".");
        return true;
    }

    private long maxMuteMillis(Player actor) {
        return switch (hierarchy.role(actor)) {
            case "suporte" -> data.getLong("limits.suporte-mute-minutes", 30) * 60_000L;
            case "mod" -> data.getLong("limits.moderador-mute-hours", 24) * 3_600_000L;
            default -> data.getLong("limits.admin-mute-days", 30) * 86_400_000L;
        };
    }

    private static boolean validReason(String reason) {
        return reason != null && !reason.isBlank() && reason.length() <= 160 && reason.chars().noneMatch(Character::isISOControl);
    }

    private static long parseDuration(String input) {
        if (input == null || !input.matches("[1-9][0-9]{0,5}[mhd]")) return -1;
        long value = Long.parseLong(input.substring(0, input.length() - 1));
        return switch (input.charAt(input.length() - 1)) {
            case 'm' -> value * 60_000L;
            case 'h' -> value * 3_600_000L;
            case 'd' -> value * 86_400_000L;
            default -> -1;
        };
    }

    private static String format(long millis) {
        long mins = Math.max(1, millis / 60_000L);
        if (mins < 60) return mins + "min";
        long hours = mins / 60;
        if (hours < 24) return hours + "h";
        return (hours / 24) + "d";
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void chat(AsyncChatEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Mute mute = mutes.get(id);
        if (mute == null) return;
        if (mute.until() <= System.currentTimeMillis()) {
            Bukkit.getScheduler().runTask(plugin, () -> { mutes.remove(id, mute); data.set("mutes." + id, null); save(); });
            return;
        }
        event.setCancelled(true);
        long remaining = mute.until() - System.currentTimeMillis();
        Bukkit.getScheduler().runTask(plugin, () -> event.getPlayer().sendMessage(Component.text("Silenciado por mais " + format(remaining) + ". Motivo: " + mute.reason(), NamedTextColor.RED)));
    }

    private void save() {
        try { data.save(file); }
        catch (Exception ex) { plugin.getLogger().severe("Falha ao salvar moderacao.yml: " + ex.getMessage()); }
    }
}
