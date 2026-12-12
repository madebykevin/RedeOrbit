package net.redeorbit.party.paper;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Locale;

/** Validações locais de teleporte entre integrantes: combate, mundo, região, tempo de espera e local seguro. */
final class TeleportGate {
    private final OrbitPartyPaper plugin;

    TeleportGate(OrbitPartyPaper plugin) { this.plugin = plugin; }

    /** Retorna o motivo da recusa (já em português) ou nulo quando o teleporte pode acontecer. */
    String check(Player requester, Player target) {
        var cfg = plugin.getConfig();
        if (!requester.isOnline() || !target.isOnline()) return "Um dos jogadores saiu.";
        if (requester.equals(target)) return "Você já está aí.";
        if (plugin.inCombat(requester.getUniqueId())) return "Você está em combate. Aguarde alguns segundos.";
        if (plugin.inCombat(target.getUniqueId())) return target.getName() + " está em combate. Aguarde alguns segundos.";
        long wait = plugin.teleportCooldownLeftMs(requester.getUniqueId());
        if (wait > 0) return "Aguarde " + ((wait + 999) / 1000) + "s para teleportar de novo.";
        Location to = target.getLocation();
        World world = to.getWorld();
        if (world == null) return "O destino não está disponível.";
        List<String> blockedWorlds = cfg.getStringList("teleport.blocked-worlds");
        for (String name : blockedWorlds) {
            if (world.getName().equalsIgnoreCase(name) || requester.getWorld().getName().equalsIgnoreCase(name)) return "Teleporte não é permitido nesse mundo.";
        }
        if (!world.getWorldBorder().isInside(to)) return "O destino está fora do limite do mundo.";
        if (cfg.getBoolean("teleport.require-safe-location", true) && !safe(to)) return "O local de " + target.getName() + " não é seguro para chegar.";
        List<String> blockedRegions = cfg.getStringList("teleport.blocked-regions");
        if (!blockedRegions.isEmpty()) {
            Plugin guard = plugin.getServer().getPluginManager().getPlugin("WorldGuard");
            if (guard != null && guard.isEnabled()) {
                try {
                    String region = WorldGuardGate.blockedRegion(to, blockedRegions);
                    if (region != null) return "Teleporte não é permitido nessa região.";
                    if (WorldGuardGate.blockedRegion(requester.getLocation(), blockedRegions) != null) return "Você está em uma região que não permite teleporte.";
                } catch (Throwable error) {
                    plugin.getLogger().warning("Falha ao consultar o WorldGuard; teleporte negado por segurança: " + error);
                    return "Não foi possível validar a região agora.";
                }
            }
        }
        return null;
    }

    private static boolean safe(Location location) {
        World world = location.getWorld();
        int x = location.getBlockX(), y = location.getBlockY(), z = location.getBlockZ();
        if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 1) return false;
        Block feet = world.getBlockAt(x, y, z), head = world.getBlockAt(x, y + 1, z);
        if (dangerous(feet.getType()) || dangerous(head.getType())) return false;
        if (head.getType().isSolid() && !head.isPassable()) return false;
        // procura chão até 4 blocos abaixo (jogadores em voo/queda curta são aceitos; vazio não)
        for (int i = 1; i <= 4; i++) {
            Block below = world.getBlockAt(x, y - i, z);
            if (dangerous(below.getType())) return false;
            if (below.getType().isSolid() || below.isLiquid() && below.getType() == Material.WATER) return true;
        }
        return false;
    }

    private static boolean dangerous(Material material) {
        String name = material.name().toLowerCase(Locale.ROOT);
        return material == Material.LAVA || material == Material.FIRE || material == Material.SOUL_FIRE || material == Material.CACTUS
                || material == Material.MAGMA_BLOCK || material == Material.CAMPFIRE || material == Material.SOUL_CAMPFIRE
                || material == Material.SWEET_BERRY_BUSH || material == Material.WITHER_ROSE || name.contains("powder_snow") || name.equals("void_air");
    }
}
