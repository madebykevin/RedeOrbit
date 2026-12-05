package net.redeorbit.smp.world;

import net.redeorbit.smp.OrbitSMP;
import org.bukkit.Bukkit;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

/** Lightweight per-world SMP rules; non-SMP worlds are never intercepted. */
public final class WorldRuleModule implements Listener {
    private final OrbitSMP plugin;

    public WorldRuleModule(OrbitSMP plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void blockBreak(BlockBreakEvent event) {
        if (plugin.isSmpWorld(event.getBlock().getWorld().getName())
                && !plugin.worldRule(event.getBlock().getWorld().getName(), "build", true)
                && !event.getPlayer().hasPermission("orbitsmp.admin")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void blockPlace(BlockPlaceEvent event) {
        if (plugin.isSmpWorld(event.getBlock().getWorld().getName())
                && !plugin.worldRule(event.getBlock().getWorld().getName(), "build", true)
                && !event.getPlayer().hasPermission("orbitsmp.admin")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void entityExplosion(EntityExplodeEvent event) {
        if (plugin.isSmpWorld(event.getLocation().getWorld().getName())
                && !plugin.worldRule(event.getLocation().getWorld().getName(), "explosions", true)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void blockExplosion(BlockExplodeEvent event) {
        if (plugin.isSmpWorld(event.getBlock().getWorld().getName())
                && !plugin.worldRule(event.getBlock().getWorld().getName(), "explosions", true)) event.setCancelled(true);
    }
}
