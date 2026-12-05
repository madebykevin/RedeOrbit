package net.redeorbit.smp.integration;

import net.redeorbit.smp.OrbitSMP;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.lang.reflect.Proxy;

/** Small reflective adapter; OrbitSMP stays optional against CustomMenus at compile time. */
public final class OrbitMenuApi {
    private final OrbitSMP plugin;
    private final Object api;
    private final Class<?> apiType;

    public OrbitMenuApi(OrbitSMP plugin) {
        this.plugin=plugin;
        Plugin menus=Bukkit.getPluginManager().getPlugin("CustomMenus");
        Object loaded=null;Class<?> type=null;
        if(menus!=null&&menus.isEnabled())try{
            type=Class.forName("net.redeorbit.custommenus.api.CustomMenusAPI",true,menus.getClass().getClassLoader());
            loaded=Bukkit.getServicesManager().load(type);
        }catch(ReflectiveOperationException|RuntimeException ex){plugin.getLogger().warning("CustomMenus indisponível: "+ex.getMessage());}
        api=loaded;apiType=type;
    }
    public boolean available(){return api!=null;}
    public boolean has(String id){return bool("hasMenu",new Class<?>[]{String.class},id);}
    public boolean hasItem(String id,int slot){return bool("hasItem",new Class<?>[]{String.class,int.class},id,slot);}
    public boolean create(String id,String title,int rows){return bool("createMenu",new Class<?>[]{String.class,String.class,int.class},id,title,rows);}
    public boolean set(String id,int slot,String material,int amount,String name,List<String> lore){return bool("setItem",new Class<?>[]{String.class,int.class,String.class,int.class,String.class,List.class},id,slot,material,amount,name,lore);}
    public boolean title(String id,String miniMessageTitle){return bool("setMenuTitle",new Class<?>[]{String.class,String.class},id,miniMessageTitle);}
    public boolean setStack(String id,int slot,ItemStack item,String name,List<String> lore,boolean nativeInfo){return bool("setItemStack",new Class<?>[]{String.class,int.class,ItemStack.class,String.class,List.class,boolean.class},id,slot,item,name,lore,nativeInfo);}
    public boolean action(String id,int slot,String click,String action,String value){return bool("addItemAction",new Class<?>[]{String.class,int.class,String.class,String.class,String.class},id,slot,click,action,value);}
    public boolean remove(String id,int slot){return bool("removeItem",new Class<?>[]{String.class,int.class},id,slot);}
    public boolean open(Player player,String id){return bool("openMenu",new Class<?>[]{Player.class,String.class},player,id);}
    public boolean submenu(Player player,String id){return bool("openSubmenu",new Class<?>[]{Player.class,String.class},player,id);}
    public boolean prompt(Player player,String message,String actionId){return bool("requestChatInput",new Class<?>[]{Player.class,String.class,String.class},player,message,actionId);}
    public void registerAction(String id,BiFunction<Player,String,Boolean> handler){call("registerAction",new Class<?>[]{String.class,BiFunction.class},id,handler);}
    public void registerItemRenderer(String id,BiFunction<Player,String,ItemStack> provider){call("registerDynamicItem",new Class<?>[]{String.class,BiFunction.class},id,provider);}
    public void registerPlaceholder(String id,java.util.function.Function<Player,String> provider){call("registerPlaceholder",new Class<?>[]{String.class,java.util.function.Function.class},id,provider);}
    public void registerClickHandler(String id,BiPredicate<Player,InventoryClickEvent> handler){
        if(api==null||handler==null)return;
        try{Class<?> type=Class.forName("java.util.function.BiPredicate",true,apiType.getClassLoader());Object proxy=Proxy.newProxyInstance(apiType.getClassLoader(),new Class<?>[]{type},(obj,method,args)->method.getName().equals("test")&&args!=null&&args.length==2?handler.test((Player)args[0],(InventoryClickEvent)args[1]):false);Method m=apiType.getMethod("registerMenuClickHandler",String.class,type);m.invoke(api,id,proxy);}
        catch(ReflectiveOperationException|RuntimeException ex){plugin.getLogger().warning("CustomMenus clique em inventÃ¡rio indisponÃ­vel: "+ex.getMessage());}
    }
    private boolean bool(String name,Class<?>[] types,Object...args){Object result=call(name,types,args);return Boolean.TRUE.equals(result);}
    private Object call(String name,Class<?>[] types,Object...args){if(api==null||!Bukkit.isPrimaryThread()&& !name.equals("openMenu") && !name.equals("requestChatInput"))return null;try{Method m=apiType.getMethod(name,types);return m.invoke(api,args);}catch(ReflectiveOperationException|RuntimeException ex){plugin.getLogger().warning("CustomMenus API "+name+" falhou: "+ex.getMessage());return null;}}
}
