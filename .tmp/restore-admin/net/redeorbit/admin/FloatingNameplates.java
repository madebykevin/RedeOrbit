/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  de.maxhenkel.voicechat.api.BukkitVoicechatService
 *  de.maxhenkel.voicechat.api.VoicechatApi
 *  de.maxhenkel.voicechat.api.VoicechatConnection
 *  de.maxhenkel.voicechat.api.VoicechatPlugin
 *  de.maxhenkel.voicechat.api.VoicechatServerApi
 *  de.maxhenkel.voicechat.api.events.EventRegistration
 *  de.maxhenkel.voicechat.api.events.MicrophonePacketEvent
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.TextComponent
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  net.luckperms.api.LuckPerms
 *  net.luckperms.api.LuckPermsProvider
 *  org.bukkit.Bukkit
 *  org.bukkit.ChatColor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.metadata.FixedMetadataValue
 *  org.bukkit.metadata.MetadataValue
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.scheduler.BukkitTask
 *  org.bukkit.scoreboard.NameTagVisibility
 *  org.bukkit.scoreboard.Scoreboard
 *  org.bukkit.scoreboard.Team
 *  org.bukkit.scoreboard.Team$Option
 *  org.bukkit.scoreboard.Team$OptionStatus
 */
package net.redeorbit.admin;

import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.redeorbit.admin.OrbitAdmin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.NameTagVisibility;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

