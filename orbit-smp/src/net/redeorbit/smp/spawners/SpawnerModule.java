package net.redeorbit.smp.spawners;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;

/** Virtual, SMP-only spawners. Natural spawners are never registered or modified. */
public final class SpawnerModule implements Listener, CommandExecutor, TabCompleter, AutoCloseable {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String SHOP = "orbit_spawners_shop", MANAGER = "orbit_spawners_manager";
    private static final String HITS = "orbit_spawners_hits", XP = "orbit_spawners_xp";
    private static final String LOOT = "orbit_spawners_loot", UPGRADE = "orbit_spawners_upgrade";
    private static final String ADMIN = "orbit_spawners_admin";
    private static final List<EntityType> TYPES = List.of(EntityType.CHICKEN, EntityType.SKELETON, EntityType.BLAZE,
            EntityType.ZOMBIE, EntityType.BREEZE, EntityType.PIG, EntityType.CAVE_SPIDER);
    private static final Map<EntityType, String> NAMES = Map.of(
            EntityType.CHICKEN,"Galinha",EntityType.SKELETON,"Esqueleto",EntityType.BLAZE,"Blaze",
            EntityType.ZOMBIE,"Zumbi",EntityType.BREEZE,"Breeze",EntityType.PIG,"Porco",EntityType.CAVE_SPIDER,"Aranha das Cavernas");
    private static final Map<EntityType, String> COLORS = Map.of(
            EntityType.CHICKEN,"<#ffe9a8>",EntityType.SKELETON,"<#d9dde3>",EntityType.BLAZE,"<#ff9a1f>",
            EntityType.ZOMBIE,"<#6fd16f>",EntityType.BREEZE,"<#8fdcff>",EntityType.PIG,"<#ffa6c0>",EntityType.CAVE_SPIDER,"<#2fc7b0>");
    private static String color(EntityType type){return COLORS.getOrDefault(type,"<light_purple>");}
    private final OrbitSMP plugin;
    private final NamespacedKey itemIdKey, visualIdKey, blockIdKey;
    private final Map<String, Data> records = new ConcurrentHashMap<>();
    private final Map<String, String> placedByBlock = new ConcurrentHashMap<>();
    private final Map<UUID, String> selected = new ConcurrentHashMap<>();
    private final Map<String, Long> attackCooldown = new ConcurrentHashMap<>();
    private final Set<String> dirty = ConcurrentHashMap.newKeySet();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OrbitSMP-SpawnerStore"); t.setDaemon(true); return t;
    });
    private final AtomicBoolean closed = new AtomicBoolean();
    private final File database;
    private final File configFile;
    private FileConfiguration spawnerConfig;
    private Connection connection;
    private Object menuApi;
    private Class<?> menuApiClass;
    private BukkitTask ticker, saver;
    private long mobsGenerated, virtualKills, visualEntities, processingNanos;
    private int activeCount;
    private final Set<UUID> purchasesInFlight = ConcurrentHashMap.newKeySet();
    private final Set<String> upgradesInFlight = ConcurrentHashMap.newKeySet();

    private static final class Data {
        String id, ownerName, world;
        UUID owner;
        EntityType type;
        int x, y, z, level, perHit, mobs, xp;
        long nextAt;
        final Map<Material,Integer> loot = new EnumMap<>(Material.class);
        final Set<UUID> trusted = new HashSet<>();
        UUID visual;
        boolean placed;
        boolean visualEnabled = true;
    }

    public SpawnerModule(OrbitSMP plugin) throws Exception {
        this.plugin = plugin;
        itemIdKey = new NamespacedKey(plugin, "spawner-id");
        visualIdKey = new NamespacedKey(plugin, "spawner-visual-id");
        blockIdKey = new NamespacedKey(plugin, "spawner-block-id");
        database = new File(plugin.getDataFolder(), "spawners.db");
        database.getParentFile().mkdirs();
        configFile = new File(plugin.getDataFolder(), "spawners.yml");
        loadSpawnerConfig();
        openDatabase(); loadDatabase();
        setupMenus();
        Objects.requireNonNull(plugin.getCommand("spawners"), "comando spawners ausente").setExecutor(this);
        Objects.requireNonNull(plugin.getCommand("spawners"), "comando spawners ausente").setTabCompleter(this);
        Objects.requireNonNull(plugin.getCommand("spawner"), "comando spawner ausente").setExecutor(this);
        Objects.requireNonNull(plugin.getCommand("spawner"), "comando spawner ausente").setTabCompleter(this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        saver = Bukkit.getScheduler().runTaskTimer(plugin, this::saveDirty, 100L, 100L);
    }

    private void openDatabase() throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + database.getAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL"); s.execute("PRAGMA synchronous=FULL");
            s.execute("CREATE TABLE IF NOT EXISTS spawners (id TEXT PRIMARY KEY, owner TEXT NOT NULL, owner_name TEXT NOT NULL, type TEXT NOT NULL, placed INTEGER NOT NULL, world TEXT, x INTEGER, y INTEGER, z INTEGER, level INTEGER NOT NULL, per_hit INTEGER NOT NULL, mobs INTEGER NOT NULL, xp INTEGER NOT NULL, loot TEXT NOT NULL, trusted TEXT NOT NULL, next_at INTEGER NOT NULL, visual_enabled INTEGER NOT NULL DEFAULT 1)");
            boolean hasVisualEnabled = false;
            try (ResultSet columns = s.executeQuery("PRAGMA table_info(spawners)")) {
                while (columns.next()) if ("visual_enabled".equalsIgnoreCase(columns.getString("name"))) hasVisualEnabled = true;
            }
            if (!hasVisualEnabled) s.execute("ALTER TABLE spawners ADD COLUMN visual_enabled INTEGER NOT NULL DEFAULT 1");
        }
    }

    private void loadDatabase() throws SQLException {
        try (PreparedStatement q = connection.prepareStatement("SELECT * FROM spawners"); ResultSet r = q.executeQuery()) {
            while (r.next()) {
                try {
                    Data d = new Data(); d.id=r.getString("id"); d.owner=UUID.fromString(r.getString("owner")); d.ownerName=r.getString("owner_name");
                    d.type=EntityType.valueOf(r.getString("type")); d.placed=r.getInt("placed")!=0; d.world=r.getString("world");
                    d.x=r.getInt("x"); d.y=r.getInt("y"); d.z=r.getInt("z"); d.level=r.getInt("level"); d.perHit=r.getInt("per_hit");
                    d.mobs=r.getInt("mobs"); d.xp=r.getInt("xp"); d.nextAt=r.getLong("next_at"); d.visualEnabled=r.getInt("visual_enabled")!=0;
                    decodeLoot(r.getString("loot"),d); decodeTrusted(r.getString("trusted"),d);
                    if (!TYPES.contains(d.type)) continue;
                    if (d.placed && (d.world==null || !plugin.isSmpWorld(d.world))) d.placed=false;
                    records.put(d.id,d);
                    if(d.placed) placedByBlock.put(blockKey(d.world,d.x,d.y,d.z),d.id);
                } catch (RuntimeException ex) { plugin.getLogger().warning("Registro de spawner inválido ignorado: " + ex.getMessage()); }
            }
        }
    }

    private void setupMenus() {
        Plugin cm=Bukkit.getPluginManager().getPlugin("CustomMenus"); if(cm==null||!cm.isEnabled())return;
        try {
            menuApiClass=Class.forName("net.redeorbit.custommenus.api.CustomMenusAPI",true,cm.getClass().getClassLoader());
            menuApi=Bukkit.getServicesManager().load(menuApiClass); if(menuApi==null)return;
            action("orbit.spawners.buy",this::buyAction); action("orbit.spawners.manager",this::managerAction);
            action("orbit.spawners.action",this::managerButton); action("orbit.spawners.hit",this::hitAction);
            action("orbit.spawners.loot",this::lootAction); action("orbit.spawners.upgrade",this::upgradeAction);
            action("orbit.spawners.admin",this::adminAction); action("orbit.spawners.lootall",(p,v)->claimAll(p));
            action("orbit.spawners.lootitem",(p,v)->true);
            invoke("registerDynamicItem", "orbit.spawners.lootitem", (BiFunction<Player,String,ItemStack>) this::lootDisplayItem);
            placeholders(); createMenus();
        } catch(Exception ex) { plugin.getLogger().warning("CustomMenus indisponível para Spawners Evolutivos: "+ex.getMessage()); menuApi=null; }
    }

    @SuppressWarnings("unchecked") private void action(String id,BiFunction<Player,String,Boolean> handler) throws Exception {
        invoke("registerAction",id,handler);
    }
    private Object invoke(String name,Object... args) throws Exception {
        for(Method m:menuApiClass.getMethods()) if(m.getName().equals(name)&&m.getParameterCount()==args.length) return m.invoke(menuApi,args);
        throw new NoSuchMethodException(name);
    }
    private boolean menuCall(String name,Object...args) throws Exception { return Boolean.TRUE.equals(invoke(name,args)); }
    private boolean hasMenu(String id) throws Exception { return Boolean.TRUE.equals(invoke("hasMenu",id)); }
    private void placeholders() throws Exception {
        List<String> keys=new ArrayList<>(List.of("type","level","mobs","per_hit","rate","xp","id","capacity","next_level","next_rate","cost_emerald","cost_diamond","owned","unplaced","owned_emerald","owned_diamond","visual"));
        for(int i=0;i<27;i++){keys.add("loot_name_"+i);keys.add("loot_amount_"+i);}
        for(String key:keys) {
            String field="spawner_"+key;
            invoke("registerPlaceholder",field,(java.util.function.Function<Player,String>)p->placeholder(p,key));
        }
    }
    private String placeholder(Player p,String key) {
        Data d=selectedData(p); if(key.equals("owned"))return Integer.toString((int)records.values().stream().filter(x->x.owner.equals(p.getUniqueId())).count());
        if(key.startsWith("loot_name_")||key.startsWith("loot_amount_")) {
            boolean amount=key.startsWith("loot_amount_");int index=parseInt(key.substring(key.lastIndexOf('_')+1),-1);
            List<Map.Entry<Material,Integer>> entries=d==null?List.of():new ArrayList<>(d.loot.entrySet());
            if(index<0||index>=entries.size())return amount?"0":"Vazio";
            return amount?Integer.toString(entries.get(index).getValue()):entries.get(index).getKey().name();
        }
        if(d==null)return "-";
        return switch(key) {
            case "type"->NAMES.getOrDefault(d.type,d.type.name()); case "level"->Integer.toString(d.level); case "mobs"->Integer.toString(d.mobs); case "per_hit"->Integer.toString(d.perHit);
            case "rate"->rate(d.type,d.level)+"s"; case "xp"->Integer.toString(d.xp); case "id"->d.id.substring(0,8);
            case "capacity"->Integer.toString(lootCount(d)); case "next_level"->Integer.toString(Math.min(maxLevel(),d.level+1));
            case "next_rate"->rate(d.type,Math.min(maxLevel(),d.level+1))+"s"; case "cost_emerald"->Integer.toString(upgradeCost(d.level)[0]);
            case "cost_diamond"->Integer.toString(upgradeCost(d.level)[1]); case "owned_emerald"->Integer.toString(count(p,Material.EMERALD)); case "owned_diamond"->Integer.toString(count(p,Material.DIAMOND)); case "unplaced"->Boolean.toString(!d.placed); case "visual"->d.visualEnabled?"Ativada":"Desativada"; default->"-";
        };
    }

    private void createMenus() throws Exception {
        create(SHOP,"<gradient:#8b35ff:#cf79ff><bold>LOJA DE SPAWNERS - ORBIT</bold></gradient>",3);
        int[] slots={10,11,12,13,14,15,16}; String[] mats={"EGG","BONE","BLAZE_ROD","ROTTEN_FLESH","BREEZE_ROD","PORKCHOP","FERMENTED_SPIDER_EYE"};
        for(int i=0;i<TYPES.size();i++) { EntityType type=TYPES.get(i); int slot=slots[i]; String key=type.name().toLowerCase(Locale.ROOT);
            set(SHOP,slot,mats[i],1,color(type)+"<bold>Spawner de "+NAMES.get(type)+"</bold>",List.of("<gray>Geração inicial: 1 a cada "+rate(type,1)+"s","<gray>Limite: "+maxMobs()+" criaturas","<yellow>Preço: "+priceText(type),"<gray>Melhorias até o nível "+maxLevel(),"<green>Clique para comprar"),"orbit.spawners.buy",key);
        }
        create(MANAGER,"<gradient:#8b35ff:#cf79ff><bold>GERENCIADOR DE SPAWNER</bold></gradient>",3);
        set(MANAGER,4,"SPAWNER",1,"<light_purple>Spawner de {spawner_type}",List.of("<gray>Nível: <white>{spawner_level}","<gray>Acumulados: <white>{spawner_mobs}","<gray>Geração: <white>1 / {spawner_rate}","<gray>XP guardado: <white>{spawner_xp}"),null,null);
        actionItem(MANAGER,10,"ARMOR_STAND","<aqua>Visual do mob: <white>{spawner_visual}",List.of("<gray>Ativa ou desativa a representação","<gray>Não altera o estoque nem a geração"),"spawn");
        actionItem(MANAGER,11,"IRON_SWORD","<yellow>Mobs por golpe",List.of("<gray>Atual: {spawner_per_hit}","<yellow>Configurar quantidade"),"hits");
        actionItem(MANAGER,12,"EXPERIENCE_BOTTLE","<green>XP armazenado",List.of("<gray>XP: {spawner_xp}","<yellow>Clique para resgatar"),"xp");
        actionItem(MANAGER,13,"CHEST","<gold>Armazenamento de loot",List.of("<gray>Itens guardados: {spawner_capacity}","<yellow>Abrir armazenamento"),"loot");
        actionItem(MANAGER,14,"EMERALD","<light_purple>Melhorar spawner",List.of("<gray>Nível atual: {spawner_level}","<yellow>Ver custos e benefício"),"upgrade");
        actionItem(MANAGER,15,"BOOK","<white>Informações",List.of("<gray>ID: {spawner_id}","<gray>Tipo: {spawner_type}","<gray>Estoque: {spawner_mobs}"),"info");
        create(HITS,"<yellow>MOBS ELIMINADOS POR GOLPE",3);
        int[] values={1,5,10,25,64}; for(int i=0;i<values.length;i++) set(HITS,10+i,"IRON_SWORD",1,"<yellow>"+values[i]+" por golpe",List.of("<gray>Independe da arma","<green>Selecionar"),"orbit.spawners.hit",Integer.toString(values[i]));
        set(HITS,16,"NETHER_STAR",1,"<light_purple>Máximo permitido",List.of("<gray>Limite: "+maxHit(),"<green>Selecionar"),"orbit.spawners.hit","max");
        create(XP,"<green>XP DO SPAWNER",3);
        set(XP,13,"EXPERIENCE_BOTTLE",1,"<green>Resgatar XP: {spawner_xp}",List.of("<gray>XP em pontos, sem orbes no chão","<yellow>Clique para resgatar tudo"),"orbit.spawners.action","xp");
        create(LOOT,"<gold>ARMAZENAMENTO DE LOOT",4);
        for(int i=0;i<27;i++) {
            set(LOOT,i,"PAPER",1,"<white>{spawner_loot_name_"+i+"}",List.of("<gray>Quantidade: <white>{spawner_loot_amount_"+i+"}","<yellow>Clique para resgatar até uma pilha"),"orbit.spawners.lootitem",Integer.toString(i));
            menuCall("addItemAction",LOOT,i,"left","CUSTOM","orbit.spawners.loot|"+i);
        }
        set(LOOT,31,"HOPPER",1,"<gold>Resgatar tudo",List.of("<gray>O que não couber permanece guardado"),"orbit.spawners.lootall","");
        set(LOOT,35,"ARROW",1,"<white>Voltar",List.of(),"orbit.spawners.action","back");
        create(UPGRADE,"<light_purple>MELHORAR SPAWNER",3);
        set(UPGRADE,11,"EMERALD",1,"<green>Esmeraldas: {spawner_cost_emerald}",List.of("<gray>Na sua mochila: {spawner_owned_emerald}"),null,null);
        set(UPGRADE,13,"CLOCK",1,"<light_purple>Nível {spawner_level} → {spawner_next_level}",List.of("<gray>Agora: 1 mob / {spawner_rate}","<gray>Depois: 1 mob / {spawner_next_rate}"),null,null);
        set(UPGRADE,15,"DIAMOND",1,"<aqua>Diamantes: {spawner_cost_diamond}",List.of("<gray>Na sua mochila: {spawner_owned_diamond}"),null,null);
        set(UPGRADE,22,"LIME_DYE",1,"<green>Confirmar melhoria",List.of("<gray>Consome os materiais ao confirmar"),"orbit.spawners.upgrade","confirm");
        set(UPGRADE,18,"ARROW",1,"<white>Voltar",List.of(),"orbit.spawners.action","back");
        create(ADMIN,"<red>ADMINISTRAÇÃO DE SPAWNERS",3);
        set(ADMIN,10,"BOOK",1,"<white>Inspecionar selecionado",List.of("<gray>Use /spawner admin inspect"),"orbit.spawners.admin","inspect");
        set(ADMIN,12,"CLOCK",1,"<yellow>Estatísticas técnicas",List.of("<gray>Totais, ativos, visuais e abates"),"orbit.spawners.admin","stats");
        set(ADMIN,14,"GOLD_INGOT",1,"<gold>Preços e limites",List.of("<gray>Edite spawners.yml e use reload"),"orbit.spawners.admin","config");
        set(ADMIN,16,"REDSTONE",1,"<red>Recarregar configuração",List.of(),"orbit.spawners.admin","reload");
        set(ADMIN,22,"ARROW",1,"<white>Voltar à loja",List.of(),"orbit.spawners.admin","shop");
    }
    private void create(String id,String title,int rows)throws Exception { if(!hasMenu(id))menuCall("createMenu",id,title,rows); }
    private void set(String menu,int slot,String material,int amount,String name,List<String> lore,String action,String value)throws Exception {
        menuCall("setItem",menu,slot,material,amount,name,lore);
        if(action!=null)menuCall("addItemAction",menu,slot,"left","CUSTOM",action+"|"+value);
    }
    private void actionItem(String menu,int slot,String material,String name,List<String> lore,String action)throws Exception { set(menu,slot,material,1,name,lore,"orbit.spawners.action",action); }
    private boolean open(Player p,String id)throws Exception { if(menuApi==null)return false; return Boolean.TRUE.equals(invoke("openMenu",p,id)); }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        String root=command.getName().toLowerCase(Locale.ROOT);
        if(!(sender instanceof Player p)) { if(root.equals("spawner")&&args.length>0&&args[0].equalsIgnoreCase("admin"))return adminCommand(sender,args); sender.sendMessage("Este comando deve ser usado no jogo."); return true; }
        if(!plugin.isSmpWorld(p.getWorld().getName())) { plugin.tell(p,"<red>Spawners Evolutivos só funcionam nos mundos do SMP."); return true; }
        if(root.equals("spawners")) { if(args.length==0||args[0].equalsIgnoreCase("loja")||args[0].equalsIgnoreCase("shop")) { if(menuApi==null){plugin.tell(p,"<red>CustomMenus não está disponível.");return true;} try{open(p,SHOP);}catch(Exception ex){plugin.tell(p,"<red>Não foi possível abrir a loja.");} return true;} plugin.tell(p,"<light_purple>Uso: /spawners [loja|shop]");return true; }
        if(args.length==0||args[0].equalsIgnoreCase("ajuda")||args[0].equalsIgnoreCase("help")){help(p);return true;}
        if(args[0].equalsIgnoreCase("admin"))return adminCommand(p,args);
        if(args[0].equalsIgnoreCase("autorizar")||args[0].equalsIgnoreCase("trust"))return trustCommand(p,args,true);
        if(args[0].equalsIgnoreCase("revogar")||args[0].equalsIgnoreCase("untrust"))return trustCommand(p,args,false);
        if(args[0].equalsIgnoreCase("info")){Data d=selectedData(p);if(d==null)d=targetSpawner(p);if(d==null){plugin.tell(p,"<red>Olhe para um spawner especial e use /spawner info.");return true;}selected.put(p.getUniqueId(),d.id);info(p,d);return true;}
        plugin.tell(p,"<light_purple>Uso: /spawner <info|ajuda|admin>");return true;
    }

    private boolean adminCommand(CommandSender sender,String[] args) {
        if(!sender.hasPermission("orbitsmp.spawners.admin")){plugin.tell(sender,"<red>Você não tem permissão para administrar spawners.");return true;}
        if(sender instanceof Player p && !plugin.isAdminModeActive(p)){plugin.tell(p,"<red>Ative o Admin Mode para usar comandos administrativos.");return true;}
        if(args.length<2){if(sender instanceof Player p){try{open(p,ADMIN);}catch(Exception ignored){} }else plugin.tell(sender,"<light_purple>Uso: /spawner admin <give|reload|inspect|setlevel|stats>");return true;}
        String sub=args[1].toLowerCase(Locale.ROOT);
        switch(sub){
            case "ajuda","help"->{adminHelp(sender);}
            case "preco","price"->{
                if(args.length<4){plugin.tell(sender,"<yellow>Uso: /spawner admin preco <tipo> <valor>");return true;}
                EntityType type=parseType(args[2]); BigDecimal amount;
                try{amount=new BigDecimal(args[3].replace(',','.')).setScale(2,RoundingMode.UNNECESSARY);}catch(Exception ex){amount=null;}
                if(type==null||amount==null||amount.signum()<0||amount.compareTo(new BigDecimal("1000000000"))>0){plugin.tell(sender,"<red>Informe um tipo válido e um preço entre 0 e 1.000.000.000, com até duas casas.");return true;}
                spawnerConfig.set("spawners.shop.prices."+type.name().toLowerCase(Locale.ROOT),amount.doubleValue());
                try{spawnerConfig.save(configFile);refreshShop();plugin.tell(sender,"<green>Preço do spawner de "+NAMES.get(type)+" definido para "+plugin.formatMoney(amount.movePointRight(2).longValueExact())+" Lumens.");}
                catch(Exception ex){plugin.tell(sender,"<red>Não foi possível salvar o preço: "+ex.getMessage());}
            }
            case "reload"->{reloadSpawnerConfig(); plugin.tell(sender,"<green>Configuração dos spawners recarregada.");}
            case "stats"->{plugin.tell(sender,"<light_purple>Spawners: <white>"+records.values().stream().filter(d->d.placed).count()+" colocados, "+activeCount+" ativos, "+visualEntities+" visuais; "+virtualKills+" abates virtuais; geração nesta sessão: "+mobsGenerated+".");}
            case "give"->{if(args.length<4){plugin.tell(sender,"<red>Uso: /spawner admin give <jogador> <tipo> [quantidade]");return true;}Player target=Bukkit.getPlayerExact(args[2]);EntityType type=parseType(args[3]);int amount=1;try{if(args.length>4)amount=Integer.parseInt(args[4]);}catch(Exception ignored){amount=0;}if(target==null||!plugin.isSmpWorld(target.getWorld().getName())||type==null||amount<1||amount>64){plugin.tell(sender,"<red>Jogador no SMP, tipo válido e quantidade de 1 a 64 são necessários.");return true;}long empty=Arrays.stream(target.getInventory().getStorageContents()).filter(Objects::isNull).count();if(empty<amount){plugin.tell(sender,"<red>O inventário de "+target.getName()+" precisa de "+amount+" espaços livres.");return true;}for(int i=0;i<amount;i++)target.getInventory().addItem(createSpawnerItem(target,type));plugin.tell(sender,"<green>Entregues "+amount+" spawners de "+NAMES.get(type)+" para "+target.getName()+".");}
            case "inspect"->{Data d=sender instanceof Player p?targetSpawner(p):null;if(d==null){plugin.tell(sender,"<red>Olhe para um spawner especial e tente novamente.");return true;}if(sender instanceof Player p)selected.put(p.getUniqueId(),d.id);info(sender,d);}
            case "setlevel"->{if(args.length<3){plugin.tell(sender,"<red>Uso: /spawner admin setlevel <1-5>");return true;}int level;try{level=Integer.parseInt(args[2]);}catch(Exception ex){level=0;}Data d=sender instanceof Player p?selectedData(p):null;if(d==null||level<1||level>maxLevel()){plugin.tell(sender,"<red>Selecione um spawner e informe nível de 1 a "+maxLevel()+".");return true;}d.level=level;mark(d,true);plugin.tell(sender,"<green>Nível definido para "+level+".");}
            default->plugin.tell(sender,"<light_purple>Uso: /spawner admin <give|reload|inspect|setlevel|stats>");
        }return true;
    }

    private void adminHelp(CommandSender s){plugin.tell(s,"<light_purple><bold>Administração de spawners</bold>");plugin.tell(s,"<gray>/spawner admin give <jogador> <tipo> [quantidade] <dark_gray>— entrega spawners especiais.");plugin.tell(s,"<gray>/spawner admin inspect <dark_gray>— consulta o spawner apontado.");plugin.tell(s,"<gray>/spawner admin setlevel <1-5> <dark_gray>— altera o spawner selecionado.");plugin.tell(s,"<gray>/spawner admin preco <tipo> <valor> <dark_gray>— ajusta o preço em Lumens.");plugin.tell(s,"<gray>/spawner admin stats | reload <dark_gray>— estatísticas ou recarga de spawners.yml.");plugin.tell(s,"<dark_gray>Tipos: chicken, skeleton, blaze, zombie, breeze, pig.");}
    private void refreshShop(){
        if(menuApi==null)return;
        try{
            int[] slots={10,11,12,13,14,15,16};
            String[] mats={"EGG","BONE","BLAZE_ROD","ROTTEN_FLESH","BREEZE_ROD","PORKCHOP","FERMENTED_SPIDER_EYE"};
            for(int i=0;i<TYPES.size();i++){
                EntityType type=TYPES.get(i);
                menuCall("setItem",SHOP,slots[i],mats[i],1,color(type)+"<bold>Spawner de "+NAMES.get(type)+"</bold>",List.of("<gray>Geração inicial: 1 a cada "+rate(type,1)+"s","<gray>Limite: "+maxMobs()+" criaturas","<yellow>Preço: "+priceText(type),"<gray>Melhorias até o nível "+maxLevel(),"<green>Clique para comprar"));
            }
        }catch(Exception ex){plugin.getLogger().warning("Não foi possível atualizar a loja de spawners: "+ex.getMessage());}
    }

    private void help(CommandSender s){plugin.tell(s,"<light_purple>Comandos: <white>/spawners loja <gray>abre loja; <white>/spawner info <gray>consulta spawner; <white>/spawner autorizar|revogar <jogador> <gray>gerencia acesso; <white>/spawner admin <gray>painel da equipe. Interaja com seu spawner para gerenciar.");}
    private boolean trustCommand(Player p,String[] args,boolean add){Data d=selectedData(p);if(d==null)d=targetSpawner(p);if(d==null||!d.owner.equals(p.getUniqueId())){plugin.tell(p,"<red>Só o proprietário pode alterar os acessos deste spawner.");return true;}if(args.length<2){plugin.tell(p,"<yellow>Uso: /spawner "+(add?"autorizar":"revogar")+" <jogador>");return true;}OfflinePlayer target=Bukkit.getOfflinePlayer(args[1]);if(target.getName()==null){plugin.tell(p,"<red>Jogador desconhecido.");return true;}if(target.getUniqueId().equals(d.owner)){plugin.tell(p,"<yellow>O proprietário já tem acesso.");return true;}if(add)d.trusted.add(target.getUniqueId());else d.trusted.remove(target.getUniqueId());mark(d,true);plugin.tell(p,add?"<green>Jogador autorizado neste spawner.":"<green>Acesso removido.");return true;}
    private void info(CommandSender s,Data d){plugin.tell(s,"<light_purple>Spawner de <white>"+NAMES.get(d.type)+" <gray>nível <white>"+d.level+" <gray>• estoque <white>"+d.mobs+" <gray>• por golpe <white>"+d.perHit+" <gray>• XP <white>"+d.xp+" <gray>• loot <white>"+lootCount(d)+".");}

    private ItemStack createSpawnerItem(Player owner,EntityType type){String id=UUID.randomUUID().toString();Data d=new Data();d.id=id;d.owner=owner.getUniqueId();d.ownerName=owner.getName();d.type=type;d.level=1;d.perHit=Math.max(1,Math.min(maxHit(),config().getInt("combat.default-mobs-per-hit",1)));d.xp=0;d.mobs=0;d.placed=false;d.nextAt=System.currentTimeMillis()+rate(type,1)*1000L;records.put(id,d);mark(d,true);ItemStack item=new ItemStack(Material.SPAWNER);ItemMeta meta=item.getItemMeta();meta.displayName(MM.deserialize("<gradient:#8b35ff:#cf79ff><bold>Spawner de "+NAMES.get(type)+"</bold></gradient>"));meta.lore(List.of(MM.deserialize("<gray>Spawner evolutivo do Orbit SMP"),MM.deserialize("<dark_gray>ID protegido")));meta.getPersistentDataContainer().set(itemIdKey,PersistentDataType.STRING,id);item.setItemMeta(meta);return item;}

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void place(BlockPlaceEvent e){ItemStack item=e.getItemInHand();if(item==null||!item.hasItemMeta())return;String id=item.getItemMeta().getPersistentDataContainer().get(itemIdKey,PersistentDataType.STRING);if(id==null)return;Data d=records.get(id);if(d==null||d.placed){e.setCancelled(true);plugin.tell(e.getPlayer(),"<red>Este spawner não é válido ou já foi colocado.");return;}if(!plugin.isSmpWorld(e.getBlock().getWorld().getName())){e.setCancelled(true);plugin.tell(e.getPlayer(),"<red>Use spawners evolutivos somente nos mundos do SMP.");return;}if(!d.owner.equals(e.getPlayer().getUniqueId())&&!d.trusted.contains(e.getPlayer().getUniqueId())){e.setCancelled(true);plugin.tell(e.getPlayer(),"<red>Este spawner pertence a outra pessoa.");return;}Block b=e.getBlockPlaced();d.placed=true;placedByBlock.put(blockKey(b.getWorld().getName(),b.getX(),b.getY(),b.getZ()),d.id);d.world=b.getWorld().getName();d.x=b.getX();d.y=b.getY();d.z=b.getZ();d.nextAt=System.currentTimeMillis()+rate(d.type,d.level)*1000L;mark(d,true);Bukkit.getScheduler().runTask(plugin,()->{if(b.getType()==Material.SPAWNER&&b.getState() instanceof CreatureSpawner cs){cs.setSpawnedType(d.type);cs.setMaxSpawnDelay(1_000_000);cs.setMinSpawnDelay(1_000_000);cs.setRequiredPlayerRange(0);cs.getPersistentDataContainer().set(blockIdKey,PersistentDataType.STRING,d.id);cs.update(true,false);}});}

    @EventHandler(priority=EventPriority.HIGHEST) public void interact(PlayerInteractEvent e){if(e.getHand()!=EquipmentSlot.HAND||e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getClickedBlock()==null||e.getClickedBlock().getType()!=Material.SPAWNER)return;Data d=at(e.getClickedBlock());if(d==null)return;e.setCancelled(true);e.setUseInteractedBlock(Event.Result.DENY);e.setUseItemInHand(Event.Result.DENY);openManager(e.getPlayer(),d);}
    @EventHandler(priority=EventPriority.HIGHEST) public void clickVisual(PlayerInteractEntityEvent e){String id=e.getRightClicked().getPersistentDataContainer().get(visualIdKey,PersistentDataType.STRING);if(id==null)return;e.setCancelled(true);if(e.getHand()!=EquipmentSlot.HAND)return;openManager(e.getPlayer(),records.get(id));}
    private void openManager(Player p,Data d){if(d==null||!d.placed){plugin.tell(p,"<red>Este spawner não está mais colocado.");return;}if(!canUse(p,d)){plugin.tell(p,"<red>Somente o proprietário ou jogadores autorizados podem usar este spawner.");return;}selected.put(p.getUniqueId(),d.id);if(menuApi==null){info(p,d);return;}try{open(p,MANAGER);}catch(Exception ex){plugin.tell(p,"<red>Não foi possível abrir o gerenciador.");}}

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void attack(EntityDamageByEntityEvent e){String id=e.getEntity().getPersistentDataContainer().get(visualIdKey,PersistentDataType.STRING);if(id==null)return;e.setCancelled(true);if(!(e.getDamager() instanceof Player p))return;Data d=records.get(id);if(d==null||!d.placed||!p.getWorld().equals(e.getEntity().getWorld())||!plugin.isSmpWorld(p.getWorld().getName()))return;if(!canUse(p,d)){plugin.tell(p,"<red>Você não está autorizado neste spawner.");return;}long now=System.currentTimeMillis();String cooldownKey=p.getUniqueId()+":"+d.id;long last=attackCooldown.getOrDefault(cooldownKey,0L);if(now-last<config().getLong("combat.player-cooldown-ms",250)){return;}attackCooldown.put(cooldownKey,now);int kill=Math.min(Math.min(d.perHit,maxHit()),d.mobs);if(kill<=0){plugin.tell(p,"<yellow>Este spawner ainda não possui criaturas acumuladas.");return;}
        Map<Material,Integer> gain=rollLoot(d.type,kill);int xpGain=rollXp(d.type,kill);long incomingLoot=gain.values().stream().mapToLong(Integer::longValue).sum();if((long)lootCount(d)+incomingLoot>lootCapacity()||(long)d.xp+xpGain>xpCapacity()){plugin.tell(p,"<red>Armazenamento cheio. Resgate XP e loot antes de abater mais criaturas.");return;}
        d.mobs-=kill;d.xp+=xpGain;gain.forEach((m,a)->d.loot.merge(m,a,Integer::sum));virtualKills+=kill;mark(d,true);p.playSound(e.getEntity().getLocation(),Sound.ENTITY_EXPERIENCE_ORB_PICKUP,0.7f,1.2f);refresh(p);}

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void naturalSpawn(SpawnerSpawnEvent e){if(at(e.getSpawner().getBlock())!=null)e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void breakBlock(BlockBreakEvent e){Data d=at(e.getBlock());if(d==null)return;if(!canUse(e.getPlayer(),d)){e.setCancelled(true);plugin.tell(e.getPlayer(),"<red>Você não pode remover este spawner.");return;}if(d.mobs>0||d.xp>0||!d.loot.isEmpty()){e.setCancelled(true);plugin.tell(e.getPlayer(),"<red>Resgate todas as criaturas, XP e loot antes de remover o spawner.");return;}if(config().getBoolean("breaking.require-silk-touch",true)&&!e.getPlayer().getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)){e.setCancelled(true);plugin.tell(e.getPlayer(),"<red>Toque Suave é necessário para recuperar este spawner.");return;}if(e.getPlayer().getInventory().firstEmpty()<0){e.setCancelled(true);plugin.tell(e.getPlayer(),"<red>Libere um espaço no inventário antes de remover o spawner.");return;}e.setCancelled(true);e.getBlock().setType(Material.AIR,false);placedByBlock.remove(blockKey(d.world,d.x,d.y,d.z),d.id);d.placed=false;removeVisual(d);d.world=null;mark(d,true);e.getPlayer().getInventory().addItem(createExistingItem(d));plugin.tell(e.getPlayer(),"<green>Spawner recuperado com tipo e nível preservados.");}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void explosion(EntityExplodeEvent e){e.blockList().removeIf(b->at(b)!=null);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void blockExplosion(BlockExplodeEvent e){e.blockList().removeIf(b->at(b)!=null);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void piston(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(b->at(b)!=null||at(b.getRelative(e.getDirection()))!=null))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void piston(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(b->at(b)!=null||at(b.getRelative(e.getDirection()))!=null))e.setCancelled(true);}
    @EventHandler public void quit(PlayerQuitEvent e){selected.remove(e.getPlayer().getUniqueId());attackCooldown.keySet().removeIf(k->k.startsWith(e.getPlayer().getUniqueId()+":"));}
    @EventHandler public void chunkUnload(ChunkUnloadEvent e){for(Entity entity:e.getChunk().getEntities())if(entity.getPersistentDataContainer().has(visualIdKey,PersistentDataType.STRING))entity.remove();}

    private ItemStack createExistingItem(Data d){ItemStack item=new ItemStack(Material.SPAWNER);ItemMeta m=item.getItemMeta();m.displayName(MM.deserialize("<gradient:#8b35ff:#cf79ff><bold>Spawner de "+NAMES.get(d.type)+"</bold></gradient>"));m.lore(List.of(MM.deserialize("<gray>Nível "+d.level+" • "+NAMES.get(d.type)),MM.deserialize("<dark_gray>ID protegido")));m.getPersistentDataContainer().set(itemIdKey,PersistentDataType.STRING,d.id);item.setItemMeta(m);return item;}

    private boolean buyAction(Player p,String raw){EntityType type=parseType(raw);if(type==null)return true;if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Compra disponível somente no SMP.");return true;}long cents=priceCents(type);if(cents<0){plugin.tell(p,"<red>Preço ainda não configurado para este tipo. Equipe: ajuste spawners.yml.");return true;}if(p.getInventory().firstEmpty()<0){plugin.tell(p,"<red>Libere um espaço no inventário antes da compra.");return true;}if(!purchasesInFlight.add(p.getUniqueId())){plugin.tell(p,"<yellow>Sua compra anterior ainda está sendo processada.");return true;}UUID account=plugin.accountId(p);if(account==null){purchasesInFlight.remove(p.getUniqueId());plugin.tell(p,"<red>Não foi possível validar sua conta autenticada.");return true;}plugin.economyService().adjust(account,p.getName(),-cents,"Compra spawner evolutivo: "+type.name()).whenComplete((result,error)->Bukkit.getScheduler().runTask(plugin,()->{purchasesInFlight.remove(p.getUniqueId());if(error!=null||result==null||!result.applied()){if(p.isOnline())plugin.tell(p,"<red>Saldo insuficiente ou falha ao concluir a compra.");return;}if(!p.isOnline()){plugin.economyService().adjust(account,p.getName(),cents,"Estorno spawner: jogador desconectou");return;}if(!plugin.isSmpWorld(p.getWorld().getName())||p.getInventory().firstEmpty()<0){plugin.economyService().adjust(account,p.getName(),cents,"Estorno compra spawner não entregue");plugin.tell(p,"<red>Compra estornada: não foi possível entregar o item.");return;}p.getInventory().addItem(createSpawnerItem(p,type));plugin.tell(p,"<green>Spawner de "+NAMES.get(type)+" comprado por "+plugin.formatMoney(cents)+" Lumens.");}));return true;}

    private boolean managerAction(Player p,String raw){openManager(p,records.get(raw));return true;}
    private boolean managerButton(Player p,String raw){Data d=selectedData(p);if(d==null){plugin.tell(p,"<red>Selecione um spawner primeiro.");return true;}if(!canUse(p,d)){plugin.tell(p,"<red>Você não tem acesso a este spawner.");return true;}switch(raw.toLowerCase(Locale.ROOT)){case "spawn"->{d.visualEnabled=!d.visualEnabled;if(d.visualEnabled){ensureVisual(d,true);plugin.tell(p,"<green>Representação do mob ativada.");}else{removeVisual(d);plugin.tell(p,"<yellow>Representação do mob desativada; geração mantida.");}mark(d,true);refresh(p);}case "hits"->show(p,HITS);case "xp"->claimXp(p,d);case "loot"->show(p,LOOT);case "upgrade"->show(p,UPGRADE);case "info"->info(p,d);case "back"->show(p,MANAGER);default->{}}return true;}
    private boolean hitAction(Player p,String raw){Data d=selectedData(p);if(d==null||!canUse(p,d))return true;int n=raw.equalsIgnoreCase("max")?maxHit():parseInt(raw,-1);if(n<1||n>maxHit()){plugin.tell(p,"<red>Quantidade inválida.");return true;}d.perHit=n;mark(d,true);plugin.tell(p,"<green>Este spawner agora elimina até "+n+" criaturas por golpe.");refresh(p);return true;}
    private boolean upgradeAction(Player p,String raw){
        Data d=selectedData(p);if(d==null||!canUse(p,d))return true;
        String lock=p.getUniqueId()+":"+d.id;
        if(!upgradesInFlight.add(lock)){plugin.tell(p,"<yellow>A melhoria já está sendo processada.");return true;}
        try{
            if(d.level>=maxLevel()){plugin.tell(p,"<yellow>Este spawner já está no nível máximo.");return true;}
            int[] cost=upgradeCost(d.level);
            if(count(p,Material.EMERALD)<cost[0]||count(p,Material.DIAMOND)<cost[1]){plugin.tell(p,"<red>Materiais insuficientes: precisa de "+cost[0]+" esmeraldas e "+cost[1]+" diamantes.");return true;}
            remove(p,Material.EMERALD,cost[0]);remove(p,Material.DIAMOND,cost[1]);d.level++;d.nextAt=System.currentTimeMillis()+rate(d.type,d.level)*1000L;mark(d,true);
            plugin.tell(p,"<green>Spawner melhorado para o nível "+d.level+".");refresh(p);return true;
        }finally{Bukkit.getScheduler().runTaskLater(plugin,()->upgradesInFlight.remove(lock),2L);}
    }

    private ItemStack lootDisplayItem(Player p,String raw){Data d=selectedData(p);int index=parseInt(raw,-1);if(d==null||!canUse(p,d)||index<0)return new ItemStack(Material.AIR);List<Map.Entry<Material,Integer>> entries=new ArrayList<>(d.loot.entrySet());if(index>=entries.size())return new ItemStack(Material.AIR);var entry=entries.get(index);return new ItemStack(entry.getKey(),Math.min(entry.getValue(),entry.getKey().getMaxStackSize()));}
    private boolean lootAction(Player p,String raw){Data d=selectedData(p);if(d==null||!canUse(p,d))return true;int index=parseInt(raw,-1);if(index<0)return true;List<Map.Entry<Material,Integer>> entries=new ArrayList<>(d.loot.entrySet());if(index>=entries.size())return true;var entry=entries.get(index);int amount=Math.min(entry.getValue(),entry.getKey().getMaxStackSize());ItemStack stack=new ItemStack(entry.getKey(),amount);Map<Integer,ItemStack> left=p.getInventory().addItem(stack);int delivered=amount;for(ItemStack remainder:left.values())delivered-=remainder.getAmount();if(delivered<=0){plugin.tell(p,"<red>Inventário cheio; nada foi removido do armazenamento.");return true;}int remaining=entry.getValue()-delivered;if(remaining==0)d.loot.remove(entry.getKey());else d.loot.put(entry.getKey(),remaining);mark(d,true);plugin.tell(p,"<green>Resgatado: "+delivered+"x "+entry.getKey().name()+".");refresh(p);return true;}
    private boolean claimAll(Player p){Data d=selectedData(p);if(d==null||!canUse(p,d))return true;for(var entry:new ArrayList<>(d.loot.entrySet())){int amount=entry.getValue();while(amount>0){int give=Math.min(amount,entry.getKey().getMaxStackSize());Map<Integer,ItemStack> left=p.getInventory().addItem(new ItemStack(entry.getKey(),give));int delivered=give;for(ItemStack item:left.values())delivered-=item.getAmount();if(delivered<give){int keep=amount-delivered;if(keep<=0)d.loot.remove(entry.getKey());else d.loot.put(entry.getKey(),keep);mark(d,true);plugin.tell(p,"<yellow>Inventário cheio; restante continua armazenado.");refresh(p);return true;}amount-=give;}}d.loot.clear();mark(d,true);plugin.tell(p,"<green>Loot resgatado.");refresh(p);return true;}
    private void claimXp(Player p,Data d){if(d.xp<=0){plugin.tell(p,"<yellow>Este spawner não possui XP armazenado.");return;}int amount=d.xp;d.xp=0;mark(d,true);p.giveExp(amount);plugin.tell(p,"<green>Você resgatou "+amount+" pontos de XP.");refresh(p);}
    private boolean adminAction(Player p,String raw){if(!p.hasPermission("orbitsmp.spawners.admin")||!plugin.isAdminModeActive(p)){plugin.tell(p,"<red>Permissão e Admin Mode são necessários.");return true;}switch(raw){case "reload"->{plugin.reloadConfig();reloadSpawnerConfig();plugin.tell(p,"<green>Configuração recarregada.");}case "stats"->plugin.tell(p,"<light_purple>Colocados: "+records.values().stream().filter(d->d.placed).count()+" • ativos: "+activeCount+" • visuais: "+visualEntities+" • abates: "+virtualKills);case "inspect"->adminCommand(p,new String[]{"admin","inspect"});case "shop"->show(p,SHOP);case "config"->adminHelp(p);default->adminHelp(p);}return true;}

    private void show(Player p,String menu){try{if(menuApi==null){plugin.tell(p,"<red>CustomMenus indisponível.");return;}invoke("openMenu",p,menu);}catch(Exception ex){plugin.getLogger().warning("Falha abrindo menu spawner: "+ex.getMessage());}}
    private void refresh(Player p){if(menuApi!=null)try{invoke("refreshMenu",p);}catch(Exception ignored){}}

    private void tick(){if(closed.get())return;long started=System.nanoTime();long now=System.currentTimeMillis();activeCount=0;visualEntities=0;for(Data d:records.values()){if(!d.placed)continue;World w=Bukkit.getWorld(d.world);if(w==null)continue;accumulate(d,now);if(!w.isChunkLoaded(d.x>>4,d.z>>4)){removeVisual(d);continue;}Block block=w.getBlockAt(d.x,d.y,d.z);if(block.getType()!=Material.SPAWNER){removeVisual(d);d.placed=false;placedByBlock.remove(blockKey(d.world,d.x,d.y,d.z),d.id);d.world=null;mark(d,true);continue;}Collection<Player> nearby=w.getNearbyPlayers(new Location(w,d.x+.5,d.y+.5,d.z+.5),activationRadius());if(nearby.isEmpty()){removeVisual(d);continue;}activeCount++;ensureVisual(d,false);if(d.visual!=null)visualEntities++;}processingNanos=System.nanoTime()-started;}
    private void accumulate(Data d,long now){if(d.mobs>=maxMobs()||now<d.nextAt)return;long interval=rate(d.type,d.level)*1000L;if(d.nextAt<=0)d.nextAt=now+interval;long due=1L+(now-d.nextAt)/interval;int generated=(int)Math.min((long)maxMobs()-d.mobs,due);if(generated<=0)return;d.mobs+=generated;mobsGenerated+=generated;if(d.mobs>=maxMobs())d.nextAt=now+interval;else d.nextAt+=generated*interval;mark(d,false);}
    private void ensureVisual(Data d,boolean force){
        if(!d.placed||!d.visualEnabled||d.mobs<=0){removeVisual(d);return;}
        World w=Bukkit.getWorld(d.world);if(w==null||!w.isChunkLoaded(d.x>>4,d.z>>4))return;
        if(!force&&w.getNearbyPlayers(new Location(w,d.x+.5,d.y+.5,d.z+.5),activationRadius()).isEmpty())return;
        Entity current=d.visual==null?null:w.getEntity(d.visual);
        if(current!=null&&current.isValid()){updateVisualName(current,d);return;}
        for(Entity entity:w.getChunkAt(d.x>>4,d.z>>4).getEntities()){
            if(d.id.equals(entity.getPersistentDataContainer().get(visualIdKey,PersistentDataType.STRING))){d.visual=entity.getUniqueId();updateVisualName(entity,d);return;}
        }
        Location loc=new Location(w,d.x+.5,d.y+1.05,d.z+.5);Entity entity=w.spawnEntity(loc,d.type,CreatureSpawnEvent.SpawnReason.CUSTOM);
        if(!(entity instanceof Mob mob)){entity.remove();return;}
        mob.setAI(false);mob.setAware(false);mob.setInvulnerable(true);mob.setSilent(true);mob.setCollidable(false);mob.setGravity(false);mob.setPersistent(false);mob.setRemoveWhenFarAway(false);mob.setCanPickupItems(false);
        entity.getPersistentDataContainer().set(visualIdKey,PersistentDataType.STRING,d.id);updateVisualName(entity,d);d.visual=entity.getUniqueId();
    }
    private void updateVisualName(Entity entity,Data d){entity.customName(MM.deserialize(color(d.type)+"<bold>"+NAMES.get(d.type)+"</bold> <dark_gray>|</dark_gray> <white><bold>× "+d.mobs+"</bold>"));entity.setCustomNameVisible(true);}

    private void removeVisual(Data d){if(d.visual==null)return;Entity e=Bukkit.getEntity(d.visual);if(e!=null&&e.isValid())e.remove();d.visual=null;}

    private Map<Material,Integer> rollLoot(EntityType type,int count){Map<Material,Integer> out=new EnumMap<>(Material.class);ThreadLocalRandom r=ThreadLocalRandom.current();String root="species."+type.name().toLowerCase(Locale.ROOT)+".drops";ConfigurationSection drops=config().getConfigurationSection(root);if(drops==null)return out;for(int n=0;n<count;n++)for(String name:drops.getKeys(false)){Material material;try{material=Material.valueOf(name.toUpperCase(Locale.ROOT));}catch(Exception ignored){continue;}if(!material.isItem())continue;String path=root+"."+name;double chance=Math.max(0,Math.min(1,config().getDouble(path+".chance",0)));if(r.nextDouble()>=chance)continue;int min=Math.max(0,Math.min(64,config().getInt(path+".min",1))),max=Math.max(min,Math.min(64,config().getInt(path+".max",min)));int amount=min==max?min:r.nextInt(min,max+1);if(amount>0)out.merge(material,amount,Integer::sum);}return out;}
    private int rollXp(EntityType type,int count){int min=Math.max(0,Math.min(1000,minXp(type))),max=Math.max(min,Math.min(1000,maxXp(type)));long total=0;ThreadLocalRandom random=ThreadLocalRandom.current();for(int i=0;i<count;i++)total+=min==max?min:random.nextInt(min,max+1);return (int)Math.min(Integer.MAX_VALUE,total);}
    private int minXp(EntityType t){return config().getInt("species."+t.name().toLowerCase(Locale.ROOT)+".xp-min",1);} private int maxXp(EntityType t){return config().getInt("species."+t.name().toLowerCase(Locale.ROOT)+".xp-max",3);}
    private int rate(EntityType t,int level){int[] defaults={0,30,25,20,15,10};int fallback=defaults[Math.min(defaults.length-1,Math.max(1,level))];return Math.max(1,config().getInt("species."+t.name().toLowerCase(Locale.ROOT)+".intervals."+level,config().getInt("upgrades.intervals."+level,fallback)));}
    private int[] upgradeCost(int current){return new int[]{config().getInt("upgrades.costs."+(current+1)+".emeralds",new int[]{0,10,20,32,48,0}[Math.min(5,current+1)]),config().getInt("upgrades.costs."+(current+1)+".diamonds",new int[]{0,5,10,16,24,0}[Math.min(5,current+1)])};}
    private int maxLevel(){return Math.max(1,Math.min(5,config().getInt("upgrades.maximum-level",5)));}private int maxHit(){return Math.max(1,Math.min(256,config().getInt("combat.maximum-mobs-per-hit",64)));}private int maxMobs(){return Math.max(1,config().getInt("stacking.maximum-stored-mobs",10000));}
    private int xpCapacity(){return config().getInt("experience.maximum-stored-points",1000000);}private int lootCapacity(){return config().getInt("loot.maximum-items",10000);}private int activationRadius(){return config().getInt("activation.player-radius",16);}
    private int lootCount(Data d){return d.loot.values().stream().mapToInt(Integer::intValue).sum();}
    private long priceCents(EntityType type){return Math.round(config().getDouble("shop.prices."+type.name().toLowerCase(Locale.ROOT),-1)*100.0);}
    private String priceText(EntityType type){long cents=priceCents(type);return cents<0?"<red>não configurado":"<gold>"+plugin.formatMoney(cents);}
    private org.bukkit.configuration.ConfigurationSection config(){return spawnerConfig.getConfigurationSection("spawners");}
    private void loadSpawnerConfig(){
        if(!configFile.exists())try{plugin.saveResource("spawners.yml",false);}catch(IllegalArgumentException ignored){}
        spawnerConfig=YamlConfiguration.loadConfiguration(configFile);
        if(spawnerConfig.getConfigurationSection("spawners")==null){spawnerConfig.createSection("spawners");try{spawnerConfig.save(configFile);}catch(Exception e){plugin.getLogger().severe("Não foi possível criar spawners.yml: "+e.getMessage());}}
    }
    private void reloadSpawnerConfig(){loadSpawnerConfig();for(Data d:records.values())if(d.placed)d.nextAt=System.currentTimeMillis()+rate(d.type,d.level)*1000L;}

    private void mark(Data d,boolean immediate){dirty.add(d.id);if(immediate)saveDirty();}
    private void saveDirty(){if(closed.get()||dirty.isEmpty())return;List<Data> snapshot=new ArrayList<>();for(String id:new HashSet<>(dirty)){Data d=records.get(id);if(d!=null){snapshot.add(copy(d));dirty.remove(id);}}if(snapshot.isEmpty())return;writer.execute(()->{try{for(Data d:snapshot)persist(d);}catch(Exception ex){plugin.getLogger().severe("Falha salvando spawners evolutivos: "+ex.getMessage());for(Data d:snapshot)dirty.add(d.id);}});}
    private Data copy(Data a){Data d=new Data();d.id=a.id;d.owner=a.owner;d.ownerName=a.ownerName;d.type=a.type;d.placed=a.placed;d.visualEnabled=a.visualEnabled;d.world=a.world;d.x=a.x;d.y=a.y;d.z=a.z;d.level=a.level;d.perHit=a.perHit;d.mobs=a.mobs;d.xp=a.xp;d.nextAt=a.nextAt;d.loot.putAll(a.loot);d.trusted.addAll(a.trusted);return d;}
    private void persist(Data d)throws SQLException{String sql="INSERT INTO spawners(id,owner,owner_name,type,placed,world,x,y,z,level,per_hit,mobs,xp,loot,trusted,next_at,visual_enabled) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET owner=excluded.owner,owner_name=excluded.owner_name,type=excluded.type,placed=excluded.placed,world=excluded.world,x=excluded.x,y=excluded.y,z=excluded.z,level=excluded.level,per_hit=excluded.per_hit,mobs=excluded.mobs,xp=excluded.xp,loot=excluded.loot,trusted=excluded.trusted,next_at=excluded.next_at,visual_enabled=excluded.visual_enabled";synchronized(connection){try(PreparedStatement p=connection.prepareStatement(sql)){p.setString(1,d.id);p.setString(2,d.owner.toString());p.setString(3,d.ownerName);p.setString(4,d.type.name());p.setInt(5,d.placed?1:0);p.setString(6,d.world);p.setInt(7,d.x);p.setInt(8,d.y);p.setInt(9,d.z);p.setInt(10,d.level);p.setInt(11,d.perHit);p.setInt(12,d.mobs);p.setInt(13,d.xp);p.setString(14,encodeLoot(d));p.setString(15,encodeTrusted(d));p.setLong(16,d.nextAt);p.setInt(17,d.visualEnabled?1:0);p.executeUpdate();}}}
    private String encodeLoot(Data d){StringJoiner j=new StringJoiner(",");d.loot.forEach((m,n)->j.add(m.name()+":"+n));return j.toString();}private String encodeTrusted(Data d){StringJoiner j=new StringJoiner(",");d.trusted.forEach(id->j.add(id.toString()));return j.toString();}
    private void decodeLoot(String raw,Data d){if(raw==null||raw.isBlank())return;for(String part:raw.split(",")){String[] a=part.split(":");try{Material m=Material.valueOf(a[0]);int n=Integer.parseInt(a[1]);if(m.isItem()&&n>0)d.loot.put(m,n);}catch(Exception ignored){}}}
    private void decodeTrusted(String raw,Data d){if(raw==null||raw.isBlank())return;for(String id:raw.split(","))try{d.trusted.add(UUID.fromString(id));}catch(Exception ignored){}}

    private Data at(Block b){if(b==null||b.getType()!=Material.SPAWNER||!(b.getState() instanceof CreatureSpawner cs))return null;String id=cs.getPersistentDataContainer().get(blockIdKey,PersistentDataType.STRING);if(id==null)id=placedByBlock.get(blockKey(b.getWorld().getName(),b.getX(),b.getY(),b.getZ()));if(id==null)return null;Data d=records.get(id);return d!=null&&d.placed&&Objects.equals(d.world,b.getWorld().getName())&&d.x==b.getX()&&d.y==b.getY()&&d.z==b.getZ()?d:null;}
    private String blockKey(String world,int x,int y,int z){return world+":"+x+":"+y+":"+z;}
    private Data targetSpawner(Player p){Block b=p.getTargetBlockExact(6);if(b!=null){Data d=at(b);if(d!=null)return d;}Entity target=p.getTargetEntity(6);if(target!=null){String id=target.getPersistentDataContainer().get(visualIdKey,PersistentDataType.STRING);if(id!=null)return records.get(id);}return null;}
    private Data selectedData(Player p){return records.get(selected.get(p.getUniqueId()));}
    private boolean canUse(Player p,Data d){return d.owner.equals(p.getUniqueId())||d.trusted.contains(p.getUniqueId());}
    private boolean canUse(CommandSender s,Data d){return s instanceof Player p?canUse(p,d):true;}
    private EntityType parseType(String raw){try{EntityType t=EntityType.valueOf(raw.toUpperCase(Locale.ROOT));return TYPES.contains(t)?t:null;}catch(Exception ex){for(EntityType t:TYPES)if(NAMES.get(t).equalsIgnoreCase(raw))return t;return null;}}
    private int parseInt(String raw,int fallback){try{return Integer.parseInt(raw);}catch(Exception ex){return fallback;}}
    private int count(Player p,Material m){return Arrays.stream(p.getInventory().getStorageContents()).filter(i->i!=null&&i.getType()==m).mapToInt(ItemStack::getAmount).sum();}
    private void remove(Player p,Material m,int amount){for(int i=0;i<p.getInventory().getStorageContents().length&&amount>0;i++){ItemStack item=p.getInventory().getItem(i);if(item==null||item.getType()!=m)continue;int n=Math.min(amount,item.getAmount());item.setAmount(item.getAmount()-n);amount-=n;if(item.getAmount()<=0)p.getInventory().setItem(i,null);}}

    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
        if(command.getName().equalsIgnoreCase("spawners")){if(args.length==1)return List.of("loja","shop");return List.of();}
        if(args.length==1)return List.of("info","ajuda","admin");
        if(args[0].equalsIgnoreCase("admin")){
            if(args.length==2)return List.of("give","reload","inspect","setlevel","stats","preco","ajuda");
            if(args.length==3&&(args[1].equalsIgnoreCase("give")||args[1].equalsIgnoreCase("preco")))return args[1].equalsIgnoreCase("give")?Bukkit.getOnlinePlayers().stream().map(Player::getName).toList():TYPES.stream().map(t->t.name().toLowerCase(Locale.ROOT)).toList();
            if(args.length==4&&args[1].equalsIgnoreCase("give"))return TYPES.stream().map(Enum::name).toList();
            if(args.length==4&&args[1].equalsIgnoreCase("preco"))return List.of("2500","5000","7500","12500","15000");
            if(args.length==3&&args[1].equalsIgnoreCase("setlevel"))return List.of("1","2","3","4","5");
        }
        return List.of();
    }

    @Override public void close(){if(!closed.compareAndSet(false,true))return;if(ticker!=null)ticker.cancel();if(saver!=null)saver.cancel();for(Data d:records.values())removeVisual(d);for(Data d:records.values())dirty.add(d.id);closed.set(false);saveDirty();closed.set(true);writer.shutdown();try{if(!writer.awaitTermination(10,TimeUnit.SECONDS)){writer.shutdownNow();}}catch(InterruptedException e){Thread.currentThread().interrupt();writer.shutdownNow();}try{synchronized(connection){connection.close();}}catch(Exception ignored){} }
}
