package net.redeorbit.smp;

import fr.xephi.authme.events.LoginEvent;
import net.redeorbit.smp.economy.EconomyService;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.persistence.PersistentDataType;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** One concise, persistent daily recap when an authenticated player enters the SMP. */
final class DailyDigestModule implements Listener {
    private static final ZoneId ZONE=ZoneId.of("America/Sao_Paulo");
    private final OrbitSMP plugin;
    private final EconomyService economy;
    private final NamespacedKey dayKey,sinceKey;
    private final Set<UUID> loading=new HashSet<>();

    DailyDigestModule(OrbitSMP plugin,EconomyService economy){
        this.plugin=plugin;this.economy=economy;
        dayKey=new NamespacedKey(plugin,"daily_smp_digest_day");sinceKey=new NamespacedKey(plugin,"daily_smp_digest_since");
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    @EventHandler public void authenticated(LoginEvent event){schedule(event.getPlayer());}
    @EventHandler public void changedWorld(PlayerChangedWorldEvent event){schedule(event.getPlayer());}

    private void schedule(Player player){Bukkit.getScheduler().runTaskLater(plugin,()->collect(player),6L);}
    private void collect(Player player){
        if(!player.isOnline()||!plugin.isSmpWorld(player.getWorld().getName()))return;
        UUID account=plugin.accountId(player);if(account==null||!loading.add(player.getUniqueId()))return;
        LocalDate today=LocalDate.now(ZONE);var data=player.getPersistentDataContainer();
        if(today.toString().equals(data.get(dayKey,PersistentDataType.STRING))){loading.remove(player.getUniqueId());return;}
        long since=data.getOrDefault(sinceKey,PersistentDataType.LONG,today.atStartOfDay(ZONE).toInstant().toEpochMilli());
        CompletableFuture<List<EconomyService.Entry>> commerce=economy.activitiesSince(account,since);
        CompletableFuture<List<EconomyService.ClanActivity>> clan=economy.clanActivities(account,since,80);
        CompletableFuture<EconomyService.ClanInvite> invite=economy.clanInvite(account);
        CompletableFuture<List<EconomyService.ClanRelation>> relations=economy.clanRelations(account,"ALLY");
        CompletableFuture<EconomyService.ClanTransfer> leadership=economy.clanLeadershipTransfer(account);
        CompletableFuture<List<EconomyService.Auction>> listings=economy.playerAuctions(account);
        CompletableFuture.allOf(commerce,clan,invite,relations,leadership,listings).whenComplete((ignored,error)->main(()->{
            loading.remove(player.getUniqueId());
            if(error!=null||!player.isOnline()||!plugin.isSmpWorld(player.getWorld().getName()))return;
            long now=System.currentTimeMillis();var pdc=player.getPersistentDataContainer();pdc.set(dayKey,PersistentDataType.STRING,today.toString());pdc.set(sinceKey,PersistentDataType.LONG,now);player.saveData();
            List<String> activity=new ArrayList<>(),pending=new ArrayList<>();
            addCommerce(activity,commerce.join());
            addClanActivity(activity,clan.join());
            EconomyService.ClanInvite pendingInvite=invite.join();
            if(pendingInvite!=null&&pendingInvite.expiresAt()>now)pending.add("Convite de clã: "+pendingInvite.clanName()+" — aceite com /clan entrar "+pendingInvite.clanName());
            for(var relation:relations.join())if(relation.status().equals("PENDING")&&relation.incoming())pending.add("Pedido de aliança: "+relation.clanName()+" — aceite com /clan aliança aceitar "+relation.clanName());
            EconomyService.ClanTransfer transfer=leadership.join();
            if(transfer!=null&&transfer.expiresAt()>now)pending.add("Transferência de liderança de "+transfer.clanName()+" aguardando sua resposta.");
            if(!listings.join().isEmpty())pending.add("Anúncios do leilão ativos, ainda sem comprador: "+listings.join().size()+" (/ah meus).");
            if(activity.isEmpty()&&pending.isEmpty())return;
            plugin.tell(player,"<dark_purple><bold>Resumo do SMP:</bold>");
            if(!activity.isEmpty()){plugin.tell(player,"<light_purple>Enquanto você estava fora:");for(String line:activity)plugin.tell(player,"<gray>• <white>"+line);}
            if(!pending.isEmpty()){plugin.tell(player,"<light_purple>Pendências:");for(String line:pending)plugin.tell(player,"<gray>• <white>"+line);}
        }));
    }

    private void addCommerce(List<String> lines,List<EconomyService.Entry> entries){
        long sales=0,salesValue=0,purchases=0,purchaseValue=0;
        for(var entry:entries)switch(entry.type()){
            case "VENDA_MERCADO","VENDA_LEILAO"->{sales++;salesValue=Math.addExact(salesValue,Math.max(0,entry.cents()));}
            case "COMPRA_MERCADO","COMPRA_LEILAO","COMPRA_LEILAO_CLA"->{purchases++;purchaseValue=Math.addExact(purchaseValue,Math.abs(entry.cents()));}
            default->{ }
        }
        if(sales>0)lines.add(sales+" venda(s) concluída(s): +"+plugin.formatMoney(salesValue)+".");
        if(purchases>0)lines.add(purchases+" compra(s) concluída(s): -"+plugin.formatMoney(purchaseValue)+".");
    }

    private void addClanActivity(List<String> lines,List<EconomyService.ClanActivity> activities){
        int shown=0;
        for(var activity:activities){
            if(shown>=8)break;
            String line=switch(activity.type()){
                case "CLAN_CREATED"->activity.actorName()+" criou o clã "+activity.targetName()+".";
                case "MEMBER_JOINED"->activity.targetName()+" entrou no clã.";
                case "MEMBER_LEFT"->activity.targetName()+" saiu do clã.";
                case "MEMBER_KICKED"->activity.targetName()+" foi removido por "+activity.actorName()+".";
                case "ROLE_CHANGED"->activity.targetName()+" teve o cargo alterado: "+role(activity.detail().split(" -> ",2)[0])+" para "+role(activity.detail().split(" -> ",2).length>1?activity.detail().split(" -> ",2)[1]:"")+".";
                case "ALLY_ADDED"->"Aliança adicionada: "+activity.targetName()+".";
                default->null;
            };
            if(line!=null){lines.add(line);shown++;}
        }
        long more=activities.stream().filter(a->Set.of("CLAN_CREATED","MEMBER_JOINED","MEMBER_LEFT","MEMBER_KICKED","ROLE_CHANGED","ALLY_ADDED").contains(a.type())).count()-shown;
        if(more>0)lines.add("E mais "+more+" movimentação(ões) no clã.");
    }
    private String role(String raw){return switch(raw){case "LEADER"->"Líder";case "COLEADER"->"Vice-líder";case "OFFICER"->"Oficial";case "MEMBER"->"Membro";default->raw;};}
    private void main(Runnable action){if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,action);}
}
