package net.redeorbit.smp.market;

import fr.xephi.authme.events.LoginEvent;
import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.CompletionException;

/** Fixed-price auction house with persistent escrow and mailbox delivery. */
public final class AuctionModule implements Listener,CommandExecutor {
    private final OrbitSMP plugin;private final EconomyService economy;private final NamespacedKey listingKey,mailKey;
    private final Set<UUID> busy=new HashSet<>();private BukkitTask expiryTask;
    private Object menusApi;private Class<?> menusApiClass;
    private final Map<UUID,MarketSession> marketSessions=new HashMap<>();
    private final Map<UUID,InputState> marketInputs=new HashMap<>();
    private final Map<UUID,ListingDraft> marketDrafts=new HashMap<>();
    private final Map<UUID,AuctionView> auctionViews=new HashMap<>();
    public AuctionModule(OrbitSMP plugin,EconomyService economy){this.plugin=plugin;this.economy=economy;listingKey=new NamespacedKey(plugin,"auction_listing");mailKey=new NamespacedKey(plugin,"auction_mail");
        for(String cmd:List.of("ah","auctionhouse","leilao","market"))Objects.requireNonNull(plugin.getCommand(cmd),cmd).setExecutor(this);
        setupCustomMenus();Bukkit.getPluginManager().registerEvents(this,plugin);expiryTask=Bukkit.getScheduler().runTaskTimerAsynchronously(plugin,()->economy.expireAuctions(System.currentTimeMillis()),1200L,1200L);
    }
    public void close(){if(expiryTask!=null)expiryTask.cancel();}
    public void claimSmpMail(Player player){UUID account=plugin.accountId(player);if(account!=null&&plugin.isSmpWorld(player.getWorld().getName()))claim(player,account);}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!(sender instanceof Player p)){sender.sendMessage("Use esse comando dentro do jogo.");return true;}
        if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Leilões só funcionam no SMP.");return true;}
        if(command.getName().equalsIgnoreCase("market")){marketCommand(p,args);return true;}
        UUID account=plugin.accountId(p);if(account==null){plugin.tell(p,"<red>Entre com sua conta antes de usar leilões.");return true;}
        String sub=args.length==0?"":args[0].toLowerCase(Locale.ROOT);if(sub.equals("claim")||sub.equals("resgatar")||sub.equals("expired")||sub.equals("expirados")){claim(p,account);return true;}
        if(sub.equals("sell")||sub.equals("vender")){if(args.length<2||args.length>3){plugin.tell(p,"<red>Uso: /ah sell <preço> [horas].");return true;}int hours=duration(args.length>2?args[2]:null,p);if(hours<1)return true;sell(p,account,args[1],-1,hours);return true;}
        if(sub.equals("cancel")||sub.equals("cancelar")){if(args.length!=2){plugin.tell(p,"<red>Uso: /ah cancel <id>.");return true;}try{cancel(p,account,UUID.fromString(args[1]));}catch(IllegalArgumentException ex){plugin.tell(p,"<red>Identificador de anúncio inválido.");}return true;}
        if(sub.equals("mine")||sub.equals("meus")){mine(p,account);return true;}
        if(sub.equals("listings")||sub.equals("anuncios")||sub.equals("anúncios")){open(p,0,args.length>1?args[1]:"");return true;}
        open(p,0,sub);
        return true;
    }

    private void setupCustomMenus(){
        Plugin menus=Bukkit.getPluginManager().getPlugin("CustomMenus");if(menus==null||!menus.isEnabled())return;
        try{menusApiClass=Class.forName("net.redeorbit.custommenus.api.CustomMenusAPI",true,menus.getClass().getClassLoader());menusApi=Bukkit.getServicesManager().load(menusApiClass);if(menusApi==null)return;
            var register=menusApiClass.getMethod("registerAction",String.class,java.util.function.BiFunction.class);
            register.invoke(menusApi,"orbit.market",(java.util.function.BiFunction<Player,String,Boolean>)this::marketAction);
            register.invoke(menusApi,"orbit.market.input",(java.util.function.BiFunction<Player,String,Boolean>)this::handleMarketInputAction);
            register.invoke(menusApi,"orbit.smp.auction.listing",(java.util.function.BiFunction<Player,String,Boolean>)this::auctionListingAction);
            menusApiClass.getMethod("registerDynamicItem",String.class,java.util.function.BiFunction.class).invoke(menusApi,"orbit.smp.auction.listing",(java.util.function.BiFunction<Player,String,ItemStack>)this::auctionListingItem);
            ensureAuctionMenu();
        }catch(ReflectiveOperationException|RuntimeException e){menusApi=null;plugin.getLogger().warning("Integração do Mercado com CustomMenus indisponível: "+e.getMessage());}
    }
    private void ensureAuctionMenu(){String id="smp_auction_listings";if(Boolean.TRUE.equals(api("hasMenu",id)))return;if(!Boolean.TRUE.equals(api("createMenu",id,"<dark_purple>Leilões do SMP",6)))return;for(int slot=0;slot<45;slot++){api("setItem",id,slot,"PAPER",1,"",List.of());api("addItemAction",id,slot,"left","CUSTOM","orbit.smp.auction.listing|buy:"+slot);}api("setItem",id,45,"ARROW",1,"<yellow>Página anterior",List.of());api("addItemAction",id,45,"left","CUSTOM","orbit.smp.auction.listing|previous");api("setItem",id,49,"BOOK",1,"<light_purple>Leilões",List.of("<gray>Use /ah <busca> para filtrar"));api("setItem",id,53,"ARROW",1,"<yellow>Próxima página",List.of());api("addItemAction",id,53,"left","CUSTOM","orbit.smp.auction.listing|next");}
    private boolean auctionListingAction(Player p,String value){AuctionView view=auctionViews.getOrDefault(p.getUniqueId(),new AuctionView(0,"",List.of()));if(value.equals("previous")){open(p,Math.max(0,view.page-1),view.search);return true;}if(value.equals("next")){open(p,view.page+1,view.search);return true;}if(value.startsWith("buy:")){try{int slot=Integer.parseInt(value.substring(4));if(slot>=0&&slot<view.rows.size()){UUID account=plugin.accountId(p);if(account!=null)buy(p,account,view.rows.get(slot).id());}}catch(NumberFormatException ignored){}}return true;}
    private ItemStack auctionListingItem(Player p,String value){AuctionView view=auctionViews.get(p.getUniqueId());if(view==null)return new ItemStack(Material.AIR);try{int slot=Integer.parseInt(value.substring(value.indexOf(':')+1));if(slot<0||slot>=view.rows.size())return new ItemStack(Material.AIR);var auction=view.rows.get(slot);ItemStack item=ItemStack.deserializeBytes(auction.itemData());if(item==null||item.getType().isAir())return new ItemStack(Material.AIR);ItemMeta meta=item.getItemMeta();List<Component> lore=meta.hasLore()?new ArrayList<>(meta.lore()):new ArrayList<>();lore.add(plugin.mm("<gray>Vendedor: <white>"+auction.sellerName()));lore.add(plugin.mm("<gold>Preço: <yellow>"+plugin.formatMoney(auction.price())));lore.add(plugin.mm("<green>Clique para comprar"));meta.lore(lore);item.setItemMeta(meta);return item;}catch(Exception ex){return new ItemStack(Material.AIR);}}
    private boolean api(String method,Object...args){
        if(menusApi==null)return false;try{for(var m:menusApiClass.getMethods())if(m.getName().equals(method)&&m.getParameterCount()==args.length)return Boolean.TRUE.equals(m.invoke(menusApi,args));}catch(ReflectiveOperationException|RuntimeException e){plugin.getLogger().warning("Falha na API CustomMenus ("+method+"): "+e.getMessage());}return false;
    }
    private String marketMenuId(Player p){return "orbitm_"+p.getUniqueId().toString().replace("-","").substring(0,16);}
    private boolean prepareMenu(Player p,String title){String id=marketMenuId(p);api("createMenu",id,title,6);if(!api("setMenuTitle",id,title))return false;for(int i=0;i<54;i++)api("removeItem",id,i);return true;}
    private boolean menuItem(Player p,int slot,ItemStack item,String name,List<String> lore,String action){
        String id=marketMenuId(p);if(!api("setItemStack",id,slot,item,name,lore,true))return false;
        return action==null||api("addItemAction",id,slot,"left","CUSTOM","orbit.market|"+action);
    }
    private ItemStack icon(Material material){return new ItemStack(material);}
    private void openMarketHome(Player p){
        if(menusApi==null){plugin.tell(p,"<red>Mercado indisponível: CustomMenus não registrou a API.");return;}
        if(!prepareMenu(p,"<dark_purple>Mercado entre jogadores")){plugin.tell(p,"<red>Não foi possível preparar o menu do Mercado.");return;}
        menuItem(p,10,icon(Material.CHEST),"<light_purple>Explorar anúncios",List.of("<gray>Itens anunciados por jogadores","<yellow>Clique para buscar"),"explore:0");
        menuItem(p,12,icon(Material.EMERALD),"<green>Anunciar item em mãos",List.of("<gray>Você define preço e quantidade","<yellow>Clique para iniciar"),"announce");
        menuItem(p,14,icon(Material.BARREL),"<aqua>Meus anúncios",List.of("<gray>Consultar ou cancelar anúncios ativos"),"mine");
        menuItem(p,16,icon(Material.BOOK),"<gold>Histórico comercial",List.of("<gray>Suas compras e vendas"),"history");
        menuItem(p,22,icon(Material.HOPPER),"<yellow>Recebimentos pendentes",List.of("<gray>Itens comprados, cancelados ou expirados"),"claim");
        if(!api("openMenu",p,marketMenuId(p)))plugin.tell(p,"<red>Não foi possível abrir o menu do Mercado.");
    }
    private void marketCommand(Player p,String[] args){
        if(!plugin.worldRule(p.getWorld().getName(),"market",true)){plugin.tell(p,"<red>O mercado está desativado neste mundo.");return;}
        UUID account=plugin.accountId(p);if(account==null){plugin.tell(p,"<red>Entre com sua conta antes de usar o mercado.");return;}
        if(args.length==0){openMarketHome(p);return;}
        String sub=args[0].toLowerCase(Locale.ROOT);
        switch(sub){
            case "sell","vender"->{if(args.length>=2){int amount=-1;try{if(args.length>=3)amount=Integer.parseInt(args[2]);}catch(NumberFormatException e){plugin.tell(p,"<red>Quantidade inválida.");return;}sell(p,account,args[1],amount);}else marketAction(p,"announce");}
            case "listings","anuncios","anúncios","explore","buscar"->{String search=args.length>1?String.join(" ",Arrays.copyOfRange(args,1,args.length)):"";openMarketListings(p,0,search);}
            case "mine","meus"->openMyListings(p,account,0);
            case "history","historico","histórico"->openMarketHistory(p,account,"all");
            case "claim","resgatar","pending"->claim(p,account);
            case "cancel","cancelar"->{if(args.length!=2){plugin.tell(p,"<red>Uso: /market cancel <id>.");return;}try{cancel(p,account,UUID.fromString(args[1]));}catch(IllegalArgumentException e){plugin.tell(p,"<red>ID de anúncio inválido.");}}
            default->openMarketListings(p,0,String.join(" ",args));
        }
    }
    private boolean marketAction(Player p,String action){
        if(!plugin.isSmpWorld(p.getWorld().getName())||!plugin.worldRule(p.getWorld().getName(),"market",true)){plugin.tell(p,"<red>O mercado está indisponível neste mundo.");return true;}
        String[] part=action.split(":",3);String op=part[0];UUID account=plugin.accountId(p);if(account==null)return true;
        try{switch(op){
            case "home"->openMarketHome(p);
            case "explore"->openMarketListings(p,part.length>1?Integer.parseInt(part[1]):0,part.length>2?part[2]:"");
            case "search"->promptMarketInput(p,new InputState("search",marketSessions.getOrDefault(p.getUniqueId(),MarketSession.empty()).search));
            case "detail"->marketDetail(p,UUID.fromString(part[1]));
            case "buy"->buy(p,account,UUID.fromString(part[1]));
            case "payment"->openPaymentChoice(p,account,UUID.fromString(part[1]));
            case "buy-clan"->buyFromClan(p,account,UUID.fromString(part[1]));
            case "announce"->beginMarketDraft(p);
            case "confirm-listing"->publishMarketDraft(p,account);
            case "mine"->openMyListings(p,account,0);
            case "mine-page"->openMyListings(p,account,part.length>1?Integer.parseInt(part[1]):0);
            case "cancel"->cancel(p,account,UUID.fromString(part[1]));
            case "history"->openMarketHistory(p,account,part.length>1?part[1]:"all");
            case "claim"->claim(p,account);
            default->plugin.tell(p,"<red>Ação do Mercado inválida.");
        }}catch(Exception e){plugin.getLogger().warning("Ação do Mercado falhou: "+e.getMessage());plugin.tell(p,"<red>Não foi possível concluir essa ação do Mercado.");}
        return true;
    }
    private void promptMarketInput(Player p,InputState state){
        if(menusApi==null){plugin.tell(p,"<red>Entrada de texto exige CustomMenus atualizado.");return;}
        marketInputs.put(p.getUniqueId(),state);String prompt=switch(state.kind){case "search"->"Digite termo de busca";case "quantity"->"Digite quantidade do item em mãos";case "price"->"Digite preço total do lote";case "duration"->"Digite duração do anúncio em horas (1 a "+maxDuration()+")";default->"Digite resposta";};try{boolean ok=(Boolean)menusApiClass.getMethod("requestChatInput",Player.class,String.class,String.class).invoke(menusApi,p,prompt,"orbit.market.input");if(!ok)plugin.tell(p,"<red>Não foi possível iniciar a entrada de texto.");}catch(ReflectiveOperationException e){plugin.tell(p,"<red>CustomMenus precisa ser atualizado para entrada do Mercado.");}
    }
    private void beginMarketDraft(Player p){ItemStack hand=p.getInventory().getItemInMainHand();if(hand.getType().isAir()||locked(hand)||blocked(hand)){plugin.tell(p,"<red>Segure o item que quer anunciar.");return;}marketDrafts.put(p.getUniqueId(),new ListingDraft(hand.clone(),hand.getAmount(),0,defaultDuration()));promptMarketInput(p,new InputState("quantity",""));}
    private boolean handleMarketInputAction(Player p,String input){if(!plugin.isSmpWorld(p.getWorld().getName())||!plugin.worldRule(p.getWorld().getName(),"market",true)){marketInputs.remove(p.getUniqueId());marketDrafts.remove(p.getUniqueId());plugin.tell(p,"<red>O mercado está indisponível neste mundo.");return true;}handleMarketInput(p,input);return true;}
    private void handleMarketInput(Player p,String input){InputState state=marketInputs.remove(p.getUniqueId());if(state==null)return;if(input.equalsIgnoreCase("cancelar")){marketDrafts.remove(p.getUniqueId());openMarketHome(p);return;}
        if(state.kind.equals("search")){MarketSession old=marketSessions.getOrDefault(p.getUniqueId(),MarketSession.empty());openMarketListings(p,0,input);return;}
        ListingDraft draft=marketDrafts.get(p.getUniqueId());if(draft==null){plugin.tell(p,"<red>Rascunho de anúncio expirou.");return;}
        if(state.kind.equals("quantity")){int amount;try{amount=Integer.parseInt(input);}catch(NumberFormatException e){plugin.tell(p,"<red>Digite um número inteiro de 1 até "+draft.snapshot.getAmount()+".");promptMarketInput(p,state);return;}if(amount<1||amount>draft.snapshot.getAmount()){plugin.tell(p,"<red>Quantidade fora do limite da pilha.");promptMarketInput(p,state);return;}marketDrafts.put(p.getUniqueId(),new ListingDraft(draft.snapshot,amount,0,defaultDuration()));promptMarketInput(p,new InputState("price",""));return;}
        if(state.kind.equals("duration")){int hours;try{hours=Integer.parseInt(input);}catch(NumberFormatException e){plugin.tell(p,"<red>Digite a duração em horas.");promptMarketInput(p,state);return;}hours=validDuration(hours,p);if(hours<1){promptMarketInput(p,state);return;}marketDrafts.put(p.getUniqueId(),new ListingDraft(draft.snapshot,draft.amount,draft.price,hours));openMarketDraftConfirmation(p);return;}
        long price;try{price=new java.math.BigDecimal(input.replace(',','.')).setScale(2,java.math.RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();}catch(Exception e){plugin.tell(p,"<red>Preço inválido; use no máximo duas casas decimais.");promptMarketInput(p,state);return;}
        long min=money("minimum-price","1.00"),max=money("maximum-price","1000000.00");if(price<min||price>max){plugin.tell(p,"<red>Preço permitido: "+plugin.formatMoney(min)+" até "+plugin.formatMoney(max)+".");promptMarketInput(p,state);return;}
        marketDrafts.put(p.getUniqueId(),new ListingDraft(draft.snapshot,draft.amount,price,defaultDuration()));promptMarketInput(p,new InputState("duration",""));
    }
    private void openMarketDraftConfirmation(Player p){ListingDraft d=marketDrafts.get(p.getUniqueId());if(d==null)return;if(!prepareMenu(p,"<dark_purple>Confirmar anúncio"))return;ItemStack item=d.snapshot.clone();item.setAmount(d.amount);menuItem(p,13,item,"",List.of("<gray>Quantidade: <white>"+d.amount,"<gray>Preço do lote: <gold>"+plugin.formatMoney(d.price),"<gray>Prazo: <white>"+d.durationHours+"h"),null);menuItem(p,11,icon(Material.BARRIER),"<red>Cancelar",List.of(),"home");menuItem(p,15,icon(Material.LIME_DYE),"<green>Publicar anúncio",List.of("<gray>Confirme item, preço e duração"),"confirm-listing");api("openMenu",p,marketMenuId(p));}
    private void publishMarketDraft(Player p,UUID account){ListingDraft d=marketDrafts.remove(p.getUniqueId());if(d==null){plugin.tell(p,"<red>Rascunho de anúncio expirou.");return;}ItemStack hand=p.getInventory().getItemInMainHand();if(!hand.isSimilar(d.snapshot)||hand.getAmount()<d.amount){plugin.tell(p,"<red>O item em mãos mudou; anúncio cancelado.");return;}sell(p,account,Long.toString(d.price/100)+"."+String.format(Locale.ROOT,"%02d",d.price%100),d.amount,d.durationHours);}
    private void marketDetail(Player p,UUID id){MarketSession session=marketSessions.get(p.getUniqueId());EconomyService.Auction a=session==null?null:session.listings.get(id);if(a==null){plugin.tell(p,"<red>Anúncio expirou ou já foi comprado. Atualize a lista.");return;}if(!prepareMenu(p,"<dark_purple>Confirmar compra"))return;ItemStack item=ItemStack.deserializeBytes(a.itemData());menuItem(p,13,item,"",List.of("<gray>Vendedor: <white>"+a.sellerName(),"<gray>Preço total: <gold>"+plugin.formatMoney(a.price()),"<gray>Expira em: <white>"+remaining(a.expiresAt())),null);menuItem(p,11,icon(Material.ARROW),"<yellow>Voltar",List.of(),"explore:"+session.page+":"+session.search);menuItem(p,15,icon(Material.EMERALD),"<green>Escolher forma de pagamento",List.of("<gray>Pagar com seu saldo ou banco do clã"),"payment:"+id);api("openMenu",p,marketMenuId(p));}
    private void openPaymentChoice(Player p,UUID account,UUID auctionId){MarketSession session=marketSessions.get(p.getUniqueId());EconomyService.Auction auction=session==null?null:session.listings.get(auctionId);if(auction==null){plugin.tell(p,"<red>Anúncio expirou ou já foi comprado. Atualize a lista.");return;}economy.clanOf(account).thenCombine(economy.balance(account,p.getName()),(clan,balance)->new PaymentInfo(clan,balance)).whenComplete((info,error)->main(p,()->{if(error!=null){fail(p,error);return;}if(!prepareMenu(p,"<dark_purple>Forma de pagamento"))return;ItemStack item;try{item=ItemStack.deserializeBytes(auction.itemData());}catch(Exception ex){item=icon(Material.BARRIER);}menuItem(p,13,item,"",List.of("<gray>Vendedor: <white>"+auction.sellerName(),"<gray>Total: <gold>"+plugin.formatMoney(auction.price())),null);menuItem(p,20,icon(Material.EMERALD),"<green>Seu saldo",List.of("<gray>Disponível: <white>"+plugin.formatMoney(info.balance()),"<yellow>Pagar com dinheiro pessoal"),"buy:"+auctionId);boolean access=info.clan()!=null&&(info.clan().role().equals("LEADER")||info.clan().role().equals("COLEADER"));if(access)menuItem(p,24,icon(Material.AMETHYST_SHARD),"<light_purple>Banco do clã",List.of("<gray>Clã: <white>"+info.clan().clanName(),"<gray>Saldo: <gold>"+plugin.formatMoney(info.clan().bankCents()),"<yellow>Comprar usando o banco do clã"),"buy-clan:"+auctionId);else menuItem(p,24,icon(Material.BARRIER),"<dark_gray>Banco do clã",List.of("<gray>Disponível para líder e vice-líder"),null);menuItem(p,45,icon(Material.ARROW),"<yellow>Voltar ao anúncio",List.of(),"detail:"+auctionId);api("openMenu",p,marketMenuId(p));}));}
    private record PaymentInfo(EconomyService.ClanMember clan,long balance){}
    private String remaining(long expiry){long s=Math.max(0,(expiry-System.currentTimeMillis())/1000);return s/3600+"h "+(s%3600)/60+"m";}
    private void openMarketListings(Player p,int page,String search){economy.auctions(45,page*45,search).whenComplete((rows,error)->main(p,()->{if(error!=null){fail(p,error);return;}MarketSession session=new MarketSession(page,search,new HashMap<>());for(var a:rows)session.listings.put(a.id(),a);marketSessions.put(p.getUniqueId(),session);if(!prepareMenu(p,"<dark_purple>Mercado <gray>· "+(page+1)))return;for(int i=0;i<rows.size();i++){var a=rows.get(i);ItemStack item;try{item=ItemStack.deserializeBytes(a.itemData());}catch(Exception ex){continue;}String name="";List<String> lore=new ArrayList<>(List.of("<gray>Vendedor: <white>"+a.sellerName(),"<gold>Preço: <yellow>"+plugin.formatMoney(a.price()),"<gray>Disponível por: <white>"+remaining(a.expiresAt()),"<green>Clique para ver detalhes"));menuItem(p,i,item,name,lore,"detail:"+a.id());}menuItem(p,45,icon(Material.ARROW),"<yellow>Voltar",List.of(),"home");menuItem(p,49,icon(Material.COMPASS),"<aqua>Buscar",List.of("<gray>Busca atual: "+(search.isBlank()?"nenhuma":search)),"search");menuItem(p,53,icon(Material.ARROW),"<yellow>Próxima página",List.of(),"explore:"+(page+1)+":"+search);api("openMenu",p,marketMenuId(p));}));}
    private void openMyListings(Player p,UUID account,int page){economy.playerAuctions(account).whenComplete((rows,error)->main(p,()->{if(error!=null){fail(p,error);return;}int size=45,start=page*size,end=Math.min(rows.size(),start+size);if(!prepareMenu(p,"<dark_purple>Meus anúncios"))return;for(int i=start;i<end;i++){var a=rows.get(i);ItemStack item=ItemStack.deserializeBytes(a.itemData());menuItem(p,i-start,item,"",List.of("<gold>Preço: <yellow>"+plugin.formatMoney(a.price()),"<gray>ID: "+a.id(),"<red>Clique para cancelar"),"cancel:"+a.id());}menuItem(p,45,icon(Material.ARROW),"<yellow>Voltar",List.of(),"home");if(end<rows.size())menuItem(p,53,icon(Material.ARROW),"<yellow>Próxima página",List.of(),"mine-page:"+(page+1));api("openMenu",p,marketMenuId(p));}));}
    private void openMarketHistory(Player p,UUID account,String filter){economy.history(account,50).whenComplete((entries,error)->main(p,()->{if(error!=null){fail(p,error);return;}List<EconomyService.Entry> rows=entries.stream().filter(e->e.type().equals("COMPRA_LEILAO")||e.type().equals("VENDA_LEILAO")).filter(e->filter.equals("all")||filter.equals("sales")&&e.type().equals("VENDA_LEILAO")||filter.equals("purchases")&&e.type().equals("COMPRA_LEILAO")).toList();if(!prepareMenu(p,"<dark_purple>Histórico comercial"))return;for(int i=0;i<Math.min(45,rows.size());i++){var e=rows.get(i);ItemStack item=icon(e.type().equals("VENDA_LEILAO")?Material.GOLD_INGOT:Material.EMERALD);String label=e.type().equals("VENDA_LEILAO")?"<green>Venda":"<aqua>Compra";menuItem(p,i,item,label,List.of("<gray>Item/jogador: <white>"+e.otherName(),"<gray>Valor: <gold>"+plugin.formatMoney(Math.abs(e.cents())),"<gray>Data: <white>"+new java.text.SimpleDateFormat("dd/MM HH:mm").format(new java.util.Date(e.createdAt()))),null);}menuItem(p,45,icon(Material.ARROW),"<yellow>Voltar",List.of(),"home");menuItem(p,48,icon(Material.GOLD_INGOT),"<green>Minhas vendas",List.of(),"history:sales");menuItem(p,50,icon(Material.EMERALD),"<aqua>Minhas compras",List.of(),"history:purchases");api("openMenu",p,marketMenuId(p));}));}
    private void sell(Player p,UUID account,String rawPrice){sell(p,account,rawPrice,-1,defaultDuration());}
    private void sell(Player p,UUID account,String rawPrice,int requestedAmount){sell(p,account,rawPrice,requestedAmount,defaultDuration());}
    private void sell(Player p,UUID account,String rawPrice,int requestedAmount,int durationHours){
        long price;try{price=new java.math.BigDecimal(rawPrice.replace(',','.')).setScale(2,java.math.RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();}catch(Exception e){plugin.tell(p,"<red>Preço inválido; use no máximo duas casas decimais.");return;}
        long min=money("minimum-price","1.00"),max=money("maximum-price","1000000.00");if(price<min||price>max){plugin.tell(p,"<red>Preço permitido: "+plugin.formatMoney(min)+" até "+plugin.formatMoney(max)+".");return;}
        ItemStack hand=p.getInventory().getItemInMainHand();if(hand.getType().isAir()||locked(hand)||blocked(hand)){plugin.tell(p,"<red>Segure um item permitido para anunciar.");return;}
        int amount=requestedAmount<0?hand.getAmount():requestedAmount;if(amount<1||amount>hand.getAmount()){plugin.tell(p,"<red>Quantidade inválida para o item em mãos.");return;}
        ItemStack original=hand.clone();ItemStack escrow=hand.clone();escrow.setAmount(amount);byte[] data=escrow.serializeAsBytes();
        if(busy.contains(account)){plugin.tell(p,"<yellow>Aguarde sua operação anterior.");return;}busy.add(account);
        String name=hand.hasItemMeta()&&hand.getItemMeta().hasDisplayName()?net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(hand.getItemMeta().displayName()):hand.getType().translationKey();
        int validHours=validDuration(durationHours,p);if(validHours<1)return;long expires=System.currentTimeMillis()+validHours*3600000L;
        economy.createAuction(account,p.getName(),hand.getType().name(),name,data,price,expires).whenComplete((id,error)->main(p,()->{
            if(error!=null){busy.remove(account);fail(p,error);return;}ItemStack current=p.getInventory().getItemInMainHand();
            if(!current.isSimilar(original)||current.getAmount()!=original.getAmount()){busy.remove(account);economy.abortPendingAuction(account,id);plugin.tell(p,"<red>Seu item mudou; o anúncio foi cancelado.");return;}
            ItemStack tagged=escrow.clone();markListing(tagged,id);
            if(amount==current.getAmount())p.getInventory().setItemInMainHand(tagged);else{int free=p.getInventory().firstEmpty();if(free<0){busy.remove(account);economy.abortPendingAuction(account,id);plugin.tell(p,"<red>Libere um espaço no inventário para anunciar parte da pilha.");return;}current.setAmount(current.getAmount()-amount);p.getInventory().setItemInMainHand(current);p.getInventory().setItem(free,tagged);}
            p.saveData();economy.activateAuction(id).whenComplete((ok,activateError)->main(p,()->{
                if(activateError!=null||!Boolean.TRUE.equals(ok)){untagAll(p,listingKey,id);p.saveData();economy.abortPendingAuction(account,id);busy.remove(account);fail(p,activateError==null?new IllegalStateException("não foi possível ativar anúncio"):activateError);return;}
                removeTagged(p,listingKey,id);p.saveData();busy.remove(account);plugin.tell(p,"<green>Anúncio publicado por <white>"+plugin.formatMoney(price)+"<green>. ID: <white>"+id+"<green>.");
            }));
        }));
    }
    private void open(Player p,int page,String search){economy.auctions(45,page*45,search).whenComplete((rows,error)->main(p,()->{if(error!=null){fail(p,error);return;}if(menusApi!=null&&Boolean.TRUE.equals(api("hasMenu","smp_auction_listings"))){auctionViews.put(p.getUniqueId(),new AuctionView(page,search,List.copyOf(rows)));api("openMenu",p,"smp_auction_listings");return;}AuctionHolder holder=new AuctionHolder(page,search);Inventory inv=Bukkit.createInventory(holder,54,plugin.mm("<dark_purple>Leilões <gray>· página "+(page+1)));holder.inventory=inv;
        for(int i=0;i<rows.size();i++){var auction=rows.get(i);ItemStack item=ItemStack.deserializeBytes(auction.itemData());if(item==null||item.getType().isAir())continue;ItemMeta meta=item.getItemMeta();List<Component> lore=meta.hasLore()?new ArrayList<>(meta.lore()):new ArrayList<>();lore.add(plugin.mm("<gray>Vendedor: <white>"+auction.sellerName()));lore.add(plugin.mm("<gold>Preço: <yellow>"+plugin.formatMoney(auction.price())));lore.add(plugin.mm("<dark_gray>Ref: "+auction.id()));lore.add(plugin.mm("<green>Clique para comprar"));meta.lore(lore);meta.getPersistentDataContainer().set(listingKey,PersistentDataType.STRING,auction.id().toString());item.setItemMeta(meta);inv.setItem(i,item);}
        inv.setItem(45,button(Material.ARROW,"<yellow>Página anterior"));inv.setItem(49,button(Material.PAPER,"<gray>Busca: "+(search.isBlank()?"nenhuma":search)));inv.setItem(53,button(Material.ARROW,"<yellow>Próxima página"));p.openInventory(inv);
    }));}
    private void mine(Player p,UUID account){economy.playerAuctions(account).whenComplete((rows,error)->main(p,()->{if(error!=null){fail(p,error);return;}if(rows.isEmpty()){plugin.tell(p,"<gray>Você não tem anúncios ativos.");return;}plugin.tell(p,"<light_purple><bold>Seus anúncios ativos");for(var a:rows)plugin.tell(p,"<gray>"+a.itemName()+" <dark_gray>· <gold>"+plugin.formatMoney(a.price())+" <dark_gray>· <white>"+a.id()+" <yellow>· /ah cancel "+a.id());}));}
    private void cancel(Player p,UUID account,UUID id){economy.cancelAuction(account,id).whenComplete((ok,error)->main(p,()->{if(error!=null)fail(p,error);else if(!ok)plugin.tell(p,"<red>Anúncio inexistente ou já encerrado.");else{plugin.tell(p,"<green>Anúncio cancelado; item enviado à sua caixa de recebimentos.");claim(p,account);}}));}
    private void buy(Player p,UUID account,UUID id){if(busy.contains(account)){plugin.tell(p,"<yellow>Aguarde sua operação anterior.");return;}busy.add(account);int tax=Math.max(0,Math.min(10000,plugin.getConfig().getInt("auction.sale-tax-basis-points",500)));if(plugin.orbitBoosts()!=null)tax=plugin.orbitBoosts().marketTaxBasisPoints(p,tax);long saleTax=tax;
        economy.buyAuction(account,p.getName(),id,saleTax).whenComplete((ok,error)->main(p,()->{busy.remove(account);if(error!=null)fail(p,error);else if(!ok)plugin.tell(p,"<red>Anúncio indisponível, expirado, seu ou sem saldo suficiente.");else{plugin.tell(p,"<green>Compra concluída. Use <white>/ah claim<green> para receber o item.");claim(p,account);}}));}
    private void buyFromClan(Player p,UUID account,UUID id){if(busy.contains(account)){plugin.tell(p,"<yellow>Aguarde sua operação anterior.");return;}busy.add(account);int tax=Math.max(0,Math.min(10000,plugin.getConfig().getInt("auction.sale-tax-basis-points",500)));if(plugin.orbitBoosts()!=null)tax=plugin.orbitBoosts().marketTaxBasisPoints(p,tax);long saleTax=tax;economy.buyAuctionFromClan(account,p.getName(),id,saleTax).whenComplete((ok,error)->main(p,()->{busy.remove(account);if(error!=null)fail(p,error);else if(!ok)plugin.tell(p,"<red>Compra não concluída: confira acesso ao banco, saldo do clã e disponibilidade do anúncio.");else{plugin.tell(p,"<green>Compra paga pelo banco do clã. O gasto foi registrado no histórico do banco.");claim(p,account);}}));}
    private void claim(Player p,UUID account){if(busy.contains(account)){plugin.tell(p,"<yellow>Aguarde sua operação anterior.");return;}busy.add(account);economy.pendingMail(account).whenComplete((mail,error)->main(p,()->{if(error!=null){busy.remove(account);fail(p,error);return;}claimNext(p,account,mail,0);}));}
    private void claimNext(Player p,UUID account,List<EconomyService.Mail> mail,int index){if(index>=mail.size()){busy.remove(account);if(!mail.isEmpty())plugin.tell(p,"<green>Caixa de recebimentos verificada.");return;}var row=mail.get(index);ItemStack item;try{item=ItemStack.deserializeBytes(row.itemData());}catch(Exception e){busy.remove(account);fail(p,e);return;}if(item==null||item.getType().isAir()){busy.remove(account);plugin.tell(p,"<red>Entrega inválida; contate a equipe.");return;}
        int existing=countTagged(p,mailKey,row.id());int remaining=item.getAmount()-existing;if(remaining>0){ItemStack part=item.clone();part.setAmount(remaining);mark(part,mailKey,row.id());if(!p.getInventory().addItem(part).isEmpty()){p.saveData();busy.remove(account);plugin.tell(p,"<yellow>Inventário cheio. Libere espaço e use <white>/ah claim<yellow>.");return;}}
        p.saveData();economy.completeMail(row.id()).whenComplete((ok,e)->main(p,()->{if(e!=null||!Boolean.TRUE.equals(ok)){busy.remove(account);fail(p,e==null?new IllegalStateException("entrega já concluída"):e);return;}untagAll(p,mailKey,row.id());p.saveData();claimNext(p,account,mail,index+1);}));}
    @EventHandler public void click(InventoryClickEvent e){if(e.getView().getTopInventory().getHolder() instanceof AuctionHolder h){e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||e.getClickedInventory()!=e.getView().getTopInventory())return;int slot=e.getRawSlot();if(slot==45){open(p,Math.max(0,h.page-1),h.search);return;}if(slot==53){open(p,h.page+1,h.search);return;}if(slot<0||slot>=45)return;ItemStack item=e.getCurrentItem();UUID id=marker(item,listingKey);if(id!=null){UUID account=plugin.accountId(p);if(account!=null)buy(p,account,id);}return;}
        if(locked(e.getCurrentItem())||locked(e.getCursor()))e.setCancelled(true);}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getNewItems().values().stream().anyMatch(this::locked))e.setCancelled(true);}
    @EventHandler public void drop(PlayerDropItemEvent e){if(locked(e.getItemDrop().getItemStack()))e.setCancelled(true);}
    @EventHandler public void interact(PlayerInteractEvent e){if(locked(e.getItem()))e.setCancelled(true);}
    @EventHandler public void death(PlayerDeathEvent e){e.getDrops().removeIf(this::locked);}
    @EventHandler public void join(LoginEvent e){Bukkit.getScheduler().runTaskLater(plugin,()->{Player p=e.getPlayer();UUID id=plugin.accountId(p);if(p.isOnline()&&id!=null&&plugin.isSmpWorld(p.getWorld().getName()))recoverEscrow(p,id);},2L);}
    private void recoverEscrow(Player p,UUID account){economy.pendingAuctions(account).whenComplete((rows,error)->main(p,()->{if(error!=null){fail(p,error);return;}for(var a:rows){boolean tagged=countTagged(p,listingKey,a.id())>0;if(tagged)economy.activateAuction(a.id()).whenComplete((ok,e)->main(p,()->{if(Boolean.TRUE.equals(ok)){removeTagged(p,listingKey,a.id());p.saveData();}}));else economy.abortPendingAuction(account,a.id());}Set<UUID> markers=new HashSet<>();for(ItemStack item:p.getInventory().getStorageContents()){UUID id=marker(item,listingKey);if(id!=null)markers.add(id);}for(UUID id:markers)economy.auctionPending(id).whenComplete((exists,e)->main(p,()->{if(e==null&&Boolean.TRUE.equals(exists)){removeTagged(p,listingKey,id);p.saveData();}else{untagAll(p,listingKey,id);p.saveData();}}));claim(p,account);}));}
    private boolean blocked(ItemStack i){return i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().getKeys().stream().anyMatch(k->k.getNamespace().equalsIgnoreCase("orbitsmp")||k.getKey().contains("admin")||k.getKey().contains("menu"));}
    private boolean locked(ItemStack i){return marker(i,listingKey)!=null||marker(i,mailKey)!=null;}
    private UUID marker(ItemStack i,NamespacedKey key){try{return UUID.fromString(i.getItemMeta().getPersistentDataContainer().get(key,PersistentDataType.STRING));}catch(Exception e){return null;}}
    private void markListing(ItemStack i,UUID id){ItemMeta m=i.getItemMeta();m.getPersistentDataContainer().set(listingKey,PersistentDataType.STRING,id.toString());i.setItemMeta(m);}
    private void mark(ItemStack i,NamespacedKey key,UUID id){ItemMeta m=i.getItemMeta();m.getPersistentDataContainer().set(key,PersistentDataType.STRING,id.toString());i.setItemMeta(m);}
    private int countTagged(Player p,NamespacedKey key,UUID id){int n=0;for(ItemStack i:p.getInventory().getStorageContents())if(id.equals(marker(i,key)))n+=i.getAmount();return n;}
    private void removeTagged(Player p,NamespacedKey key,UUID id){ItemStack[] a=p.getInventory().getStorageContents();for(int i=0;i<a.length;i++)if(id.equals(marker(a[i],key)))a[i]=null;p.getInventory().setStorageContents(a);}
    private void untag(ItemStack i,NamespacedKey key,UUID id){if(i==null||!id.equals(marker(i,key)))return;ItemMeta m=i.getItemMeta();m.getPersistentDataContainer().remove(key);i.setItemMeta(m);}
    private void untagAll(Player p,NamespacedKey key,UUID id){for(ItemStack i:p.getInventory().getStorageContents())untag(i,key,id);}
    private ItemStack button(Material m,String name){ItemStack i=new ItemStack(m);ItemMeta meta=i.getItemMeta();meta.displayName(plugin.mm(name));i.setItemMeta(meta);return i;}
    private long money(String path,String fallback){return new java.math.BigDecimal(plugin.getConfig().getString("auction."+path,fallback)).movePointRight(2).longValueExact();}
    private void main(Player p,Runnable run){if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())run.run();});}
    private void fail(Player p,Throwable e){Throwable cause=e instanceof CompletionException&&e.getCause()!=null?e.getCause():e;plugin.getLogger().warning("Falha no leilão: "+cause.getMessage());plugin.tell(p,"<red>Não foi possível concluir a operação do leilão.");}
    private static final class AuctionHolder implements InventoryHolder{final int page;final String search;Inventory inventory;AuctionHolder(int page,String search){this.page=page;this.search=search;}public Inventory getInventory(){return inventory;}}
    private record AuctionView(int page,String search,List<EconomyService.Auction> rows){}
    private record InputState(String kind,String data){}
    private int defaultDuration(){return Math.max(1,Math.min(maxDuration(),plugin.getConfig().getInt("auction.duration-hours",72)));}
    private int maxDuration(){return Math.max(1,Math.min(720,plugin.getConfig().getInt("auction.max-duration-hours",720)));}
    private int validDuration(int hours,Player p){if(hours<1||hours>maxDuration()){plugin.tell(p,"<red>Prazo permitido: 1 até "+maxDuration()+" horas.");return -1;}return hours;}
    private int duration(String raw,Player p){if(raw==null)return defaultDuration();try{return validDuration(Integer.parseInt(raw),p);}catch(NumberFormatException e){plugin.tell(p,"<red>Informe duração em horas, entre 1 e "+maxDuration()+".");return -1;}}
    private record ListingDraft(ItemStack snapshot,int amount,long price,int durationHours){}
    private static final class MarketSession{final int page;final String search;final Map<UUID,EconomyService.Auction> listings;MarketSession(int page,String search,Map<UUID,EconomyService.Auction> listings){this.page=page;this.search=search;this.listings=listings;}static MarketSession empty(){return new MarketSession(0,"",new HashMap<>());}}
}
