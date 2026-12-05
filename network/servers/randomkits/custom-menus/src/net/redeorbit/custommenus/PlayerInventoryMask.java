package net.redeorbit.custommenus;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;

/** Hides player-inventory slots inside the menu window. Player hotbar and held item stay visible in game HUD. */
final class PlayerInventoryMask {
    private final JavaPlugin plugin;
    private final Map<UUID, BukkitTask> tasks = new HashMap<>();
    private final Map<UUID, Integer> topSizes = new ConcurrentHashMap<>();
    private boolean reflectionReady = true;
    private boolean warned;

    PlayerInventoryMask(JavaPlugin plugin) {
        this.plugin = plugin;
        if (plugin.getServer().getPluginManager().isPluginEnabled("packetevents")) {
            try {
                PacketEvents.getAPI().getEventManager().registerListener(new PacketListenerAbstract() {
                    @Override public void onPacketSend(PacketSendEvent event) { maskPacket(event); }
                });
            } catch (Throwable error) {
                plugin.getLogger().warning("Não consegui ativar máscara de troca de menus: " + error.getMessage());
            }
        }
    }

    private void maskPacket(PacketSendEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        Integer topSize = topSizes.get(player.getUniqueId());
        if (topSize == null) return;
        if (event.getPacketType() != PacketType.Play.Server.WINDOW_ITEMS) return;
        WrapperPlayServerWindowItems packet = new WrapperPlayServerWindowItems(event);
        if (packet.getWindowId() == 0) return;
        java.util.List<com.github.retrooper.packetevents.protocol.item.ItemStack> items = new ArrayList<>(packet.getItems());
        if (items.size() < 36) return;
        int firstBottom = items.size() - 36;
        for (int slot = firstBottom; slot < items.size(); slot++) {
            items.set(slot, com.github.retrooper.packetevents.protocol.item.ItemStack.EMPTY);
        }
        packet.setItems(items);
    }

    void activate(Player player, int topSize) {
        clear(player);
        if (!reflectionReady) return;
        topSizes.put(player.getUniqueId(), topSize);
    }

    private void mask(Player player, int topSize) {
        for (int bottomSlot = 0; bottomSlot < 36; bottomSlot++)
            send(player, topSize + bottomSlot, new ItemStack(org.bukkit.Material.AIR));
    }

    void clear(Player player) {
        BukkitTask task = tasks.remove(player.getUniqueId());
        if (task != null) task.cancel();
        topSizes.remove(player.getUniqueId());
        // Inventário real nunca é alterado nem re-enviado ao cliente.
    }

    private void send(Player player, int rawSlot, ItemStack item) {
        try {
            Object handle = player.getClass().getMethod("getHandle").invoke(player);
            Object menu = field(handle, "containerMenu");
            Object connection = field(handle, "connection");
            if (menu == null || connection == null) throw new ReflectiveOperationException("conexão do jogador indisponível");
            int containerId = number(menu, "containerId");
            int stateId = number(menu, "getStateId");
            Class<?> craftItemStack = Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack");
            Method asNmsCopy = craftItemStack.getMethod("asNMSCopy", ItemStack.class);
            Object nmsItem = asNmsCopy.invoke(null, item == null ? new ItemStack(org.bukkit.Material.AIR) : item);
            Object packet = null;
            for (Constructor<?> constructor : Class.forName("net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket").getConstructors()) {
                Class<?>[] types = constructor.getParameterTypes();
                if (types.length == 4 && types[0] == int.class && types[1] == int.class && types[2] == int.class) {
                    packet = constructor.newInstance(containerId, stateId, rawSlot, nmsItem);
                    break;
                }
            }
            if (packet == null) throw new ReflectiveOperationException("construtor de pacote não encontrado");
            Method send = connection.getClass().getMethod("send", packet.getClass().getInterfaces().length > 0
                    ? packet.getClass().getInterfaces()[0] : Class.forName("net.minecraft.network.protocol.Packet"));
            send.invoke(connection, packet);
        } catch (ReflectiveOperationException | RuntimeException error) {
            reflectionReady = false;
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("Não consegui ocultar inventário do jogador nos menus do lobby: " + error.getMessage());
            }
        }
    }

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) { type = type.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

    private static int number(Object target, String name) throws ReflectiveOperationException {
        try {
            Method method = target.getClass().getMethod(name);
            return ((Number) method.invoke(target)).intValue();
        } catch (NoSuchMethodException ignored) {
            return ((Number) field(target, name)).intValue();
        }
    }
}
