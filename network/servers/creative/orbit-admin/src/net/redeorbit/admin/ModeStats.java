package net.redeorbit.admin;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.Statistic;
import org.bukkit.plugin.java.JavaPlugin;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistent per-mode PvP results. Worlds assigned to the same mode share their result totals. */
final class ModeStats implements Listener, CommandExecutor, TabCompleter {
    record LeaderboardRow(UUID id, String name, String prefix, String value, String role) {}
    private record RankInfo(String prefix, String role) {}
    private record RankStyle(String label, String from, String to) {}
    private final JavaPlugin plugin;
    private final OrbitLobby lobby;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, RankInfo> rankCache = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Set<UUID> rankLoads = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final List<String> RANKS = List.of("dono", "gerente", "admin", "mod", "suporte", "parceiro", "oblivion", "quasar", "astral", "eclipse");

    ModeStats(JavaPlugin plugin, OrbitLobby lobby) {
        this.plugin = plugin;
        this.lobby = lobby;
        file = new File(plugin.getDataFolder(), "mode-stats.yml");
        data = YamlConfiguration.loadConfiguration(file);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        ConfigurationSection storedPlayers = data.getConfigurationSection("players");
        if (storedPlayers != null) for (String key : storedPlayers.getKeys(false)) try { loadRank(UUID.fromString(key)); } catch (IllegalArgumentException ignored) { }
        Bukkit.getOnlinePlayers().forEach(this::captureLegacy);
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { captureLegacy(event.getPlayer()); loadRank(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        String mode = lobby.gameMode(victim.getWorld());
        if (mode == null) return;
        add(victim.getUniqueId(), mode, "deaths");
        // Random Kits has custom recent-damage credit, including deaths after lava/fall.
        if (mode.equals("randomkits")) {
            data.set("players." + victim.getUniqueId() + ".modes.randomkits.current-streak", 0);
            save();
            return;
        }
        Player killer = victim.getKiller();
        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId())
                && lobby.gameMode(killer.getWorld()) != null
                && mode.equals(lobby.gameMode(killer.getWorld()))) add(killer.getUniqueId(), mode, "kills");
    }

    public void recordRandomKitsKill(UUID playerId) {
        if (playerId == null) return;
        String path = "players." + playerId + ".modes.randomkits";
        recordRandomKitsKill(playerId, data.getInt(path + ".current-streak", 0) + 1);
    }

    public void recordRandomKitsKill(UUID playerId, int currentStreak) {
        if (playerId == null) return;
        add(playerId, "randomkits", "kills");
        String path = "players." + playerId + ".modes.randomkits";
        int streak = Math.max(1, currentStreak);
        data.set(path + ".current-streak", streak);
        data.set(path + ".best-streak", Math.max(streak, data.getInt(path + ".best-streak", 0)));
        save();
    }

    List<LeaderboardRow> leaderboard(String kind, int limit) {
        ConfigurationSection players = data.getConfigurationSection("players");
        if (players == null) return List.of();
        List<LeaderboardRow> rows = new ArrayList<>();
        for (String key : players.getKeys(false)) {
            String path = "players." + key + ".modes.randomkits";
            long kills = data.getLong(path + ".kills", 0), deaths = data.getLong(path + ".deaths", 0);
            long value;
            String display;
            switch (kind) {
                case "kills" -> { value = kills; display = Long.toString(kills); }
                case "kd" -> {
                    if (kills == 0) continue;
                    // Zero deaths uses the conventional one-death floor: show kills as a finite K/D.
                    double ratio = kills / (double) Math.max(1, deaths);
                    value = Math.round(ratio * 100);
                    display = String.format(Locale.ROOT, "%.2f", ratio);
                }
                case "streak" -> { value = data.getLong(path + ".best-streak", 0); display = Long.toString(value); }
                default -> { return List.of(); }
            }
            if (value <= 0) continue;
            UUID id;
            try { id = UUID.fromString(key); } catch (IllegalArgumentException ignored) { continue; }
            String name = data.getString("players." + key + ".name", Bukkit.getOfflinePlayer(id).getName());
            if (name == null || name.isBlank()) name = id.toString().substring(0, 8);
            RankInfo rank = rank(id);
            rows.add(new LeaderboardRow(id, name, rank.prefix(), display, rank.role()));
        }
        rows.sort((a, b) -> {
            int compared = Long.compare(sortValue(b, kind), sortValue(a, kind));
            return compared != 0 ? compared : a.name().compareToIgnoreCase(b.name());
        });
        return rows.stream().limit(Math.max(1, limit)).toList();
    }

