/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.TextComponent
 *  net.kyori.adventure.text.minimessage.MiniMessage
 *  net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
 *  net.luckperms.api.LuckPerms
 *  net.luckperms.api.LuckPermsProvider
 *  net.luckperms.api.model.user.User
 *  org.bukkit.Bukkit
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.Statistic
 *  org.bukkit.World
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.entity.PlayerDeathEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 */
package net.redeorbit.admin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.redeorbit.admin.OrbitLobby;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

final class ModeStats
implements Listener,
CommandExecutor,
TabCompleter {
    private final JavaPlugin plugin;
    private final OrbitLobby lobby;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, RankInfo> rankCache = new ConcurrentHashMap<UUID, RankInfo>();
    private final Set<UUID> rankLoads = ConcurrentHashMap.newKeySet();
    private static final List<String> RANKS = List.of("dono", "admin", "mod", "suporte", "parceiro", "oblivion", "quasar", "astral", "eclipse");

    ModeStats(JavaPlugin javaPlugin, OrbitLobby orbitLobby) {
        this.plugin = javaPlugin;
        this.lobby = orbitLobby;
        this.file = new File(javaPlugin.getDataFolder(), "mode-stats.yml");
        this.data = YamlConfiguration.loadConfiguration((File)this.file);
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
        ConfigurationSection configurationSection = this.data.getConfigurationSection("players");
        if (configurationSection != null) {
            for (String string : configurationSection.getKeys(false)) {
                try {
                    this.loadRank(UUID.fromString(string));
                }
                catch (IllegalArgumentException illegalArgumentException) {}
            }
        }
        Bukkit.getOnlinePlayers().forEach(this::captureLegacy);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent playerJoinEvent) {
        this.captureLegacy(playerJoinEvent.getPlayer());
        this.loadRank(playerJoinEvent.getPlayer().getUniqueId());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void onDeath(PlayerDeathEvent playerDeathEvent) {
        Player player = playerDeathEvent.getEntity();
        String string = this.lobby.gameMode(player.getWorld());
        if (string == null) {
            return;
        }
        this.add(player.getUniqueId(), string, "deaths");
        if (string.equals("randomkits")) {
            this.data.set("players." + String.valueOf(player.getUniqueId()) + ".modes.randomkits.current-streak", (Object)0);
            this.save();
            return;
        }
        Player player2 = player.getKiller();
        if (player2 != null && !player2.getUniqueId().equals(player.getUniqueId()) && this.lobby.gameMode(player2.getWorld()) != null && string.equals(this.lobby.gameMode(player2.getWorld()))) {
            this.add(player2.getUniqueId(), string, "kills");
        }
    }

    public void recordRandomKitsKill(UUID uUID) {
        if (uUID == null) {
            return;
        }
        String string = "players." + String.valueOf(uUID) + ".modes.randomkits";
        this.recordRandomKitsKill(uUID, this.data.getInt(string + ".current-streak", 0) + 1);
    }

    public void recordRandomKitsKill(UUID uUID, int n) {
        if (uUID == null) {
            return;
        }
        this.add(uUID, "randomkits", "kills");
        String string = "players." + String.valueOf(uUID) + ".modes.randomkits";
        int n2 = Math.max(1, n);
        this.data.set(string + ".current-streak", (Object)n2);
        this.data.set(string + ".best-streak", (Object)Math.max(n2, this.data.getInt(string + ".best-streak", 0)));
        this.save();
    }

    List<LeaderboardRow> leaderboard(String string, int n) {
        ConfigurationSection configurationSection = this.data.getConfigurationSection("players");
        if (configurationSection == null) {
            return List.of();
        }
        ArrayList<LeaderboardRow> arrayList = new ArrayList<LeaderboardRow>();
        block12: for (String string2 : configurationSection.getKeys(false)) {
            Object object;
            String string3;
            long l;
            String string4 = "players." + string2 + ".modes.randomkits";
            long l2 = this.data.getLong(string4 + ".kills", 0L);
            long l3 = this.data.getLong(string4 + ".deaths", 0L);
            switch (string) {
                case "kills": {
                    l = l2;
                    string3 = Long.toString(l2);
                    break;
                }
                case "kd": {
                    if (l2 == 0L) continue block12;
                    double d = (double)l2 / (double)Math.max(1L, l3);
                    l = Math.round(d * 100.0);
                    string3 = String.format(Locale.ROOT, "%.2f", d);
                    break;
                }
                case "streak": {
                    l = this.data.getLong(string4 + ".best-streak", 0L);
                    string3 = Long.toString(l);
                    break;
                }
                default: {
                    return List.of();
                }
            }
            if (l <= 0L) continue;
            try {
                object = UUID.fromString(string2);
            }
            catch (IllegalArgumentException illegalArgumentException) {
                continue;
            }
            String string5 = this.data.getString("players." + string2 + ".name", Bukkit.getOfflinePlayer((UUID)object).getName());
            if (string5 == null || string5.isBlank()) {
                string5 = ((UUID)object).toString().substring(0, 8);
            }
            RankInfo rankInfo = this.rank((UUID)object);
            arrayList.add(new LeaderboardRow((UUID)object, string5, rankInfo.prefix(), string3, rankInfo.role()));
        }
        arrayList.sort((leaderboardRow, leaderboardRow2) -> {
            int n = Long.compare(this.sortValue((LeaderboardRow)leaderboardRow2, string), this.sortValue((LeaderboardRow)leaderboardRow, string));
            return n != 0 ? n : leaderboardRow.name().compareToIgnoreCase(leaderboardRow2.name());
        });
        return arrayList.stream().limit(Math.max(1, n)).toList();
    }

    LeaderboardRow leaderboardRow(String string, int n) {
        if (n < 1) {
            return null;
        }
        List<LeaderboardRow> list = this.leaderboard(string, n);
        return list.size() < n ? null : list.get(n - 1);
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (!commandSender.hasPermission("orbitadmin.stats.reset") && !commandSender.isOp()) {
            commandSender.sendMessage("\u00a7cVoc\u00ea n\u00e3o tem permiss\u00e3o para alterar estat\u00edsticas.");
            return true;
        }
        if (stringArray.length < 3 || !stringArray[0].equalsIgnoreCase("reset")) {
            commandSender.sendMessage("\u00a7dUso: /rkstats reset <jogador> <abates|mortes|streak|todos>");
            return true;
        }
        UUID uUID = this.findPlayer(stringArray[1]);
        if (uUID == null) {
            commandSender.sendMessage("\u00a7cN\u00e3o encontrei registro de Random Kits para esse jogador.");
            return true;
        }
        String string2 = stringArray[2].toLowerCase(Locale.ROOT);
        String string3 = "players." + String.valueOf(uUID) + ".modes.randomkits";
        switch (string2) {
            case "abate": 
            case "abates": 
            case "kill": 
            case "kills": {
                this.data.set(string3 + ".kills", (Object)0);
                break;
            }
            case "morte": 
            case "mortes": 
            case "death": 
            case "deaths": {
                this.data.set(string3 + ".deaths", (Object)0);
                break;
            }
            case "streak": 
            case "sequencia": 
            case "sequ\u00eancia": 
            case "killstreak": {
                this.clearStreak(uUID, string3);
                break;
            }
            case "todos": 
            case "all": {
                this.data.set(string3 + ".kills", (Object)0);
                this.data.set(string3 + ".deaths", (Object)0);
                this.clearStreak(uUID, string3);
                break;
            }
            default: {
                commandSender.sendMessage("\u00a7cEscolha: abates, mortes, streak ou todos.");
                return true;
            }
        }
        this.save();
        commandSender.sendMessage("\u00a7aEstat\u00edstica '" + string2 + "' de " + this.data.getString("players." + String.valueOf(uUID) + ".name", stringArray[1]) + " zerada no Random Kits.");
        return true;
    }

    private void clearStreak(UUID uUID, String string) {
        this.data.set(string + ".current-streak", (Object)0);
        this.data.set(string + ".best-streak", (Object)0);
        Plugin plugin = Bukkit.getPluginManager().getPlugin("RandomKits");
        if (plugin != null) {
            try {
                plugin.getClass().getMethod("resetKillStreak", UUID.class).invoke((Object)plugin, uUID);
            }
            catch (ReflectiveOperationException reflectiveOperationException) {
                this.plugin.getLogger().warning("N\u00e3o consegui zerar sequ\u00eancia ativa no RandomKits: " + reflectiveOperationException.getMessage());
            }
        }
    }

    private UUID findPlayer(String string) {
        if (string == null || !string.matches("[A-Za-z0-9_]{3,16}")) {
            return null;
        }
        ConfigurationSection configurationSection = this.data.getConfigurationSection("players");
        if (configurationSection == null) {
            return null;
        }
        for (String string2 : configurationSection.getKeys(false)) {
            String string3 = this.data.getString("players." + string2 + ".name", "");
            if (!string3.equalsIgnoreCase(string)) continue;
            try {
                return UUID.fromString(string2);
            }
            catch (IllegalArgumentException illegalArgumentException) {
            }
        }
        return null;
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string2, String[] stringArray) {
        if (!commandSender.hasPermission("orbitadmin.stats.reset") && !commandSender.isOp()) {
            return List.of();
        }
        if (stringArray.length == 1) {
            return List.of("reset").stream().filter(string -> string.startsWith(stringArray[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (stringArray.length == 2 && this.data.getConfigurationSection("players") != null) {
            ArrayList<String> arrayList = new ArrayList<String>();
            for (String string3 : this.data.getConfigurationSection("players").getKeys(false)) {
                String string4 = this.data.getString("players." + string3 + ".name");
                if (string4 == null) continue;
                arrayList.add(string4);
            }
            return arrayList.stream().distinct().filter(string -> string.toLowerCase(Locale.ROOT).startsWith(stringArray[1].toLowerCase(Locale.ROOT))).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
        if (stringArray.length == 3) {
            return List.of("abates", "mortes", "streak", "todos").stream().filter(string -> string.startsWith(stringArray[2].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }

    private long sortValue(LeaderboardRow leaderboardRow, String string) {
        String string2 = "players." + String.valueOf(leaderboardRow.id()) + ".modes.randomkits";
        return switch (string) {
            case "kills" -> this.data.getLong(string2 + ".kills", 0L);
            case "kd" -> {
                long var6_6 = this.data.getLong(string2 + ".kills", 0L);
                long var8_7 = this.data.getLong(string2 + ".deaths", 0L);
                yield Math.round((double)var6_6 / (double)Math.max(1L, var8_7) * 100.0);
            }
            case "streak" -> this.data.getLong(string2 + ".best-streak", 0L);
            default -> 0L;
        };
    }

    private String rankPrefix(UUID uUID) {
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return "";
        }
        try {
            Class<?> clazz = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            Object object = clazz.getMethod("setPlaceholders", OfflinePlayer.class, String.class).invoke(null, Bukkit.getOfflinePlayer((UUID)uUID), "%luckperms_prefix%");
            return object == null || object.equals("%luckperms_prefix%") ? "" : object.toString();
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            return "";
        }
    }

    private RankInfo rank(UUID uUID) {
        User user = this.luckPermsUser(uUID);
        if (user != null) {
            RankInfo rankInfo = this.rankInfo(user);
            this.rankCache.put(uUID, rankInfo);
            return rankInfo;
        }
        this.loadRank(uUID);
        return this.rankCache.getOrDefault(uUID, new RankInfo(this.rankPrefix(uUID), "default"));
    }

    private User luckPermsUser(UUID uUID) {
        if (!Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            return null;
        }
        try {
            return LuckPermsProvider.get().getUserManager().getUser(uUID);
        }
        catch (IllegalStateException illegalStateException) {
            return null;
        }
    }

    private void loadRank(UUID uUID) {
        if (!this.rankLoads.add(uUID) || !Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            return;
        }
        try {
            LuckPerms luckPerms = LuckPermsProvider.get();
            User user2 = luckPerms.getUserManager().getUser(uUID);
            if (user2 != null) {
                this.rankCache.put(uUID, this.rankInfo(user2));
                this.rankLoads.remove(uUID);
                return;
            }
            luckPerms.getUserManager().loadUser(uUID).whenComplete((user, throwable) -> {
                this.rankLoads.remove(uUID);
                if (throwable == null && user != null) {
                    this.rankCache.put(uUID, this.rankInfo((User)user));
                }
            });
        }
        catch (RuntimeException runtimeException) {
            this.rankLoads.remove(uUID);
        }
    }

    private RankInfo rankInfo(User user) {
        Object object;
        String string;
        String string2 = string = user.getPrimaryGroup() == null ? "default" : user.getPrimaryGroup().toLowerCase(Locale.ROOT);
        if (!RANKS.contains(string)) {
            object = RANKS.iterator();
            while (object.hasNext()) {
                String string3 = (String)object.next();
                try {
                    if (!user.getCachedData().getPermissionData().checkPermission("orbit.nametag." + string3).asBoolean()) continue;
                    string = string3;
                    break;
                }
                catch (RuntimeException runtimeException) {
                }
            }
        }
        return new RankInfo((String)((object = user.getCachedData().getMetaData().getPrefix()) == null ? "" : object), string);
    }

    private static RankStyle style(String string) {
        return switch (string.toLowerCase(Locale.ROOT)) {
            case "dono" -> new RankStyle("DONO", "#E066FF", "#6B00B5");
            case "admin" -> new RankStyle("ADMIN", "#FF6666", "#AA0000");
            case "mod" -> new RankStyle("MOD", "#AAFFFF", "#00AAAA");
            case "suporte" -> new RankStyle("SUPORTE", "#FFFFAA", "#D4A900");
            case "parceiro" -> new RankStyle("PARCEIRO", "#FFAAAA", "#CC2222");
            case "oblivion", "shine" -> new RankStyle("OBLIVION", "#FFBF00", "#805F00");
            case "quasar", "overlord" -> new RankStyle("QUASAR", "#00D5FF", "#005368");
            case "astral", "pro" -> new RankStyle("ASTRAL", "#B44AFF", "#562080");
            case "eclipse", "vip" -> new RankStyle("ECLIPSE", "#FF304F", "#791327");
            default -> new RankStyle("", "#D0D0D0", "#AAAAAA");
        };
    }

    String rankingPrefix(LeaderboardRow leaderboardRow, UUID uUID) {
        String string = leaderboardRow.prefix();
        if (string == null || string.isBlank()) {
            string = "";
        }
        if (string.isBlank()) {
            RankStyle rankStyle = ModeStats.style(leaderboardRow.role());
            return rankStyle.label().isBlank() ? "" : "<gradient:" + rankStyle.from() + ":" + rankStyle.to() + ">[" + rankStyle.label() + "]</gradient> ";
        }
        try {
            TextComponent textComponent = string.indexOf(167) >= 0 ? LegacyComponentSerializer.legacySection().deserialize(string) : LegacyComponentSerializer.legacyAmpersand().deserialize(string);
            return (String)MiniMessage.miniMessage().serialize((Component)textComponent);
        }
        catch (RuntimeException runtimeException) {
            return "";
        }
    }

    String rankingName(LeaderboardRow leaderboardRow, UUID uUID) {
        RankStyle rankStyle = ModeStats.style(leaderboardRow.role());
        String string = "<gradient:" + rankStyle.from() + ":" + rankStyle.to() + ">" + leaderboardRow.name() + "</gradient>";
        return leaderboardRow.id().equals(uUID) ? "<light_purple>\u25c6</light_purple> " + string : string;
    }

    int total(UUID uUID, String string, World world) {
        if (uUID == null) {
            return 0;
        }
        String string2 = this.lobby.gameMode(world);
        String string3 = "players." + String.valueOf(uUID) + ".modes";
        if (string2 != null) {
            return Math.max(0, this.data.getInt(string3 + "." + string2 + "." + string, 0));
        }
        ConfigurationSection configurationSection = this.data.getConfigurationSection(string3);
        long l = Math.max(0L, this.data.getLong("players." + String.valueOf(uUID) + ".legacy." + string, 0L));
        if (configurationSection == null) {
            return (int)Math.min(Integer.MAX_VALUE, l);
        }
        for (String string4 : configurationSection.getKeys(false)) {
            l += Math.max(0L, this.data.getLong(string3 + "." + string4 + "." + string, 0L));
        }
        return (int)Math.min(Integer.MAX_VALUE, l);
    }

    private void captureLegacy(Player player) {
        String string = "players." + String.valueOf(player.getUniqueId());
        if (this.data.getBoolean(string + ".legacy-initialized", false)) {
            return;
        }
        this.data.set(string + ".legacy.kills", (Object)player.getStatistic(Statistic.PLAYER_KILLS));
        this.data.set(string + ".legacy.deaths", (Object)player.getStatistic(Statistic.DEATHS));
        this.data.set(string + ".legacy-initialized", (Object)true);
        try {
            this.data.save(this.file);
        }
        catch (IOException iOException) {
            this.plugin.getLogger().warning("Falha migrando estat\u00edsticas antigas: " + iOException.getMessage());
        }
    }

    private void add(UUID uUID, String string, String string2) {
        String string3 = string.toLowerCase(Locale.ROOT);
        String string4 = "players." + String.valueOf(uUID) + ".modes." + string3 + "." + string2;
        this.data.set(string4, (Object)(this.data.getLong(string4, 0L) + 1L));
        Player player = Bukkit.getPlayer((UUID)uUID);
        if (player != null) {
            this.data.set("players." + String.valueOf(uUID) + ".name", (Object)player.getName());
        }
        this.save();
    }

    private void save() {
        try {
            this.data.save(this.file);
        }
        catch (IOException iOException) {
            this.plugin.getLogger().warning("Falha salvando estat\u00edsticas por modo: " + iOException.getMessage());
        }
    }

    private record RankInfo(String prefix, String role) {
    }

    record LeaderboardRow(UUID id, String name, String prefix, String value, String role) {
    }

    private record RankStyle(String label, String from, String to) {
    }
}

