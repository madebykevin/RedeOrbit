package net.redeorbit.admin;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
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
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/** Admin GUI for online player storage, ender chests, and nested shulker boxes. */
final class PlayerInventoryViewer implements Listener, CommandExecutor, TabCompleter {
    private enum Kind { PLAYER, ENDER, SHULKER }

    private static final class ContainerRef {
        final Kind kind;
        final int size;
        final ContainerRef parent;
        final int parentSlot;
        final ItemStack containerItem;
        ItemStack[] contents;
        ContainerRef(Kind kind, int size, ItemStack[] contents, ContainerRef parent, int parentSlot, ItemStack containerItem) {
            this.kind=kind; this.size=size; this.contents=contents; this.parent=parent; this.parentSlot=parentSlot; this.containerItem=containerItem;
        }
    }

    private static final class Session {
        final UUID viewer, target;
        final String targetName;
        ContainerRef current;
        boolean transitioning;
        Session(UUID viewer, Player target) { this.viewer=viewer; this.target=target.getUniqueId(); this.targetName=target.getName(); }
    }

    private static final class View implements InventoryHolder {
        final Session session;
        final ContainerRef ref;
        final boolean confirmClear;
        final ItemStack[] baseline;
        Inventory inventory;
        View(Session session, ContainerRef ref, boolean confirmClear) { this.session=session; this.ref=ref; this.confirmClear=confirmClear; this.baseline=confirmClear?new ItemStack[0]:cloneContents(ref.contents); }
        @Override public Inventory getInventory() { return inventory; }
    }

    private final JavaPlugin plugin;
    private final NamespacedKey actionKey;
    private final Map<UUID,Session> sessions=new HashMap<>();
    private final Map<UUID,UUID> targetLocks=new HashMap<>();

