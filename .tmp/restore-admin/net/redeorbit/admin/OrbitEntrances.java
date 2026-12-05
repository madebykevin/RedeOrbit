/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.ComponentLike
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  org.bukkit.NamespacedKey
 *  org.bukkit.Statistic
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.persistence.PersistentDataType
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 */
package net.redeorbit.admin;

import java.io.File;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

final class OrbitEntrances
implements Listener {
    private final JavaPlugin plugin;
    private final File file;
    private final NamespacedKey lastAnnouncement;
    private YamlConfiguration config;

    OrbitEntrances(JavaPlugin javaPlugin) {
        this.plugin = javaPlugin;
        this.file = new File(javaPlugin.getDataFolder(), "entradas.yml");
        this.lastAnnouncement = new NamespacedKey((Plugin)javaPlugin, "last_entrance_announcement");
        if (!this.file.exists()) {
            javaPlugin.saveResource("entradas.yml", false);
        }
        this.reload();
        javaPlugin.getServer().getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
    }

    void reload() {
        this.config = YamlConfiguration.loadConfiguration((File)this.file);
    }

    private String select(int n) {
        List<String> list = this.config.getStringList("normal");
        int n2 = -1;
        ConfigurationSection configurationSection = this.config.getConfigurationSection("tiers");
        if (configurationSection != null) {
            for (String string2 : configurationSection.getKeys(false)) {
                int n3 = configurationSection.getInt(string2 + ".min-kills", -1);
                List<String> list2 = configurationSection.getStringList(string2 + ".messages").stream().filter(string -> !string.isBlank()).toList();
                if (n3 < 0 || n < n3 || n3 <= n2 || list2.isEmpty()) continue;
                n2 = n3;
                list = list2;
            }
        }
        return (list = list.stream().filter(string -> !string.isBlank()).toList()).isEmpty() ? "{player} chegou \u00e0 Orbit." : list.get(ThreadLocalRandom.current().nextInt(list.size()));
    }

    private Component announcement(Player player, long l) {
        long l2 = (Long)player.getPersistentDataContainer().getOrDefault(this.lastAnnouncement, PersistentDataType.LONG, (Object)0L);
        long l3 = Math.clamp(this.config.getLong("cooldown-seconds", 600L), 0L, 86400L) * 1000L;
        if (l2 > 0L && l >= l2 && l - l2 < l3) {
            return null;
        }
        int n = Math.max(0, player.getStatistic(Statistic.PLAYER_KILLS));
        String string = this.select(n);
        Component component = Component.text((String)string, (TextColor)NamedTextColor.GRAY).replaceText(builder -> builder.matchLiteral("{player}").replacement((ComponentLike)Component.text((String)player.getName(), (TextColor)NamedTextColor.LIGHT_PURPLE))).replaceText(builder -> builder.matchLiteral("{kills}").replacement((ComponentLike)Component.text((int)n, (TextColor)NamedTextColor.GOLD)));
        player.getPersistentDataContainer().set(this.lastAnnouncement, PersistentDataType.LONG, (Object)l);
        return component;
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void join(PlayerJoinEvent playerJoinEvent) {
        if (!this.config.getBoolean("enabled", true) || playerJoinEvent.joinMessage() == null) {
            return;
        }
        playerJoinEvent.joinMessage(this.announcement(playerJoinEvent.getPlayer(), System.currentTimeMillis()));
    }
}

