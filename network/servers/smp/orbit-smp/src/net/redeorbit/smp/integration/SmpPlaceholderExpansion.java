package net.redeorbit.smp.integration;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import net.redeorbit.smp.economy.WalletModule;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Cached, non-blocking PlaceholderAPI values for the TAB SMP sidebar. */
public final class SmpPlaceholderExpansion extends PlaceholderExpansion {
    private final OrbitSMP plugin;
    private final EconomyService economy;
    private final WalletModule wallet;
    private final Map<UUID,Values> cache=new ConcurrentHashMap<>();
    private BukkitTask updater;
    private volatile int online;

    public SmpPlaceholderExpansion(OrbitSMP plugin,EconomyService economy,WalletModule wallet){this.plugin=plugin;this.economy=economy;this.wallet=wallet;}
    public void start(){if(!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI"))return;if(!register()){plugin.getLogger().warning("Não foi possível registrar placeholders SMP no PlaceholderAPI.");return;}updater=Bukkit.getScheduler().runTaskTimer(plugin,this::refresh,20L,40L);}
    public void close(){if(updater!=null)updater.cancel();unregister();cache.clear();}
    private void refresh(){Set<UUID> present=new HashSet<>();int count=0;for(Player p:Bukkit.getOnlinePlayers())if(plugin.isSmpWorld(p.getWorld().getName())){count++;UUID accountId=plugin.accountId(p);if(accountId==null)continue;UUID playerId=p.getUniqueId();present.add(playerId);Values current=cache.computeIfAbsent(playerId,k->new Values());current.balance=plugin.formatMoney(0);current.balanceTab=plugin.formatTabMoney(0);economy.balance(accountId,p.getName()).whenComplete((value,error)->{if(error==null){current.balance=plugin.formatMoney(value);current.balanceTab=plugin.formatTabMoney(value);}});economy.soulStats(accountId,p.getName()).whenComplete((stats,error)->{if(error==null){current.souls=Long.toString(stats.souls());current.kills=Long.toString(stats.kills());current.deaths=Long.toString(stats.deaths());current.streak=Long.toString(stats.streak());}});economy.clanDetails(accountId).whenComplete((clan,error)->{if(error==null){current.clan=clan==null?"-":clan.name();current.clanTag=clan==null?"-":clan.tag();current.clanBalanceTab=clan==null?"0":plugin.formatTabMoney(clan.bankCents());String color=clan==null?"#AA00AA":clan.color();if(color==null||!color.matches("#[0-9A-Fa-f]{6}"))color="#AA00AA";current.clanTagColored=clan==null?"-":"&#"+color.substring(1).toUpperCase(Locale.ROOT)+"["+clan.tag()+"]";}});}online=count;cache.keySet().removeIf(id->!present.contains(id));}
    @Override public String getIdentifier(){return "orbitsmp";}
    @Override public String getAuthor(){return "Rede Orbit";}
    @Override public String getVersion(){return plugin.getDescription().getVersion();}
    @Override public boolean persist(){return true;}
    @Override public String onRequest(OfflinePlayer player,String params){if(params.equalsIgnoreCase("online"))return Integer.toString(online);if(player==null)return "-";String key=params.toLowerCase(Locale.ROOT);if(key.startsWith("quest_")&&plugin.questModule()!=null)return plugin.questModule().placeholder(player.getUniqueId(),key);if(key.startsWith("wallet_")&&wallet!=null)return wallet.placeholder(player.getUniqueId(),key);Player onlinePlayer=Bukkit.getPlayer(player.getUniqueId());if(key.equals("clan_prefix")){if(onlinePlayer==null||!plugin.isSmpWorld(onlinePlayer.getWorld().getName()))return "";Values clanValues=cache.get(player.getUniqueId());return clanValues==null||clanValues.clanTag.equals("-")||clanValues.clanTag.isBlank()?"":"<light_purple>["+clanValues.clanTag+"]</light_purple> ";}Values value=cache.get(player.getUniqueId());if(value==null)return switch(key){case "balance"->plugin.formatMoney(0);case "balance_tab"->plugin.formatTabMoney(0);case "clan_balance_tab"->"0";case "souls","kills","deaths","streak"->"0";case "clan","clan_tag","clan_tag_color"->"-";default->null;};return switch(key){case "balance"->value.balance;case "balance_tab"->value.balanceTab;case "clan_balance_tab"->value.clanBalanceTab;case "souls"->value.souls;case "kills"->value.kills;case "deaths"->value.deaths;case "streak"->value.streak;case "clan"->value.clan;case "clan_tag"->value.clanTag;case "clan_tag_color"->value.clanTagColored;default->null;};}
    private static final class Values{volatile String balance="0",balanceTab="0 Lum",clanBalanceTab="0",souls="0",kills="0",deaths="0",streak="0",clan="-",clanTag="-",clanTagColored="-";}
}