    PlayerInventoryViewer(JavaPlugin plugin) {
        this.plugin=plugin;
        this.actionKey=new NamespacedKey(plugin,"inventory_admin_action");
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player viewer)) { sender.sendMessage("Use /inventario dentro do jogo."); return true; }
        if (!viewer.hasPermission("orbitadmin.inventory")) { viewer.sendMessage("§cVocê não tem permissão para inspecionar inventários."); return true; }
        if (args.length<1 || args.length>2) { viewer.sendMessage("§dUso: /inventario <jogador> [ender]. O jogador precisa estar online."); return true; }
        boolean ender=args.length==2&&Set.of("ender","enderchest","baú","bau").contains(args[1].toLowerCase(Locale.ROOT));
        if(args.length==2&&!ender){viewer.sendMessage("§cUse /inventario <jogador> [ender].");return true;}
        Player target=Bukkit.getPlayerExact(args[0]);
        if(target==null){viewer.sendMessage("§cEsse jogador precisa estar online.");return true;}
        if(viewer.equals(target)){viewer.sendMessage("§cUse /inventario apenas para inspecionar outro jogador.");return true;}
        UUID lockedBy=targetLocks.get(target.getUniqueId());
        if(lockedBy!=null&&!lockedBy.equals(viewer.getUniqueId())){viewer.sendMessage("§eOutro administrador já está editando esse inventário.");return true;}
        Session old=sessions.get(viewer.getUniqueId());
        if(old!=null){targetLocks.remove(old.target,viewer.getUniqueId());viewer.closeInventory();sessions.remove(viewer.getUniqueId());}
        Session session=new Session(viewer.getUniqueId(),target);sessions.put(viewer.getUniqueId(),session);targetLocks.put(target.getUniqueId(),viewer.getUniqueId());
        ContainerRef root=ender?enderRef(target):playerRef(target);
        open(viewer,session,root,false);
        return true;
    }

    private ContainerRef playerRef(Player target) {
        ItemStack[] contents=new ItemStack[41];
        ItemStack[] storage=target.getInventory().getStorageContents();
        System.arraycopy(storage,0,contents,0,Math.min(36,storage.length));
        ItemStack[] armor=target.getInventory().getArmorContents();
        // Menu shows helmet, chestplate, leggings, boots.
        for(int i=0;i<4;i++)contents[36+i]=cloneItem(armor[3-i]);
        contents[40]=cloneItem(target.getInventory().getItemInOffHand());
        return new ContainerRef(Kind.PLAYER,41,contents,null,-1,null);
    }

    private ContainerRef enderRef(Player target) {
        return new ContainerRef(Kind.ENDER,27,cloneContents(target.getEnderChest().getContents()),null,-1,null);
    }

    private void open(Player viewer,Session session,ContainerRef ref,boolean confirm) {
        session.current=ref;
        View holder=new View(session,ref,confirm);
        int size=confirm?27:54;
        String title=confirm?"§4Confirmar limpeza":switch(ref.kind){
            case PLAYER -> "§5Inventário: §f"+session.targetName;
            case ENDER -> "§5Ender chest: §f"+session.targetName;
            case SHULKER -> "§5Shulker: §f"+session.targetName;
        };
        holder.inventory=Bukkit.createInventory(holder,size,title);
        if(confirm){
            put(holder.inventory,11,Material.LIME_CONCRETE,"§aConfirmar limpeza","confirm-clear");
            put(holder.inventory,15,Material.RED_CONCRETE,"§cCancelar","cancel-clear");
        }else{
            for(int i=0;i<Math.min(ref.size,41);i++)holder.inventory.setItem(i,cloneItem(ref.contents[i]));
            fillControls(holder.inventory);
            switch(ref.kind){
                case PLAYER -> put(holder.inventory,45,Material.ENDER_CHEST,"§dVer Ender Chest","open-ender");
                case ENDER -> put(holder.inventory,45,Material.CHEST,"§dVoltar ao inventário","open-player");
                case SHULKER -> put(holder.inventory,45,Material.ARROW,"§dVoltar","back");
            }
            put(holder.inventory,49,Material.BARRIER,"§cLimpar este inventário","clear");
            put(holder.inventory,53,Material.OAK_DOOR,"§7Fechar","close");
        }
        session.transitioning=true;
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!viewer.isOnline()||sessions.get(viewer.getUniqueId())!=session)return;
            viewer.openInventory(holder.inventory);
            session.transitioning=false;
        });
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if(!(event.getView().getTopInventory().getHolder() instanceof View view))return;
        if(!(event.getWhoClicked() instanceof Player viewer)||!viewer.getUniqueId().equals(view.session.viewer)) {event.setCancelled(true);return;}
        if(target(view.session)==null){event.setCancelled(true);viewer.sendMessage("§cJogador desconectou; sessão de edição encerrada.");viewer.closeInventory();return;}
        if(view.confirmClear){
            event.setCancelled(true);
            if(event.getClickedInventory()!=event.getView().getTopInventory())return;
            String action=action(event.getCurrentItem());
            if("confirm-clear".equals(action)){
                Arrays.fill(view.ref.contents,null);commit(view.session,view.ref);
                viewer.sendMessage("§aInventário limpo: "+view.session.targetName+".");open(viewer,view.session,view.ref,false);
            }else if("cancel-clear".equals(action)||"close".equals(action)){open(viewer,view.session,view.ref,false);}
            return;
        }
        if(event.getClickedInventory()==event.getView().getTopInventory()){
            int slot=event.getSlot();
            if(slot>=45){
                event.setCancelled(true);
                switch(action(event.getCurrentItem())){
                    case "open-ender" -> open(viewer,view.session,enderRef(target(view.session)),false);
                    case "open-player" -> open(viewer,view.session,playerRef(target(view.session)),false);
                    case "back" -> open(viewer,view.session,view.ref.parent==null?playerRef(target(view.session)):view.ref.parent,false);
                    case "clear" -> open(viewer,view.session,view.ref,true);
                    case "close" -> viewer.closeInventory();
                    default -> { }
                }
                return;
            }
            if(slot>=view.ref.size){event.setCancelled(true);return;}
            if(event.getClick().isRightClick()&&slot<view.ref.size&&isShulker(event.getCurrentItem())){
                event.setCancelled(true);
                ItemStack boxItem=cloneItem(event.getCurrentItem());
                ContainerRef child=shulkerRef(boxItem,view.ref,slot);
                if(child!=null)open(viewer,view.session,child,false);
                return;
            }
            if(view.ref.kind==Kind.PLAYER&&event.getClick().isShiftClick()&&event.getClickedInventory()==event.getView().getBottomInventory()){
                event.setCancelled(true);return;
            }
            if(event.getClick()==org.bukkit.event.inventory.ClickType.NUMBER_KEY||event.getClick()==org.bukkit.event.inventory.ClickType.SWAP_OFFHAND){event.setCancelled(true);return;}
            scheduleCommit(viewer,view);
            return;
        }
        // Let admin place withdrawn items in their own inventory, but prevent shift-transfer into the target.
        if(event.getClickedInventory()==event.getView().getBottomInventory()&&(event.isShiftClick()||event.getClick()==org.bukkit.event.inventory.ClickType.NUMBER_KEY))event.setCancelled(true);
        else scheduleCommit(viewer,view);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if(!(event.getView().getTopInventory().getHolder() instanceof View view))return;
        if(view.confirmClear){event.setCancelled(true);return;}
        for(int raw:event.getRawSlots())if(raw<view.inventory.getSize()&&(raw>=view.ref.size||raw>=45)){event.setCancelled(true);return;}
        if(event.getWhoClicked() instanceof Player viewer)scheduleCommit(viewer,view);
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if(!(event.getInventory().getHolder() instanceof View view))return;
        if(!view.confirmClear){copyFromView(view);commit(view.session,view.ref);}
        if(view.session.transitioning)return;
        sessions.remove(view.session.viewer,view.session);
        targetLocks.remove(view.session.target,view.session.viewer);
    }

    private void scheduleCommit(Player viewer,View view) {
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!viewer.isOnline()||viewer.getOpenInventory().getTopInventory()!=view.inventory)return;
            copyFromView(view);commit(view.session,view.ref);
        });
    }

    private void copyFromView(View view) {
        boolean conflict=false;
        for(int i=0;i<view.ref.size;i++){
            ItemStack shown=cloneItem(view.inventory.getItem(i)), old=view.baseline[i], live=liveItem(view.session,view.ref,i);
            boolean adminChanged=!same(shown,old),targetChanged=!same(live,old);
            if(adminChanged&&targetChanged&&!same(shown,live)){shown=live;view.inventory.setItem(i,cloneItem(live));conflict=true;}
            else if(!adminChanged&&targetChanged){shown=live;view.inventory.setItem(i,cloneItem(live));}
            view.ref.contents[i]=cloneItem(shown);view.baseline[i]=cloneItem(shown);
        }
        if(conflict){Player viewer=Bukkit.getPlayer(view.session.viewer);if(viewer!=null)viewer.sendMessage("§eUm slot mudou durante a edição; preservei o item atualizado do jogador. Reabra o menu para alterar esse slot.");}
    }

    private ItemStack liveItem(Session session,ContainerRef ref,int index){
        Player target=Bukkit.getPlayer(session.target);if(target==null)return cloneItem(ref.contents[index]);
        return switch(ref.kind){
            case PLAYER -> {if(index<36)yield target.getInventory().getItem(index);yield switch(index){case 36->target.getInventory().getHelmet();case 37->target.getInventory().getChestplate();case 38->target.getInventory().getLeggings();case 39->target.getInventory().getBoots();default->target.getInventory().getItemInOffHand();};}
            case ENDER -> target.getEnderChest().getItem(index);
            case SHULKER -> ref.contents[index];
        };
    }
    private static boolean same(ItemStack first,ItemStack second){return Objects.equals(cloneItem(first),cloneItem(second));}

    private void commit(Session session,ContainerRef ref) {
        Player target=target(session);
        if(target==null)return;
        if(ref.kind==Kind.PLAYER){
            ItemStack[] storage=new ItemStack[36];System.arraycopy(ref.contents,0,storage,0,36);target.getInventory().setStorageContents(storage);
            target.getInventory().setHelmet(cloneItem(ref.contents[36]));target.getInventory().setChestplate(cloneItem(ref.contents[37]));target.getInventory().setLeggings(cloneItem(ref.contents[38]));target.getInventory().setBoots(cloneItem(ref.contents[39]));target.getInventory().setItemInOffHand(cloneItem(ref.contents[40]));
            target.updateInventory();return;
        }
        if(ref.kind==Kind.ENDER){
            ItemStack[] contents=new ItemStack[27];System.arraycopy(ref.contents,0,contents,0,Math.min(27,ref.contents.length));target.getEnderChest().setContents(contents);target.updateInventory();return;
        }
        if(ref.parent==null||ref.parentSlot<0||!(ref.containerItem.getItemMeta() instanceof BlockStateMeta meta)||!(meta.getBlockState() instanceof ShulkerBox box))return;
        ItemStack[] content=new ItemStack[box.getInventory().getSize()];System.arraycopy(ref.contents,0,content,0,Math.min(content.length,ref.contents.length));box.getInventory().setContents(content);meta.setBlockState(box);ref.containerItem.setItemMeta(meta);
        ref.parent.contents[ref.parentSlot]=cloneItem(ref.containerItem);commit(session,ref.parent);
    }

    private ContainerRef shulkerRef(ItemStack item,ContainerRef parent,int slot) {
        if(item==null||!(item.getItemMeta() instanceof BlockStateMeta meta)||!(meta.getBlockState() instanceof ShulkerBox box))return null;
        Inventory inventory=box.getInventory();
        return new ContainerRef(Kind.SHULKER,inventory.getSize(),cloneContents(inventory.getContents()),parent,slot,item);
    }

    private static boolean isShulker(ItemStack item) {
        return item!=null&&item.getType().name().endsWith("_SHULKER_BOX")&&item.getItemMeta() instanceof BlockStateMeta;
    }

    private Player target(Session session) {
        return Bukkit.getPlayer(session.target);
    }

    private void fillControls(Inventory inventory) {
        ItemStack filler=new ItemStack(Material.GRAY_STAINED_GLASS_PANE);ItemMeta meta=filler.getItemMeta();meta.setDisplayName("§8 ");filler.setItemMeta(meta);
        for(int i=41;i<54;i++)if(inventory.getItem(i)==null)inventory.setItem(i,filler);
    }

    private void put(Inventory inventory,int slot,Material material,String name,String action) {
        ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.setDisplayName(name);meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);meta.getPersistentDataContainer().set(actionKey,PersistentDataType.STRING,action);item.setItemMeta(meta);inventory.setItem(slot,item);
    }

    private String action(ItemStack item) {return item==null||!item.hasItemMeta()?null:item.getItemMeta().getPersistentDataContainer().get(actionKey,PersistentDataType.STRING);}
    private static ItemStack[] cloneContents(ItemStack[] source){ItemStack[] copy=new ItemStack[source.length];for(int i=0;i<source.length;i++)copy[i]=cloneItem(source[i]);return copy;}
    private static ItemStack cloneItem(ItemStack item){return item==null||item.getType().isAir()?null:item.clone();}

    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
        if (!command.testPermissionSilent(sender)) return List.of();
        if(args.length==1)return Bukkit.getOnlinePlayers().stream().filter(p->!sender.getName().equalsIgnoreCase(p.getName())).map(Player::getName).filter(n->n.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        if(args.length==2)return List.of("ender").stream().filter(v->v.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
}
