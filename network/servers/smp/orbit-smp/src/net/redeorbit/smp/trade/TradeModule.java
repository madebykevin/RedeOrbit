package net.redeorbit.smp.trade;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import net.redeorbit.smp.integration.OrbitMenuApi;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.CompletionException;

/** Confirmed two-party item and coin trades with persistent final settlement. */
public final class TradeModule implements Listener {
    private final OrbitSMP plugin;
    private final EconomyService economy;
    private final Map<UUID,Invite> invites=new HashMap<>();
    private final Map<UUID,Trade> sessions=new HashMap<>();

    public TradeModule(OrbitSMP plugin,EconomyService economy){this.plugin=plugin;this.economy=economy;Objects.requireNonNull(plugin.getCommand("trade")).setExecutor(this::command);setupCustomMenu();Bukkit.getPluginManager().registerEvents(this,plugin);}

    private void setupCustomMenu(){OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available())return;api.registerAction("orbit.smp.trade.offer",(p,value)->tradeOfferAction(p,value));api.registerItemRenderer("orbit.smp.trade.offer",(p,value)->tradeOfferItem(p,value));api.registerAction("orbit.smp.trade.confirm",(p,value)->tradeConfirmAction(p,value));api.registerItemRenderer("orbit.smp.trade.confirm",(p,value)->tradeConfirmItem(p,value));api.registerAction("orbit.smp.trade.status",(p,value)->true);api.registerItemRenderer("orbit.smp.trade.status",(p,value)->tradeStatusItem(p));api.registerAction("orbit.smp.trade.button",(p,value)->tradeButton(p,value));api.registerClickHandler("smp_trade",this::tradeInventoryClick);
        if(api.has("smp_trade"))return;if(!api.create("smp_trade","<dark_purple>Troca segura",6))return;
        for(int slot=0;slot<18;slot++){api.set("smp_trade",slot,"PAPER",1,"",List.of());api.action("smp_trade",slot,"left","CUSTOM","orbit.smp.trade.offer|"+slot);}
        for(int slot=27;slot<45;slot++){api.set("smp_trade",slot,"PAPER",1,"",List.of());api.action("smp_trade",slot,"left","CUSTOM","orbit.smp.trade.offer|"+slot);}
        api.set("smp_trade",20,"GREEN_STAINED_GLASS_PANE",1,"<green>Confirmar",List.of());api.action("smp_trade",20,"left","CUSTOM","orbit.smp.trade.confirm|a");
        api.set("smp_trade",22,"PAPER",1,"<light_purple>Resumo da troca",List.of());api.action("smp_trade",22,"left","CUSTOM","orbit.smp.trade.status|info");
        api.set("smp_trade",24,"GREEN_STAINED_GLASS_PANE",1,"<green>Confirmar",List.of());api.action("smp_trade",24,"left","CUSTOM","orbit.smp.trade.confirm|b");
        api.set("smp_trade",46,"CHEST",1,"<aqua>Oferecer item da mão",List.of("<gray>Coloque na mão principal","<yellow>Clique para adicionar à troca"));api.action("smp_trade",46,"left","CUSTOM","orbit.smp.trade.button|deposit");
        api.set("smp_trade",48,"GOLD_INGOT",1,"<gold>Oferta em Lumens",List.of("<gray>Use /trade money <valor>"));api.action("smp_trade",48,"left","CUSTOM","orbit.smp.trade.button|money");
        api.set("smp_trade",49,"BARRIER",1,"<red>Cancelar troca",List.of());api.action("smp_trade",49,"left","CUSTOM","orbit.smp.trade.button|cancel");
    }
    private boolean tradeInventoryClick(Player p,InventoryClickEvent e){Trade t=sessions.get(p.getUniqueId());if(t==null)return false;int top=e.getView().getTopInventory().getSize();if(e.getRawSlot()<top)return false;e.setCancelled(true);if(e.getClickedInventory()!=p.getInventory()||t.finished||t.settling)return true;int slot=e.getSlot();if(slot<0||slot>=36)return true;if(e.isShiftClick()||e.getClick()==ClickType.LEFT||e.getClick()==ClickType.RIGHT)offerAt(t,p,slot,e.getCurrentItem());return true;}
    private boolean tradeOfferAction(Player p,String value){Trade t=sessions.get(p.getUniqueId());if(t==null||t.finished||t.settling)return true;int slot;try{slot=Integer.parseInt(value);}catch(NumberFormatException ex){return true;}int start=t.a.equals(p.getUniqueId())?0:27;if(slot>=start&&slot<start+18)withdraw(t,p,slot);return true;}
    private ItemStack tradeOfferItem(Player p,String value){Trade t=sessions.get(p.getUniqueId());if(t==null)return new ItemStack(Material.AIR);try{int slot=Integer.parseInt(value);ItemStack offer=t.inventory.getItem(slot);return offer==null?new ItemStack(Material.AIR):offer.clone();}catch(Exception ex){return new ItemStack(Material.AIR);}}
    private boolean tradeConfirmAction(Player p,String value){Trade t=sessions.get(p.getUniqueId());if(t==null||t.finished||t.settling)return true;boolean isA=t.a.equals(p.getUniqueId());if(value.equals(isA?"a":"b"))confirm(t,p);return true;}
    private ItemStack tradeConfirmItem(Player p,String value){Trade t=sessions.get(p.getUniqueId());boolean confirmed=t!=null&&(value.equals("a")?t.confirmA:t.confirmB);return button(confirmed?Material.LIME_STAINED_GLASS_PANE:Material.GREEN_STAINED_GLASS_PANE,confirmed?"<green>Confirmado":"<green>Confirmar");}
    private ItemStack tradeStatusItem(Player p){Trade t=sessions.get(p.getUniqueId());ItemStack item=button(Material.PAPER,"<light_purple>Troca Orbit SMP");if(t==null)return item;ItemMeta meta=item.getItemMeta();meta.lore(List.of(plugin.mm("<gray>"+t.playerA.getName()+" oferece <white>"+plugin.formatMoney(t.aPays)),plugin.mm("<gray>"+t.playerB.getName()+" oferece <white>"+plugin.formatMoney(t.bPays)),plugin.mm("<yellow>Use /trade money <valor> para incluir Lumens."),plugin.mm("<red>/trade cancel cancela a troca.")));item.setItemMeta(meta);return item;}
    private boolean tradeButton(Player p,String value){Trade t=sessions.get(p.getUniqueId());if(t==null)return true;if(value.equals("cancel")){cancel(t,"<yellow>Troca cancelada.");return true;}if(value.equals("deposit")){int slot=p.getInventory().getHeldItemSlot();offerAt(t,p,slot,p.getInventory().getItem(slot));return true;}if(value.equals("money")){plugin.tell(p,"<yellow>Defina oferta em moedas com <white>/trade money <valor><yellow>.");return true;}return true;}

    private boolean command(org.bukkit.command.CommandSender sender,org.bukkit.command.Command command,String label,String[] args){
        if(!(sender instanceof Player p)){sender.sendMessage("Use esse comando dentro do jogo.");return true;}
        if(!plugin.getConfig().getBoolean("trade.enabled",true)){plugin.tell(p,"<red>As trocas estão desativadas neste momento.");return true;}
        if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Trocas só funcionam no modo SMP.");return true;}
        UUID account=plugin.accountId(p);if(account==null){plugin.tell(p,"<red>Entre com sua conta antes de negociar.");return true;}
        String sub=args.length==0?"":args[0].toLowerCase(Locale.ROOT);
        if(sub.equals("accept")||sub.equals("aceitar")){accept(p);return true;}
        if(sub.equals("deny")||sub.equals("recusar")){deny(p);return true;}
        if(sub.equals("cancel")||sub.equals("cancelar")){Trade t=sessions.get(p.getUniqueId());if(t==null)plugin.tell(p,"<gray>Você não está em uma troca.");else cancel(t,"<yellow>Troca cancelada.");return true;}
        if(sub.equals("money")||sub.equals("dinheiro")){setMoney(p,args);return true;}
        if(args.length!=1){plugin.tell(p,"<light_purple>Uso: /trade <jogador>, /trade accept|deny|cancel ou /trade money <valor>.");return true;}
        invite(p,args[0]);return true;
    }

    private void invite(Player sender,String targetName){
        Player target=Bukkit.getPlayerExact(targetName);if(target==null||target.equals(sender)||!target.isOnline()){plugin.tell(sender,"<red>Jogador não encontrado ou inválido.");return;}
        UUID senderAccount=plugin.accountId(sender),targetAccount=plugin.accountId(target);if(senderAccount==null||targetAccount==null){plugin.tell(sender,"<red>Os dois jogadores precisam estar autenticados.");return;}
        if(!plugin.isSmpWorld(target.getWorld().getName())||sameWorldRequired()&&!sender.getWorld().equals(target.getWorld())){plugin.tell(sender,sameWorldRequired()?"<red>Os dois jogadores precisam estar no mesmo mundo SMP.":"<red>Esse jogador não está em um mundo SMP.");return;}
        if(sessions.containsKey(sender.getUniqueId())||sessions.containsKey(target.getUniqueId())||blocked(sender)||blocked(target)){plugin.tell(sender,"<red>Você ou esse jogador não pode iniciar uma troca agora.");return;}
        int seconds=Math.max(10,Math.min(120,plugin.getConfig().getInt("trade.invite-seconds",60)));Invite invite=new Invite(sender.getUniqueId(),target.getUniqueId(),senderAccount,targetAccount,System.currentTimeMillis()+seconds*1000L);invites.put(target.getUniqueId(),invite);
        plugin.tell(sender,"<green>Pedido de troca enviado para <white>"+target.getName()+"<green>.");plugin.tell(target,"<light_purple>"+sender.getName()+" quer trocar com você. Use <white>/trade accept<light_purple> ou <white>/trade deny<light_purple> ("+seconds+" segundos).");
        Bukkit.getScheduler().runTaskLater(plugin,()->{if(invites.remove(target.getUniqueId(),invite)){if(sender.isOnline())plugin.tell(sender,"<gray>Pedido de troca expirou.");if(target.isOnline())plugin.tell(target,"<gray>Pedido de troca expirou.");}},seconds*20L);
    }
    private void accept(Player target){Invite invite=invites.remove(target.getUniqueId());if(invite==null||invite.expiresAt<System.currentTimeMillis()){plugin.tell(target,"<red>Você não tem pedido de troca válido.");return;}Player sender=Bukkit.getPlayer(invite.sender);if(sender==null||!sender.isOnline()||!plugin.isSmpWorld(target.getWorld().getName())||!plugin.isSmpWorld(sender.getWorld().getName())||sessions.containsKey(sender.getUniqueId())||sessions.containsKey(target.getUniqueId())||blocked(sender)||blocked(target)||sameWorldRequired()&&!sender.getWorld().equals(target.getWorld())){plugin.tell(target,"<red>O pedido não pode mais ser aceito.");return;}
        Trade t=new Trade(invite.sender,target.getUniqueId(),invite.senderAccount,invite.targetAccount,sender,target);t.inventory=Bukkit.createInventory(t,54);sessions.put(t.a,t);sessions.put(t.b,t);refresh(t);plugin.tell(sender,"<green>Troca aberta com <white>"+target.getName()+"<green>. Use <white>/trade money <valor><green> para oferecer Lumens; clique em Oferecer item da mão ou mova item do inventário.");plugin.tell(target,"<green>Troca aberta com <white>"+sender.getName()+"<green>. Use <white>/trade money <valor><green> para oferecer Lumens; clique em Oferecer item da mão ou mova item do inventário.");
    }
    private void deny(Player target){Invite invite=invites.remove(target.getUniqueId());if(invite==null){plugin.tell(target,"<red>Você não tem pedido de troca válido.");return;}Player sender=Bukkit.getPlayer(invite.sender);plugin.tell(target,"<gray>Pedido de troca recusado.");if(sender!=null)plugin.tell(sender,"<gray>"+target.getName()+" recusou o pedido de troca.");}
    private void setMoney(Player p,String[] args){Trade t=sessions.get(p.getUniqueId());if(t==null||t.settling){plugin.tell(p,"<red>Você não está em uma troca ativa.");return;}if(args.length!=2){plugin.tell(p,"<light_purple>Uso: /trade money <valor|0>.");return;}long value;try{value=new BigDecimal(args[1].replace(',','.')).setScale(2,RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();}catch(Exception ex){plugin.tell(p,"<red>Valor inválido. Use até duas casas decimais.");return;}long limit;try{limit=new BigDecimal(plugin.getConfig().getString("economy.max-transfer","1000000000.00")).movePointRight(2).longValueExact();}catch(Exception e){limit=Long.MAX_VALUE;}if(value<0||value>limit){plugin.tell(p,"<red>Valor fora do limite permitido.");return;}if(t.a.equals(p.getUniqueId()))t.aPays=value;else t.bPays=value;changed(t);plugin.tell(p,"<green>Oferta em moedas atualizada: <white>"+plugin.formatMoney(value)+"<green>.");}

    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;Trade t=holder(e.getView().getTopInventory());Trade active=sessions.get(p.getUniqueId());if(t==null){if(active!=null)e.setCancelled(true);return;}e.setCancelled(true);if(t.finished||t.settling||t!=active)return;
        int raw=e.getRawSlot();boolean isA=t.a.equals(p.getUniqueId());if(raw==49){cancel(t,"<yellow>Troca cancelada.");return;}if(raw==(isA?20:24)){confirm(t,p);return;}
        int ownStart=isA?0:27,ownEnd=isA?18:45;if(raw>=ownStart&&raw<ownEnd){withdraw(t,p,raw);return;}
        if(e.getClickedInventory()==p.getInventory()&&raw>=54&&raw<90&&(e.isShiftClick()||e.getClick()==ClickType.LEFT||e.getClick()==ClickType.RIGHT)){offer(t,p,raw-54,e.getCurrentItem());}
    }
    private void offer(Trade t,Player p,int viewSlot,ItemStack item){if(item==null||item.getType().isAir())return;if(blockedItem(item)){plugin.tell(p,"<red>Itens administrativos ou de plugins não podem ser trocados.");return;}int start=t.a.equals(p.getUniqueId())?0:27,end=start+18;for(int slot=start;slot<end;slot++)if(t.inventory.getItem(slot)==null||t.inventory.getItem(slot).getType().isAir()){int inventorySlot=viewSlot<27?viewSlot+9:viewSlot-27;t.inventory.setItem(slot,item.clone());t.origin.put(slot,inventorySlot);p.getInventory().setItem(inventorySlot,null);p.updateInventory();changed(t);return;}plugin.tell(p,"<red>Seu lado da troca está cheio.");}
    private void withdraw(Trade t,Player p,int slot){ItemStack item=t.inventory.getItem(slot);if(item==null||item.getType().isAir())return;Integer origin=t.origin.get(slot);if(origin==null)return;if(p.getInventory().getItem(origin)!=null&&!p.getInventory().getItem(origin).getType().isAir()){plugin.tell(p,"<red>O espaço original do item foi ocupado; libere-o para retirar.");return;}p.getInventory().setItem(origin,item.clone());t.inventory.setItem(slot,null);t.origin.remove(slot);p.updateInventory();changed(t);}
    private void confirm(Trade t,Player p){if(blocked(p)){cancel(t,"<red>Troca cancelada porque alguém entrou em combate ou mudou de modo.");return;}if(t.a.equals(p.getUniqueId()))t.confirmA=true;else t.confirmB=true;refresh(t);plugin.tell(p,"<green>Proposta confirmada. Qualquer alteração cancela as duas confirmações.");if(t.confirmA&&t.confirmB)settle(t);}
    private void changed(Trade t){t.confirmA=false;t.confirmB=false;refresh(t);}
    private void settle(Trade t){Player a=Bukkit.getPlayer(t.a),b=Bukkit.getPlayer(t.b);if(a==null||b==null||!a.isOnline()||!b.isOnline()||!plugin.isSmpWorld(a.getWorld().getName())||!plugin.isSmpWorld(b.getWorld().getName())||sameWorldRequired()&&!a.getWorld().equals(b.getWorld())||blocked(a)||blocked(b)){cancel(t,"<red>Troca cancelada: participantes indisponíveis.");return;}t.settling=true;plugin.tell(a,"<yellow>Concluindo troca com segurança...");plugin.tell(b,"<yellow>Concluindo troca com segurança...");List<byte[]> toA=new ArrayList<>(),toB=new ArrayList<>();for(int i=27;i<45;i++)if(validItem(t.inventory.getItem(i)))toA.add(t.inventory.getItem(i).serializeAsBytes());for(int i=0;i<18;i++)if(validItem(t.inventory.getItem(i)))toB.add(t.inventory.getItem(i).serializeAsBytes());UUID id=t.id;
        economy.settlePlayerTrade(id,t.accountA,a.getName(),t.accountB,b.getName(),t.aPays,t.bPays,toA,toB).whenComplete((result,error)->main(()->{if(t.finished)return;t.settling=false;if(error!=null){if(!a.isOnline()||!b.isOnline()){cancel(t,"<yellow>Troca cancelada porque alguém saiu durante a confirmação.");return;}fail(a,error);fail(b,error);t.confirmA=false;t.confirmB=false;refresh(t);return;}if(!result.completed()){if(!a.isOnline()||!b.isOnline()){cancel(t,"<yellow>Troca cancelada porque alguém saiu durante a confirmação.");return;}plugin.tell(a,"<red>Troca não concluída: saldo insuficiente.");plugin.tell(b,"<red>Troca não concluída: saldo insuficiente.");t.confirmA=false;t.confirmB=false;refresh(t);return;}t.finished=true;sessions.remove(t.a);sessions.remove(t.b);clearOffers(t);a.saveData();b.saveData();if(a.isOnline())a.closeInventory();if(b.isOnline())b.closeInventory();if(plugin.questModule()!=null){plugin.questModule().recordTrade(a,"trade:"+id);plugin.questModule().recordTrade(b,"trade:"+id);}plugin.tell(a,"<green>Troca concluída. Itens recebidos foram enviados para <white>/ah claim<green>.");plugin.tell(b,"<green>Troca concluída. Itens recebidos foram enviados para <white>/ah claim<green>.");if(a.isOnline())plugin.claimSmpMail(a);if(b.isOnline())plugin.claimSmpMail(b);}));
    }

    @EventHandler public void close(InventoryCloseEvent e){if(!(e.getPlayer() instanceof Player p))return;Trade t=sessions.get(p.getUniqueId());if(t!=null&&!t.finished&&!t.settling&&!t.refreshing)cancel(t,"<yellow>Troca cancelada porque alguém fechou o menu.");}
    @EventHandler public void drag(InventoryDragEvent e){if(holder(e.getView().getTopInventory())!=null||e.getWhoClicked() instanceof Player p&&sessions.containsKey(p.getUniqueId()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void damage(EntityDamageEvent e){if(e.getEntity() instanceof Player p){Trade t=sessions.get(p.getUniqueId());if(t!=null&&!t.settling)cancel(t,"<red>Troca cancelada ao receber dano.");}}
    @EventHandler public void quit(PlayerQuitEvent e){Trade t=sessions.get(e.getPlayer().getUniqueId());if(t!=null&&!t.settling)cancel(t,"<yellow>Troca cancelada porque alguém saiu.");invites.remove(e.getPlayer().getUniqueId());invites.values().removeIf(i->i.sender.equals(e.getPlayer().getUniqueId()));}
    @EventHandler public void teleport(PlayerTeleportEvent e){Trade t=sessions.get(e.getPlayer().getUniqueId());if(t!=null&&!t.settling)cancel(t,"<yellow>Troca cancelada por teletransporte.");}
    @EventHandler public void drop(PlayerDropItemEvent e){if(sessions.containsKey(e.getPlayer().getUniqueId()))e.setCancelled(true);}
    @EventHandler public void pickup(EntityPickupItemEvent e){if(e.getEntity() instanceof Player p&&sessions.containsKey(p.getUniqueId()))e.setCancelled(true);}
    @EventHandler public void interact(PlayerInteractEvent e){if(sessions.containsKey(e.getPlayer().getUniqueId()))e.setCancelled(true);}
    @EventHandler public void swap(PlayerSwapHandItemsEvent e){if(sessions.containsKey(e.getPlayer().getUniqueId()))e.setCancelled(true);}

    private void cancel(Trade t,String message){if(t.finished||t.settling)return;t.finished=true;sessions.remove(t.a);sessions.remove(t.b);for(var entry:new HashMap<>(t.origin).entrySet()){ItemStack item=t.inventory.getItem(entry.getKey());if(item==null||item.getType().isAir())continue;boolean isA=entry.getKey()<18;Player owner=isA?t.playerA:t.playerB;UUID account=isA?t.accountA:t.accountB;int original=entry.getValue();if(!owner.isOnline()){queueReturn(account,owner,item);continue;}if(owner.getInventory().getItem(original)==null||owner.getInventory().getItem(original).getType().isAir())owner.getInventory().setItem(original,item.clone());else {Map<Integer,ItemStack> left=owner.getInventory().addItem(item.clone());for(ItemStack remaining:left.values())queueReturn(account,owner,remaining);}}t.origin.clear();for(int i=0;i<54;i++)t.inventory.setItem(i,null);Player a=t.playerA,b=t.playerB;if(a.isOnline()){a.saveData();plugin.tell(a,message);a.closeInventory();}if(b.isOnline()){b.saveData();plugin.tell(b,message);b.closeInventory();}}
    private void queueReturn(UUID account,Player owner,ItemStack item){economy.queueMailboxItem(account,owner.getName(),"Retorno de troca cancelada",item.serializeAsBytes()).whenComplete((ok,error)->main(()->{if(error!=null)plugin.getLogger().severe("Falha ao devolver item de troca para "+owner.getName()+": "+error.getMessage());else if(owner.isOnline())plugin.claimSmpMail(owner);}));}
    private void clearOffers(Trade t){t.origin.clear();for(int i=0;i<18;i++)t.inventory.setItem(i,null);for(int i=27;i<45;i++)t.inventory.setItem(i,null);}
    private void refresh(Trade t){if(t.finished)return;OrbitMenuApi api=plugin.customMenus();if(api!=null&&api.available()&&api.has("smp_trade")){t.refreshing=true;if(t.playerA.isOnline())api.open(t.playerA,"smp_trade");if(t.playerB.isOnline())api.open(t.playerB,"smp_trade");t.refreshing=false;return;}t.inventory.setItem(20,button(t.confirmA?Material.LIME_STAINED_GLASS_PANE:Material.GREEN_STAINED_GLASS_PANE,(t.confirmA?"<green>Confirmado":"<green>Confirmar")+" <gray>"+t.playerA.getName()));t.inventory.setItem(24,button(t.confirmB?Material.LIME_STAINED_GLASS_PANE:Material.GREEN_STAINED_GLASS_PANE,(t.confirmB?"<green>Confirmado":"<green>Confirmar")+" <gray>"+t.playerB.getName()));ItemStack status=button(Material.PAPER,"<light_purple>Troca Orbit SMP");ItemMeta meta=status.getItemMeta();meta.lore(List.of(plugin.mm("<gray>"+t.playerA.getName()+" oferece <white>"+plugin.formatMoney(t.aPays)),plugin.mm("<gray>"+t.playerB.getName()+" oferece <white>"+plugin.formatMoney(t.bPays)),plugin.mm("<yellow>Use /trade money <valor> para incluir moedas."),plugin.mm("<red>/trade cancel cancela a troca.")));status.setItemMeta(meta);t.inventory.setItem(22,status);t.inventory.setItem(49,button(Material.BARRIER,"<red>Cancelar troca"));}
    private ItemStack button(Material m,String name){ItemStack item=new ItemStack(m);ItemMeta meta=item.getItemMeta();meta.displayName(plugin.mm(name));item.setItemMeta(meta);return item;}
    private boolean blocked(Player p){return plugin.getConfig().getBoolean("trade.block-admin-mode",true)&&plugin.isAdminModeActive(p)||plugin.getConfig().getBoolean("trade.block-combat",true)&&plugin.teleportModule().isInCombat(p);}
    private boolean sameWorldRequired(){return plugin.getConfig().getBoolean("trade.require-same-world",true);}
    private boolean blockedItem(ItemStack item){if(!validItem(item))return true;PersistentDataContainer pdc=item.getItemMeta().getPersistentDataContainer();return pdc.getKeys().stream().anyMatch(k->!Set.of("minecraft","paper").contains(k.getNamespace())||k.getKey().contains("admin")||k.getKey().contains("menu"));}
    private boolean validItem(ItemStack i){return i!=null&&!i.getType().isAir();}
    private Trade holder(Inventory i){return i!=null&&i.getHolder() instanceof Trade t?t:null;}
    public void close(){for(Trade t:new HashSet<>(sessions.values()))if(!t.settling)cancel(t,"<yellow>Troca cancelada durante o desligamento do servidor.");}
    private void main(Runnable r){if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,r);}
    private void fail(Player p,Throwable error){Throwable cause=error instanceof CompletionException&&error.getCause()!=null?error.getCause():error;plugin.getLogger().warning("Falha ao concluir troca SMP: "+cause.getMessage());if(p.isOnline())plugin.tell(p,"<red>Não foi possível concluir a troca. A proposta continua aberta.");}
    private void offerAt(Trade t,Player p,int inventorySlot,ItemStack item){if(item==null||item.getType().isAir())return;if(blockedItem(item)){plugin.tell(p,"<red>Itens administrativos ou de plugins não podem ser trocados.");return;}int start=t.a.equals(p.getUniqueId())?0:27,end=start+18;for(int slot=start;slot<end;slot++)if(t.inventory.getItem(slot)==null||t.inventory.getItem(slot).getType().isAir()){t.inventory.setItem(slot,item.clone());t.origin.put(slot,inventorySlot);p.getInventory().setItem(inventorySlot,null);p.updateInventory();changed(t);return;}plugin.tell(p,"<red>Seu lado da troca está cheio.");}
    private static final class Invite{final UUID sender,target,senderAccount,targetAccount;final long expiresAt;Invite(UUID sender,UUID target,UUID senderAccount,UUID targetAccount,long expiresAt){this.sender=sender;this.target=target;this.senderAccount=senderAccount;this.targetAccount=targetAccount;this.expiresAt=expiresAt;}}
    private final class Trade implements InventoryHolder{final UUID id=UUID.randomUUID(),a,b,accountA,accountB;final Player playerA,playerB;final Map<Integer,Integer> origin=new HashMap<>();Inventory inventory;boolean confirmA,confirmB,settling,finished,refreshing;long aPays,bPays;Trade(UUID a,UUID b,UUID accountA,UUID accountB,Player playerA,Player playerB){this.a=a;this.b=b;this.accountA=accountA;this.accountB=accountB;this.playerA=playerA;this.playerB=playerB;}public Inventory getInventory(){return inventory;}}
}
