package net.redeorbit.admin;

import java.io.File;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

final class OrbitEntrances implements Listener {
    private final JavaPlugin plugin;
    private final File file;
    private final NamespacedKey lastAnnouncement;
    private YamlConfiguration config;
    OrbitEntrances(JavaPlugin plugin){
        this.plugin=plugin;file=new File(plugin.getDataFolder(),"entradas.yml");
        lastAnnouncement=new NamespacedKey(plugin,"last_entrance_announcement");
        if(!file.exists())plugin.saveResource("entradas.yml",false);
        reload();plugin.getServer().getPluginManager().registerEvents(this,plugin);
    }
    void reload(){config=YamlConfiguration.loadConfiguration(file);}
    private String select(int kills){
        List<String> messages=config.getStringList("normal");
        int best=-1;ConfigurationSection tiers=config.getConfigurationSection("tiers");
        if(tiers!=null)for(String id:tiers.getKeys(false)){
            int threshold=tiers.getInt(id+".min-kills",-1);
            List<String> options=tiers.getStringList(id+".messages").stream().filter(s->!s.isBlank()).toList();
            if(threshold>=0&&kills>=threshold&&threshold>best&&!options.isEmpty()){best=threshold;messages=options;}
        }
        messages=messages.stream().filter(s->!s.isBlank()).toList();
        return messages.isEmpty()?"{player} chegou à Orbit.":messages.get(ThreadLocalRandom.current().nextInt(messages.size()));
    }
    private Component announcement(Player player,long now){
        long last=player.getPersistentDataContainer().getOrDefault(lastAnnouncement,PersistentDataType.LONG,0L);
        long cooldown=Math.clamp(config.getLong("cooldown-seconds",600),0L,86400L)*1000L;
        if(last>0&&now>=last&&now-last<cooldown)return null;
        int kills=Math.max(0,player.getStatistic(Statistic.PLAYER_KILLS));
        String template=select(kills);
        Component result=Component.text(template,NamedTextColor.GRAY)
            .replaceText(b->b.matchLiteral("{player}").replacement(Component.text(player.getName(),NamedTextColor.LIGHT_PURPLE)))
            .replaceText(b->b.matchLiteral("{kills}").replacement(Component.text(kills,NamedTextColor.GOLD)));
        player.getPersistentDataContainer().set(lastAnnouncement,PersistentDataType.LONG,now);
        return result;
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void join(PlayerJoinEvent event){
        if(!config.getBoolean("enabled",true)||event.joinMessage()==null)return;
        event.joinMessage(announcement(event.getPlayer(),System.currentTimeMillis()));
    }
}
