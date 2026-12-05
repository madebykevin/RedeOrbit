package net.redeorbit.smp.ranking;

import fr.xephi.authme.events.LoginEvent;
import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks authenticated SMP world time across world changes and server restarts. */
public final class PlaytimeModule implements Listener, AutoCloseable {
    private final OrbitSMP plugin;
    private final EconomyService store;
    private final Map<UUID, UUID> active = new ConcurrentHashMap<>();

    public PlaytimeModule(OrbitSMP plugin, EconomyService store) {
        this.plugin = plugin;
        this.store = store;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) Bukkit.getScheduler().runTaskLater(plugin, () -> refresh(player), 2L);
    }

    @EventHandler public void login(LoginEvent event) { Bukkit.getScheduler().runTaskLater(plugin, () -> refresh(event.getPlayer()), 2L); }
    @EventHandler public void changedWorld(PlayerChangedWorldEvent event) { refresh(event.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent event) { stop(event.getPlayer()); }

    private void refresh(Player player) {
        if (!player.isOnline()) return;
        if (plugin.isSmpWorld(player.getWorld().getName())) {
            UUID account = plugin.accountId(player);
            if (account == null) return;
            UUID previous = active.putIfAbsent(player.getUniqueId(), account);
            if (previous == null) store.startPlaySession(account, player.getName(), System.currentTimeMillis());
            else if (!previous.equals(account)) { active.put(player.getUniqueId(), account); store.endPlaySession(previous, System.currentTimeMillis()).thenRun(() -> store.startPlaySession(account, player.getName(), System.currentTimeMillis())); }
        } else stop(player);
    }

    private void stop(Player player) {
        UUID account = active.remove(player.getUniqueId());
        if (account != null) store.endPlaySession(account, System.currentTimeMillis());
    }

    @Override public void close() { for (UUID account : active.values()) store.endPlaySession(account, System.currentTimeMillis()); active.clear(); }
}