    LeaderboardRow leaderboardRow(String kind, int position) {
        if (position < 1) return null;
        List<LeaderboardRow> rows = leaderboard(kind, position);
        return rows.size() < position ? null : rows.get(position - 1);
    }

    List<LeaderboardRow> globalLeaderboard(String kind, int limit) {
        ConfigurationSection players = data.getConfigurationSection("players");
        if (players == null) return List.of();
        List<LeaderboardRow> rows = new ArrayList<>();
        for (String key : players.getKeys(false)) {
            UUID id;
            try { id = UUID.fromString(key); } catch (IllegalArgumentException ignored) { continue; }
            long value;
            String display;
            switch (kind.toLowerCase(Locale.ROOT)) {
                case "kills" -> { value = globalKills(id); display = Long.toString(value); }
                case "playtime" -> { value = globalPlaytimeTicks(id); display = formatPlaytime(value); }
                case "minigame_wins" -> { value = data.getLong("players." + key + ".global.minigame-wins", 0); display = Long.toString(value); }
                default -> { return List.of(); }
            }
            if (value <= 0) continue;
            String name = data.getString("players." + key + ".name", Bukkit.getOfflinePlayer(id).getName());
            if (name == null || name.isBlank()) name = id.toString().substring(0, 8);
            RankInfo rank = rank(id);
            rows.add(new LeaderboardRow(id, name, rank.prefix(), display, rank.role()));
        }
        rows.sort((a, b) -> {
            long compared = Long.compare(globalSortValue(b, kind), globalSortValue(a, kind));
            return compared != 0 ? (int) compared : a.name().compareToIgnoreCase(b.name());
        });
        return rows.stream().limit(Math.max(1, limit)).toList();
    }

    LeaderboardRow globalLeaderboardRow(String kind, int position) {
        if (position < 1) return null;
        List<LeaderboardRow> rows = globalLeaderboard(kind, position);
        return rows.size() < position ? null : rows.get(position - 1);
    }

    String globalSkin(LeaderboardRow row) { return row == null ? "" : row.name(); }

