package net.redeorbit.party.paper;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.bukkit.Location;

import java.util.List;
import java.util.Locale;

/** Isolada para só ser carregada quando o WorldGuard existe. */
final class WorldGuardGate {
    private WorldGuardGate() { }

    static String blockedRegion(Location location, List<String> blocked) {
        var query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        for (ProtectedRegion region : query.getApplicableRegions(BukkitAdapter.adapt(location))) {
            for (String id : blocked) if (region.getId().toLowerCase(Locale.ROOT).equals(id.toLowerCase(Locale.ROOT))) return region.getId();
        }
        return null;
    }
}
