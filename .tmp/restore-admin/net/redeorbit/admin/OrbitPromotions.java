/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.TextComponent
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  net.kyori.adventure.text.format.TextDecoration
 *  net.kyori.adventure.title.Title
 *  net.kyori.adventure.title.Title$Times
 *  net.luckperms.api.LuckPerms
 *  net.luckperms.api.LuckPermsProvider
 *  net.luckperms.api.event.EventSubscription
 *  net.luckperms.api.event.node.NodeAddEvent
 *  net.luckperms.api.event.node.NodeClearEvent
 *  net.luckperms.api.event.node.NodeMutateEvent
 *  net.luckperms.api.event.node.NodeRemoveEvent
 *  net.luckperms.api.model.data.DataType
 *  net.luckperms.api.model.user.User
 *  net.luckperms.api.node.Node
 *  net.luckperms.api.node.types.InheritanceNode
 *  org.bukkit.Bukkit
 *  org.bukkit.Sound
 *  org.bukkit.SoundCategory
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.scheduler.BukkitTask
 */
package net.redeorbit.admin;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.EventSubscription;
import net.luckperms.api.event.node.NodeAddEvent;
import net.luckperms.api.event.node.NodeClearEvent;
import net.luckperms.api.event.node.NodeMutateEvent;
import net.luckperms.api.event.node.NodeRemoveEvent;
import net.luckperms.api.model.data.DataType;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.types.InheritanceNode;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

final class OrbitPromotions {
    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration config;
    private final Map<String, Rank> ranks = new HashMap<String, Rank>();
    private final Map<UUID, Change> pending = new HashMap<UUID, Change>();
    private final List<EventSubscription<?>> subscriptions = new ArrayList();

    OrbitPromotions(JavaPlugin javaPlugin) {
        this.plugin = javaPlugin;
        this.file = new File(javaPlugin.getDataFolder(), "promocoes.yml");
        if (!this.file.exists()) {
            javaPlugin.saveResource("promocoes.yml", false);
        }
        this.reload();
        LuckPerms luckPerms = LuckPermsProvider.get();
        this.subscriptions.add(luckPerms.getEventBus().subscribe((Object)javaPlugin, NodeAddEvent.class, this::changed));
        this.subscriptions.add(luckPerms.getEventBus().subscribe((Object)javaPlugin, NodeRemoveEvent.class, this::changed));
        this.subscriptions.add(luckPerms.getEventBus().subscribe((Object)javaPlugin, NodeClearEvent.class, this::changed));
    }

    void reload() {
        for (Change object : this.pending.values()) {
            object.task.cancel();
        }
        this.pending.clear();
        this.config = YamlConfiguration.loadConfiguration((File)this.file);
        this.ranks.clear();
        ConfigurationSection configurationSection = this.config.getConfigurationSection("ranks");
        if (configurationSection == null) {
            return;
        }
        for (String string : configurationSection.getKeys(false)) {
            String string2 = "ranks." + string;
            TextColor textColor = TextColor.fromHexString((String)this.config.getString(string2 + ".color", "#FFFFFF"));
            String string3 = this.config.getString(string2 + ".glyph", "");
            if (string3.matches("\\\\u[0-9a-fA-F]{4}")) {
                string3 = String.valueOf((char)Integer.parseInt(string3.substring(2), 16));
            }
            this.ranks.put(string, new Rank(string, this.config.getString(string2 + ".name", string), this.config.getInt(string2 + ".order", 0), (TextColor)(textColor == null ? NamedTextColor.WHITE : textColor), string3));
        }
    }

    private Rank highest(Collection<Node> collection) {
        Rank rank = null;
        for (Node node : collection) {
            Rank rank2;
            if (!(node instanceof InheritanceNode)) continue;
            InheritanceNode inheritanceNode = (InheritanceNode)node;
            if (!node.getValue() || node.hasExpired() || !node.getContexts().isEmpty() || (rank2 = this.ranks.get(inheritanceNode.getGroupName())) == null || rank2.order <= 0 || rank != null && rank2.order <= rank.order) continue;
            rank = rank2;
        }
        return rank;
    }

