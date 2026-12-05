/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.Material
 *  org.bukkit.NamespacedKey
 *  org.bukkit.block.BlockState
 *  org.bukkit.block.ShulkerBox
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.entity.HumanEntity
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.inventory.ClickType
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.event.inventory.InventoryCloseEvent
 *  org.bukkit.event.inventory.InventoryDragEvent
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.InventoryHolder
 *  org.bukkit.inventory.ItemFlag
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.BlockStateMeta
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.persistence.PersistentDataType
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 */
package net.redeorbit.admin;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockState;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

final class PlayerInventoryViewer
implements Listener,
CommandExecutor,
TabCompleter {
    private final JavaPlugin plugin;
    private final NamespacedKey actionKey;
    private final Map<UUID, Session> sessions = new HashMap<UUID, Session>();
    private final Map<UUID, UUID> targetLocks = new HashMap<UUID, UUID>();

    PlayerInventoryViewer(JavaPlugin javaPlugin) {
        this.plugin = javaPlugin;
        this.actionKey = new NamespacedKey((Plugin)javaPlugin, "inventory_admin_action");
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        boolean bl;
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use /inventario dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        if (!player.hasPermission("orbitadmin.inventory")) {
            player.sendMessage("\u00a7cVoc\u00ea n\u00e3o tem permiss\u00e3o para inspecionar invent\u00e1rios.");
            return true;
        }
        if (stringArray.length < 1 || stringArray.length > 2) {
            player.sendMessage("\u00a7dUso: /inventario <jogador> [ender]. O jogador precisa estar online.");
            return true;
        }
        boolean bl2 = bl = stringArray.length == 2 && Set.of("ender", "enderchest", "ba\u00fa", "bau").contains(stringArray[1].toLowerCase(Locale.ROOT));
        if (stringArray.length == 2 && !bl) {
            player.sendMessage("\u00a7cUse /inventario <jogador> [ender].");
            return true;
        }
        Player player2 = Bukkit.getPlayerExact((String)stringArray[0]);
        if (player2 == null) {
            player.sendMessage("\u00a7cEsse jogador precisa estar online.");
            return true;
        }
        if (player.equals((Object)player2)) {
            player.sendMessage("\u00a7cUse /inventario apenas para inspecionar outro jogador.");
            return true;
        }
        UUID uUID = this.targetLocks.get(player2.getUniqueId());
        if (uUID != null && !uUID.equals(player.getUniqueId())) {
            player.sendMessage("\u00a7eOutro administrador j\u00e1 est\u00e1 editando esse invent\u00e1rio.");
            return true;
        }
        Session session = this.sessions.get(player.getUniqueId());
        if (session != null) {
            this.targetLocks.remove(session.target, player.getUniqueId());
            player.closeInventory();
            this.sessions.remove(player.getUniqueId());
        }
        Session session2 = new Session(player.getUniqueId(), player2);
        this.sessions.put(player.getUniqueId(), session2);
        this.targetLocks.put(player2.getUniqueId(), player.getUniqueId());
        ContainerRef containerRef = bl ? this.enderRef(player2) : this.playerRef(player2);
        this.open(player, session2, containerRef, false);
        return true;
    }

    private ContainerRef playerRef(Player player) {
        ItemStack[] itemStackArray = new ItemStack[41];
        ItemStack[] itemStackArray2 = player.getInventory().getStorageContents();
        System.arraycopy(itemStackArray2, 0, itemStackArray, 0, Math.min(36, itemStackArray2.length));
        ItemStack[] itemStackArray3 = player.getInventory().getArmorContents();
        for (int i = 0; i < 4; ++i) {
            itemStackArray[36 + i] = PlayerInventoryViewer.cloneItem(itemStackArray3[3 - i]);
        }
        itemStackArray[40] = PlayerInventoryViewer.cloneItem(player.getInventory().getItemInOffHand());
        return new ContainerRef(Kind.PLAYER, 41, itemStackArray, null, -1, null);
    }

    private ContainerRef enderRef(Player player) {
        return new ContainerRef(Kind.ENDER, 27, PlayerInventoryViewer.cloneContents(player.getEnderChest().getContents()), null, -1, null);
    }

    private void open(Player player, Session session, ContainerRef containerRef, boolean bl) {
        Object object;
        int n;
        session.current = containerRef;
        View view = new View(session, containerRef, bl);
        int n2 = n = bl ? 27 : 54;
        if (bl) {
            object = "\u00a74Confirmar limpeza";
        } else {
            switch (containerRef.kind.ordinal()) {
                default: {
                    throw new MatchException(null, null);
                }
                case 0: {
                    object = "\u00a75Invent\u00e1rio: \u00a7f" + session.targetName;
                    break;
                }
                case 1: {
                    object = "\u00a75Ender chest: \u00a7f" + session.targetName;
                    break;
                }
                case 2: {
                    object = "\u00a75Shulker: \u00a7f" + session.targetName;
                }
            }
        }
        String string = object;
        view.inventory = Bukkit.createInventory((InventoryHolder)view, (int)n, (String)string);
        if (bl) {
            this.put(view.inventory, 11, Material.LIME_CONCRETE, "\u00a7aConfirmar limpeza", "confirm-clear");
            this.put(view.inventory, 15, Material.RED_CONCRETE, "\u00a7cCancelar", "cancel-clear");
        } else {
            for (int i = 0; i < Math.min(containerRef.size, 41); ++i) {
                view.inventory.setItem(i, PlayerInventoryViewer.cloneItem(containerRef.contents[i]));
            }
            this.fillControls(view.inventory);
            switch (containerRef.kind.ordinal()) {
                case 0: {
                    this.put(view.inventory, 45, Material.ENDER_CHEST, "\u00a7dVer Ender Chest", "open-ender");
                    break;
                }
                case 1: {
                    this.put(view.inventory, 45, Material.CHEST, "\u00a7dVoltar ao invent\u00e1rio", "open-player");
                    break;
                }
                case 2: {
                    this.put(view.inventory, 45, Material.ARROW, "\u00a7dVoltar", "back");
                }
            }
            this.put(view.inventory, 49, Material.BARRIER, "\u00a7cLimpar este invent\u00e1rio", "clear");
            this.put(view.inventory, 53, Material.OAK_DOOR, "\u00a77Fechar", "close");
        }
        session.transitioning = true;
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            if (!player.isOnline() || this.sessions.get(player.getUniqueId()) != session) {
                return;
            }
            player.openInventory(view.inventory);
            session.transitioning = false;
        });
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent inventoryClickEvent) {
        InventoryHolder inventoryHolder = inventoryClickEvent.getView().getTopInventory().getHolder();
        if (!(inventoryHolder instanceof View)) {
            return;
        }
        View view = (View)inventoryHolder;
        Object object = inventoryClickEvent.getWhoClicked();
        if (!(object instanceof Player) || !(inventoryHolder = (Player)object).getUniqueId().equals(view.session.viewer)) {
            inventoryClickEvent.setCancelled(true);
            return;
        }
        if (this.target(view.session) == null) {
            inventoryClickEvent.setCancelled(true);
            inventoryHolder.sendMessage("\u00a7cJogador desconectou; sess\u00e3o de edi\u00e7\u00e3o encerrada.");
            inventoryHolder.closeInventory();
            return;
        }
        if (view.confirmClear) {
            inventoryClickEvent.setCancelled(true);
            if (inventoryClickEvent.getClickedInventory() != inventoryClickEvent.getView().getTopInventory()) {
                return;
            }
            object = this.action(inventoryClickEvent.getCurrentItem());
            if ("confirm-clear".equals(object)) {
                Arrays.fill(view.ref.contents, null);
                this.commit(view.session, view.ref);
                inventoryHolder.sendMessage("\u00a7aInvent\u00e1rio limpo: " + view.session.targetName + ".");
                this.open((Player)inventoryHolder, view.session, view.ref, false);
            } else if ("cancel-clear".equals(object) || "close".equals(object)) {
                this.open((Player)inventoryHolder, view.session, view.ref, false);
            }
            return;
        }
        if (inventoryClickEvent.getClickedInventory() == inventoryClickEvent.getView().getTopInventory()) {
            int n = inventoryClickEvent.getSlot();
            if (n >= 45) {
                inventoryClickEvent.setCancelled(true);
                switch (this.action(inventoryClickEvent.getCurrentItem())) {
                    case "open-ender": {
                        this.open((Player)inventoryHolder, view.session, this.enderRef(this.target(view.session)), false);
                        break;
                    }
                    case "open-player": {
                        this.open((Player)inventoryHolder, view.session, this.playerRef(this.target(view.session)), false);
                        break;
                    }
                    case "back": {
                        this.open((Player)inventoryHolder, view.session, view.ref.parent == null ? this.playerRef(this.target(view.session)) : view.ref.parent, false);
                        break;
                    }
                    case "clear": {
                        this.open((Player)inventoryHolder, view.session, view.ref, true);
                        break;
                    }
                    case "close": {
                        inventoryHolder.closeInventory();
                        break;
                    }
                }
                return;
            }
            if (n >= view.ref.size) {
                inventoryClickEvent.setCancelled(true);
                return;
            }
            if (inventoryClickEvent.getClick().isRightClick() && n < view.ref.size && PlayerInventoryViewer.isShulker(inventoryClickEvent.getCurrentItem())) {
                inventoryClickEvent.setCancelled(true);
                ItemStack itemStack = PlayerInventoryViewer.cloneItem(inventoryClickEvent.getCurrentItem());
                ContainerRef containerRef = this.shulkerRef(itemStack, view.ref, n);
                if (containerRef != null) {
                    this.open((Player)inventoryHolder, view.session, containerRef, false);
                }
                return;
            }
            if (view.ref.kind == Kind.PLAYER && inventoryClickEvent.getClick().isShiftClick() && inventoryClickEvent.getClickedInventory() == inventoryClickEvent.getView().getBottomInventory()) {
                inventoryClickEvent.setCancelled(true);
                return;
            }
            if (inventoryClickEvent.getClick() == ClickType.NUMBER_KEY || inventoryClickEvent.getClick() == ClickType.SWAP_OFFHAND) {
                inventoryClickEvent.setCancelled(true);
                return;
            }
            this.scheduleCommit((Player)inventoryHolder, view);
            return;
        }
        if (inventoryClickEvent.getClickedInventory() == inventoryClickEvent.getView().getBottomInventory() && (inventoryClickEvent.isShiftClick() || inventoryClickEvent.getClick() == ClickType.NUMBER_KEY)) {
            inventoryClickEvent.setCancelled(true);
        } else {
            this.scheduleCommit((Player)inventoryHolder, view);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent inventoryDragEvent) {
        Object object = inventoryDragEvent.getView().getTopInventory().getHolder();
        if (!(object instanceof View)) {
            return;
        }
        View view = (View)object;
        if (view.confirmClear) {
            inventoryDragEvent.setCancelled(true);
            return;
        }
        object = inventoryDragEvent.getRawSlots().iterator();
        while (object.hasNext()) {
            int n = (Integer)object.next();
            if (n >= view.inventory.getSize() || n < view.ref.size && n < 45) continue;
            inventoryDragEvent.setCancelled(true);
            return;
        }
        HumanEntity humanEntity = inventoryDragEvent.getWhoClicked();
        if (humanEntity instanceof Player) {
            object = (Player)humanEntity;
            this.scheduleCommit((Player)object, view);
        }
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent inventoryCloseEvent) {
        InventoryHolder inventoryHolder = inventoryCloseEvent.getInventory().getHolder();
        if (!(inventoryHolder instanceof View)) {
            return;
        }
        View view = (View)inventoryHolder;
        if (!view.confirmClear) {
            this.copyFromView(view);
            this.commit(view.session, view.ref);
        }
        if (view.session.transitioning) {
            return;
        }
        this.sessions.remove(view.session.viewer, view.session);
        this.targetLocks.remove(view.session.target, view.session.viewer);
    }

    private void scheduleCommit(Player player, View view) {
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory() != view.inventory) {
                return;
            }
            this.copyFromView(view);
            this.commit(view.session, view.ref);
        });
    }

    private void copyFromView(View view) {
        Player player;
        boolean bl = false;
        for (int i = 0; i < view.ref.size; ++i) {
            boolean bl2;
            ItemStack itemStack = PlayerInventoryViewer.cloneItem(view.inventory.getItem(i));
            ItemStack itemStack2 = view.baseline[i];
            ItemStack itemStack3 = this.liveItem(view.session, view.ref, i);
            boolean bl3 = !PlayerInventoryViewer.same(itemStack, itemStack2);
            boolean bl4 = bl2 = !PlayerInventoryViewer.same(itemStack3, itemStack2);
            if (bl3 && bl2 && !PlayerInventoryViewer.same(itemStack, itemStack3)) {
                itemStack = itemStack3;
                view.inventory.setItem(i, PlayerInventoryViewer.cloneItem(itemStack3));
                bl = true;
            } else if (!bl3 && bl2) {
                itemStack = itemStack3;
                view.inventory.setItem(i, PlayerInventoryViewer.cloneItem(itemStack3));
            }
            view.ref.contents[i] = PlayerInventoryViewer.cloneItem(itemStack);
            view.baseline[i] = PlayerInventoryViewer.cloneItem(itemStack);
        }
        if (bl && (player = Bukkit.getPlayer((UUID)view.session.viewer)) != null) {
            player.sendMessage("\u00a7eUm slot mudou durante a edi\u00e7\u00e3o; preservei o item atualizado do jogador. Reabra o menu para alterar esse slot.");
        }
    }

    private ItemStack liveItem(Session session, ContainerRef containerRef, int n) {
        Player player = Bukkit.getPlayer((UUID)session.target);
        if (player == null) {
            return PlayerInventoryViewer.cloneItem(containerRef.contents[n]);
        }
        return switch (containerRef.kind.ordinal()) {
            default -> throw new MatchException(null, null);
            case 0 -> {
                if (n < 36) {
                    yield player.getInventory().getItem(n);
                }
                switch (n) {
                    case 36: {
                        yield player.getInventory().getHelmet();
                    }
                    case 37: {
                        yield player.getInventory().getChestplate();
                    }
                    case 38: {
                        yield player.getInventory().getLeggings();
                    }
                    case 39: {
                        yield player.getInventory().getBoots();
                    }
                }
                yield player.getInventory().getItemInOffHand();
            }
            case 1 -> player.getEnderChest().getItem(n);
            case 2 -> containerRef.contents[n];
        };
    }

    private static boolean same(ItemStack itemStack, ItemStack itemStack2) {
        return Objects.equals(PlayerInventoryViewer.cloneItem(itemStack), PlayerInventoryViewer.cloneItem(itemStack2));
    }

    private void commit(Session session, ContainerRef containerRef) {
        BlockStateMeta blockStateMeta;
        ItemStack[] itemStackArray;
        Player player = this.target(session);
        if (player == null) {
            return;
        }
        if (containerRef.kind == Kind.PLAYER) {
            ItemStack[] itemStackArray2 = new ItemStack[36];
            System.arraycopy(containerRef.contents, 0, itemStackArray2, 0, 36);
            player.getInventory().setStorageContents(itemStackArray2);
            player.getInventory().setHelmet(PlayerInventoryViewer.cloneItem(containerRef.contents[36]));
            player.getInventory().setChestplate(PlayerInventoryViewer.cloneItem(containerRef.contents[37]));
            player.getInventory().setLeggings(PlayerInventoryViewer.cloneItem(containerRef.contents[38]));
            player.getInventory().setBoots(PlayerInventoryViewer.cloneItem(containerRef.contents[39]));
            player.getInventory().setItemInOffHand(PlayerInventoryViewer.cloneItem(containerRef.contents[40]));
            player.updateInventory();
            return;
        }
        if (containerRef.kind == Kind.ENDER) {
            ItemStack[] itemStackArray3 = new ItemStack[27];
            System.arraycopy(containerRef.contents, 0, itemStackArray3, 0, Math.min(27, containerRef.contents.length));
            player.getEnderChest().setContents(itemStackArray3);
            player.updateInventory();
            return;
        }
        if (containerRef.parent == null || containerRef.parentSlot < 0 || !((itemStackArray = containerRef.containerItem.getItemMeta()) instanceof BlockStateMeta) || !((itemStackArray = (blockStateMeta = (BlockStateMeta)itemStackArray).getBlockState()) instanceof ShulkerBox)) {
            return;
        }
        ShulkerBox shulkerBox = (ShulkerBox)itemStackArray;
        itemStackArray = new ItemStack[shulkerBox.getInventory().getSize()];
        System.arraycopy(containerRef.contents, 0, itemStackArray, 0, Math.min(itemStackArray.length, containerRef.contents.length));
        shulkerBox.getInventory().setContents(itemStackArray);
        blockStateMeta.setBlockState((BlockState)shulkerBox);
        containerRef.containerItem.setItemMeta((ItemMeta)blockStateMeta);
        containerRef.parent.contents[containerRef.parentSlot] = PlayerInventoryViewer.cloneItem(containerRef.containerItem);
        this.commit(session, containerRef.parent);
    }

    private ContainerRef shulkerRef(ItemStack itemStack, ContainerRef containerRef, int n) {
        BlockStateMeta blockStateMeta;
        ItemMeta itemMeta;
        if (itemStack == null || !((itemMeta = itemStack.getItemMeta()) instanceof BlockStateMeta) || !((itemMeta = (blockStateMeta = (BlockStateMeta)itemMeta).getBlockState()) instanceof ShulkerBox)) {
            return null;
        }
        ShulkerBox shulkerBox = (ShulkerBox)itemMeta;
        itemMeta = shulkerBox.getInventory();
        return new ContainerRef(Kind.SHULKER, itemMeta.getSize(), PlayerInventoryViewer.cloneContents(itemMeta.getContents()), containerRef, n, itemStack);
    }

    private static boolean isShulker(ItemStack itemStack) {
        return itemStack != null && itemStack.getType().name().endsWith("_SHULKER_BOX") && itemStack.getItemMeta() instanceof BlockStateMeta;
    }

    private Player target(Session session) {
        return Bukkit.getPlayer((UUID)session.target);
    }

    private void fillControls(Inventory inventory) {
        ItemStack itemStack = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.setDisplayName("\u00a78 ");
        itemStack.setItemMeta(itemMeta);
        for (int i = 41; i < 54; ++i) {
            if (inventory.getItem(i) != null) continue;
            inventory.setItem(i, itemStack);
        }
    }

    private void put(Inventory inventory, int n, Material material, String string, String string2) {
        ItemStack itemStack = new ItemStack(material);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.setDisplayName(string);
        itemMeta.addItemFlags(new ItemFlag[]{ItemFlag.HIDE_ATTRIBUTES});
        itemMeta.getPersistentDataContainer().set(this.actionKey, PersistentDataType.STRING, (Object)string2);
        itemStack.setItemMeta(itemMeta);
        inventory.setItem(n, itemStack);
    }

    private String action(ItemStack itemStack) {
        return itemStack == null || !itemStack.hasItemMeta() ? null : (String)itemStack.getItemMeta().getPersistentDataContainer().get(this.actionKey, PersistentDataType.STRING);
    }

    private static ItemStack[] cloneContents(ItemStack[] itemStackArray) {
        ItemStack[] itemStackArray2 = new ItemStack[itemStackArray.length];
        for (int i = 0; i < itemStackArray.length; ++i) {
            itemStackArray2[i] = PlayerInventoryViewer.cloneItem(itemStackArray[i]);
        }
        return itemStackArray2;
    }

    private static ItemStack cloneItem(ItemStack itemStack) {
        return itemStack == null || itemStack.getType().isAir() ? null : itemStack.clone();
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string2, String[] stringArray) {
        if (!command.testPermissionSilent(commandSender)) {
            return List.of();
        }
        if (stringArray.length == 1) {
            return Bukkit.getOnlinePlayers().stream().filter(player -> !commandSender.getName().equalsIgnoreCase(player.getName())).map(Player::getName).filter(string -> string.toLowerCase(Locale.ROOT).startsWith(stringArray[0].toLowerCase(Locale.ROOT))).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
        if (stringArray.length == 2) {
            return List.of("ender").stream().filter(string -> string.startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }

    private static final class Session {
        final UUID viewer;
        final UUID target;
        final String targetName;
        ContainerRef current;
        boolean transitioning;

        Session(UUID uUID, Player player) {
            this.viewer = uUID;
            this.target = player.getUniqueId();
            this.targetName = player.getName();
        }
    }

    private static final class ContainerRef {
        final Kind kind;
        final int size;
        final ContainerRef parent;
        final int parentSlot;
        final ItemStack containerItem;
        ItemStack[] contents;

        ContainerRef(Kind kind, int n, ItemStack[] itemStackArray, ContainerRef containerRef, int n2, ItemStack itemStack) {
            this.kind = kind;
            this.size = n;
            this.contents = itemStackArray;
            this.parent = containerRef;
            this.parentSlot = n2;
            this.containerItem = itemStack;
        }
    }

    private static enum Kind {
        PLAYER,
        ENDER,
        SHULKER;

    }

    private static final class View
    implements InventoryHolder {
        final Session session;
        final ContainerRef ref;
        final boolean confirmClear;
        final ItemStack[] baseline;
        Inventory inventory;

        View(Session session, ContainerRef containerRef, boolean bl) {
            this.session = session;
            this.ref = containerRef;
            this.confirmClear = bl;
            this.baseline = bl ? new ItemStack[]{} : PlayerInventoryViewer.cloneContents(containerRef.contents);
        }

        public Inventory getInventory() {
            return this.inventory;
        }
    }
}