final class FloatingNameplates
implements Listener,
VoicechatPlugin {
    private static final long SPEAKING_WINDOW_MS = 850L;
    private final OrbitAdmin plugin;
    private final YamlConfiguration rankConfig;
    private final Scoreboard scoreboard;
    private final Map<String, Team> teams = new HashMap<String, Team>();
    private final Map<UUID, String> assignedTeams = new HashMap<UUID, String>();
    private final Map<UUID, String> nametagContexts = new HashMap<UUID, String>();
    private final Map<UUID, Long> lastMicrophonePacket = new ConcurrentHashMap<UUID, Long>();
    private final Map<UUID, VoiceState> shownVoice = new HashMap<UUID, VoiceState>();
    private LuckPerms luckPerms;
    private volatile VoicechatServerApi voicechat;
    private BukkitTask updater;

    FloatingNameplates(OrbitAdmin orbitAdmin) {
        this.plugin = orbitAdmin;
        this.rankConfig = YamlConfiguration.loadConfiguration((File)new File(orbitAdmin.getDataFolder(), "promocoes.yml"));
        this.scoreboard = Objects.requireNonNull(Bukkit.getScoreboardManager()).getMainScoreboard();
        for (Team team : List.copyOf(this.scoreboard.getTeams())) {
            if (!team.getName().startsWith("orb") && !team.getName().equals("orbit_namehide")) continue;
            team.unregister();
        }
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)orbitAdmin);
        try {
            this.luckPerms = LuckPermsProvider.get();
        }
        catch (IllegalStateException illegalStateException) {
            // empty catch block
        }
        BukkitVoicechatService bukkitVoicechatService = (BukkitVoicechatService)Bukkit.getServicesManager().load(BukkitVoicechatService.class);
        if (bukkitVoicechatService != null) {
            bukkitVoicechatService.registerPlugin((VoicechatPlugin)this);
        }
        Bukkit.getScheduler().runTask((Plugin)orbitAdmin, () -> Bukkit.getOnlinePlayers().forEach(this::restoreNativeTag));
        this.updater = Bukkit.getScheduler().runTaskTimer((Plugin)orbitAdmin, this::updateAll, 1L, 2L);
    }

    public String getPluginId() {
        return "redeorbit_nameplates";
    }

    public void initialize(VoicechatApi voicechatApi) {
        if (voicechatApi instanceof VoicechatServerApi) {
            VoicechatServerApi voicechatServerApi;
            this.voicechat = voicechatServerApi = (VoicechatServerApi)voicechatApi;
        }
    }

    public void registerEvents(EventRegistration eventRegistration) {
        eventRegistration.registerEvent(MicrophonePacketEvent.class, microphonePacketEvent -> {
            VoicechatConnection voicechatConnection = microphonePacketEvent.getSenderConnection();
            if (voicechatConnection != null && voicechatConnection.getPlayer() != null) {
                this.lastMicrophonePacket.put(voicechatConnection.getPlayer().getUuid(), System.currentTimeMillis());
            }
        });
    }

    @EventHandler
    public void join(PlayerJoinEvent playerJoinEvent) {
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            this.restoreNativeTag(playerJoinEvent.getPlayer());
            this.updateAll();
        });
    }

    @EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        Team team;
        Player player = playerQuitEvent.getPlayer();
        String string = this.assignedTeams.remove(player.getUniqueId());
        if (string != null && (team = this.scoreboard.getTeam(string)) != null) {
            team.removeEntry(player.getName());
        }
        this.nametagContexts.remove(player.getUniqueId());
        this.shownVoice.remove(player.getUniqueId());
        this.lastMicrophonePacket.remove(player.getUniqueId());
        player.removeMetadata("orbit_voice_state", (Plugin)this.plugin);
    }

    private void updateAll() {
        HashMap<Integer, Integer> hashMap;
        ArrayList<Player> arrayList = new ArrayList<Player>(Bukkit.getOnlinePlayers());
        HashMap hashMap2 = new HashMap();
        TreeSet treeSet = new TreeSet(Comparator.reverseOrder());
        for (Player player2 : arrayList) {
            hashMap = this.rank(player2);
            hashMap2.put(player2.getUniqueId(), hashMap);
            treeSet.add(((Rank)((Object)hashMap)).order());
        }
        HashMap hashMap3 = new HashMap();
        int n = 0;
        hashMap = treeSet.iterator();
        while (hashMap.hasNext()) {
            int n2 = (Integer)hashMap.next();
            hashMap3.put(n2, n++);
        }
        arrayList.sort(Comparator.comparingInt(player -> ((Rank)hashMap2.get(player.getUniqueId())).order()).reversed().thenComparing(Player::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(Player::getName));
        hashMap = new HashMap<Integer, Integer>();
        for (Player player3 : arrayList) {
            Rank rank = (Rank)hashMap2.get(player3.getUniqueId());
            int n3 = hashMap.merge(rank.order(), 1, Integer::sum) - 1;
            String string = String.format(Locale.ROOT, "orb%03d%05d", hashMap3.get(rank.order()), n3);
            this.update(player3, string, rank);
        }
    }

    private void update(Player player, String string, Rank rank) {
        if (!player.isOnline() || !player.isValid()) {
            return;
        }
        VoiceState voiceState = this.voiceState(player);
        this.publishVoiceState(player, voiceState);
        this.refreshUnlimitedNametag(player, rank);
        String string2 = this.assignedTeams.put(player.getUniqueId(), string);
        if (!string.equals(string2)) {
            Team team;
            if (string2 != null && (team = this.scoreboard.getTeam(string2)) != null) {
                team.removeEntry(player.getName());
            }
            if (!(team = this.team(string, player.getName(), rank)).hasEntry(player.getName())) {
                team.addEntry(player.getName());
            }
        } else {
            this.team(string, player.getName(), rank);
        }
    }

    private void refreshUnlimitedNametag(Player player, Rank rank) {
        String string2;
        if (!Bukkit.getPluginManager().isPluginEnabled("UnlimitedNameTags")) {
            return;
        }
        StringBuilder stringBuilder = new StringBuilder(player.getWorld().getName()).append('|').append(rank.id());
        for (String string2 : List.of("dono", "admin", "mod", "suporte", "parceiro", "oblivion", "quasar", "astral", "eclipse")) {
            stringBuilder.append('|').append(player.hasPermission("orbit.nametag." + string2) ? (char)'1' : '0');
        }
        String string3 = stringBuilder.toString();
        string2 = this.nametagContexts.put(player.getUniqueId(), string3);
        if (string2 == null || string2.equals(string3)) {
            return;
        }
        Bukkit.getScheduler().runTaskLater((Plugin)this.plugin, () -> {
            if (player.isOnline() && Bukkit.getPluginManager().isPluginEnabled("UnlimitedNameTags")) {
                Bukkit.dispatchCommand((CommandSender)Bukkit.getConsoleSender(), (String)("unt refresh " + player.getName()));
            }
        }, 3L);
    }

    private void publishVoiceState(Player player, VoiceState voiceState) {
        if (voiceState == VoiceState.ABSENT) {
            player.removeMetadata("orbit_voice_state", (Plugin)this.plugin);
            return;
        }
        boolean bl = player.getMetadata("orbit_voice_state").stream().anyMatch(metadataValue -> metadataValue.getOwningPlugin() == this.plugin && metadataValue.asString().equals(voiceState.name()));
        if (!bl) {
            player.setMetadata("orbit_voice_state", (MetadataValue)new FixedMetadataValue((Plugin)this.plugin, (Object)voiceState.name()));
        }
    }

    private Team team(String string2, String string3, Rank rank) {
        Team team = this.teams.computeIfAbsent(string2, string -> {
            Team team = this.scoreboard.getTeam(string);
            if (team == null) {
                team = this.scoreboard.registerNewTeam(string);
            }
            team.prefix((Component)Component.empty());
            team.setNameTagVisibility(NameTagVisibility.ALWAYS);
            team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.ALWAYS);
            return team;
        });
        team.setColor(this.nearestLegacyColor(rank.color()));
        return team;
    }

    private Component negativeSpace(int n) {
        TextComponent textComponent = Component.empty();
        int[] nArray = new int[]{1, 2, 4, 8, 16, 32, 64, 128};
        for (int i = nArray.length - 1; i >= 0; --i) {
            if (n < nArray[i]) continue;
            textComponent = textComponent.append((Component)Component.text((String)Character.toString((char)(57392 + i))));
            n -= nArray[i];
        }
        return textComponent;
    }

    private char nametagGlyph(String string) {
        return switch (string) {
            case "dono" -> '\ue020';
            case "admin" -> '\ue021';
            case "suporte" -> '\ue022';
            case "parceiro" -> '\ue023';
            case "oblivion", "shine" -> '\ue024';
            case "quasar", "overlord" -> '\ue025';
            case "astral", "pro" -> '\ue026';
            case "eclipse", "vip" -> '\ue027';
            default -> '\u0000';
        };
    }

    private VoiceState voiceState(Player player) {
        VoicechatServerApi voicechatServerApi = this.voicechat;
        if (voicechatServerApi == null) {
            return VoiceState.ABSENT;
        }
        try {
            VoicechatConnection voicechatConnection = voicechatServerApi.getConnectionOf(player.getUniqueId());
            if (voicechatConnection == null || !voicechatConnection.isInstalled() || !voicechatConnection.isConnected()) {
                return VoiceState.ABSENT;
            }
            if (voicechatConnection.isDisabled() || this.plugin.voicechatDisabledFor(player)) {
                return VoiceState.DISABLED;
            }
            return System.currentTimeMillis() - this.lastMicrophonePacket.getOrDefault(player.getUniqueId(), 0L) <= 850L ? VoiceState.SPEAKING : VoiceState.IDLE;
        }
        catch (RuntimeException runtimeException) {
            return VoiceState.ABSENT;
        }
    }

    private NamedTextColor voiceColor(VoiceState voiceState) {
        return switch (voiceState.ordinal()) {
            case 2 -> NamedTextColor.GREEN;
            case 3 -> NamedTextColor.RED;
            default -> NamedTextColor.GRAY;
        };
    }

    private Rank rank(Player player) {
        NamedTextColor namedTextColor;
        ConfigurationSection configurationSection;
        String string = "default";
        if (this.luckPerms != null && (configurationSection = this.luckPerms.getUserManager().getUser(player.getUniqueId())) != null) {
            string = configurationSection.getPrimaryGroup().toLowerCase(Locale.ROOT);
        }
        if ((configurationSection = this.rankConfig.getConfigurationSection("ranks." + string)) == null) {
            return new Rank(string, string.equals("default") ? "" : string, (TextColor)NamedTextColor.WHITE, "", string.equals("default") ? Integer.MIN_VALUE : 0);
        }
        String string2 = configurationSection.getString("nametag", configurationSection.getString("name", string));
        String string3 = this.decodeGlyph(configurationSection.getString("glyph", ""));
        try {
            namedTextColor = TextColor.fromHexString((String)configurationSection.getString("color", "#FFFFFF"));
        }
        catch (IllegalArgumentException illegalArgumentException) {
            namedTextColor = NamedTextColor.GRAY;
        }
        return new Rank(string, string2, (TextColor)(namedTextColor == null ? NamedTextColor.WHITE : namedTextColor), string3, configurationSection.getInt("order", string.equals("default") ? Integer.MIN_VALUE : 0));
    }

    private String decodeGlyph(String string) {
        if (string != null && string.length() == 6 && string.charAt(0) == '\\' && string.charAt(1) == 'u') {
            try {
                return Character.toString((char)Integer.parseInt(string.substring(2), 16));
            }
            catch (NumberFormatException numberFormatException) {
                // empty catch block
            }
        }
        return string == null ? "" : string;
    }

    private ChatColor nearestLegacyColor(TextColor textColor) {
        ChatColor chatColor = ChatColor.WHITE;
        long l = Long.MAX_VALUE;
        Map map = Map.ofEntries(Map.entry(ChatColor.BLACK, new int[]{0, 0, 0}), Map.entry(ChatColor.DARK_BLUE, new int[]{0, 0, 170}), Map.entry(ChatColor.DARK_GREEN, new int[]{0, 170, 0}), Map.entry(ChatColor.DARK_AQUA, new int[]{0, 170, 170}), Map.entry(ChatColor.DARK_RED, new int[]{170, 0, 0}), Map.entry(ChatColor.DARK_PURPLE, new int[]{170, 0, 170}), Map.entry(ChatColor.GOLD, new int[]{255, 170, 0}), Map.entry(ChatColor.GRAY, new int[]{170, 170, 170}), Map.entry(ChatColor.DARK_GRAY, new int[]{85, 85, 85}), Map.entry(ChatColor.BLUE, new int[]{85, 85, 255}), Map.entry(ChatColor.GREEN, new int[]{85, 255, 85}), Map.entry(ChatColor.AQUA, new int[]{85, 255, 255}), Map.entry(ChatColor.RED, new int[]{255, 85, 85}), Map.entry(ChatColor.LIGHT_PURPLE, new int[]{255, 85, 255}), Map.entry(ChatColor.YELLOW, new int[]{255, 255, 85}), Map.entry(ChatColor.WHITE, new int[]{255, 255, 255}));
        for (Map.Entry entry : map.entrySet()) {
            long l2;
            long l3;
            int[] nArray = (int[])entry.getValue();
            long l4 = nArray[0] - textColor.red();
            long l5 = l4 * l4 + (l3 = (long)(nArray[1] - textColor.green())) * l3 + (l2 = (long)(nArray[2] - textColor.blue())) * l2;
            if (l5 >= l) continue;
            l = l5;
            chatColor = (ChatColor)entry.getKey();
        }
        return chatColor;
    }

    private void restoreNativeTag(Player player) {
    }

    void close() {
        if (this.updater != null) {
            this.updater.cancel();
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            Team team;
            String string = this.assignedTeams.remove(player.getUniqueId());
            if (string != null && (team = this.scoreboard.getTeam(string)) != null) {
                team.removeEntry(player.getName());
            }
            this.restoreNativeTag(player);
            player.removeMetadata("orbit_voice_state", (Plugin)this.plugin);
        }
        this.shownVoice.clear();
    }

    private record Rank(String id, String name, TextColor color, String glyph, int order) {
    }

    private static enum VoiceState {
        ABSENT,
        IDLE,
        SPEAKING,
        DISABLED;

    }
}

