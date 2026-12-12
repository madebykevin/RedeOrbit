package net.redeorbit.cosmetics;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Cajado do Astral lançado: o jogo desenha o tridente em voo com o modelo vanilla, sem olhar o modelo do item. Aqui o
 * tridente fica escondido para todos os jogadores e um ItemDisplay com o cajado (contexto none, modelo
 * orbit:item/vip/astral-cajado3d_voando) acompanha a posição dele a cada tick, apontando para onde ele voa. O display
 * some quando o tridente é recolhido ou deixa de existir. Funciona com lealdade, porque segue o próprio tridente.
 */
final class VipTridents implements Listener {
    private static final NamespacedKey STAFF = new NamespacedKey("orbit", "vip/astral-cajado");
    private static final Vector3f UP = new Vector3f(0, 1, 0);
    private final OrbitCosmetics plugin;
    private final Map<Trident, ItemDisplay> flying = new HashMap<>();
    private BukkitTask task;

    VipTridents(OrbitCosmetics plugin) { this.plugin = plugin; }

    void start() { task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L); }

    void stop() {
        if (task != null) task.cancel();
        for (ItemDisplay display : flying.values()) display.remove();
        flying.clear();
    }

    private static boolean isStaff(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return false;
        ItemMeta meta = stack.getItemMeta();
        return meta.hasItemModel() && STAFF.equals(meta.getItemModel());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof Trident trident)) return;
        ItemStack stack = trident.getItemStack();
        if (!isStaff(stack)) return;
        ItemStack shown = stack.clone();
        ItemDisplay display = trident.getWorld().spawn(trident.getLocation(), ItemDisplay.class, d -> {
            d.setItemStack(shown);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
        });
        orient(display, trident.getVelocity());
        for (Player p : Bukkit.getOnlinePlayers()) p.hideEntity(plugin, trident);
        flying.put(trident, display);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        for (Trident trident : flying.keySet()) event.getPlayer().hideEntity(plugin, trident);
    }

    private void tick() {
        Iterator<Map.Entry<Trident, ItemDisplay>> it = flying.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Trident, ItemDisplay> e = it.next();
            Trident trident = e.getKey();
            ItemDisplay display = e.getValue();
            if (!trident.isValid() || !display.isValid()) { display.remove(); it.remove(); continue; }
            Location at = trident.getLocation();
            display.teleport(at);
            if (!trident.isInBlock() && trident.getVelocity().lengthSquared() > 1.0E-4) orient(display, trident.getVelocity());
        }
    }

    /** Gira o cajado (que no modelo aponta para cima) para a direção do voo, no tamanho da mão (escala 2). */
    private static void orient(ItemDisplay display, Vector velocity) {
        Vector3f dir = new Vector3f((float) velocity.getX(), (float) velocity.getY(), (float) velocity.getZ());
        if (dir.lengthSquared() < 1.0E-8f) return;
        dir.normalize();
        Quaternionf rotation = new Quaternionf().rotationTo(UP, dir);
        display.setTransformation(new Transformation(new Vector3f(), rotation, new Vector3f(2, 2, 2), new Quaternionf()));
    }
}