    private boolean upward(Rank rank, Rank rank2) {
        return rank2 != null && (rank == null || rank2.order > rank.order);
    }

    private void changed(NodeMutateEvent nodeMutateEvent) {
        User user;
        Object object;
        block3: {
            block2: {
                object = nodeMutateEvent.getTarget();
                if (!(object instanceof User)) break block2;
                user = (User)object;
                if (nodeMutateEvent.getDataType() == DataType.NORMAL && this.plugin.isEnabled()) break block3;
            }
            return;
        }
        object = user.getUniqueId();
        String string = user.getUsername();
        Set set = Set.copyOf(nodeMutateEvent.getDataBefore());
        Set set2 = Set.copyOf(nodeMutateEvent.getDataAfter());
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.lambda$changed$0(set, set2, (UUID)object, string));
    }

    private void queue(UUID uUID, String string, Rank rank, Rank rank2) {
        Change change = this.pending.get(uUID);
        if (change == null) {
            change = new Change(rank, rank2, string);
            this.pending.put(uUID, change);
        } else {
            change.task.cancel();
            change.after = rank2;
            if (string != null) {
                change.name = string;
            }
        }
        change.task = Bukkit.getScheduler().runTaskLater((Plugin)this.plugin, () -> this.flush(uUID), 10L);
    }

    private void flush(UUID uUID) {
        String string;
        Change change = this.pending.remove(uUID);
        if (change == null) {
            return;
        }
        change.task.cancel();
        if (!this.config.getBoolean("enabled", true) || !this.upward(change.before, change.after)) {
            return;
        }
        Player player = Bukkit.getPlayer((UUID)uUID);
        String string2 = string = player == null ? change.name : player.getName();
        if (string == null || string.isBlank()) {
            return;
        }
        Title title = this.title(string, change.after);
        for (Player player2 : Bukkit.getOnlinePlayers()) {
            this.show(player2, title);
        }
        this.plugin.getLogger().info("Promo\u00e7\u00e3o anunciada: " + string + " -> " + change.after.name);
    }

    private Title title(String string, Rank rank) {
        TextComponent textComponent = rank.glyph.isBlank() ? Component.text((String)("[" + rank.name + "]"), (TextColor)rank.color) : Component.text((String)rank.glyph, (TextColor)NamedTextColor.WHITE);
        return Title.title((Component)Component.text((String)string, (TextColor)rank.color).decorate(TextDecoration.BOLD), (Component)Component.text((String)"se tornou ", (TextColor)NamedTextColor.WHITE).append((Component)textComponent), (Title.Times)Title.Times.times((Duration)Duration.ofMillis(Math.clamp(this.config.getLong("fade-in-ms", 500L), 0, 5000)), (Duration)Duration.ofMillis(Math.clamp(this.config.getLong("stay-ms", 3500L), 500, 10000)), (Duration)Duration.ofMillis(Math.clamp(this.config.getLong("fade-out-ms", 1000L), 0, 5000))));
    }

    private void show(Player player, Title title) {
        player.showTitle(title);
        player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.MASTER, (float)Math.clamp(this.config.getDouble("sound-volume", 0.8), 0.0, 2.0), (float)Math.clamp(this.config.getDouble("sound-pitch", 1.0), 0.5, 2.0));
    }

    void close() {
        for (EventSubscription<?> object : this.subscriptions) {
            object.close();
        }
        for (Change change : this.pending.values()) {
            change.task.cancel();
        }
        this.pending.clear();
    }

    private /* synthetic */ void lambda$changed$0(Set set, Set set2, UUID uUID, String string) {
        Rank rank;
        if (!this.config.getBoolean("enabled", true)) {
            return;
        }
        Rank rank2 = this.highest(set);
        if (Objects.equals(rank2, rank = this.highest(set2))) {
            return;
        }
        this.queue(uUID, string, rank2, rank);
    }

    private static final class Change {
        final Rank before;
        Rank after;
        String name;
        BukkitTask task;

        Change(Rank rank, Rank rank2, String string) {
            this.before = rank;
            this.after = rank2;
            this.name = string;
        }
    }

    private record Rank(String id, String name, int order, TextColor color, String glyph) {
    }
}

