package net.redeorbit.bridge;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/** Estatísticas do The Bridge (vitórias, derrotas, Éteres ganhos e tempo de jogo), salvas em stats.yml. */
final class BridgeStats {
    static final List<String> KINDS = List.of("wins", "losses", "ethers", "playtime");

    /** Totais de um jogador. */
    record Totals(String name, long wins, long losses, long ethers, long playSeconds) {
        long value(String kind) {
            return switch (kind) {
                case "wins" -> wins;
                case "losses" -> losses;
                case "ethers" -> ethers;
                case "playtime" -> playSeconds;
                default -> 0;
            };
        }
    }

    /** Uma linha do ranking. */
    record Row(UUID id, String name, long value) { }

    private final File file;
    private final Logger logger;
    private final Map<UUID, Totals> data = new LinkedHashMap<>();

    BridgeStats(File folder, Logger logger) {
        this.file = new File(folder, "stats.yml");
        this.logger = logger;
        load();
    }

    private void load() {
        if (!file.isFile()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) return;
        for (String key : players.getKeys(false)) {
            UUID id;
            try { id = UUID.fromString(key); } catch (IllegalArgumentException ignored) { continue; }
            ConfigurationSection s = players.getConfigurationSection(key);
            if (s == null) continue;
            data.put(id, new Totals(s.getString("name", key.substring(0, 8)), s.getLong("wins"), s.getLong("losses"),
                    s.getLong("ethers"), s.getLong("play-seconds")));
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Totals> e : data.entrySet()) {
            String path = "players." + e.getKey();
            Totals t = e.getValue();
            yaml.set(path + ".name", t.name());
            yaml.set(path + ".wins", t.wins());
            yaml.set(path + ".losses", t.losses());
            yaml.set(path + ".ethers", t.ethers());
            yaml.set(path + ".play-seconds", t.playSeconds());
        }
        try { yaml.save(file); } catch (IOException e) { logger.warning("Não consegui salvar stats.yml: " + e.getMessage()); }
    }

    /** Soma uma partida. {@code ranked=false} (partida privada casual) conta só o tempo de jogo. */
    synchronized Totals record(UUID id, String name, boolean win, boolean ranked, long ethers, long seconds) {
        Totals old = data.getOrDefault(id, new Totals(name, 0, 0, 0, 0));
        Totals next = new Totals(name,
                old.wins() + (ranked && win ? 1 : 0),
                old.losses() + (ranked && !win ? 1 : 0),
                old.ethers() + (ranked ? Math.max(0, ethers) : 0),
                old.playSeconds() + Math.max(0, seconds));
        data.put(id, next);
        save();
        return next;
    }

    synchronized Totals of(UUID id) {
        return data.getOrDefault(id, new Totals("", 0, 0, 0, 0));
    }

    synchronized List<Row> top(String kind, int limit) {
        List<Row> rows = new ArrayList<>();
        for (Map.Entry<UUID, Totals> e : data.entrySet()) {
            long value = e.getValue().value(kind);
            if (value > 0) rows.add(new Row(e.getKey(), e.getValue().name(), value));
        }
        rows.sort((a, b) -> {
            int c = Long.compare(b.value(), a.value());
            return c != 0 ? c : a.name().compareToIgnoreCase(b.name());
        });
        return rows.size() > limit ? new ArrayList<>(rows.subList(0, limit)) : rows;
    }

    static String format(String kind, long value) {
        if (!kind.equals("playtime")) return Long.toString(value);
        return duration(value);
    }

    /** 3725 s vira "1h 2m"; abaixo de uma hora, "42m". */
    static String duration(long seconds) {
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }

    static boolean validKind(String kind) { return KINDS.contains(kind.toLowerCase(Locale.ROOT)); }
}
