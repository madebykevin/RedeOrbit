package net.redeorbit.smp.market;

import fr.xephi.authme.events.LoginEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import net.redeorbit.smp.integration.OrbitMenuApi;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.math.*;
import java.util.*;
import java.util.concurrent.CompletionException;

/** Config-driven SMP market with durable, idempotent item delivery and sale recovery. */
public final class MarketModule implements Listener, CommandExecutor {
    private final OrbitSMP plugin;
    private final EconomyService economy;
    private final NamespacedKey orderKey;
    private final Set<UUID> busy=new HashSet<>();
    private final File file;
    private org.bukkit.configuration.file.YamlConfiguration config;
    private final Map<String,Product> products=new LinkedHashMap<>();
    private final Map<Material,Product> sellProducts=new EnumMap<>(Material.class);
    private final List<String> categories=new ArrayList<>();
    private final Map<UUID,ShopSession> shopSessions=new HashMap<>();

    public MarketModule(OrbitSMP plugin,EconomyService economy)throws Exception{
        this.plugin=plugin;this.economy=economy;this.orderKey=new NamespacedKey(plugin,"market_order");
        this.file=new File(plugin.getDataFolder(),"market.yml");
        for(String cmd:List.of("shop","buy","sell"))Objects.requireNonNull(plugin.getCommand(cmd),cmd).setExecutor(this);
        reload();
        setupCustomMenu();
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    public void claimPendingOrders(Player player,UUID account){recover(player,account);}

    private void ensureCompleteCatalog(){
        boolean changed=false;String[][] defaults={{"blocos","Blocos"},{"minerios","Minérios"},{"comida","Comida"},{"ferramentas","Ferramentas"},{"itens","Itens"}};
        for(String[] category:defaults)if(!config.contains("categories."+category[0])){config.set("categories."+category[0],category[1]);changed=true;}
        Set<Material> configured=new HashSet<>();var existing=config.getConfigurationSection("products");if(existing!=null)for(String id:existing.getKeys(false)){Material m=Material.matchMaterial(config.getString("products."+id+".material",""));if(m!=null)configured.add(m);}
        for(Material material:Material.values()){
            if(!marketItem(material)||configured.contains(material))continue;
            String id=material.name().toLowerCase(Locale.ROOT),path="products."+id,category=categoryFor(material);long buy=defaultBuyPrice(material),sell=material==Material.END_PORTAL_FRAME?0:Math.max(1,buy/10);
            config.set(path+".material",material.name());config.set(path+".category",category);config.set(path+".lore",List.of());config.set(path+".buy-price",priceText(buy));config.set(path+".sell-price",sell==0?"0.00":priceText(sell));config.set(path+".max-buy",Math.min(64,material.getMaxStackSize()));config.set(path+".stock",-1);config.set(path+".enabled",true);configured.add(material);changed=true;
        }
        if(changed)try{config.save(file);}catch(Exception error){plugin.getLogger().warning("NÃ£o foi possÃ­vel salvar o catálogo do mercado: "+error.getMessage());}
    }
    private boolean marketItem(Material material){if(!material.isItem()||material.isAir())return false;String n=material.name();if(material==Material.END_PORTAL_FRAME)return true;if(n.endsWith("_SPAWN_EGG"))return false;return !Set.of("BEDROCK","BARRIER","COMMAND_BLOCK","CHAIN_COMMAND_BLOCK","REPEATING_COMMAND_BLOCK","COMMAND_BLOCK_MINECART","STRUCTURE_BLOCK","STRUCTURE_VOID","JIGSAW","LIGHT","DEBUG_STICK","KNOWLEDGE_BOOK","END_PORTAL","END_GATEWAY","NETHER_PORTAL","MOVING_PISTON","PISTON_HEAD","SPAWNER","BUDDING_AMETHYST","REINFORCED_DEEPSLATE").contains(n);}
    private String categoryFor(Material m){String n=m.name();if(m.isBlock())return "blocos";if(m.isEdible())return "comida";if(n.contains("INGOT")||n.contains("NUGGET")||n.contains("RAW_")||Set.of("COAL","CHARCOAL","DIAMOND","EMERALD","LAPIS_LAZULI","REDSTONE","QUARTZ","AMETHYST_SHARD","ANCIENT_DEBRIS","NETHERITE_SCRAP").contains(n))return "minerios";if(n.endsWith("_SWORD")||n.endsWith("_AXE")||n.endsWith("_HOE")||n.endsWith("_PICKAXE")||n.endsWith("_SHOVEL")||n.endsWith("_HELMET")||n.endsWith("_CHESTPLATE")||n.endsWith("_LEGGINGS")||n.endsWith("_BOOTS")||Set.of("BOW","CROSSBOW","TRIDENT","SHIELD","MACE").contains(n))return "ferramentas";return "itens";}
    private long defaultBuyPrice(Material m){String n=m.name();if(m==Material.END_PORTAL_FRAME)return 75_000;if(n.equals("ELYTRA"))return 500_000;if(n.equals("NETHER_STAR"))return 1_000_000;if(n.equals("TOTEM_OF_UNDYING"))return 250_000;if(n.equals("DRAGON_EGG"))return 2_000_000;if(n.contains("NETHERITE"))return 100_000;if(n.contains("DIAMOND"))return n.contains("BLOCK")?450_000:50_000;if(n.contains("EMERALD"))return n.contains("BLOCK")?225_000:25_000;if(n.contains("ANCIENT_DEBRIS"))return 80_000;if(n.contains("GOLD"))return n.contains("BLOCK")?180_000:20_000;if(n.contains("IRON"))return n.contains("BLOCK")?135_000:15_000;if(n.contains("COPPER"))return n.contains("BLOCK")?45_000:5_000;if(n.contains("OBSIDIAN"))return 2_500;if(n.contains("ENDER_PEARL"))return 2_000;if(n.contains("ENDER_EYE"))return 7_500;if(n.contains("SHULKER"))return 12_500;if(n.contains("BLAZE"))return 1_500;if(m.isEdible())return 300;if(m.isBlock())return 100;return 250;}
    private String priceText(long cents){return (cents/100)+"."+String.format(Locale.ROOT,"%02d",cents%100);}

    public void reload(){
        config=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);products.clear();sellProducts.clear();categories.clear();
        ensureCompleteCatalog();
        var categorySection=config.getConfigurationSection("categories");
        if(categorySection!=null)for(String id:categorySection.getKeys(false))categories.add(id);
        var section=config.getConfigurationSection("products");
        if(section==null){plugin.getLogger().warning("market.yml sem produtos.");return;}
        for(String id:section.getKeys(false))try{
            String path="products."+id;Material material=Material.matchMaterial(config.getString(path+".material",""));
            if(material==null||!material.isItem())throw new IllegalArgumentException("material inválido");
            String category=config.getString(path+".category","itens");if(!categories.contains(category))throw new IllegalArgumentException("categoria inexistente: "+category);
            Product product=new Product(id.toLowerCase(Locale.ROOT),material,category,config.getString(path+".display-name",""),config.getStringList(path+".lore"),price(config.getString(path+".buy-price","0")),price(config.getString(path+".sell-price","0")),Math.max(1,Math.min(2304,config.getInt(path+".max-buy",64))),config.getInt(path+".stock",-1),config.getBoolean(path+".enabled",true),config.getString(path+".permission",""));
            if(!id.matches("[a-zA-Z0-9_-]{1,32}")||product.stock < -1)throw new IllegalArgumentException("identificador ou estoque inválido");
            products.put(product.id,product);if(product.sellPrice>0){if(sellProducts.putIfAbsent(material,product)!=null)throw new IllegalArgumentException("material duplicado na tabela de venda");}
            economy.registerMarketStock(product.id,product.stock);
        }catch(Exception e){plugin.getLogger().warning("Produto ignorado ("+id+"): "+e.getMessage());}
    }

