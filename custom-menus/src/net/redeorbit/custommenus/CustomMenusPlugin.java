package net.redeorbit.custommenus;

import net.redeorbit.custommenus.api.CustomMenusAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.BiPredicate;

public final class CustomMenusPlugin extends JavaPlugin implements CustomMenusAPI {
    private MenuStore store;
    private MenuController controller;
    private final Map<String, BiFunction<Player, String, Boolean>> actions = new ConcurrentHashMap<>();
    private final Map<String, BiFunction<Player, String, ItemStack>> dynamicItems = new ConcurrentHashMap<>();
    private final Map<String, Function<Player, String>> placeholders = new ConcurrentHashMap<>();
    private final Map<String, BiPredicate<Player, InventoryClickEvent>> clickHandlers = new ConcurrentHashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        store = new MenuStore(getDataFolder());
        controller = new MenuController(this, store);
        Bukkit.getPluginManager().registerEvents(controller, this);
        Bukkit.getServicesManager().register(CustomMenusAPI.class, this, this, org.bukkit.plugin.ServicePriority.Normal);
        Bukkit.getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        if (getCommand("menus") == null) throw new IllegalStateException("Comando /menus ausente em plugin.yml");
        getCommand("menus").setExecutor(controller);
        getCommand("menus").setTabCompleter(controller);
        Bukkit.getPluginManager().registerEvents(new AliasListener(this, controller), this);
        Bukkit.getPluginManager().registerEvents(new StaffCommandGuard(), this);
        getLogger().info("CustomMenus iniciado: " + store.all().size() + " menu(s).");
    }

    @Override public void onDisable() {
        if (controller != null) controller.closeAll();
        Bukkit.getServicesManager().unregisterAll(this);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(this);
    }

    @Override public boolean openMenu(Player player, String menuId) { return controller != null && controller.openMenu(player, menuId, false); }
    @Override public boolean openSubmenu(Player player, String menuId) { return controller != null && controller.openMenu(player, menuId, true); }
    @Override public boolean refreshMenu(Player player) { return controller != null && controller.refreshMenu(player); }
    @Override public void closeMenu(Player player) { if (controller != null) controller.close(player); }

    @Override public boolean createMenu(String menuId,String title,int rows){
        if(!org.bukkit.Bukkit.isPrimaryThread()||store==null||rows<1||rows>6)return false;
        MenuDefinition menu=store.create(menuId);if(menu==null)return false;menu.scope=MenuStore.inferScope(menuId);menu.rows=rows;menu.title=Objects.requireNonNullElse(title,menu.title);return store.save(menu);
    }
    @Override public boolean hasMenu(String menuId){return store!=null&&store.contains(menuId);}
    @Override public boolean hasItem(String menuId,int slot){MenuDefinition menu=store==null?null:store.get(menuId);return menu!=null&&menu.items.containsKey(slot);}
    @Override public boolean setMenuTitle(String menuId,String title){MenuDefinition menu=store==null?null:store.get(menuId);if(!org.bukkit.Bukkit.isPrimaryThread()||menu==null||title==null)return false;menu.title=title;return store.save(menu);}
    @Override public boolean setMenuColumns(String menuId,int columns){MenuDefinition menu=store==null?null:store.get(menuId);if(!org.bukkit.Bukkit.isPrimaryThread()||menu==null||columns<1||columns>9)return false;menu.columns=columns;return store.save(menu);}
    @Override public boolean setMenuAppearance(String menuId,String appearance){MenuDefinition menu=store==null?null:store.get(menuId);if(!Bukkit.isPrimaryThread()||menu==null||appearance==null)return false;try{menu.appearance=MenuDefinition.Appearance.valueOf(appearance.toUpperCase(Locale.ROOT));return store.save(menu);}catch(IllegalArgumentException ex){return false;}}
    @Override public boolean setSlotAppearance(String menuId,int slot,String appearance){MenuDefinition menu=store==null?null:store.get(menuId);if(!Bukkit.isPrimaryThread()||menu==null||slot<0||slot>=menu.rows*9||appearance==null)return false;try{MenuDefinition.SlotAppearance value=MenuDefinition.SlotAppearance.valueOf(appearance.toUpperCase(Locale.ROOT));if(value==MenuDefinition.SlotAppearance.DEFAULT)menu.slotAppearances.remove(slot);else menu.slotAppearances.put(slot,value);return store.save(menu);}catch(IllegalArgumentException ex){return false;}}
    @Override public boolean setItem(String menuId,int slot,String material,int amount,String name,List<String> lore){
        MenuDefinition menu=store==null?null:store.get(menuId);Material type=Material.matchMaterial(material==null?"":material);
        if(!org.bukkit.Bukkit.isPrimaryThread()||menu==null||slot<0||slot>=menu.rows*9||type==null||!type.isItem()||type.isAir()||amount<1||amount>type.getMaxStackSize())return false;
        MenuDefinition.MenuItem item=menu.items.computeIfAbsent(slot,k->new MenuDefinition.MenuItem());item.material=type;item.amount=amount;item.name=Objects.requireNonNullElse(name,"");item.lore=lore==null?new java.util.ArrayList<>():new java.util.ArrayList<>(lore);item.heldItem=null;item.useHeldItem=false;return store.save(menu);
    }
    @Override public boolean setItemStack(String menuId,int slot,ItemStack stack,String name,List<String> lore,boolean showNativeInfo){
        MenuDefinition menu=store==null?null:store.get(menuId);
        if(!Bukkit.isPrimaryThread()||menu==null||slot<0||slot>=menu.rows*9||stack==null||stack.getType().isAir()||!stack.getType().isItem())return false;
        MenuDefinition.MenuItem item=menu.items.computeIfAbsent(slot,k->new MenuDefinition.MenuItem());item.heldItem=stack.clone();item.useHeldItem=true;item.material=stack.getType();item.amount=stack.getAmount();item.name=Objects.requireNonNullElse(name,"");item.lore=lore==null?new java.util.ArrayList<>():new java.util.ArrayList<>(lore);item.showNativeInfo=showNativeInfo;item.hidden=false;return store.save(menu);
    }
    @Override public boolean setItemShowNativeInfo(String menuId,int slot,boolean show){MenuDefinition.MenuItem item=item(menuId,slot);if(item==null)return false;item.showNativeInfo=show;return store.save(store.get(menuId));}
    @Override public boolean setItemMaterial(String id,int slot,String material,int amount){MenuDefinition menu=store==null?null:store.get(id);if(menu==null||slot<0||slot>=menu.rows*9)return false;MenuDefinition.MenuItem current=menu.items.get(slot);return setItem(id,slot,material,amount,current==null?"":current.name,current==null?List.of():current.lore);}
    @Override public boolean setItemName(String id,int slot,String name){MenuDefinition menu=store==null?null:store.get(id);if(menu==null||slot<0||slot>=menu.rows*9||name==null)return false;MenuDefinition.MenuItem item=menu.items.computeIfAbsent(slot,k->new MenuDefinition.MenuItem());item.name=name;return store.save(menu);}
    @Override public boolean setItemLore(String id,int slot,List<String> lore){MenuDefinition menu=store==null?null:store.get(id);if(menu==null||slot<0||slot>=menu.rows*9)return false;MenuDefinition.MenuItem item=menu.items.computeIfAbsent(slot,k->new MenuDefinition.MenuItem());item.lore=lore==null?new java.util.ArrayList<>():new java.util.ArrayList<>(lore);return store.save(menu);}
    @Override public boolean setItemGlow(String id,int slot,boolean glow){MenuDefinition.MenuItem item=item(id,slot);if(item==null)return false;item.glow=glow;return store.save(store.get(id));}
    @Override public boolean setItemHidden(String id,int slot,boolean hidden){MenuDefinition.MenuItem item=item(id,slot);if(item==null)return false;item.hidden=hidden;return store.save(store.get(id));}
    @Override public boolean setItemConditions(String id,int slot,String permission,String world){MenuDefinition.MenuItem item=item(id,slot);if(item==null)return false;item.permission=Objects.requireNonNullElse(permission,"");item.world=Objects.requireNonNullElse(world,"");return store.save(store.get(id));}
    @Override public boolean setItemCustomModelData(String id,int slot,Integer data){MenuDefinition.MenuItem item=item(id,slot);if(item==null||data!=null&&data<0)return false;item.customModelData=data;return store.save(store.get(id));}
    @Override public boolean addItemAction(String id,int slot,String click,String action,String value){MenuDefinition.MenuItem item=item(id,slot);if(item==null||click==null||action==null)return false;String key=click.toLowerCase(Locale.ROOT);if(!java.util.Set.of("default","left","right","shift_left","shift_right","middle").contains(key))return false;String type=action.toUpperCase(Locale.ROOT),payload=Objects.requireNonNullElse(value,"");java.util.List<MenuDefinition.MenuAction> list=item.actions.computeIfAbsent(key,k->new java.util.ArrayList<>());list.removeIf(existing->existing.type().equalsIgnoreCase(type)&&existing.value().equals(payload));list.add(new MenuDefinition.MenuAction(type,payload));return store.save(store.get(id));}
    @Override public boolean removeItem(String id,int slot){MenuDefinition menu=store==null?null:store.get(id);return org.bukkit.Bukkit.isPrimaryThread()&&menu!=null&&menu.items.remove(slot)!=null&&store.save(menu);}
    @Override public boolean deleteMenu(String id){return org.bukkit.Bukkit.isPrimaryThread()&&store!=null&&store.delete(id);}
    @Override public boolean requestChatInput(Player player,String message,String actionId){return controller!=null&&controller.requestExternalInput(player,message,actionId);}
    private MenuDefinition.MenuItem item(String id,int slot){MenuDefinition menu=store==null?null:store.get(id);if(!org.bukkit.Bukkit.isPrimaryThread()||menu==null||slot<0||slot>=menu.rows*9)return null;return menu.items.computeIfAbsent(slot,k->new MenuDefinition.MenuItem());}

    @Override public void registerAction(String actionId, BiFunction<Player, String, Boolean> handler) {
        if (actionId == null || !actionId.matches("[a-zA-Z0-9_.-]{1,64}") || handler == null) throw new IllegalArgumentException("ID de ação inválido");
        actions.put(actionId.toLowerCase(Locale.ROOT), handler);
    }

    @Override public void registerDynamicItem(String actionId, BiFunction<Player, String, ItemStack> provider) {
        if (actionId == null || !actionId.matches("[a-zA-Z0-9_.-]{1,64}") || provider == null) throw new IllegalArgumentException("ID de item dinâmico inválido");
        dynamicItems.put(actionId.toLowerCase(Locale.ROOT), provider);
    }

    @Override public void registerMenuClickHandler(String menuId, BiPredicate<Player, InventoryClickEvent> handler) {
        if (menuId == null || !menuId.matches("[a-zA-Z0-9_-]{1,48}") || handler == null) throw new IllegalArgumentException("Menu ou manipulador de clique inválido");
        clickHandlers.put(menuId.toLowerCase(Locale.ROOT), handler);
    }

    boolean runMenuClickHandler(String menuId, Player player, InventoryClickEvent event) {
        BiPredicate<Player, InventoryClickEvent> handler = clickHandlers.get(menuId.toLowerCase(Locale.ROOT));
        if (handler == null) return false;
        try { return handler.test(player, event); }
        catch (RuntimeException ex) { getLogger().warning("Manipulador de clique falhou no menu " + menuId + ": " + ex.getMessage()); return true; }
    }

    ItemStack dynamicItem(String id, Player player, String value) {
        BiFunction<Player, String, ItemStack> provider = dynamicItems.get(id.toLowerCase(Locale.ROOT));
        if (provider == null) return null;
        try { ItemStack item = provider.apply(player, value); return item == null ? null : item.clone(); }
        catch (RuntimeException ex) { getLogger().warning("Item dinâmico falhou: " + id); return null; }
    }

    @Override public void registerPlaceholder(String placeholderId, Function<Player, String> provider) {
        if (placeholderId == null || !placeholderId.matches("[a-zA-Z0-9_.-]{1,64}") || provider == null) throw new IllegalArgumentException("ID de placeholder inválido");
        placeholders.put(placeholderId.toLowerCase(Locale.ROOT), provider);
    }

    boolean runCustomAction(String id, Player player, String value) {
        BiFunction<Player, String, Boolean> handler = actions.get(id.toLowerCase(Locale.ROOT));
        return handler != null && Boolean.TRUE.equals(handler.apply(player, value));
    }

    String customPlaceholder(String id, Player player) {
        Function<Player, String> provider = placeholders.get(id.toLowerCase(Locale.ROOT));
        if (provider == null) return null;
        try { return Objects.requireNonNullElse(provider.apply(player), ""); }
        catch (RuntimeException ex) { getLogger().warning("Placeholder custom falhou: " + id); return ""; }
    }

    MenuStore store() { return store; }
}
