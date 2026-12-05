/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  me.clip.placeholderapi.expansion.PlaceholderExpansion
 *  net.kyori.adventure.text.minimessage.MiniMessage
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.entity.Player
 *  org.bukkit.metadata.MetadataValue
 */
package net.redeorbit.admin;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.redeorbit.admin.ModeStats;
import net.redeorbit.admin.OrbitAdmin;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;

public final class OrbitVoiceExpansion
extends PlaceholderExpansion {
    private static final Pattern RANKING = Pattern.compile("rank_(kills|kd|streak)_(prefix|name|value)_(\\d+)", 2);
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private final OrbitAdmin plugin;

    public OrbitVoiceExpansion(OrbitAdmin orbitAdmin) {
        this.plugin = orbitAdmin;
    }

    public String getIdentifier() {
        return "orbit";
    }

    public String getAuthor() {
        return "Rede Orbit";
    }

    public String getVersion() {
        return this.plugin.getDescription().getVersion();
    }

    public String onRequest(OfflinePlayer offlinePlayer, String string) {
        if (string.equalsIgnoreCase("voice_icon")) {
            return this.voiceIcon(offlinePlayer);
        }
        Matcher matcher = RANKING.matcher(string);
        if (matcher.matches()) {
            return this.ranking(matcher, offlinePlayer);
        }
        return null;
    }

    private String voiceIcon(OfflinePlayer offlinePlayer) {
        if (offlinePlayer == null) {
            return "";
        }
        Player player = offlinePlayer.getPlayer();
        if (player == null) {
            return "";
        }
        String string = player.getMetadata("orbit_voice_state").stream().filter(metadataValue -> metadataValue.getOwningPlugin() == this.plugin).map(MetadataValue::asString).findFirst().orElse("");
        String string2 = Character.toString('\ue028');
        return switch (string) {
            case "SPEAKING" -> "<green>" + string2 + "</green>";
            case "DISABLED" -> "<red>" + string2 + "</red>";
            case "IDLE" -> "<gray>" + string2 + "</gray>";
            default -> "";
        };
    }

    private String ranking(Matcher matcher, OfflinePlayer offlinePlayer) {
        int n;
        ModeStats modeStats = this.plugin.modeStats();
        if (modeStats == null) {
            return "";
        }
        String string = matcher.group(1).toLowerCase(Locale.ROOT);
        String string2 = matcher.group(2).toLowerCase(Locale.ROOT);
        try {
            n = Integer.parseInt(matcher.group(3));
        }
        catch (NumberFormatException numberFormatException) {
            return "";
        }
        if (n < 1 || n > 10) {
            return "";
        }
        ModeStats.LeaderboardRow leaderboardRow = modeStats.leaderboardRow(string, n);
        if (leaderboardRow == null) {
            return string2.equals("value") ? "0" : "<dark_gray>\u2014</dark_gray>";
        }
        return switch (string2) {
            case "prefix" -> modeStats.rankingPrefix(leaderboardRow, offlinePlayer == null ? null : offlinePlayer.getUniqueId());
            case "name" -> modeStats.rankingName(leaderboardRow, offlinePlayer == null ? null : offlinePlayer.getUniqueId());
            case "value" -> leaderboardRow.value();
            default -> "";
        };
    }
}

