package net.redeorbit.smp.kits;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Public integration contract for mode plugins. Mode id is always explicit. */
public interface OrbitKitsAPI {
    String resolveMode(Player player);
    List<String> listKits(String modeId);
    String getDefaultKit(Player player, String modeId);
    CompletableFuture<Boolean> canClaim(Player player, String modeId, String kitId);
    CompletableFuture<Long> getCooldownMillis(Player player, String modeId, String kitId);
    boolean selectKit(Player player, String modeId, String kitId, String matchId);
    boolean deliverSelectedKit(Player player, String modeId, String matchId);
    boolean deliverKit(Player player, String modeId, String kitId);
    default boolean claimKit(Player player, String modeId, String kitId) { return deliverKit(player, modeId, kitId); }
    ItemStack[] getKitContents(String modeId, String kitId);
}
