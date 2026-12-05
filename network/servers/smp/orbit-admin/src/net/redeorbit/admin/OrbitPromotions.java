package net.redeorbit.admin;

import java.io.File;
import java.time.Duration;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import net.kyori.adventure.title.Title;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.EventSubscription;
import net.luckperms.api.event.node.*;
import net.luckperms.api.model.user.User;
import net.luckperms.api.model.data.DataType;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.types.InheritanceNode;

final class OrbitPromotions {
    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration config;
    private final Map<String,Rank> ranks=new HashMap<>();
    private final Map<UUID,Change> pending=new HashMap<>();
    private final List<EventSubscription<?>> subscriptions=new ArrayList<>();
    private record Rank(String id,String name,int order,TextColor color,String glyph) {}
    private static final class Change {
        final Rank before;
        Rank after;
        String name;
        BukkitTask task;
        Change(Rank before,Rank after,String name){this.before=before;this.after=after;this.name=name;}
    }
    OrbitPromotions(JavaPlugin plugin){
        this.plugin=plugin;file=new File(plugin.getDataFolder(),"promocoes.yml");
        if(!file.exists())plugin.saveResource("promocoes.yml",false);
        reload();
        LuckPerms api=LuckPermsProvider.get();
        subscriptions.add(api.getEventBus().subscribe(plugin,NodeAddEvent.class,this::changed));
        subscriptions.add(api.getEventBus().subscribe(plugin,NodeRemoveEvent.class,this::changed));
        subscriptions.add(api.getEventBus().subscribe(plugin,NodeClearEvent.class,this::changed));
    }
    void reload(){
        for(Change change:pending.values())change.task.cancel();pending.clear();
        config=YamlConfiguration.loadConfiguration(file);ranks.clear();
        var section=config.getConfigurationSection("ranks");if(section==null)return;
        for(String id:section.getKeys(false)){
            String path="ranks."+id;
            TextColor color=TextColor.fromHexString(config.getString(path+".color","#FFFFFF"));
            String glyph=config.getString(path+".glyph","");
            // Decode the single escaped Unicode glyph preserved by YAML single quotes.
            if(glyph.matches("\\\\u[0-9a-fA-F]{4}"))glyph=String.valueOf((char)Integer.parseInt(glyph.substring(2),16));
            ranks.put(id,new Rank(id,config.getString(path+".name",id),config.getInt(path+".order",0),color==null?NamedTextColor.WHITE:color,glyph));
        }
    }
    private Rank highest(Collection<Node> nodes){
        Rank result=null;
        for(Node node:nodes)if(node instanceof InheritanceNode group&&node.getValue()&&!node.hasExpired()&&node.getContexts().isEmpty()){
            Rank rank=ranks.get(group.getGroupName());
            if(rank!=null&&rank.order>0&&(result==null||rank.order>result.order))result=rank;
        }
        return result;
    }
    private boolean upward(Rank before,Rank after){return after!=null&&(before==null||after.order>before.order);}
    private void changed(NodeMutateEvent event){
        if(!(event.getTarget() instanceof User user)||event.getDataType()!=DataType.NORMAL||!plugin.isEnabled())return;
        UUID uuid=user.getUniqueId();String name=user.getUsername();
        Set<Node> before=Set.copyOf(event.getDataBefore()),after=Set.copyOf(event.getDataAfter());
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!config.getBoolean("enabled",true))return;
            Rank old=highest(before),next=highest(after);
            if(Objects.equals(old,next))return;
            queue(uuid,name,old,next);
        });
    }
    private void queue(UUID uuid,String name,Rank before,Rank after){
        Change change=pending.get(uuid);
        if(change==null){change=new Change(before,after,name);pending.put(uuid,change);}
        else{change.task.cancel();change.after=after;if(name!=null)change.name=name;}
        // parent set may clear and add nodes separately. Announce only the final result.
        change.task=Bukkit.getScheduler().runTaskLater(plugin,()->flush(uuid),10L);
    }
    private void flush(UUID uuid){
        Change change=pending.remove(uuid);if(change==null)return;change.task.cancel();
        if(!config.getBoolean("enabled",true)||!upward(change.before,change.after))return;
        Player subject=Bukkit.getPlayer(uuid);
        String name=subject==null?change.name:subject.getName();
        if(name==null||name.isBlank())return;
        Title title=title(name,change.after);
        for(Player viewer:Bukkit.getOnlinePlayers())show(viewer,title);
        plugin.getLogger().info("Promoção anunciada: "+name+" -> "+change.after.name);
    }
    private Title title(String name,Rank rank){
        Component badge=rank.glyph.isBlank()?Component.text("["+rank.name+"]",rank.color):Component.text(rank.glyph,NamedTextColor.WHITE);
        return Title.title(Component.text(name,rank.color).decorate(TextDecoration.BOLD),
            Component.text("se tornou ",NamedTextColor.WHITE).append(badge),
            Title.Times.times(Duration.ofMillis(Math.clamp(config.getLong("fade-in-ms",500),0,5000)),
                Duration.ofMillis(Math.clamp(config.getLong("stay-ms",3500),500,10000)),
                Duration.ofMillis(Math.clamp(config.getLong("fade-out-ms",1000),0,5000))));
    }
    private void show(Player viewer,Title title){
        viewer.showTitle(title);
        viewer.playSound(viewer.getLocation(),Sound.ENTITY_ENDER_DRAGON_GROWL,SoundCategory.MASTER,
            (float)Math.clamp(config.getDouble("sound-volume",0.8),0,2),
            (float)Math.clamp(config.getDouble("sound-pitch",1),0.5,2));
    }
    void close(){for(var subscription:subscriptions)subscription.close();for(Change change:pending.values())change.task.cancel();pending.clear();}
}
