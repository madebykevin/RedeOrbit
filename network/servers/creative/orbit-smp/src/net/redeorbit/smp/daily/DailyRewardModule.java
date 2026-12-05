package net.redeorbit.smp.daily;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletionException;

/** Persistent daily rewards, with rank-selected payouts and mailbox-backed items. */
public final class DailyRewardModule implements Listener {
    private final OrbitSMP plugin;
    private final EconomyService economy;
    private final File file;
    private YamlConfiguration config;

    public DailyRewardModule(OrbitSMP plugin,EconomyService economy){this.plugin=plugin;this.economy=economy;file=new File(plugin.getDataFolder(),"daily.yml");plugin.saveResource("daily.yml",false);reload();Objects.requireNonNull(plugin.getCommand("daily")).setExecutor(this::command);Bukkit.getPluginManager().registerEvents(this,plugin);}

    private boolean command(CommandSender sender,Command command,String label,String[] args){
        if(!(sender instanceof Player p)){sender.sendMessage("Use esse comando dentro do jogo.");return true;}
        if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Recompensas diárias só funcionam no modo SMP.");return true;}
        if(!config.getBoolean("enabled",true)){plugin.tell(p,"<gray>As recompensas diárias estão desativadas.");return true;}
        UUID account=plugin.accountId(p);if(account==null){plugin.tell(p,"<red>Entre com sua conta antes de resgatar a recompensa.");return true;}
        Reward reward=rewardFor(p);long cooldown=Math.multiplyExact(Math.max(1,Math.min(720,config.getLong("cooldown-hours",24))),3_600_000L);
        List<byte[]> items;long money;
        try{money=parseMoney(reward.money);items=parseItems(reward.items);long max=parseMoney(config.getString("max-money","1000.00"));if(money>max)throw new IllegalArgumentException("recompensa maior que o limite");if(money==0&&items.isEmpty())throw new IllegalArgumentException("recompensa vazia");}
        catch(Exception e){plugin.getLogger().warning("Recompensa diária inválida ("+reward.id+"): "+e.getMessage());plugin.tell(p,"<red>A recompensa diária está configurada incorretamente. Avise a equipe.");return true;}
        economy.claimDaily(account,p.getName(),cooldown,money,items).whenComplete((result,error)->main(()->{if(!p.isOnline())return;if(error!=null){Throwable cause=error instanceof CompletionException&&error.getCause()!=null?error.getCause():error;plugin.getLogger().warning("Falha ao resgatar recompensa diária: "+cause.getMessage());plugin.tell(p,"<red>Não foi possível resgatar. Tente novamente.");return;}if(!result.claimed()){plugin.tell(p,"<yellow>Você já resgatou hoje. Volte em <white>"+formatRemaining(result.nextClaimAt()-System.currentTimeMillis())+"<yellow>.");return;}if(reward.ethers()>0&&!plugin.ethers().deposit(account,reward.ethers()))plugin.getLogger().warning("Falha ao creditar Éteres da recompensa diária para "+p.getName());plugin.tell(p,"<green>Recompensa diária resgatada: <white>"+plugin.formatMoney(result.rewardCents())+"<green>, <light_purple>"+reward.ethers()+" Éteres<green> e itens enviados para sua caixa.");plugin.claimSmpMail(p);}));
        return true;
    }

    public boolean handleAdmin(CommandSender sender,String[] args){if(args.length!=2||!args[0].equalsIgnoreCase("daily")||!args[1].equalsIgnoreCase("reload"))return false;if(!sender.hasPermission("orbitsmp.admin.daily")){plugin.tell(sender,"<red>Você não tem permissão para administrar recompensas.");return true;}reload();plugin.tell(sender,"<green>Recompensas recarregadas.");return true;}
    private void reload(){config=YamlConfiguration.loadConfiguration(file);}
    private Reward rewardFor(Player p){var section=config.getConfigurationSection("rewards");if(section==null)return new Reward("default","0.00",List.of(),25);List<Reward> allowed=new ArrayList<>();for(String id:section.getKeys(false)){String permission=config.getString("rewards."+id+".permission","");if(id.equalsIgnoreCase("default")||permission.isBlank()||p.hasPermission(permission))allowed.add(new Reward(id,config.getString("rewards."+id+".money","0.00"),config.getStringList("rewards."+id+".items"),config.getLong("rewards."+id+".ethers",25),config.getInt("rewards."+id+".priority",0)));}return allowed.stream().max(Comparator.comparingInt(Reward::priority)).orElseGet(()->new Reward("default","0.00",List.of(),25));}
    private long parseMoney(String text){return new BigDecimal(text.replace(',','.')).setScale(2,RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();}
    private List<byte[]> parseItems(List<String> entries){List<byte[]> out=new ArrayList<>();for(String entry:entries){String[] parts=entry.split(":",2);if(parts.length!=2)throw new IllegalArgumentException("Use MATERIAL:quantidade");Material material=Material.matchMaterial(parts[0].trim());int amount=Integer.parseInt(parts[1].trim());if(material==null||!material.isItem()||amount<1||amount>4096)throw new IllegalArgumentException("Item ou quantidade inválida: "+entry);int remaining=amount;while(remaining>0){int stack=Math.min(material.getMaxStackSize(),remaining);out.add(new ItemStack(material,stack).serializeAsBytes());remaining-=stack;}}return out;}
    private String formatRemaining(long millis){long seconds=Math.max(0,(millis+999)/1000);long hours=seconds/3600,minutes=(seconds%3600)/60,remaining=seconds%60;if(hours>=24)return (hours/24)+"d "+(hours%24)+"h";if(hours>0)return hours+"h "+minutes+"m";return minutes+"m "+remaining+"s";}
    private void main(Runnable r){if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,r);}
    private record Reward(String id,String money,List<String> items,long ethers,int priority){Reward(String id,String money,List<String> items,long ethers){this(id,money,items,ethers,0);}}
}
