package net.redeorbit.admin;

import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.scoreboard.NameTagVisibility;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.map.MinecraftFont;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Native scoreboard-team nametags. No display entities are teleported above players. */
final class FloatingNameplates implements Listener, VoicechatPlugin {
    private static final long SPEAKING_WINDOW_MS = 850;
    private final OrbitAdmin plugin;
    private final YamlConfiguration rankConfig;
    private final Scoreboard scoreboard;
    private final Map<String, Team> teams = new HashMap<>();
    private final Map<UUID, String> assignedTeams = new HashMap<>();
    private final Map<UUID, String> nametagContexts = new HashMap<>();
    private final Map<UUID, Long> lastMicrophonePacket = new ConcurrentHashMap<>();
    private final Map<UUID, VoiceState> shownVoice = new HashMap<>();
    private LuckPerms luckPerms;
    private volatile VoicechatServerApi voicechat;
    private BukkitTask updater;

    private record Rank(String id, String name, TextColor color, String glyph, int order) {}
    private enum VoiceState { ABSENT, IDLE, SPEAKING, DISABLED }

    FloatingNameplates(OrbitAdmin plugin) {
        this.plugin = plugin;
        rankConfig = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "promocoes.yml"));
        scoreboard = Objects.requireNonNull(Bukkit.getScoreboardManager()).getMainScoreboard();
        // Remove teams from Orbit's previous native nametag renderer. UnlimitedNameTags
        // now owns the visual tag; OrbitAdmin only publishes Simple Voice Chat state.
        for (Team existing : List.copyOf(scoreboard.getTeams())) {
            if (existing.getName().startsWith("orb") || existing.getName().equals("orbit_namehide")) {
                existing.unregister();
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        try { luckPerms = LuckPermsProvider.get(); } catch (IllegalStateException ignored) {}
        BukkitVoicechatService service = Bukkit.getServicesManager().load(BukkitVoicechatService.class);
        if (service != null) service.registerPlugin(this);
        Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::restoreNativeTag));
        updater = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 1L, 2L);
    }

    @Override public String getPluginId() { return "redeorbit_nameplates"; }
    @Override public void initialize(VoicechatApi api) { if (api instanceof VoicechatServerApi serverApi) voicechat = serverApi; }
    @Override public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, event -> {
            var connection = event.getSenderConnection();
            if (connection != null && connection.getPlayer() != null) lastMicrophonePacket.put(connection.getPlayer().getUuid(), System.currentTimeMillis());
        });
    }

    @EventHandler public void join(PlayerJoinEvent event) { Bukkit.getScheduler().runTask(plugin, () -> { restoreNativeTag(event.getPlayer()); updateAll(); }); }
    @EventHandler public void quit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        String old = assignedTeams.remove(player.getUniqueId());
        if (old != null) { Team team = scoreboard.getTeam(old); if (team != null) team.removeEntry(player.getName()); }
        nametagContexts.remove(player.getUniqueId());
        shownVoice.remove(player.getUniqueId());
        lastMicrophonePacket.remove(player.getUniqueId());
        player.removeMetadata("orbit_voice_state", plugin);
    }

    private void updateAll() {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        Map<UUID, Rank> ranks = new HashMap<>();
        TreeSet<Integer> orders = new TreeSet<>(Comparator.reverseOrder());
        for (Player player : online) {
            Rank rank = rank(player);
            ranks.put(player.getUniqueId(), rank);
            orders.add(rank.order());
        }
        Map<Integer, Integer> groupOrder = new HashMap<>();
        int groupIndex = 0;
        for (int order : orders) groupOrder.put(order, groupIndex++);
        online.sort(Comparator
                .comparingInt((Player player) -> ranks.get(player.getUniqueId()).order()).reversed()
                .thenComparing(Player::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Player::getName));
        Map<Integer, Integer> playerIndex = new HashMap<>();
        for (Player player : online) {
            Rank rank = ranks.get(player.getUniqueId());
            int index = playerIndex.merge(rank.order(), 1, Integer::sum) - 1;
            String teamName = String.format(Locale.ROOT, "orb%03d%05d", groupOrder.get(rank.order()), index);
            update(player, teamName, rank);
        }
    }

    private void update(Player player, String teamName, Rank rank) {
        if (!player.isOnline() || !player.isValid()) return;
        VoiceState voice = voiceState(player);
        publishVoiceState(player, voice);
        refreshUnlimitedNametag(player, rank);
        String oldTeamName = assignedTeams.put(player.getUniqueId(), teamName);
        if (!teamName.equals(oldTeamName)) {
            if (oldTeamName != null) {
                Team oldTeam = scoreboard.getTeam(oldTeamName);
                if (oldTeam != null) oldTeam.removeEntry(player.getName());
            }
            Team newTeam = team(teamName, player.getName(), rank);
            if (!newTeam.hasEntry(player.getName())) newTeam.addEntry(player.getName());
        } else team(teamName, player.getName(), rank);
    }

    /** Refreshes UNT after LuckPerms rank changes and world-context changes. */
    private void refreshUnlimitedNametag(Player player, Rank rank) {
        if (!Bukkit.getPluginManager().isPluginEnabled("UnlimitedNameTags")) return;
        StringBuilder context = new StringBuilder(player.getWorld().getName()).append('|').append(rank.id());
        for (String role : List.of("dono", "gerente", "admin", "mod", "suporte", "parceiro", "oblivion", "hypernova", "blazar", "quasar", "astral", "eclipse")) {
            context.append('|').append(player.hasPermission("orbit.nametag." + role) ? '1' : '0');
        }
        String next = context.toString();
        String previous = nametagContexts.put(player.getUniqueId(), next);
        if (previous == null || previous.equals(next)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && Bukkit.getPluginManager().isPluginEnabled("UnlimitedNameTags")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "unt refresh " + player.getName());
            }
        }, 3L);
    }

    private void publishVoiceState(Player player, VoiceState state) {
        if (state == VoiceState.ABSENT) {
            player.removeMetadata("orbit_voice_state", plugin);
            return;
        }
        boolean unchanged = player.getMetadata("orbit_voice_state").stream()
                .anyMatch(value -> value.getOwningPlugin() == plugin && value.asString().equals(state.name()));
        if (!unchanged) player.setMetadata("orbit_voice_state", new org.bukkit.metadata.FixedMetadataValue(plugin, state.name()));
    }

    private Team team(String key, String playerName, Rank rank) {
        Team team = teams.computeIfAbsent(key, name -> {
            Team created = scoreboard.getTeam(name);
            if (created == null) created = scoreboard.registerNewTeam(name);
            // BetterNametags draws rank and voice above the player. Keep native team
            // prefix empty; use team color only for the vanilla nickname below it.
            created.prefix(Component.empty());
            created.setNameTagVisibility(NameTagVisibility.ALWAYS);
            created.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.ALWAYS);
            return created;
        });
        team.setColor(nearestLegacyColor(rank.color()));
        return team;
    }

    private Component negativeSpace(int pixels) {
        Component result = Component.empty();
        int[] values = {1, 2, 4, 8, 16, 32, 64, 128};
        for (int i = values.length - 1; i >= 0; i--) {
            if (pixels >= values[i]) {
                result = result.append(Component.text(Character.toString((char) (0xE030 + i))));
                pixels -= values[i];
            }
        }
        return result;
    }

    private char nametagGlyph(String rankId) {
        return switch (rankId) {
            case "dono" -> (char) 0xE020; case "admin" -> (char) 0xE021;
            case "gerente" -> (char) 0xE02B; case "suporte" -> (char) 0xE022; case "parceiro" -> (char) 0xE023;
            case "oblivion", "shine" -> (char) 0xE024; case "quasar", "overlord" -> (char) 0xE025;
            case "astral", "pro" -> (char) 0xE026; case "eclipse", "vip" -> (char) 0xE027;
            default -> 0;
        };
    }

    private VoiceState voiceState(Player player) {
        VoicechatServerApi api = voicechat;
        if (api == null) return VoiceState.ABSENT;
        try {
            var connection = api.getConnectionOf(player.getUniqueId());
            if (connection == null || !connection.isInstalled() || !connection.isConnected()) return VoiceState.ABSENT;
            if (connection.isDisabled() || plugin.voicechatDisabledFor(player)) return VoiceState.DISABLED;
            return System.currentTimeMillis() - lastMicrophonePacket.getOrDefault(player.getUniqueId(), 0L) <= SPEAKING_WINDOW_MS ? VoiceState.SPEAKING : VoiceState.IDLE;
        } catch (RuntimeException ignored) { return VoiceState.ABSENT; }
    }

    private NamedTextColor voiceColor(VoiceState state) {
        return switch (state) { case SPEAKING -> NamedTextColor.GREEN; case DISABLED -> NamedTextColor.RED; default -> NamedTextColor.GRAY; };
    }

    private Rank rank(Player player) {
        String id = "default";
        if (luckPerms != null) {
            User user = luckPerms.getUserManager().getUser(player.getUniqueId());
            if (user != null) id = user.getPrimaryGroup().toLowerCase(Locale.ROOT);
        }
        var section = rankConfig.getConfigurationSection("ranks." + id);
        if (section == null) return new Rank(id, id.equals("default") ? "" : id, NamedTextColor.WHITE, "", id.equals("default") ? Integer.MIN_VALUE : 0);
        String name = section.getString("nametag", section.getString("name", id));
        String glyph = decodeGlyph(section.getString("glyph", ""));
        TextColor color;
        try { color = TextColor.fromHexString(section.getString("color", "#FFFFFF")); } catch (IllegalArgumentException ex) { color = NamedTextColor.GRAY; }
        return new Rank(id, name, color == null ? NamedTextColor.WHITE : color, glyph, section.getInt("order", id.equals("default") ? Integer.MIN_VALUE : 0));
    }

    private String decodeGlyph(String value) {
        if (value != null && value.length() == 6 && value.charAt(0) == '\\' && value.charAt(1) == 'u') {
            try { return Character.toString((char) Integer.parseInt(value.substring(2), 16)); } catch (NumberFormatException ignored) {}
        }
        return value == null ? "" : value;
    }

    private ChatColor nearestLegacyColor(TextColor color) {
        ChatColor best = ChatColor.WHITE;
        long bestDistance = Long.MAX_VALUE;
        Map<ChatColor, int[]> legacy = Map.ofEntries(
                Map.entry(ChatColor.BLACK, new int[]{0, 0, 0}), Map.entry(ChatColor.DARK_BLUE, new int[]{0, 0, 170}),
                Map.entry(ChatColor.DARK_GREEN, new int[]{0, 170, 0}), Map.entry(ChatColor.DARK_AQUA, new int[]{0, 170, 170}),
                Map.entry(ChatColor.DARK_RED, new int[]{170, 0, 0}), Map.entry(ChatColor.DARK_PURPLE, new int[]{170, 0, 170}),
                Map.entry(ChatColor.GOLD, new int[]{255, 170, 0}), Map.entry(ChatColor.GRAY, new int[]{170, 170, 170}),
                Map.entry(ChatColor.DARK_GRAY, new int[]{85, 85, 85}), Map.entry(ChatColor.BLUE, new int[]{85, 85, 255}),
                Map.entry(ChatColor.GREEN, new int[]{85, 255, 85}), Map.entry(ChatColor.AQUA, new int[]{85, 255, 255}),
                Map.entry(ChatColor.RED, new int[]{255, 85, 85}), Map.entry(ChatColor.LIGHT_PURPLE, new int[]{255, 85, 255}),
                Map.entry(ChatColor.YELLOW, new int[]{255, 255, 85}), Map.entry(ChatColor.WHITE, new int[]{255, 255, 255}));
        for (var entry : legacy.entrySet()) {
            int[] rgb = entry.getValue();
            long dr = rgb[0] - color.red(), dg = rgb[1] - color.green(), db = rgb[2] - color.blue();
            long distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) { bestDistance = distance; best = entry.getKey(); }
        }
        return best;
    }

    private void restoreNativeTag(Player player) {
        // Visibility is controlled by the scoreboard team above to avoid a duplicate vanilla nametag.
    }

    void close() {
        if (updater != null) updater.cancel();
        for (Player player : Bukkit.getOnlinePlayers()) {
            String old = assignedTeams.remove(player.getUniqueId());
            if (old != null) { Team team = scoreboard.getTeam(old); if (team != null) team.removeEntry(player.getName()); }
            restoreNativeTag(player);
            player.removeMetadata("orbit_voice_state", plugin);
        }
        shownVoice.clear();
    }
}
