package net.redeorbit.smp.souls;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.projectiles.ProjectileSource;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadLocalRandom;

/** PvP soul and combat statistics; environmental deaths never award souls. */
public final class SoulModule implements Listener,CommandExecutor {
    private final OrbitSMP plugin;private final EconomyService store;private final Map<UUID,Damage> lastHit=new ConcurrentHashMap<>();
    public SoulModule(OrbitSMP plugin,EconomyService store){this.plugin=plugin;this.store=store;for(String command:List.of("souls","soulstop"))Objects.requireNonNull(plugin.getCommand(command),command).setExecutor(this);Bukkit.getPluginManager().registerEvents(this,plugin);}

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void damage(EntityDamageByEntityEvent event){if(!(event.getEntity() instanceof Player victim)||!plugin.isSmpWorld(victim.getWorld().getName()))return;Player attacker=null;Entity damager=event.getDamager();if(damager instanceof Player p)attacker=p;else if(damager instanceof Projectile projectile){ProjectileSource source=projectile.getShooter();if(source instanceof Player p)attacker=p;}if(attacker==null||attacker.getUniqueId().equals(victim.getUniqueId())||!plugin.isSmpWorld(attacker.getWorld().getName())||plugin.isAdminModeActive(attacker))return;UUID account=plugin.accountId(attacker);if(account!=null)lastHit.put(victim.getUniqueId(),new Damage(account,attacker.getName(),System.currentTimeMillis()));}
    @EventHandler public void death(PlayerDeathEvent event){Player victim=event.getEntity();Damage damage=lastHit.remove(victim.getUniqueId());if(!plugin.isSmpWorld(victim.getWorld().getName())||plugin.isAdminModeActive(victim))return;UUID victimId=plugin.accountId(victim);if(victimId==null)return;long window=Math.max(0,plugin.getConfig().getLong("souls.assist-window-seconds",90))*1000L;UUID killer=null;String killerName="";boolean valid=damage!=null&&System.currentTimeMillis()-damage.at()<=window&&!damage.account().equals(victimId);if(valid){killer=damage.account();killerName=damage.name();}
        UUID deathId=UUID.randomUUID();long reward=range("souls.player-range",10,40);long cooldown=Math.max(0,plugin.getConfig().getLong("souls.same-pair-cooldown-minutes",10))*60_000L;UUID finalKiller=killer;String finalKillerName=killerName;
        store.recordDeath(deathId,victimId,victim.getName(),killer,killerName,reward,cooldown).whenComplete((result,error)->main(victim,()->{if(error!=null){fail(error);return;}if(!result.processed())return;
            if(finalKiller==null){plugin.tell(victim,"<gray>Você morreu. Nenhuma alma foi atribuída: não houve um abate PvP válido.");return;}
            Player attacker=Bukkit.getPlayer(finalKiller);plugin.tell(victim,"<red>Você foi derrotado por <white>"+finalKillerName+"<red>.");if(attacker!=null){if(result.soulAwarded())plugin.tell(attacker,"<light_purple>+"+reward+" alma(s)! <gray>Total: <white>"+result.killerStats().souls());else plugin.tell(attacker,"<gray>Abate contado; almas desse adversário estão em espera contra farming.");}
        }));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void entityDeath(EntityDeathEvent event){if(event.getEntity() instanceof Player||!plugin.isSmpWorld(event.getEntity().getWorld().getName()))return;Player killer=event.getEntity().getKiller();if(killer==null||plugin.isAdminModeActive(killer)||!plugin.isSmpWorld(killer.getWorld().getName()))return;UUID account=plugin.accountId(killer);if(account==null)return;if(event.getEntity() instanceof org.bukkit.entity.ArmorStand)return;String type=event.getEntity().getType().name();boolean hostile=event.getEntity() instanceof org.bukkit.entity.Enemy;long reward=plugin.getConfig().isList("souls.mob-drop-values."+type)?roll("souls.mob-drop-values."+type,List.of()):range(hostile?"souls.hostile-range":"souls.passive-range",hostile?5:1,hostile?10:5);if(reward<=0)return;store.awardEntitySouls(account,killer.getName(),reward).whenComplete((stats,error)->main(killer,()->{if(error!=null){fail(error);return;}plugin.tell(killer,"<light_purple>+"+reward+" eco(s)! <gray>Total: <white>"+stats.souls());}));}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){if(!(sender instanceof Player p)){sender.sendMessage("Use esse comando dentro do jogo.");return true;}if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Almas só existem no modo SMP.");return true;}UUID id=plugin.accountId(p);if(id==null){plugin.tell(p,"<red>Entre com sua conta para consultar suas almas.");return true;}
        if(command.getName().equalsIgnoreCase("soulstop")){int page=1;try{if(args.length>1)throw new NumberFormatException();if(args.length==1)page=Math.max(1,Integer.parseInt(args[0]));}catch(NumberFormatException e){plugin.tell(p,"<red>Uso: /soulstop [página].");return true;}final int currentPage=page;int offset=(currentPage-1)*10;store.topSouls(10,offset).whenComplete((rows,error)->main(p,()->{if(error!=null){fail(error);return;}plugin.tell(p,"<light_purple><bold>Ranking de Almas · página "+currentPage);if(rows.isEmpty()){plugin.tell(p,"<gray>Nenhum resultado nesta página.");return;}int rank=offset+1;for(var row:rows)plugin.tell(p,"<dark_gray>"+(rank++)+". <white>"+row.name()+" <light_purple>· "+row.souls()+" almas <gray>· "+row.kills()+" abates");}));return true;}
        store.soulStats(id,p.getName()).whenComplete((stats,error)->main(p,()->{if(error!=null){fail(error);return;}plugin.tell(p,"<light_purple><bold>Suas estatísticas de PvP");plugin.tell(p,"<gray>Almas: <light_purple>"+stats.souls());plugin.tell(p,"<gray>Abates: <white>"+stats.kills()+" <dark_gray>· <gray>Mortes: <white>"+stats.deaths());plugin.tell(p,"<gray>Sequência: <white>"+stats.streak()+" <dark_gray>· <gray>Recorde: <white>"+stats.bestStreak());}));return true;
    }
    private void main(Player p,Runnable task){if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())task.run();});}
    private void fail(Throwable error){Throwable cause=error instanceof CompletionException&&error.getCause()!=null?error.getCause():error;plugin.getLogger().warning("Falha ao registrar almas: "+cause.getMessage());}
    /** Random whole value between the two numbers saved at the path; the defaults apply when the config is missing or invalid. */
    private long range(String path,int defaultMin,int defaultMax){List<Integer> values=plugin.getConfig().getIntegerList(path);int min=values.size()==2?values.get(0):defaultMin,max=values.size()==2?values.get(1):defaultMax;min=Math.max(0,min);max=Math.max(min,max);return ThreadLocalRandom.current().nextInt(min,max+1);}
    private long roll(String path,List<Integer> fallback){List<Integer> values=plugin.getConfig().getIntegerList(path);if(values.isEmpty())values=fallback;if(values.isEmpty())return 0;return Math.max(0,values.get(ThreadLocalRandom.current().nextInt(values.size())));}
    private record Damage(UUID account,String name,long at){}
}
