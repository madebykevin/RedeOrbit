package net.redeorbit.admin;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OrbitVoiceExpansion extends PlaceholderExpansion {
    private static final Pattern RANKING = Pattern.compile("rank_(kills|kd|streak|global_kills|global_playtime|minigame_wins)_(prefix|name|value|skin)_(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private final OrbitAdmin plugin;

    public OrbitVoiceExpansion(OrbitAdmin plugin) {
        this.plugin = plugin;
    }

    @Override public String getIdentifier() { return "orbit"; }
    @Override public String getAuthor() { return "Rede Orbit"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }

    @Override
    public String onRequest(OfflinePlayer offlinePlayer, String params) {
        if (params.equalsIgnoreCase("voice_icon")) return voiceIcon(offlinePlayer);
        if (params.equalsIgnoreCase("category_sandbox") || params.equalsIgnoreCase("category_aventura") || params.equalsIgnoreCase("category_minigames")) {
            return plugin.categoryOnline(params.substring("category_".length()));
        }
        Matcher matcher = RANKING.matcher(params);
        if (matcher.matches()) return ranking(matcher, offlinePlayer);
        return null;
    }

    private String voiceIcon(OfflinePlayer offlinePlayer) {
        if (offlinePlayer == null) return "";
        Player player = offlinePlayer.getPlayer();
        if (player == null) return "";

        String state = player.getMetadata("orbit_voice_state").stream()
                .filter(value -> value.getOwningPlugin() == plugin)
                .map(MetadataValue::asString)
                .findFirst().orElse("");
        String icon = Character.toString((char) 0xE028);
        return switch (state) {
            case "SPEAKING" -> "<green>" + icon + "</green>";
            case "DISABLED" -> "<red>" + icon + "</red>";
            case "IDLE" -> "<gray>" + icon + "</gray>";
            default -> "";
        };
    }

    private String ranking(Matcher matcher, OfflinePlayer viewer) {
        ModeStats stats = plugin.modeStats();
        if (stats == null) return "";
        String kind = matcher.group(1).toLowerCase(Locale.ROOT);
        String field = matcher.group(2).toLowerCase(Locale.ROOT);
        int position;
        try { position = Integer.parseInt(matcher.group(3)); }
        catch (NumberFormatException ignored) { return ""; }
        if (position < 1 || position > 10) return "";
        boolean global = kind.startsWith("global_") || kind.equals("minigame_wins");
        String globalKind = kind.equals("global_kills") ? "kills" : kind.equals("global_playtime") ? "playtime" : kind;
        ModeStats.LeaderboardRow row = global ? stats.globalLeaderboardRow(globalKind, position) : stats.leaderboardRow(kind, position);
        if (row == null) return field.equals("value") ? "0" : "<dark_gray>—</dark_gray>";
        return switch (field) {
            case "prefix" -> stats.rankingPrefix(row, viewer == null ? null : viewer.getUniqueId());
            case "name" -> stats.rankingName(row, viewer == null ? null : viewer.getUniqueId());
            case "skin" -> stats.globalSkin(row);
            case "value" -> row.value();
            default -> "";
        };
    }
}