    public void recordMinigameVictory(UUID playerId) {
        if (playerId == null) return;
        String path = "players." + playerId + ".global.minigame-wins";
        data.set(path, data.getLong(path, 0) + 1);
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) data.set("players." + playerId + ".name", player.getName());
        save();
    }

    private long globalKills(UUID id) {
        String path = "players." + id + ".modes";
        long total = data.getLong("players." + id + ".legacy.kills", 0);
        ConfigurationSection modes = data.getConfigurationSection(path);
        if (modes != null) for (String mode : modes.getKeys(false)) total += data.getLong(path + "." + mode + ".kills", 0);
        return Math.max(0, total);
    }

    private long globalPlaytimeTicks(UUID id) {
        try { return Math.max(0, Bukkit.getOfflinePlayer(id).getStatistic(Statistic.PLAY_ONE_MINUTE)); }
        catch (IllegalArgumentException ignored) { return 0; }
    }

    private long globalSortValue(LeaderboardRow row, String kind) {
        return switch (kind.toLowerCase(Locale.ROOT)) {
            case "kills" -> globalKills(row.id());
            case "playtime" -> globalPlaytimeTicks(row.id());
            case "minigame_wins" -> data.getLong("players." + row.id() + ".global.minigame-wins", 0);
            default -> 0;
        };
    }

    private String formatPlaytime(long ticks) {
        long seconds = ticks / 20;
        long days = seconds / 86400; seconds %= 86400;
        long hours = seconds / 3600; seconds %= 3600;
        long minutes = seconds / 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("orbitadmin.stats.reset") && !sender.isOp()) {
            sender.sendMessage("§cVocê não tem permissão para alterar estatísticas."); return true;
        }
        if (args.length < 3 || !args[0].equalsIgnoreCase("reset")) {
            sender.sendMessage("§dUso: /rkstats reset <jogador> <abates|mortes|streak|todos>"); return true;
        }
        UUID id = findPlayer(args[1]);
        if (id == null) { sender.sendMessage("§cNão encontrei registro de Random Kits para esse jogador."); return true; }
        String stat = args[2].toLowerCase(Locale.ROOT);
        String path = "players." + id + ".modes.randomkits";
        switch (stat) {
            case "abate", "abates", "kill", "kills" -> data.set(path + ".kills", 0);
            case "morte", "mortes", "death", "deaths" -> data.set(path + ".deaths", 0);
            case "streak", "sequencia", "sequência", "killstreak" -> clearStreak(id, path);
            case "todos", "all" -> { data.set(path + ".kills", 0); data.set(path + ".deaths", 0); clearStreak(id, path); }
            default -> { sender.sendMessage("§cEscolha: abates, mortes, streak ou todos."); return true; }
        }
        save();
        sender.sendMessage("§aEstatística '" + stat + "' de " + data.getString("players." + id + ".name", args[1]) + " zerada no Random Kits.");
        return true;
    }

    private void clearStreak(UUID id, String path) {
        data.set(path + ".current-streak", 0); data.set(path + ".best-streak", 0);
        org.bukkit.plugin.Plugin randomKits = Bukkit.getPluginManager().getPlugin("RandomKits");
        if (randomKits != null) try { randomKits.getClass().getMethod("resetKillStreak", UUID.class).invoke(randomKits, id); }
        catch (ReflectiveOperationException ex) { plugin.getLogger().warning("Não consegui zerar sequência ativa no RandomKits: " + ex.getMessage()); }
    }

    private UUID findPlayer(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_]{3,16}")) return null;
        ConfigurationSection players = data.getConfigurationSection("players");
        if (players == null) return null;
        for (String key : players.getKeys(false)) {
            String stored = data.getString("players." + key + ".name", "");
            if (stored.equalsIgnoreCase(name)) try { return UUID.fromString(key); } catch (IllegalArgumentException ignored) { }
        }
        return null;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("orbitadmin.stats.reset") && !sender.isOp()) return List.of();
        if (args.length == 1) return List.of("reset").stream().filter(v -> v.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && data.getConfigurationSection("players") != null) {
            List<String> names = new ArrayList<>();
            for (String key : data.getConfigurationSection("players").getKeys(false)) {
                String name = data.getString("players." + key + ".name"); if (name != null) names.add(name);
            }
            return names.stream().distinct().filter(v -> v.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
        if (args.length == 3) return List.of("abates", "mortes", "streak", "todos").stream().filter(v -> v.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }

    private long sortValue(LeaderboardRow row, String kind) {
        String path = "players." + row.id() + ".modes.randomkits";
        return switch (kind) {
            case "kills" -> data.getLong(path + ".kills", 0);
            case "kd" -> {
                long kills = data.getLong(path + ".kills", 0), deaths = data.getLong(path + ".deaths", 0);
                yield Math.round(kills / (double) Math.max(1, deaths) * 100);
            }
            case "streak" -> data.getLong(path + ".best-streak", 0);
            default -> 0;
        };
    }

    private String rankPrefix(UUID id) {
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return "";
        try {
            Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            Object value = api.getMethod("setPlaceholders", org.bukkit.OfflinePlayer.class, String.class)
                    .invoke(null, Bukkit.getOfflinePlayer(id), "%luckperms_prefix%");
            return value == null || value.equals("%luckperms_prefix%") ? "" : value.toString();
        } catch (ReflectiveOperationException ignored) { return ""; }
    }

    private RankInfo rank(UUID id) {
        User user = luckPermsUser(id);
        if (user != null) {
            RankInfo info = rankInfo(user); rankCache.put(id, info); return info;
        }
        loadRank(id);
        return rankCache.getOrDefault(id, new RankInfo(rankPrefix(id), "default"));
    }

    private User luckPermsUser(UUID id) {
        if (!Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) return null;
        try { return LuckPermsProvider.get().getUserManager().getUser(id); }
        catch (IllegalStateException ignored) { return null; }
    }

    private void loadRank(UUID id) {
        if (!rankLoads.add(id) || !Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) return;
        try {
            LuckPerms api = LuckPermsProvider.get();
            User loaded = api.getUserManager().getUser(id);
            if (loaded != null) { rankCache.put(id, rankInfo(loaded)); rankLoads.remove(id); return; }
            api.getUserManager().loadUser(id).whenComplete((user, error) -> {
                rankLoads.remove(id);
                if (error == null && user != null) rankCache.put(id, rankInfo(user));
            });
        } catch (RuntimeException error) { rankLoads.remove(id); }
    }

    private RankInfo rankInfo(User user) {
        String role = user.getPrimaryGroup() == null ? "default" : user.getPrimaryGroup().toLowerCase(Locale.ROOT);
        if (!RANKS.contains(role)) {
            for (String candidate : RANKS) try {
                if (user.getCachedData().getPermissionData().checkPermission("orbit.nametag." + candidate).asBoolean()) { role = candidate; break; }
            } catch (RuntimeException ignored) { }
        }
        String prefix = user.getCachedData().getMetaData().getPrefix();
        return new RankInfo(prefix == null ? "" : prefix, role);
    }

    private static RankStyle style(String role) {
        return switch (role.toLowerCase(Locale.ROOT)) {
            case "dono" -> new RankStyle("DONO", "#A855F7", "#F0ABFC");
            case "gerente" -> new RankStyle("GERENTE", "#00B86B", "#79FFC3");
            case "admin" -> new RankStyle("ADMIN", "#FF4500", "#FFB347");
            case "mod" -> new RankStyle("MODERADOR", "#195BFF", "#73C5FF");
            case "suporte" -> new RankStyle("SUPORTE", "#FF168A", "#FF99D7");
            case "parceiro" -> new RankStyle("PARCEIRO", "#FFAAAA", "#CC2222");
            case "oblivion", "shine" -> new RankStyle("OBLIVION", "#AD7929", "#F5D17B");
            case "quasar", "overlord" -> new RankStyle("QUASAR", "#167F9F", "#81D8E8");
            case "astral", "pro" -> new RankStyle("ASTRAL", "#7043B8", "#BF91F0");
            case "eclipse", "vip" -> new RankStyle("ECLIPSE", "#B83B55", "#F28A9B");
            default -> new RankStyle("", "#D0D0D0", "#AAAAAA");
        };
    }

    String rankingPrefix(LeaderboardRow row, UUID viewer) {
        String prefix = row.prefix();
        if (prefix == null || prefix.isBlank()) prefix = "";
        if (prefix.isBlank()) {
            RankStyle style = style(row.role());
            return style.label().isBlank() ? "" : "<gradient:" + style.from() + ":" + style.to() + ">[" + style.label() + "]</gradient> ";
        }
        try {
            var component = prefix.indexOf('§') >= 0
                    ? net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(prefix)
                    : net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacyAmpersand().deserialize(prefix);
            return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().serialize(component);
        } catch (RuntimeException ignored) { return ""; }
    }

    String rankingName(LeaderboardRow row, UUID viewer) {
        RankStyle style = style(row.role());
        String name = "<gradient:" + style.from() + ":" + style.to() + ">" + row.name() + "</gradient>";
        return row.id().equals(viewer) ? "<light_purple>◆</light_purple> " + name : name;
    }

    int total(UUID playerId, String stat, World currentWorld) {
        if (playerId == null) return 0;
        String mode = lobby.gameMode(currentWorld);
        String path = "players." + playerId + ".modes";
        if (mode != null) return Math.max(0, data.getInt(path + "." + mode + "." + stat, 0));
        ConfigurationSection modes = data.getConfigurationSection(path);
        long sum = Math.max(0, data.getLong("players." + playerId + ".legacy." + stat, 0));
        if (modes == null) return (int)Math.min(Integer.MAX_VALUE, sum);
        for (String id : modes.getKeys(false)) sum += Math.max(0, data.getLong(path + "." + id + "." + stat, 0));
        return (int)Math.min(Integer.MAX_VALUE, sum);
    }

    private void captureLegacy(Player player) {
        String path = "players." + player.getUniqueId();
        if (data.getBoolean(path + ".legacy-initialized", false)) return;
        data.set(path + ".legacy.kills", player.getStatistic(Statistic.PLAYER_KILLS));
        data.set(path + ".legacy.deaths", player.getStatistic(Statistic.DEATHS));
        data.set(path + ".legacy-initialized", true);
        try { data.save(file); }
        catch (IOException ex) { plugin.getLogger().warning("Falha migrando estatísticas antigas: " + ex.getMessage()); }
    }

    private void add(UUID playerId, String mode, String stat) {
        String normalized = mode.toLowerCase(Locale.ROOT);
        String path = "players." + playerId + ".modes." + normalized + "." + stat;
        data.set(path, data.getLong(path, 0) + 1);
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) data.set("players." + playerId + ".name", player.getName());
        save();
    }

    private void save() {
        try { data.save(file); }
        catch (IOException ex) { plugin.getLogger().warning("Falha salvando estatísticas por modo: " + ex.getMessage()); }
    }
}