    private void setupCustomMenu(){OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available())return;
        api.registerAction("orbit.smp.market.ui",(p,value)->marketMenuAction(p,value));
        api.registerAction("orbit.smp.market.product",(p,value)->marketMenuAction(p,value));
        api.registerItemRenderer("orbit.smp.market.product",(p,value)->marketMenuItem(p,value));
        if(api.has("smp_market_shop"))return;
        if(!api.create("smp_market_shop","<dark_purple>Mercado do SMP",6))return;
        for(int slot=0;slot<45;slot++){api.set("smp_market_shop",slot,"CHEST",1,"",List.of());api.action("smp_market_shop",slot,"left","CUSTOM","orbit.smp.market.product|buy:"+slot+":1");api.action("smp_market_shop",slot,"right","CUSTOM","orbit.smp.market.product|buy:"+slot+":16");api.action("smp_market_shop",slot,"shift_left","CUSTOM","orbit.smp.market.product|buy:"+slot+":64");api.action("smp_market_shop",slot,"shift_right","CUSTOM","orbit.smp.market.product|buy:"+slot+":64");}
        api.set("smp_market_shop",45,"ARROW",1,"<yellow>Página anterior",List.of());api.action("smp_market_shop",45,"left","CUSTOM","orbit.smp.market.ui|previous");
        api.set("smp_market_shop",49,"COMPASS",1,"<light_purple>Alternar categoria",List.of());api.action("smp_market_shop",49,"left","CUSTOM","orbit.smp.market.ui|category");
        api.set("smp_market_shop",53,"ARROW",1,"<yellow>Próxima página",List.of());api.action("smp_market_shop",53,"left","CUSTOM","orbit.smp.market.ui|next");
    }
    private boolean marketMenuAction(Player player,String value){ShopSession session=shopSessions.getOrDefault(player.getUniqueId(),new ShopSession("todas",0));if(value.startsWith("buy:")){String[] parts=value.split(":");if(parts.length!=3)return true;int slot,amount;try{slot=Integer.parseInt(parts[1]);amount=Integer.parseInt(parts[2]);}catch(NumberFormatException ex){return true;}List<Product> rows=visible(session.category);int index=session.page*45+slot;if(slot>=0&&slot<45&&index<rows.size()){UUID account=plugin.accountId(player);if(account!=null)buy(player,account,rows.get(index),Math.min(amount,rows.get(index).maxBuy));}return true;}if(value.equals("previous")){open(player,session.category,session.page-1);return true;}if(value.equals("next")){open(player,session.category,session.page+1);return true;}if(value.equals("category")){String next=categories.isEmpty()?"todas":categories.get((categories.indexOf(session.category)+1+categories.size())%categories.size());open(player,next,0);return true;}return true;}
    private ItemStack marketMenuItem(Player player,String value){String[] parts=value.split(":");if(parts.length<2)return new ItemStack(Material.AIR);try{int slot=Integer.parseInt(parts[1]);ShopSession session=shopSessions.get(player.getUniqueId());if(session==null)return new ItemStack(Material.AIR);List<Product> rows=visible(session.category);int index=session.page*45+slot;return slot>=0&&slot<45&&index<rows.size()?display(rows.get(index)):new ItemStack(Material.AIR);}catch(NumberFormatException ex){return new ItemStack(Material.AIR);}}
    private List<Product> visible(String category){return products.values().stream().filter(p->p.enabled&&(category.equals("todas")||p.category.equals(category))).toList();}
    public java.util.concurrent.CompletableFuture<Boolean> setStock(String product,int stock){if(!products.containsKey(product.toLowerCase(Locale.ROOT))||stock < -1)return java.util.concurrent.CompletableFuture.completedFuture(false);return economy.setMarketStock(product.toLowerCase(Locale.ROOT),stock);}

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!(sender instanceof Player player)){sender.sendMessage("Este comando deve ser usado dentro do jogo.");return true;}
        if(!plugin.isSmpWorld(player.getWorld().getName())){plugin.tell(player,"<red>O mercado só funciona no modo SMP.");return true;}
        if(!plugin.worldRule(player.getWorld().getName(),"market",true)){plugin.tell(player,"<red>O mercado está desativado neste mundo.");return true;}
        UUID account=plugin.accountId(player);if(account==null){plugin.tell(player,"<red>Entre com sua conta antes de usar o mercado.");return true;}
        switch(command.getName().toLowerCase(Locale.ROOT)){
            case "shop" -> {
                if(args.length>0&&(args[0].equalsIgnoreCase("claim")||args[0].equalsIgnoreCase("resgatar"))){recover(player,account);return true;}
                if(args.length>0&&args[0].equalsIgnoreCase("reload")){if(!player.hasPermission("orbitsmp.admin.market")){plugin.tell(player,"<red>Sem permissao.");return true;}reload();plugin.tell(player,"<green>Catalogo da loja recarregado.");return true;}
                open(player,args.length>0?args[0].toLowerCase(Locale.ROOT):"todas",0);
            }
            case "buy" -> buyCommand(player,account,args);
            case "sell" -> sellCommand(player,account,args);
            default -> plugin.tell(player,"<red>Comando de mercado desconhecido.");
        }
        return true;
    }

    private void buyCommand(Player player,UUID account,String[] args){
        if(args.length<1||args.length>2){plugin.tell(player,"<red>Uso: /comprar (buy) <item> [quantidade].");return;}
        Product p=findProduct(args[0]);if(p==null||!p.enabled){plugin.tell(player,"<red>Item não encontrado ou indisponível.");return;}
        int amount=1;try{if(args.length==2)amount=Integer.parseInt(args[1]);}catch(NumberFormatException e){plugin.tell(player,"<red>Quantidade inválida.");return;}
        buy(player,account,p,amount);
    }
    private Product findProduct(String raw){String key=raw.toLowerCase(Locale.ROOT).replace(' ','_');if(Set.of("portal_do_end","portal_do_fim","moldura_portal_do_end","moldura_do_portal_do_fim").contains(key))key="end_portal_frame";Product byId=products.get(key);if(byId!=null)return byId;Material material=Material.matchMaterial(raw);if(material==null)return null;for(Product product:products.values())if(product.material==material)return product;return null;}
    private void buy(Player player,UUID account,Product p,int amount){
        if(account==null){plugin.tell(player,"<red>Entre com sua conta antes de usar o mercado.");return;}
        if(!p.enabled||p.buyPrice<=0){plugin.tell(player,"<red>Esse produto não está à venda.");return;}
        if(amount<=0||amount>p.maxBuy){plugin.tell(player,"<red>Quantidade permitida: 1 a "+p.maxBuy+".");return;}
        if(!hasPermission(player,p)){plugin.tell(player,"<red>Você não tem permissão para comprar esse produto.");return;}
        if(!busy.add(player.getUniqueId())){plugin.tell(player,"<yellow>Já existe uma operação de mercado em andamento.");return;}
        long total;try{total=Math.multiplyExact(p.buyPrice,amount);}catch(ArithmeticException e){busy.remove(player.getUniqueId());plugin.tell(player,"<red>Valor da compra excede limite.");return;}
        economy.beginMarketPurchase(account,player.getName(),p.id,p.material.name(),amount,total).whenComplete((result,error)->main(player,()->{
            if(error!=null){busy.remove(player.getUniqueId());failure(player,error);return;}
            if(result.orderId()==null){busy.remove(player.getUniqueId());plugin.tell(player,result.failure().equals("out_of_stock")?"<red>Estoque insuficiente.":"<red>Saldo insuficiente.");return;}
            deliver(player,new EconomyService.MarketOrder(result.orderId(),account,"PURCHASE",total,0,List.of(new EconomyService.ItemLine(p.material.name(),amount))));
        }));
    }

    private void sellCommand(Player player,UUID account,String[] args){
        if(args.length!=1){plugin.tell(player,"<red>Uso: /vender mão|mao|hand ou /vender tudo|all (sell).");return;}
        String mode=args[0].toLowerCase(Locale.ROOT);if(mode.equals("mao")||mode.equals("mão"))mode="hand";if(mode.equals("tudo"))mode="all";
        if(mode.equals("hand")){ItemStack hand=player.getInventory().getItemInMainHand();if(!eligible(hand)){plugin.tell(player,"<red>Segure um item simples aceito pelo mercado.");return;}startSale(player,account,Map.of(hand.getType(),hand.getAmount()));}
        else if(mode.equals("all")){Map<Material,Integer> items=new EnumMap<>(Material.class);for(ItemStack item:player.getInventory().getStorageContents())if(eligible(item))items.merge(item.getType(),item.getAmount(),Integer::sum);if(items.isEmpty()){plugin.tell(player,"<gray>Você não tem itens aceitos para vender.");return;}startSale(player,account,items);}
        else plugin.tell(player,"<red>Uso: /vender mão|mao|hand ou /vender tudo|all (sell).");
    }

    private void startSale(Player player,UUID account,Map<Material,Integer> selected){
        if(busy.contains(player.getUniqueId())){plugin.tell(player,"<yellow>Já existe uma operação de mercado em andamento.");return;}
        List<EconomyService.ItemLine> lines=new ArrayList<>();long total=0;
        try{for(var entry:selected.entrySet()){Product p=sellProducts.get(entry.getKey());if(p==null||!p.enabled||p.sellPrice<=0)continue;long value=Math.multiplyExact(p.sellPrice,entry.getValue());total=Math.addExact(total,value);lines.add(new EconomyService.ItemLine(entry.getKey().name(),entry.getValue()));}}
        catch(ArithmeticException e){plugin.tell(player,"<red>Valor da venda excedeu o limite.");return;}
        if(lines.isEmpty()||total<=0){plugin.tell(player,"<gray>Esses itens não têm preço de venda.");return;}
        busy.add(player.getUniqueId());long finalTotal=total;
        economy.beginMarketSale(account,player.getName(),total,lines).whenComplete((order,error)->main(player,()->{
            if(error!=null){busy.remove(player.getUniqueId());failure(player,error);return;}
            if(!tagSelectedItems(player,order,lines)){busy.remove(player.getUniqueId());economy.cancelPendingMarketSale(order);plugin.tell(player,"<red>Seu inventário mudou; a venda foi cancelada sem cobrar os itens.");return;}
            player.saveData();
            economy.markMarketSaleRemoving(order).whenComplete((marked,markError)->main(player,()->{
                if(markError!=null||!Boolean.TRUE.equals(marked)){untag(player,order);player.saveData();busy.remove(player.getUniqueId());failure(player,markError==null?new IllegalStateException("venda não pôde ser reservada"):markError);return;}
                removeTagged(player,order);player.saveData();
                economy.completeMarketSale(order).whenComplete((done,saleError)->main(player,()->{
                    busy.remove(player.getUniqueId());if(saleError!=null||!Boolean.TRUE.equals(done)){plugin.tell(player,"<yellow>Venda está em processamento seguro. Use /loja claim em alguns instantes.");return;}
                    if(plugin.questModule()!=null)plugin.questModule().recordMarket(player,false,"market-sale:"+order);
                    plugin.tell(player,"<green>Itens vendidos por <white>"+plugin.formatMoney(finalTotal)+"<green>.");
                }));
            }));
        }));
    }

    private boolean tagSelectedItems(Player player,UUID order,List<EconomyService.ItemLine> lines){
        Map<Material,Integer> needed=new EnumMap<>(Material.class);for(var line:lines)needed.put(Material.valueOf(line.material()),line.amount());
        ItemStack[] storage=player.getInventory().getStorageContents();
        for(int i=0;i<storage.length;i++)if(storage[i]!=null)storage[i]=storage[i].clone();
        int requiredSplits=0;
        for(ItemStack item:storage)if(eligible(item)){int need=needed.getOrDefault(item.getType(),0);if(need>0&&item.getAmount()>need){requiredSplits++;needed.put(item.getType(),0);}else if(need>0)needed.put(item.getType(),need-item.getAmount());}
        int free=0;for(ItemStack item:storage)if(item==null||item.getType().isAir())free++;
        if(requiredSplits>free)return false;
        needed.clear();for(var line:lines)needed.put(Material.valueOf(line.material()),line.amount());
        for(int slot=0;slot<storage.length;slot++){ItemStack item=storage[slot];if(!eligible(item))continue;int need=needed.getOrDefault(item.getType(),0);if(need<=0)continue;
            if(item.getAmount()<=need){mark(item,order);needed.put(item.getType(),need-item.getAmount());}
            else {ItemStack marked=item.clone();marked.setAmount(need);mark(marked,order);item.setAmount(item.getAmount()-need);int empty=-1;for(int i=0;i<storage.length;i++)if(storage[i]==null||storage[i].getType().isAir()){empty=i;break;}if(empty<0)return false;storage[empty]=marked;needed.put(item.getType(),0);}
        }
        if(needed.values().stream().anyMatch(v->v>0))return false;player.getInventory().setStorageContents(storage);return true;
    }

    private void recover(Player player,UUID account){
        if(busy.contains(player.getUniqueId())){plugin.tell(player,"<yellow>Aguarde a operação atual terminar.");return;}
        busy.add(player.getUniqueId());
        economy.pendingMarketOrders(account).whenComplete((orders,error)->main(player,()->{
            if(error!=null){busy.remove(player.getUniqueId());failure(player,error);return;}
            if(orders.isEmpty()){cleanCompletedMarkers(player);busy.remove(player.getUniqueId());return;}
            recoverNext(player,orders,0);
        }));
    }
    private void recoverNext(Player player,List<EconomyService.MarketOrder> orders,int index){
        if(index>=orders.size()){busy.remove(player.getUniqueId());plugin.tell(player,"<green>Pedidos pendentes verificados.");cleanCompletedMarkers(player);return;}
        EconomyService.MarketOrder order=orders.get(index);
        if(order.kind().equals("PURCHASE")){deliver(player,order,()->recoverNext(player,orders,index+1));return;}
        int tagged=countTagged(player,order.id());
        if(order.status()==0&&tagged==0){economy.cancelPendingMarketSale(order.id()).whenComplete((ok,e)->main(player,()->recoverNext(player,orders,index+1)));return;}
        economy.markMarketSaleRemoving(order.id()).whenComplete((ok,e)->main(player,()->{
            if(e!=null||!Boolean.TRUE.equals(ok)){failure(player,e==null?new IllegalStateException("venda pendente inválida"):e);busy.remove(player.getUniqueId());return;}
            removeTagged(player,order.id());player.saveData();economy.completeMarketSale(order.id()).whenComplete((done,saleError)->main(player,()->{
                if(saleError!=null||!Boolean.TRUE.equals(done)){failure(player,saleError==null?new IllegalStateException("venda não concluída"):saleError);busy.remove(player.getUniqueId());return;}
                plugin.tell(player,"<green>Venda pendente concluída: <white>"+plugin.formatMoney(order.cents())+"<green>.");recoverNext(player,orders,index+1);
            }));
        }));
    }

    private void deliver(Player player,EconomyService.MarketOrder order){deliver(player,order,()->{});}
    private void deliver(Player player,EconomyService.MarketOrder order,Runnable after){
        if(!player.isOnline())return;
        for(var line:order.items()){
            Material material=Material.matchMaterial(line.material());if(material==null){plugin.tell(player,"<red>Produto pendente inválido; contate a equipe.");busy.remove(player.getUniqueId());return;}
            int current=countTagged(player,order.id(),material),remaining=line.amount()-current;if(remaining<=0)continue;
            int max=material.getMaxStackSize();while(remaining>0){int amount=Math.min(max,remaining);ItemStack stack=new ItemStack(material,amount);mark(stack,order.id());Map<Integer,ItemStack> leftovers=player.getInventory().addItem(stack);if(!leftovers.isEmpty())break;remaining-=amount;}
        }
        player.saveData();
        boolean complete=order.items().stream().allMatch(line->{Material m=Material.matchMaterial(line.material());return m!=null&&countTagged(player,order.id(),m)>=line.amount();});
        if(!complete){busy.remove(player.getUniqueId());plugin.tell(player,"<yellow>Compra paga, mas seu inventário está cheio. Libere espaço e use <white>/loja claim<yellow>.");return;}
        economy.completeMarketPurchase(order.id()).whenComplete((ok,error)->main(player,()->{
            if(error!=null||!Boolean.TRUE.equals(ok)){busy.remove(player.getUniqueId());plugin.tell(player,"<yellow>Itens guardados como entrega pendente. Use /loja claim.");return;}
            untag(player,order.id());player.saveData();busy.remove(player.getUniqueId());if(plugin.questModule()!=null&&order.kind().equalsIgnoreCase("PURCHASE"))plugin.questModule().recordMarket(player,true,"market-purchase:"+order.id());plugin.tell(player,"<green>Compra concluída: <white>"+plugin.formatMoney(order.cents())+"<green>.");after.run();
        }));
    }

    private void open(Player player,String category,int page){
        OrbitMenuApi menuApi=plugin.customMenus();if(menuApi!=null&&menuApi.available()&&menuApi.has("smp_market_shop")){int max=Math.max(0,(visible(category).size()-1)/45);int current=Math.max(0,Math.min(page,max));shopSessions.put(player.getUniqueId(),new ShopSession(category,current));menuApi.open(player,"smp_market_shop");return;}
        List<Product> visible=products.values().stream().filter(p->p.enabled&&(category.equals("todas")||p.category.equals(category))).toList();
        int maxPage=Math.max(0,(visible.size()-1)/45);int current=Math.max(0,Math.min(page,maxPage));MarketHolder holder=new MarketHolder(category,current);
        String categoryLabel=config.getString("categories."+category,category);Inventory inventory=Bukkit.createInventory(holder,54,plugin.mm("<dark_purple>Loja SMP <dark_gray>· <light_purple>"+categoryLabel+" <gray>"+(current+1)+"/"+(maxPage+1)));holder.inventory=inventory;
        int start=current*45;for(int i=0;i<45&&start+i<visible.size();i++)inventory.setItem(i,display(visible.get(start+i)));
        inventory.setItem(45,button(Material.ARROW,"<yellow>Página anterior","<gray>Clique para voltar"));inventory.setItem(49,button(Material.COMPASS,"<light_purple>Categoria: "+category,"<gray>Clique para alternar"));inventory.setItem(53,button(Material.ARROW,"<yellow>Próxima página","<gray>Clique para avançar"));
        player.openInventory(inventory);
    }
    private ItemStack display(Product p){
        ItemStack item=new ItemStack(p.material);ItemMeta meta=item.getItemMeta();if(!p.displayName.isBlank())meta.displayName(plugin.mm(p.displayName));
        List<Component> lore=new ArrayList<>();for(String line:p.lore)lore.add(plugin.mm(line));
        lore.add(plugin.mm("<gray>Compra: <green>"+(p.buyPrice>0?plugin.formatMoney(p.buyPrice):"indisponível")));
        lore.add(plugin.mm("<gray>Venda: <gold>"+(p.sellPrice>0?plugin.formatMoney(p.sellPrice):"indisponível")));
        lore.add(plugin.mm("<dark_gray>Categoria: "+config.getString("categories."+p.category,p.category)));
        lore.add(plugin.mm("<yellow>Clique esquerdo: 1 · direito: 16 · Shift: até 64"));
        meta.lore(lore);item.setItemMeta(meta);return item;
    }
    private ItemStack button(Material m,String name,String lore){ItemStack i=new ItemStack(m);ItemMeta meta=i.getItemMeta();meta.displayName(plugin.mm(name));meta.lore(List.of(plugin.mm(lore)));i.setItemMeta(meta);return i;}
    @EventHandler public void menuClick(InventoryClickEvent event){
        if(event.getView().getTopInventory().getHolder() instanceof MarketHolder holder){
            event.setCancelled(true);if(!(event.getWhoClicked() instanceof Player player)||event.getClickedInventory()!=event.getView().getTopInventory())return;
            int slot=event.getRawSlot();if(slot==45){open(player,holder.category,holder.page-1);return;}if(slot==53){open(player,holder.category,holder.page+1);return;}
            if(slot==49){String next=categories.isEmpty()?"todas":categories.get((categories.indexOf(holder.category)+1+categories.size())%categories.size());open(player,next,0);return;}
            int index=holder.page*45+slot;List<Product> visible=products.values().stream().filter(p->p.enabled&&(holder.category.equals("todas")||p.category.equals(holder.category))).toList();if(slot<0||slot>=45||index>=visible.size())return;
            Product p=visible.get(index);int amount=event.isShiftClick()?64:event.getClick()==ClickType.RIGHT?16:1;buy(player,plugin.accountId(player),p,Math.min(amount,p.maxBuy));
            return;
        }
        if(tagged(event.getCurrentItem())||tagged(event.getCursor())){
            event.setCancelled(true);if(event.getWhoClicked() instanceof Player p)plugin.tell(p,"<yellow>Esse item está sendo processado pelo mercado.");
        }
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getNewItems().values().stream().anyMatch(this::tagged)){e.setCancelled(true);}}
    @EventHandler public void drop(PlayerDropItemEvent e){if(tagged(e.getItemDrop().getItemStack())){e.setCancelled(true);plugin.tell(e.getPlayer(),"<yellow>Esse item está sendo processado pelo mercado.");}}
    @EventHandler public void use(PlayerInteractEvent e){if(tagged(e.getItem()))e.setCancelled(true);}
    @EventHandler public void move(InventoryMoveItemEvent e){if(tagged(e.getItem()))e.setCancelled(true);}
    @EventHandler public void hurt(EntityDamageByEntityEvent e){if(e.getDamager() instanceof Player p&&(tagged(p.getInventory().getItemInMainHand())||tagged(p.getInventory().getItemInOffHand())))e.setCancelled(true);}
    @EventHandler public void death(PlayerDeathEvent e){e.getDrops().removeIf(this::tagged);}
    @EventHandler public void join(PlayerChangedWorldEvent e){if(plugin.isSmpWorld(e.getPlayer().getWorld().getName()))Bukkit.getScheduler().runTaskLater(plugin,()->{if(plugin.accountId(e.getPlayer())!=null)recover(e.getPlayer(),plugin.accountId(e.getPlayer()));},2L);}
    @EventHandler public void auth(LoginEvent e){Bukkit.getScheduler().runTaskLater(plugin,()->{Player p=e.getPlayer();if(p.isOnline()&&plugin.isSmpWorld(p.getWorld().getName())){UUID id=plugin.accountId(p);if(id!=null)recover(p,id);}},2L);}

    private boolean eligible(ItemStack item){return item!=null&&!item.getType().isAir()&&!item.hasItemMeta()&&sellProducts.containsKey(item.getType())&&sellProducts.get(item.getType()).enabled;}
    private boolean hasPermission(Player p,Product product){return product.permission.isBlank()||p.hasPermission(product.permission);}
    private void mark(ItemStack item,UUID order){ItemMeta meta=item.getItemMeta();meta.getPersistentDataContainer().set(orderKey,PersistentDataType.STRING,order.toString());item.setItemMeta(meta);}
    private boolean tagged(ItemStack item){return item!=null&&item.hasItemMeta()&&item.getItemMeta().getPersistentDataContainer().has(orderKey,PersistentDataType.STRING);}
    private UUID marker(ItemStack item){try{return UUID.fromString(item.getItemMeta().getPersistentDataContainer().get(orderKey,PersistentDataType.STRING));}catch(Exception ignored){return null;}}
    private int countTagged(Player p,UUID order){int count=0;for(ItemStack item:p.getInventory().getStorageContents())if(order.equals(marker(item)))count+=item.getAmount();return count;}
    private int countTagged(Player p,UUID order,Material material){int count=0;for(ItemStack item:p.getInventory().getStorageContents())if(item!=null&&item.getType()==material&&order.equals(marker(item)))count+=item.getAmount();return count;}
    private void removeTagged(Player p,UUID order){ItemStack[] contents=p.getInventory().getStorageContents();for(int i=0;i<contents.length;i++)if(order.equals(marker(contents[i])))contents[i]=null;p.getInventory().setStorageContents(contents);if(order.equals(marker(p.getItemOnCursor())))p.setItemOnCursor(null);}
    private void untag(Player p,UUID order){ItemStack[] contents=p.getInventory().getStorageContents();for(ItemStack item:contents)if(order.equals(marker(item))){ItemMeta meta=item.getItemMeta();meta.getPersistentDataContainer().remove(orderKey);item.setItemMeta(meta);}p.getInventory().setStorageContents(contents);ItemStack cursor=p.getItemOnCursor();if(order.equals(marker(cursor))){ItemMeta meta=cursor.getItemMeta();meta.getPersistentDataContainer().remove(orderKey);cursor.setItemMeta(meta);p.setItemOnCursor(cursor);}}
    private void cleanCompletedMarkers(Player p){Set<UUID> ids=new HashSet<>();for(ItemStack item:p.getInventory().getStorageContents()){UUID id=marker(item);if(id!=null)ids.add(id);}for(UUID id:ids)economy.marketOrderPending(id).whenComplete((pending,error)->main(p,()->{if(error==null&&!Boolean.TRUE.equals(pending)){untag(p,id);p.saveData();}}));}
    private void main(Player p,Runnable action){if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())action.run();});}
    private void failure(Player p,Throwable error){Throwable cause=error instanceof CompletionException&&error.getCause()!=null?error.getCause():error;plugin.getLogger().warning("Falha no mercado SMP: "+cause.getMessage());plugin.tell(p,"<red>Não foi possível concluir a operação do mercado. Tente novamente.");}
    private long price(String value){return new BigDecimal(value.replace(',','.')).setScale(2,RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();}
    private record ShopSession(String category,int page){}
    private record Product(String id,Material material,String category,String displayName,List<String> lore,long buyPrice,long sellPrice,int maxBuy,int stock,boolean enabled,String permission){}
    private static final class MarketHolder implements InventoryHolder{final String category;final int page;Inventory inventory;MarketHolder(String category,int page){this.category=category;this.page=page;}@Override public Inventory getInventory(){return inventory;}}
}
