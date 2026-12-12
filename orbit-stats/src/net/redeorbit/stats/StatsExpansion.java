package net.redeorbit.stats;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;

import java.util.Locale;

/** %orbitstats_top_<kills|playtime|wins>_<name|value|label>_<1..10>% */
final class StatsExpansion extends PlaceholderExpansion {
    private final OrbitStats plugin;

    StatsExpansion(OrbitStats plugin) { this.plugin = plugin; }

    @Override public String getIdentifier() { return "orbitstats"; }
    @Override public String getAuthor() { return "RedeOrbit"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        String[] part = params.toLowerCase(Locale.ROOT).split("_");
        if (part.length != 4 || !part[0].equals("top") || !OrbitStats.KINDS.contains(part[1])) return null;
        int position;
        try { position = Integer.parseInt(part[3]); } catch (NumberFormatException e) { return null; }
        Database.Row row = plugin.row(part[1], position);
        return switch (part[2]) {
            case "name" -> row == null ? "Sem posição" : row.name();
            case "value" -> row == null ? "" : Fmt.value(part[1], row.value());
            case "label" -> Fmt.label(part[1], position, row);
            default -> null;
        };
    }
}
