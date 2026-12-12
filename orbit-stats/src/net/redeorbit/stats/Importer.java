package net.redeorbit.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Importa o histórico deste servidor, uma única vez: abates do OrbitAdmin ({@code mode-stats.yml}) e tempo jogado
 * das estatísticas do Minecraft ({@code <mundo>/stats/<uuid>.json}).
 */
final class Importer {
    private Importer() { }

    private record Old(String name, long kills, long playSeconds) { }

    static int run(OrbitStats plugin) throws IOException {
        Map<UUID, Old> found = new HashMap<>();

        File modeStats = new File(plugin.getDataFolder().getParentFile(), "OrbitAdmin/mode-stats.yml");
        if (modeStats.isFile()) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(modeStats);
            ConfigurationSection players = yaml.getConfigurationSection("players");
            if (players != null) for (String key : players.getKeys(false)) {
                UUID id = parse(key);
                if (id == null) continue;
                long kills = players.getLong(key + ".legacy.kills", 0);
                ConfigurationSection modes = players.getConfigurationSection(key + ".modes");
                if (modes != null) for (String mode : modes.getKeys(false)) kills += modes.getLong(mode + ".kills", 0);
                found.put(id, new Old(players.getString(key + ".name", null), Math.max(0, kills), 0));
            }
        }

        if (!Bukkit.getWorlds().isEmpty()) {
            World main = Bukkit.getWorlds().get(0);
            File[] files = new File(main.getWorldFolder(), "stats").listFiles((d, n) -> n.endsWith(".json"));
            if (files != null) for (File f : files) {
                UUID id = parse(f.getName().substring(0, f.getName().length() - 5));
                if (id == null) continue;
                long ticks = playTicks(f);
                if (ticks <= 0) continue;
                Old old = found.get(id);
                found.put(id, new Old(old == null ? null : old.name(), old == null ? 0 : old.kills(), ticks / 20));
            }
        }

        for (Map.Entry<UUID, Old> e : found.entrySet()) {
            Old o = e.getValue();
            String name = o.name();
            if (name == null || name.isBlank()) name = Bukkit.getOfflinePlayer(e.getKey()).getName();
            if (name == null || name.isBlank()) name = e.getKey().toString().substring(0, 8);
            plugin.addImported(e.getKey(), name, o.kills(), o.playSeconds());
        }
        return found.size();
    }

    /**
     * Importa, uma vez por servidor, os dados que faltavam para o perfil: mortes, tempo e abates da modalidade deste servidor
     * e a data do primeiro acesso. A gravação no banco é idempotente para a modalidade.
     */
    static int runProfile(OrbitStats plugin, Database database, String mode) throws IOException {
        Map<UUID, long[]> found = new HashMap<>(); // kills, deaths, playSeconds
        Map<UUID, String> names = new HashMap<>();

        File modeStats = new File(plugin.getDataFolder().getParentFile(), "OrbitAdmin/mode-stats.yml");
        if (modeStats.isFile()) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(modeStats);
            ConfigurationSection players = yaml.getConfigurationSection("players");
            if (players != null) for (String key : players.getKeys(false)) {
                UUID id = parse(key);
                if (id == null) continue;
                long kills = players.getLong(key + ".modes." + mode + ".kills", 0);
                long deaths = players.getLong(key + ".modes." + mode + ".deaths", 0);
                if (mode.equals("smp")) { kills += players.getLong(key + ".legacy.kills", 0); deaths += players.getLong(key + ".legacy.deaths", 0); }
                found.put(id, new long[] { Math.max(0, kills), Math.max(0, deaths), 0 });
                names.put(id, players.getString(key + ".name", null));
            }
        }

        if (!Bukkit.getWorlds().isEmpty()) {
            File[] files = new File(Bukkit.getWorlds().get(0).getWorldFolder(), "stats").listFiles((d, n) -> n.endsWith(".json"));
            if (files != null) for (File f : files) {
                UUID id = parse(f.getName().substring(0, f.getName().length() - 5));
                if (id == null) continue;
                long[] row = found.computeIfAbsent(id, k -> new long[3]);
                row[2] = Math.max(row[2], playTicks(f) / 20);
                row[1] = Math.max(row[1], customStat(f, "minecraft:deaths"));
            }
        }

        int count = 0;
        for (Map.Entry<UUID, long[]> e : found.entrySet()) {
            UUID id = e.getKey();
            String name = names.get(id);
            long first = 0;
            try {
                org.bukkit.OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
                if (name == null || name.isBlank()) name = offline.getName();
                first = offline.getFirstPlayed();
            } catch (RuntimeException ignored) { }
            if (name == null || name.isBlank()) name = id.toString().substring(0, 8);
            try { database.importMode(id, name, mode, e.getValue()[0], e.getValue()[1], e.getValue()[2], first); count++; }
            catch (java.sql.SQLException ex) { throw new IOException(ex.getMessage(), ex); }
        }
        return count;
    }

    private static long customStat(File file, String key) {
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject stats = root.has("stats") ? root.getAsJsonObject("stats") : root;
            JsonObject custom = stats.getAsJsonObject("minecraft:custom");
            return custom == null || !custom.has(key) ? 0 : custom.get(key).getAsLong();
        } catch (IOException | RuntimeException e) { return 0; }
    }

    private static UUID parse(String text) {
        try { return UUID.fromString(text); } catch (IllegalArgumentException e) { return null; }
    }

    private static long playTicks(File file) {
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject stats = root.has("stats") ? root.getAsJsonObject("stats") : root;
            JsonObject custom = stats.getAsJsonObject("minecraft:custom");
            if (custom == null) return 0;
            JsonElement value = custom.has("minecraft:play_time") ? custom.get("minecraft:play_time") : custom.get("minecraft:play_one_minute");
            return value == null ? 0 : value.getAsLong();
        } catch (IOException | RuntimeException e) { return 0; }
    }
}
