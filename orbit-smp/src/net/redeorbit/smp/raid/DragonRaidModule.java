package net.redeorbit.smp.raid;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.integration.OrbitMenuApi;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.util.SideEffect;
import com.sk89q.worldedit.util.SideEffectSet;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.boss.*;
import org.bukkit.boss.BarColor;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Isolated SMP dragon raid with durable player escrow and tightly scoped world cleanup. */
public final class DragonRaidModule implements Listener, CommandExecutor, TabCompleter, AutoCloseable {
    private static final class VoidRaidGenerator extends ChunkGenerator {
        @Override public void generateNoise(WorldInfo world, Random random, int x, int z, ChunkData data) {}
        @Override public void generateSurface(WorldInfo world, Random random, int x, int z, ChunkData data) {}
        @Override public void generateBedrock(WorldInfo world, Random random, int x, int z, ChunkData data) {}
        @Override public void generateCaves(WorldInfo world, Random random, int x, int z, ChunkData data) {}
        @Override public boolean shouldGenerateNoise() { return false; }
        @Override public boolean shouldGenerateSurface() { return false; }
        @Override public boolean shouldGenerateBedrock() { return false; }
        @Override public boolean shouldGenerateCaves() { return false; }
        @Override public boolean shouldGenerateDecorations() { return false; }
        @Override public boolean shouldGenerateMobs() { return false; }
        @Override public boolean shouldGenerateStructures() { return false; }
        @Override public Location getFixedSpawnLocation(World world, Random random) { return new Location(world, 0.5, 64, 0.5); }
    }
    private enum State { IDLE, QUEUE, PREPARING, FIGHT, CLEANUP }
    private enum Danger {
        LATENTE("Latente", "GREEN", 1.0, 1.0), AMEACADOR("Ameaçador", "YELLOW", 1.25, 1.1),
        LETAL("Letal", "GOLD", 1.65, 1.25), APOCALIPTICO("Apocalíptico", "RED", 2.0, 1.5), COSMICO("Cósmico", "PURPLE", 2.5, 1.8);
        final String label, color; final double health, damage;
        Danger(String label,String color,double health,double damage){this.label=label;this.color=color;this.health=health;this.damage=damage;}
        static Danger parse(String value){String v=norm(value);for(Danger d:values())if(norm(d.name()).equals(v)||norm(d.label).equals(v))return d;return null;}
    }
    private enum Element {
        FIRE("Ígneo",BarColor.RED,"Igneo","934f6f35-75f3-43d5-b9a8-b0a66ebebd31"),
        TOXIC("Tóxico",BarColor.GREEN,"Toxico","f61d708e-b97f-4e48-87e4-e6503f9c2f5a"),
        ICE("Glacial",BarColor.BLUE,"Glacial","d3a5c2c8-3af3-4fbc-93d0-a8854b6d7e21"),
        SHADOW("Sombrio",BarColor.PURPLE,"Sombrio","6bd27540-454d-4d22-b526-34122d4d289d"),
        STORM("Tempestuoso",BarColor.WHITE,"Tempestuoso","07a67f4a-dc1a-47fa-85b6-45faec066c0d");
        final String label,packName;final BarColor bossColor;final UUID packId;
        Element(String label,BarColor c,String packName,String packId){this.label=label;bossColor=c;this.packName=packName;this.packId=UUID.fromString(packId);}
        static Element parse(String value){String v=norm(value);for(Element e:values())if(norm(e.name()).equals(v)||norm(e.label).equals(v))return e;return null;}
    }
    private record Snapshot(byte[] inventory,byte[] armor,byte[] offhand,String world,double x,double y,double z,float yaw,float pitch,
                            double health,int food,float saturation,int level,float exp,GameMode mode,int fireTicks,boolean allowFlight,boolean flying,byte[] effects){}

    private final OrbitSMP plugin;
    private final Map<UUID,Element> elementPackPlayers=new HashMap<>();
    private final Map<UUID,BukkitTask> elementPackTasks=new HashMap<>();
    private final Map<Element,byte[]> elementPackSha1=new EnumMap<>(Element.class);
    private final Connection db;
    private final BukkitTask ticker;
    private BukkitTask arenaPasteTask;
    private BukkitTask dragonResolveTask;
    private EditSession arenaPasteSession;
    private final Set<UUID> queue=new LinkedHashSet<>();
    private final Map<UUID,Snapshot> pendingSnapshots=new HashMap<>();
    private static final class FleeProgress { int secondsAway; int secondsBackInFight; }
    private static final class BridgeProgress {
        int outwardBlocks;
        int lastX, lastY, lastZ;
        double lastRadius;
        long lastPlacedAt;
        long chaseReadyAt;
    }
    private final Map<UUID,FleeProgress> fleeProgress=new HashMap<>();
    private final Map<UUID,BridgeProgress> bridgeProgress=new HashMap<>();
    private record RaidHit(UUID attacker,long at){}
    private final Map<UUID,RaidHit> recentRaidDamage=new HashMap<>();
    private final Map<UUID,Integer> lootViews=new HashMap<>();
    private final Path templatesFolder;
    private final NamespacedKey raidDragonKey;
    private DragonIntelligence intelligence;
    private State state=State.IDLE;
    private World raidWorld;
    private String raidId,worldName;
    private UUID worldUid,dragonId;
    private Danger danger;
    private Element element;
    private BossBar bossBar;
    private long queueEndsAt,battleEndsAt,nextRaidAt;
    private long plannedRaidAt=-1;
    private Danger plannedDanger;
    private Element plannedElement;
    private boolean victory,closing;
    private UUID pursuitTarget;
    private long pursuitUntil;
    private int warningSecond=-1;
    private final Random random=new Random();

    public DragonRaidModule(OrbitSMP plugin) throws SQLException {
        this.plugin=plugin;
        Path packs=plugin.getServer().getWorldContainer().toPath().toAbsolutePath().normalize().resolve("resource-pack");
        for(Element variant:Element.values())try{Path pack=packs.resolve("Orbit-Dragon-"+variant.packName+".zip");if(Files.isRegularFile(pack)){byte[] hash=MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(pack));elementPackSha1.put(variant,hash);plugin.getLogger().info("Pacote visual "+variant.label+" carregado: "+pack.getFileName()+" (SHA-1 "+HexFormat.of().formatHex(hash)+").");}else plugin.getLogger().warning("Pacote visual "+variant.label+" ausente em "+pack+"; este dragão usará textura padrão.");}catch(Exception ex){plugin.getLogger().warning("Falha carregando pacote visual "+variant.label+": "+ex.getMessage());}
        File folder=new File(plugin.getDataFolder(),"raids");folder.mkdirs();
        templatesFolder=new File(folder,"templates").toPath();try{Files.createDirectories(templatesFolder);}catch(IOException e){throw new SQLException("Não foi possível preparar pasta de modelos das raids.",e);}
        db=DriverManager.getConnection("jdbc:sqlite:"+new File(folder,"raids.db").getAbsolutePath());
        try(Statement s=db.createStatement()){
            s.execute("PRAGMA journal_mode=WAL");s.execute("PRAGMA synchronous=FULL");
            s.execute("CREATE TABLE IF NOT EXISTS raid_meta(k TEXT PRIMARY KEY,v TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS raid_worlds(raid_id TEXT PRIMARY KEY,world_name TEXT NOT NULL,world_uuid TEXT NOT NULL,created_at INTEGER NOT NULL,state TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS player_escrow(uuid TEXT PRIMARY KEY,raid_id TEXT NOT NULL,inventory BLOB NOT NULL,armor BLOB NOT NULL,offhand BLOB NOT NULL,world TEXT NOT NULL,x REAL NOT NULL,y REAL NOT NULL,z REAL NOT NULL,yaw REAL NOT NULL,pitch REAL NOT NULL,health REAL NOT NULL,food INTEGER NOT NULL,saturation REAL NOT NULL,level INTEGER NOT NULL,exp REAL NOT NULL,gamemode TEXT NOT NULL,fire_ticks INTEGER NOT NULL,allow_flight INTEGER NOT NULL,flying INTEGER NOT NULL,effects BLOB NOT NULL,created_at INTEGER NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS participants(raid_id TEXT NOT NULL,uuid TEXT NOT NULL,name TEXT NOT NULL,status TEXT NOT NULL,PRIMARY KEY(raid_id,uuid))");
            s.execute("CREATE TABLE IF NOT EXISTS loot(uuid TEXT NOT NULL,slot INTEGER NOT NULL,item BLOB NOT NULL,PRIMARY KEY(uuid,slot))");
            s.execute("CREATE TABLE IF NOT EXISTS history(id INTEGER PRIMARY KEY AUTOINCREMENT,raid_id TEXT NOT NULL,element TEXT NOT NULL,danger TEXT NOT NULL,result TEXT NOT NULL,participants INTEGER NOT NULL,started_at INTEGER NOT NULL,ended_at INTEGER NOT NULL)");
        }
        raidDragonKey=new NamespacedKey(plugin,"raid_dragon");
        recoverAfterRestart();
        intelligence=new DragonIntelligence(plugin,new DragonIntelligence.Host(){
            @Override public DragonIntelligence.View view(){
                if(state!=State.FIGHT||raidWorld==null||dragonId==null||element==null)return null;
                Entity entity=Bukkit.getEntity(dragonId);
                if(!(entity instanceof EnderDragon dragon)||dragon.isDead())return null;
                List<Player> active=raidWorld.getPlayers().stream().filter(DragonRaidModule.this::isActiveParticipant).toList();
                return new DragonIntelligence.View(raidWorld,dragon,active,element.name().toLowerCase(Locale.ROOT),danger==null?0:danger.ordinal(),active.size());
            }
            @Override public void announce(String text){broadcastRaid(text);}
            @Override public void damage(Player player,EnderDragon source,double amount){player.damage(amount,source);}
        });
        long interval=plugin.getConfig().getLong("dragon-raids.scheduling.interval-minutes",180)*60_000L;
        nextRaidAt=readLong("next_raid_at",System.currentTimeMillis()+interval);
        if(nextRaidAt<System.currentTimeMillis()){
            do{nextRaidAt+=interval;}while(nextRaidAt<System.currentTimeMillis());writeMeta("next_raid_at",Long.toString(nextRaidAt));
        }
        loadScheduledPlan();
        Bukkit.getPluginManager().registerEvents(this,plugin);
        PluginCommand command=plugin.getCommand("raid");if(command!=null){command.setExecutor(this);command.setTabCompleter(this);}
        setupMenus();
        ticker=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,20L,20L);
    }

    private static String norm(String s){return s==null?"":java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").replaceAll("[^A-Za-z0-9]","").toUpperCase(Locale.ROOT);}
    private boolean enabled(){return plugin.getConfig().getBoolean("dragon-raids.enabled",true);}
    private boolean inRaid(Player p){return raidWorld!=null&&p.getWorld().equals(raidWorld);}
    private boolean participant(Player p){try(PreparedStatement q=db.prepareStatement("SELECT 1 FROM participants WHERE raid_id=? AND uuid=? AND status IN ('ACTIVE','ELIMINATED')")){q.setString(1,raidId==null?"":raidId);q.setString(2,p.getUniqueId().toString());try(ResultSet r=q.executeQuery()){return r.next();}}catch(SQLException e){return false;}}
    private boolean admin(CommandSender sender){
        if(!(sender instanceof Player p))return sender.hasPermission("orbitsmp.raid.admin");
        if(!sender.hasPermission("orbitsmp.raid.admin")&&!sender.isOp())return false;
        return !plugin.getConfig().getBoolean("dragon-raids.admin-requires-admin-mode",true)||plugin.isAdminModeActive(p);
    }
    private boolean smp(CommandSender sender){return !(sender instanceof Player p)||plugin.isSmpWorld(p.getWorld().getName());}
    private void msg(CommandSender sender,String text){plugin.tell(sender,"<dark_purple>[Raid]</dark_purple> "+text);}
    private Component raidComponent(String text){return plugin.mm(plugin.getConfig().getString("messages.prefix","")+"<dark_purple><bold>✦ RAID ORBIT ✦</bold></dark_purple> "+text);}
    private void broadcast(String text){plugin.announce(raidComponent(text));}
    private void broadcastRaid(String text){if(raidWorld==null)return;Component message=raidComponent(text);for(Player player:raidWorld.getPlayers())if(player.isOnline())player.sendMessage(message);}
    private Component clickableJoin(String text){return raidComponent(text).append(plugin.mm(" <dark_gray>[<light_purple><bold>CLIQUE PARA ENTRAR</bold></light_purple>]</dark_gray>").clickEvent(ClickEvent.runCommand("/raid entrar")).hoverEvent(HoverEvent.showText(plugin.mm("<yellow>Clique para entrar na fila da raid."))));}
    private void broadcastClickable(String text){plugin.announce(clickableJoin(text));}
    private void writeMeta(String key,String value){try(PreparedStatement p=db.prepareStatement("INSERT INTO raid_meta(k,v) VALUES(?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v")){p.setString(1,key);p.setString(2,value);p.executeUpdate();}catch(SQLException e){plugin.getLogger().severe("Não foi possível salvar estado da raid: "+e.getMessage());}}
    private long readLong(String key,long fallback){try(PreparedStatement p=db.prepareStatement("SELECT v FROM raid_meta WHERE k=?")){p.setString(1,key);try(ResultSet r=p.executeQuery()){return r.next()?Long.parseLong(r.getString(1)):fallback;}}catch(Exception e){return fallback;}}
    private String readText(String key,String fallback){try(PreparedStatement q=db.prepareStatement("SELECT v FROM raid_meta WHERE k=?")){q.setString(1,key);try(ResultSet r=q.executeQuery()){return r.next()?r.getString(1):fallback;}}catch(SQLException e){return fallback;}}
    private void loadScheduledPlan(){plannedRaidAt=readLong("planned_raid_at",-1);if(plannedRaidAt!=nextRaidAt){clearScheduledPlan();return;}plannedElement=Element.parse(readText("planned_element",""));plannedDanger=Danger.parse(readText("planned_danger",""));}
    private void ensureScheduledPlan(){if(plannedRaidAt==nextRaidAt&&plannedElement!=null&&plannedDanger!=null)return;plannedRaidAt=nextRaidAt;plannedElement=selectElement();plannedDanger=selectDanger();writeMeta("planned_raid_at",Long.toString(plannedRaidAt));writeMeta("planned_element",plannedElement.name());writeMeta("planned_danger",plannedDanger.name());}
    private void clearScheduledPlan(){plannedRaidAt=-1;plannedElement=null;plannedDanger=null;writeMeta("planned_raid_at","-1");writeMeta("planned_element","");writeMeta("planned_danger","");writeMeta("announced_raid_at","-1");}
    private void broadcastPreannouncement(int lead){broadcast("<gold>Preparem-se! Em <white>"+lead+" minuto(s)<gold> começa uma raid do Ender Dragon. Tipo: <white>"+plannedElement.label+"<gold> • Perigo: <white>"+plannedDanger.label+"<gold>. A fila abrirá no anúncio de início.");}

    private void recoverAfterRestart(){
        try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT uuid,raid_id,inventory,armor,offhand,world,x,y,z,yaw,pitch,health,food,saturation,level,exp,gamemode,fire_ticks,allow_flight,flying,effects FROM player_escrow")){
            while(r.next()){UUID id=UUID.fromString(r.getString(1));pendingSnapshots.put(id,new Snapshot(r.getBytes(3),r.getBytes(4),r.getBytes(5),r.getString(6),r.getDouble(7),r.getDouble(8),r.getDouble(9),r.getFloat(10),r.getFloat(11),r.getDouble(12),r.getInt(13),r.getFloat(14),r.getInt(15),r.getFloat(16),GameMode.valueOf(r.getString(17)),r.getInt(18),r.getInt(19)!=0,r.getInt(20)!=0,r.getBytes(21)));}
        }catch(Exception e){plugin.getLogger().severe("Falha lendo inventários em custódia das raids: "+e.getMessage());}
        try(Statement s=db.createStatement()){s.executeUpdate("UPDATE raid_worlds SET state='RECUPERACAO' WHERE state NOT IN ('LIMPO','RECUPERACAO')");}catch(SQLException ignored){}
        try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT raid_id,world_name,world_uuid FROM raid_worlds WHERE state='RECUPERACAO'")){List<String[]> old=new ArrayList<>();while(r.next())old.add(new String[]{r.getString(1),r.getString(2),r.getString(3)});if(!old.isEmpty())Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{for(String[] row:old)try{safeDeleteRegistered(row[0],row[1],UUID.fromString(row[2]));}catch(Exception ex){plugin.getLogger().warning("Instância antiga preservada: "+ex.getMessage());}});}catch(Exception e){plugin.getLogger().warning("Instância de raid antiga será mantida até validação segura: "+e.getMessage());}
        try(Statement s=db.createStatement()){s.executeUpdate("UPDATE participants SET status='RECUPERACAO' WHERE status='ACTIVE'");}catch(SQLException ignored){}
        Bukkit.getScheduler().runTask(plugin,()->{for(Player p:Bukkit.getOnlinePlayers())if(pendingSnapshots.containsKey(p.getUniqueId()))restore(p,"<yellow>A raid anterior foi encerrada com segurança após a reinicialização.");});
    }

    private void tick(){
        if(!enabled())return;
        long now=System.currentTimeMillis();
        if(plugin.getConfig().getBoolean("dragon-raids.scheduling.enabled",true)&&state==State.IDLE){
            int lead=Math.max(0,Math.min(60,plugin.getConfig().getInt("dragon-raids.announcements.lead-minutes",5)));
            if(now>=nextRaidAt-lead*60_000L&&now<nextRaidAt){ensureScheduledPlan();if(readLong("announced_raid_at",-1)!=nextRaidAt){writeMeta("announced_raid_at",Long.toString(nextRaidAt));broadcastPreannouncement(lead);}}
            if(now>=nextRaidAt){ensureScheduledPlan();Element eventElement=plannedElement==null?selectElement():plannedElement;Danger eventDanger=plannedDanger==null?selectDanger():plannedDanger;long interval=Math.max(5,plugin.getConfig().getLong("dragon-raids.scheduling.interval-minutes",180))*60_000L;do{nextRaidAt+=interval;}while(nextRaidAt<=now);writeMeta("next_raid_at",Long.toString(nextRaidAt));clearScheduledPlan();openQueueWithPlan(false,eventElement,eventDanger);}
        }
        if(state==State.QUEUE){int left=(int)Math.ceil((queueEndsAt-now)/1000.0);if(left<=0){closeQueue(false);return;}if(left<=10){if(warningSecond==-1){warningSecond=left;broadcast("<yellow>Restam <white>"+left+"s<yellow> para entrar na fila da raid.");}sendQueueCountdown(left);}}
        if(state==State.FIGHT){suppressVanillaDragonBar();updateBossBar();if(now>=battleEndsAt){finish(false,"TEMPO ESGOTADO");return;}if(activeParticipants()==0){finish(false,"Todos foram eliminados");return;}if(raidWorld!=null&&dragonId!=null){Entity e=Bukkit.getEntity(dragonId);if(e==null||e.isDead()){finish(victory,victory?"Dragão derrotado":"O dragão desapareceu");return;}}checkFleeingPlayers();}
    }

    private void setupMenus(){
        OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available())return;
        try{
            createMenu(api,"orbit_raid_public","<gradient:#8b35ff:#cf79ff><bold>Raids Orbit SMP</bold></gradient>",3);
            api.registerAction("orbit.raid.action",(p,v)->{switch(v){case "join"->join(p);case "leave"->leave(p);case "info"->status(p);case "loot"->openLoot(p);default->{}}return true;});
            setMenu(api,"orbit_raid_public",10,"CLOCK","<light_purple>Próxima raid",List.of("<gray>Consulte o horário e estado."),"info");
            setMenu(api,"orbit_raid_public",12,"ENDER_EYE","<aqua>Entrar na fila",List.of("<gray>Participe da próxima batalha."),"join");
            setMenu(api,"orbit_raid_public",14,"BARRIER","<yellow>Sair da fila",List.of(),"leave");
            setMenu(api,"orbit_raid_public",16,"CHEST","<gold>Baú de espólios",List.of("<gray>Retire itens obtidos na raid."),"loot");
            createMenu(api,"orbit_raid_admin","<gradient:#ff5555:#aa00aa><bold>Administração de raids</bold></gradient>",3);
            api.registerAction("orbit.raid.admin",(p,v)->{if(!admin(p)){msg(p,"<red>Sem permissão. Ative o Admin Mode.");return true;}switch(v){case "start"->startImmediate(p);case "queue"->openQueue(true);case "force"->closeQueue(true);case "stop"->finish(false,"Encerrada pela staff");case "status"->status(p);case "odi"->msg(p,"<aqua>ODI: <white>"+(intelligence==null?"indisponível":intelligence.status()));default->{}}return true;});
            setMenu(api,"orbit_raid_admin",10,"DRAGON_EGG","<red>Começar agora",List.of("<gray>Teste imediato, sem fila."),"start");
            setMenu(api,"orbit_raid_admin",12,"CLOCK","<yellow>Abrir fila",List.of(),"queue");
            setMenu(api,"orbit_raid_admin",14,"LIME_CONCRETE","<green>Iniciar fila agora",List.of(),"force");
            setMenu(api,"orbit_raid_admin",16,"BARRIER","<red>Encerrar raid",List.of(),"stop");
            setMenu(api,"orbit_raid_admin",22,"AMETHYST_SHARD","<light_purple>Inteligência do Dragão",List.of("<gray>Estado, alvo e decisão atual."),"odi");
        }catch(Exception ex){plugin.getLogger().warning("Menus de raid indisponíveis: "+ex.getMessage());}
    }
    private void createMenu(OrbitMenuApi api,String id,String title,int rows){if(!api.has(id))api.create(id,title,rows);}
    private void setMenu(OrbitMenuApi api,String id,int slot,String mat,String title,List<String> lore,String action){api.set(id,slot,mat,1,title,lore);api.action(id,slot,"left","CUSTOM","orbit.raid.action|"+action);if(id.equals("orbit_raid_admin"))api.action(id,slot,"left","CUSTOM","orbit.raid.admin|"+action);}

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        String sub=args.length==0?"menu":norm(args[0]);
        boolean staffUtility=Set.of("ARENA","TESTAR","TEST").contains(sub)&&requireAdmin(sender);
        if(staffUtility){if(sub.equals("ARENA")){handleArenaCommand(sender,args);return true;}handleMessageTest(sender,args);return true;}
        if(sub.equals("MENU")||sub.equals("AJUDA")||sub.equals("HELP")){if(sender instanceof Player p&&args.length==0&&plugin.customMenus()!=null&&plugin.customMenus().available()&&plugin.customMenus().has("orbit_raid_public")){plugin.customMenus().open(p,"orbit_raid_public");return true;}help(sender);return true;}
        switch(sub){
            case "ENTRAR","JOIN"->{if(sender instanceof Player p)join(p);else msg(sender,"<red>Use no jogo.");}
            case "SAIR","LEAVE"->{if(sender instanceof Player p)leave(p);else msg(sender,"<red>Use no jogo.");}
            case "PROXIMA","NEXT"->next(sender);
            case "STATUS","INFO"->status(sender);
            case "PARTICIPANTES","PLAYERS"->showParticipants(sender);
            case "BAU","LOOT"->{if(sender instanceof Player p)openLoot(p);else msg(sender,"<red>Use no jogo.");}
            case "COMEÇAR","COMECAR","START"->{if(requireAdmin(sender))startImmediate(sender instanceof Player p?p:null);}
            case "ABRIRFILA","OPENQUEUE"->{if(requireAdmin(sender))openQueue(true);}
            case "INICIARAGORA","STARTNOW"->{if(requireAdmin(sender))closeQueue(true);}
            case "CANCELAR","CANCEL"->{if(requireAdmin(sender))cancelQueue();}
            case "ENCERRAR","STOP"->{if(requireAdmin(sender))finish(false,"Encerrada pela staff");}
            case "DIFICULDADE","DIFFICULTY"->{if(requireAdmin(sender)&&args.length>1)setNextDanger(sender,args[1]);else adminHelp(sender);}
            case "TIPO","TYPE"->{if(requireAdmin(sender)&&args.length>1)setNextElement(sender,args[1]);else adminHelp(sender);}
            case "INTERVALO","INTERVAL"->{if(requireAdmin(sender)&&args.length>1)setInterval(sender,args[1]);else adminHelp(sender);}
            case "DURACAO","DURATION"->{if(requireAdmin(sender)&&args.length>1)setDuration(sender,args[1]);else adminHelp(sender);}
            case "CONFIGURAR","CONFIG"->{if(requireAdmin(sender))adminHelp(sender);}
            case "RESETAR","RESET"->{if(requireAdmin(sender))reset(sender);}
            case "ARENA"->{if(requireAdmin(sender))handleArenaCommand(sender,args);}
            case "TESTAR","TEST"->{if(requireAdmin(sender))handleMessageTest(sender,args);}
            case "IA","AI"->{if(requireAdmin(sender))handleIntelligenceCommand(sender,args);}
            case "ADMIN","ADMINISTRAR"->{if(requireAdmin(sender)&&sender instanceof Player p)openAdminMenu(p);else if(sender instanceof ConsoleCommandSender)adminHelp(sender);}
            default->{msg(sender,"<red>Subcomando desconhecido. Use /raid ajuda.");}
        }
        return true;
    }
    private boolean requireAdmin(CommandSender sender){if(!admin(sender)){msg(sender,"<red>Sem permissão. Admins precisam ativar o Admin Mode.");return false;}return true;}
    private void help(CommandSender s){msg(s,"<light_purple>/raid entrar <dark_gray>• entrar na fila");msg(s,"<light_purple>/raid sair <dark_gray>• sair da fila");msg(s,"<light_purple>/raid status <dark_gray>• estado da raid");msg(s,"<light_purple>/raid bau <dark_gray>• seus espólios");msg(s,"<light_purple>/raid proxima <dark_gray>• próximo horário");if(s.hasPermission("orbitsmp.raid.admin"))adminHelp(s);}
    private void adminHelp(CommandSender s){msg(s,"<red>Staff: /raid admin, começar, abrirfila, iniciaragora, cancelar, encerrar, dificuldade <nível>, tipo <elemento>, intervalo <min>, duração <min>, arena <salvar|usar|listar|limpar>, testar <chat|pre-aviso|fila|inicio|vitoria|derrota>, resetar, ia <status|debug|comportamento|alvo|habilidade|cooldowns|resetar>.");}
    private void handleIntelligenceCommand(CommandSender sender,String[] args){
        if(intelligence==null){msg(sender,"<red>Inteligência do dragão indisponível.");return;}
        if(args.length<2){msg(sender,"<light_purple>Uso: /raid ia <status|debug on/off|comportamento|alvo|habilidade|cooldowns|resetar>");return;}
        switch(norm(args[1])){
            case "STATUS"->msg(sender,"<aqua>ODI: <white>"+intelligence.status());
            case "COMPORTAMENTO","BEHAVIOR"->msg(sender,"<aqua>Decisão: <white>"+intelligence.status());
            case "ALVO","TARGET"->msg(sender,"<aqua>Alvo: <white>"+intelligence.targetStatus());
            case "COOLDOWNS","RECARGAS"->msg(sender,"<aqua>Recargas: <white>"+intelligence.cooldownStatus());
            case "DEBUG"->{if(args.length<3){msg(sender,"<yellow>Depuração ODI: "+(intelligence.debugEnabled()?"ligada":"desligada")+". Use /raid ia debug on|off.");break;}boolean on=Set.of("ON","LIGAR","TRUE").contains(norm(args[2]));if(!on&&!Set.of("OFF","DESLIGAR","FALSE").contains(norm(args[2]))){msg(sender,"<red>Use on ou off.");break;}intelligence.setDebug(on);msg(sender,"<green>Depuração ODI "+(on?"ligada":"desligada")+".");}
            case "HABILIDADE","ABILITY"->{if(intelligence.forceDecision())msg(sender,"<green>Decisão ODI forçada; ataque telegráfico iniciado.");else msg(sender,"<yellow>Não foi possível iniciar ataque: raid inativa, ataque já em curso ou sem alvo válido.");}
            case "RESETAR","RESET"->{intelligence.reset();msg(sender,"<green>Estado temporário da ODI limpo; blocos da arena restaurados.");}
            default->msg(sender,"<red>Opção ODI desconhecida. Use /raid ia ajuda.");
        }
    }
    @Override public List<String> onTabComplete(CommandSender s,Command c,String a,String[] args){if(args.length==1){List<String> xs=new ArrayList<>(List.of("entrar","sair","status","info","proxima","participantes","bau","ajuda"));if(s.hasPermission("orbitsmp.raid.admin"))xs.addAll(List.of("admin","administrar","começar","abrirfila","iniciaragora","cancelar","encerrar","dificuldade","tipo","intervalo","duração","configurar","resetar","arena","testar","ia","ai"));return xs.stream().filter(x->x.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();}if(args.length==2&&Set.of("ia","ai").contains(args[0].toLowerCase(Locale.ROOT)))return List.of("status","debug","comportamento","alvo","habilidade","cooldowns","resetar").stream().filter(x->x.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();if(args.length==3&&Set.of("ia","ai").contains(args[0].toLowerCase(Locale.ROOT))&&norm(args[1]).equals("DEBUG"))return List.of("on","off").stream().filter(x->x.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();if(args.length==2&&Set.of("dificuldade","difficulty").contains(args[0].toLowerCase(Locale.ROOT)))return Arrays.stream(Danger.values()).map(d->d.label).filter(x->x.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();if(args.length==2&&Set.of("tipo","type").contains(args[0].toLowerCase(Locale.ROOT)))return Arrays.stream(Element.values()).map(e->e.label).filter(x->x.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();if(args.length==2&&norm(args[0]).equals("ARENA"))return List.of("salvar","usar","listar","limpar").stream().filter(x->x.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();if(args.length==3&&norm(args[0]).equals("ARENA")&&norm(args[1]).equals("USAR"))return templateNames().stream().filter(x->x.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();if(args.length==2&&Set.of("testar","test").contains(args[0].toLowerCase(Locale.ROOT)))return List.of("chat","pre-aviso","fila","inicio","vitoria","derrota").stream().filter(x->x.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();return List.of();}

    private void join(Player p){if(state!=State.QUEUE){msg(p,"<red>Nenhuma fila de raid está aberta.");return;}int max=plugin.getConfig().getInt("dragon-raids.queue.maximum-players",40);if(queue.contains(p.getUniqueId())){msg(p,"<yellow>Você já está na fila.");return;}if(queue.size()>=max){msg(p,"<red>A fila atingiu o limite de "+max+" jogadores.");return;}queue.add(p.getUniqueId());applyElementPack(p);broadcast("<white>"+p.getName()+" <green>entrou na fila. <gray>("+queue.size()+" inscritos)");}
    private void leave(Player p){if(!queue.remove(p.getUniqueId())){msg(p,"<yellow>Você não está na fila.");return;}removeElementPack(p);msg(p,"<gray>Você saiu da fila.");}
    private String elementPackConfigKey(Element variant){return switch(variant){case FIRE->"igneo";case TOXIC->"toxico";case ICE->"glacial";case SHADOW->"sombrio";case STORM->"tempestuoso";};}
    private boolean elementPackEnabled(Element variant){String key="dragon-raids.visuals.element-packs."+elementPackConfigKey(variant)+".enabled";return plugin.getConfig().getBoolean(key,variant==Element.ICE?plugin.getConfig().getBoolean("dragon-raids.visuals.glacial-pack-enabled",true):true);}
    private String elementPackUrl(Element variant){String key="dragon-raids.visuals.element-packs."+elementPackConfigKey(variant)+".url";String legacy=variant==Element.ICE?plugin.getConfig().getString("dragon-raids.visuals.glacial-pack-url",""):"";return plugin.getConfig().getString(key,legacy.isBlank()?"http://26.28.234.184:25566/Orbit-Dragon-"+variant.packName+".zip":legacy);}
    private void applyElementPack(Player player){Element variant=element;if(variant==null||!elementPackEnabled(variant))return;byte[] hash=elementPackSha1.get(variant);if(hash==null)return;UUID id=player.getUniqueId();if(elementPackPlayers.get(id)==variant)return;removeElementPack(player);elementPackPlayers.put(id,variant);elementPackTasks.put(id,Bukkit.getScheduler().runTaskLater(plugin,()->{elementPackTasks.remove(id);Player online=Bukkit.getPlayer(id);if(online==null||!online.isOnline()||elementPackPlayers.get(id)!=variant)return;try{online.addResourcePack(variant.packId,elementPackUrl(variant),hash,"Visual "+variant.label+" da raid Orbit (opcional)",false);plugin.getLogger().info("Pacote visual "+variant.label+" enviado por último para "+online.getName()+" (SHA-1 "+HexFormat.of().formatHex(hash)+").");}catch(IllegalArgumentException ex){elementPackPlayers.remove(id);plugin.getLogger().warning("Falha enviando visual "+variant.label+" para "+online.getName()+": "+ex.getMessage());}},40L));}
    private void removeElementPack(Player player){UUID id=player.getUniqueId();Element variant=elementPackPlayers.remove(id);BukkitTask pending=elementPackTasks.remove(id);if(pending!=null)pending.cancel();if(variant==null)return;try{player.removeResourcePack(variant.packId);}catch(IllegalArgumentException ex){plugin.getLogger().warning("Falha removendo visual "+variant.label+" de "+player.getName()+": "+ex.getMessage());}}
    private void removeElementPack(UUID id){Player player=Bukkit.getPlayer(id);if(player!=null&&player.isOnline())removeElementPack(player);else{elementPackPlayers.remove(id);BukkitTask pending=elementPackTasks.remove(id);if(pending!=null)pending.cancel();}}
    @EventHandler public void onElementPackStatus(PlayerResourcePackStatusEvent event){for(Element variant:Element.values())if(variant.packId.equals(event.getID())){plugin.getLogger().info("Status do pacote "+variant.label+" para "+event.getPlayer().getName()+": "+event.getStatus()+".");return;}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void recolorDragonBreath(EntitySpawnEvent event){if(raidWorld==null||element==null||!(event.getEntity() instanceof AreaEffectCloud cloud)||!cloud.getWorld().equals(raidWorld)||cloud.getParticle()!=Particle.DRAGON_BREATH)return;Color tint=switch(element){case FIRE->Color.fromRGB(255,90,34);case TOXIC->Color.fromRGB(102,235,91);case ICE->Color.fromRGB(106,220,255);case SHADOW->Color.fromRGB(153,85,255);case STORM->Color.fromRGB(74,205,255);};cloud.setColor(tint);cloud.setParticle(Particle.DUST,new Particle.DustOptions(tint,1.35f));}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cancelVanillaDragonBreath(ProjectileLaunchEvent event){if(state!=State.FIGHT||dragonId==null||raidWorld==null||!(event.getEntity() instanceof DragonFireball fireball)||!fireball.getWorld().equals(raidWorld))return;if(fireball.getShooter() instanceof EnderDragon dragon&&dragon.getUniqueId().equals(dragonId))event.setCancelled(true);}
    private void openQueue(boolean manual){openQueueWithPlan(manual,selectElement(),selectDanger());}
    private void sendQueueCountdown(int seconds){Component display=plugin.mm("<light_purple>FILA FECHA EM <white><bold>"+seconds+"</bold></white> <gray>segundos");for(UUID id:queue){Player player=Bukkit.getPlayer(id);if(player!=null&&player.isOnline())player.sendActionBar(display);}}
    private void openQueueWithPlan(boolean manual,Element selectedElement,Danger selectedDanger){if(state!=State.IDLE){msg(Bukkit.getConsoleSender(),"<red>Fila não aberta: já existe raid em andamento.");return;}queue.clear();state=State.PREPARING;closing=false;danger=selectedDanger;element=selectedElement;raidId=UUID.randomUUID().toString();worldName="orbit_raid_"+raidId.replace("-","");
        try{createRaidWorld();pasteArenaTemplate(raidWorld,()->{if(state!=State.PREPARING)return;state=State.QUEUE;queueEndsAt=System.currentTimeMillis()+Math.max(5,plugin.getConfig().getLong("dragon-raids.queue.duration-seconds",60))*1000L;warningSecond=-1;broadcastClickable("<light_purple>Raid pronta! <white>"+element.label+"<gray> • Perigo: "+danger.label+" • fila por "+plugin.getConfig().getLong("dragon-raids.queue.duration-seconds",60)+"s. Use <white>/raid entrar<gray>."+(manual?" <yellow>(manual)":""));},this::failPreparation);}catch(Exception ex){failPreparation(ex);}}
    private void closeQueue(boolean force){if(state!=State.QUEUE){if(force)broadcast("<red>Não há fila aberta para iniciar.");return;}List<UUID> members=new ArrayList<>(queue);for(UUID id:members){Player player=Bukkit.getPlayer(id);if(player!=null&&player.isOnline())player.sendActionBar(Component.empty());}queue.clear();if(members.isEmpty()){broadcast("<gray>Fila vazia; raid cancelada.");cancelPreparedRaid("FILA_VAZIA");return;}if(!force&&members.size()<plugin.getConfig().getInt("dragon-raids.queue.minimum-players",1)){broadcast("<gray>Inscrições insuficientes; raid cancelada.");cancelPreparedRaid("FILA_INSUFICIENTE");return;}List<Player> admitted=members.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).filter(Player::isOnline).toList();if(admitted.isEmpty()){broadcast("<gray>Nenhum participante válido; raid cancelada.");cancelPreparedRaid("SEM_PARTICIPANTES");return;}state=State.PREPARING;closing=false;startPreparedRaid(admitted);}
    private void createRaidWorld()throws Exception{WorldCreator wc=new WorldCreator(worldName).environment(World.Environment.THE_END).seed(random.nextLong()).generator(new VoidRaidGenerator()).generateStructures(false);raidWorld=wc.createWorld();if(raidWorld==null)throw new IllegalStateException("Paper não criou o mundo End temporário.");worldUid=raidWorld.getUID();writeWorldMarker(raidId,raidWorld);try(PreparedStatement p=db.prepareStatement("INSERT INTO raid_worlds(raid_id,world_name,world_uuid,created_at,state) VALUES(?,?,?,?,?)")){p.setString(1,raidId);p.setString(2,worldName);p.setString(3,worldUid.toString());p.setLong(4,System.currentTimeMillis());p.setString(5,"PREPARANDO");p.executeUpdate();}configureRaidWorld();}
    private void configureRaidWorld(){raidWorld.setDifficulty(Difficulty.NORMAL);raidWorld.setGameRule(GameRule.DO_MOB_SPAWNING,true);raidWorld.setGameRule(GameRule.DO_INSOMNIA,false);raidWorld.getWorldBorder().setCenter(0,0);raidWorld.getWorldBorder().setSize(plugin.getConfig().getDouble("dragon-raids.world.border-size",500));raidWorld.getChunkAt(0,0);}

    private boolean worldEditEnabled(){return Bukkit.getPluginManager().isPluginEnabled("WorldEdit");}
    private Path templatePath(String name){if(name==null||!name.matches("[A-Za-z0-9_-]{1,32}"))return null;Path path=templatesFolder.resolve(name+".schem").normalize();return path.getParent().equals(templatesFolder)?path:null;}
    private List<String> templateNames(){try(var files=Files.list(templatesFolder)){return files.filter(p->p.getFileName().toString().matches("[A-Za-z0-9_-]{1,32}\\.schem")).map(p->p.getFileName().toString().replaceFirst("\\.schem$","")).sorted(String.CASE_INSENSITIVE_ORDER).toList();}catch(IOException e){return List.of();}}
    private void handleArenaCommand(CommandSender sender,String[] args){
        if(args.length<2){msg(sender,"<yellow>Use /raid arena <salvar|usar|listar|limpar> [nome].");return;}
        String action=norm(args[1]);
        if(action.equals("LISTAR")){String active=plugin.getConfig().getString("dragon-raids.arena.template","");List<String> names=templateNames();msg(sender,"<light_purple>Modelos de arena: <white>"+(names.isEmpty()?"nenhum":String.join(", ",names))+(active.isBlank()?"":" <gray>• ativo: <white>"+active));return;}
        if(action.equals("LIMPAR")){plugin.getConfig().set("dragon-raids.arena.template","");plugin.saveConfig();msg(sender,"<green>Modelo removido. Próximas raids usarão End vanilla.");return;}
        if(args.length<3){msg(sender,"<yellow>Informe nome: /raid arena salvar <nome> ou usar <nome>.");return;}
        Path path=templatePath(args[2]);if(path==null){msg(sender,"<red>Nome inválido. Use 1 a 32 caracteres: letras, números, _ ou -.");return;}
        if(action.equals("USAR")){if(!Files.isRegularFile(path)){msg(sender,"<red>Modelo não existe. Use /raid arena listar.");return;}plugin.getConfig().set("dragon-raids.arena.template",args[2]);plugin.saveConfig();msg(sender,"<green>Modelo de arena <white>"+args[2]+"<green> será reconstruído em toda raid.");return;}
        if(!action.equals("SALVAR")){msg(sender,"<yellow>Ações: salvar, usar, listar ou limpar.");return;}
        if(!(sender instanceof Player player)){msg(sender,"<red>Salvamento exige jogador com seleção WorldEdit.");return;}
        if(!worldEditEnabled()){msg(sender,"<red>WorldEdit está desativado; não consigo ler a seleção.");return;}
        try{
            LocalSession session=WorldEdit.getInstance().getSessionManager().get(BukkitAdapter.adapt(player));
            if(session.getSelectionWorld()==null)throw new IllegalArgumentException("Faça seleção com //wand antes de salvar.");
            org.bukkit.World source=BukkitAdapter.adapt(session.getSelectionWorld());
            if(source==null||source.equals(raidWorld)||source.getName().matches("orbit_raid_[0-9a-f]{32}"))throw new IllegalArgumentException("Não salve seleção dentro de uma instância temporária de raid.");
            Region region=session.getSelection(BukkitAdapter.adapt(source));
            long volume=region.getVolume(),limit=plugin.getConfig().getLong("dragon-raids.arena.max-template-blocks",1_000_000L);
            if(volume<=0||volume>limit)throw new IllegalArgumentException("Seleção tem "+volume+" blocos; limite configurado é "+limit+".");
            Clipboard clipboard=new BlockArrayClipboard(region);
            BlockVector3 min=region.getMinimumPoint(),max=region.getMaximumPoint();
            clipboard.setOrigin(BlockVector3.at(Math.floorDiv(min.x()+max.x(),2),min.y(),Math.floorDiv(min.z()+max.z(),2)));
            ForwardExtentCopy copy=new ForwardExtentCopy(BukkitAdapter.adapt(source),region,clipboard,min);copy.setCopyingEntities(false);copy.setCopyingBiomes(false);Operations.complete(copy);
            ClipboardFormat format=ClipboardFormats.findByAlias("schem");if(format==null)throw new IllegalStateException("Formato .schem do WorldEdit indisponível.");
            Files.createDirectories(templatesFolder);Path temp=templatesFolder.resolve(args[2]+".schem.tmp");
            try(OutputStream out=Files.newOutputStream(temp);var writer=format.getWriter(out)){writer.write(clipboard);}
            Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            msg(sender,"<green>Modelo <white>"+args[2]+"<green> salvo: <white>"+volume+"<green> blocos. Use /raid arena usar "+args[2]+" para ativar.");
        }catch(Exception ex){msg(sender,"<red>Não consegui salvar arena: <gray>"+ex.getMessage());}
    }
    private Clipboard readArenaTemplate()throws IOException{
        String name=plugin.getConfig().getString("dragon-raids.arena.template","");if(name==null||name.isBlank())return null;
        Path path=templatePath(name);if(path==null||!Files.isRegularFile(path))throw new IOException("Modelo ativo não encontrado: "+name);
        ClipboardFormat format=ClipboardFormats.findByPath(path);if(format==null)throw new IOException("Formato do modelo não reconhecido: "+name);
        try(InputStream in=Files.newInputStream(path);var reader=format.getReader(in)){return reader.read();}
    }
    private void pasteArenaTemplate(World world,Runnable completed,java.util.function.Consumer<Exception> failed)throws Exception{
        Clipboard clipboard=readArenaTemplate();if(clipboard==null){completed.run();return;}
        if(!worldEditEnabled())throw new IllegalStateException("WorldEdit precisa estar ativo para reconstruir o modelo da arena.");
        Region region=clipboard.getRegion();BlockVector3 min=region.getMinimumPoint(),max=region.getMaximumPoint(),origin=clipboard.getOrigin();
        long width=(long)max.x()-min.x()+1,depth=(long)max.z()-min.z()+1,height=(long)max.y()-min.y()+1,total=width*depth*height;
        if(total<=0||total>plugin.getConfig().getLong("dragon-raids.arena.max-template-blocks",10_000_000L))throw new IllegalStateException("Modelo de arena excede o limite de blocos configurado.");
        int pasteY=plugin.getConfig().getInt("dragon-raids.arena.paste-y",48);
        int batch=Math.max(500,Math.min(20_000,plugin.getConfig().getInt("dragon-raids.arena.blocks-per-tick",4_000)));
        EditSession edit=WorldEdit.getInstance().newEditSession(BukkitAdapter.adapt(world));
        edit.setSideEffectApplier(SideEffectSet.defaults().with(SideEffect.NEIGHBORS,SideEffect.State.OFF));
        arenaPasteSession=edit;final long[] cursor={0};
        plugin.getLogger().info("Colando modelo da raid em lotes: "+total+" posições, "+batch+" por tick.");
        Bukkit.getScheduler().runTaskTimer(plugin,(java.util.function.Consumer<BukkitTask>)self->{
            arenaPasteTask=self;
            if(state!=State.PREPARING){self.cancel();arenaPasteTask=null;try{edit.close();}catch(Exception ignored){}if(arenaPasteSession==edit)arenaPasteSession=null;return;}
            try{
                long stop=Math.min(total,cursor[0]+batch);
                while(cursor[0]<stop){long index=cursor[0]++;int x=min.x()+(int)(index%width);long row=index/width;int z=min.z()+(int)(row%depth);int y=min.y()+(int)(row/depth);
                    BlockVector3 source=BlockVector3.at(x,y,z),target=BlockVector3.at(x-origin.x(),y-origin.y()+pasteY,z-origin.z());
                    edit.setBlock(target,clipboard.getFullBlock(source));
                }
                edit.flushSession();
                if(cursor[0]>=total){self.cancel();if(arenaPasteTask==self)arenaPasteTask=null;edit.close();if(arenaPasteSession==edit)arenaPasteSession=null;completed.run();}
            }catch(Exception ex){self.cancel();if(arenaPasteTask==self)arenaPasteTask=null;try{edit.close();}catch(Exception ignored){}if(arenaPasteSession==edit)arenaPasteSession=null;failed.accept(ex);}
        },1L,1L);
    }
    private void handleMessageTest(CommandSender sender,String[] args){
        String which=args.length>1?norm(args[1]):"CHAT";Element e=selectElement();Danger d=selectDanger();int seconds=(int)Math.max(5,plugin.getConfig().getLong("dragon-raids.queue.duration-seconds",60));
        List<String> preview=switch(which){
            case "CHAT","TODAS"->List.of("<gold>Preparem-se! Em <white>5 minutos<gold> começa uma raid. Tipo: <white>"+e.label+"<gold> • Perigo: <white>"+d.label+".","<light_purple>Uma raid do Ender Dragon está sendo preparada! <white>"+e.label+"<gray> • Perigo: "+d.label+" • fila por "+seconds+"s. Use <white>/raid entrar<gray>.","<yellow>A fila fecha em <white>30s<yellow>. Participantes: <white>8<yellow>. Use <white>/raid entrar<yellow>.","<green>A raid começou! <white>"+e.label+" • "+d.label+" • 8 aventureiros.","<green>DRAGÃO DERROTADO! <gray>Os aventureiros venceram a raid "+e.label+".","<red>Raid encerrada: Todos foram eliminados.");
            case "PREAVISO"->List.of("<gold>Preparem-se! Em <white>5 minutos<gold> começa uma raid. Tipo: <white>"+e.label+"<gold> • Perigo: <white>"+d.label+".");
            case "FILA"->List.of("<light_purple>Uma raid do Ender Dragon está sendo preparada! <white>"+e.label+"<gray> • Perigo: "+d.label+" • fila por "+seconds+"s. Use <white>/raid entrar<gray>.");
            case "INICIO"->List.of("<green>A raid começou! <white>"+e.label+" • "+d.label+" • 8 aventureiros. Construção e quebra estão liberadas dentro desta instância temporária.");
            case "VITORIA"->List.of("<green>DRAGÃO DERROTADO! <gray>Os aventureiros venceram a raid "+e.label+".");
            case "DERROTA"->List.of("<red>Raid encerrada: Todos foram eliminados.");
            default->List.of();
        };
        if(preview.isEmpty()){msg(sender,"<yellow>Use /raid testar <chat|pre-aviso|fila|inicio|vitoria|derrota>.");return;}
        msg(sender,"<gray>Prévia local; nada foi anunciado globalmente.");for(String line:preview){if(line.contains("/raid entrar"))sender.sendMessage(clickableJoin(line));else sender.sendMessage(raidComponent(line));}
    }
    private void startImmediate(Player actor){if(state!=State.IDLE){msg(actor==null?Bukkit.getConsoleSender():actor,"<red>Já existe raid ativa; encerre ou cancele antes.");return;}queue.clear();if(actor!=null)queue.add(actor.getUniqueId());danger=selectDanger();element=selectElement();if(actor!=null)applyElementPack(actor);prepareAndStart(new ArrayList<>(queue),actor==null?null:actor.getUniqueId());}

    private void prepareAndStart(List<UUID> ids){prepareAndStart(ids,null);}
    private void prepareAndStart(List<UUID> ids,UUID adminTestActor){state=State.PREPARING;closing=false;raidId=UUID.randomUUID().toString();danger=danger==null?selectDanger():danger;element=element==null?selectElement():element;worldName="orbit_raid_"+raidId.replace("-","");
        try{
            List<Player> admitted=new ArrayList<>();for(UUID id:ids){Player p=Bukkit.getPlayer(id);if(p!=null&&p.isOnline())admitted.add(p);}if(admitted.isEmpty())throw new IllegalStateException("Nenhum participante válido permaneceu na fila.");
            WorldCreator wc=new WorldCreator(worldName).environment(World.Environment.THE_END).seed(random.nextLong()).generator(new VoidRaidGenerator()).generateStructures(false);
            raidWorld=wc.createWorld();if(raidWorld==null)throw new IllegalStateException("Paper não criou o mundo End temporário.");worldUid=raidWorld.getUID();writeWorldMarker(raidId,raidWorld);
            try(PreparedStatement p=db.prepareStatement("INSERT INTO raid_worlds(raid_id,world_name,world_uuid,created_at,state) VALUES(?,?,?,?,?)")){p.setString(1,raidId);p.setString(2,worldName);p.setString(3,worldUid.toString());p.setLong(4,System.currentTimeMillis());p.setString(5,"ATIVA");p.executeUpdate();}
            configureRaidWorld();
            pasteArenaTemplate(raidWorld,()->startPreparedRaid(admitted),this::failPreparation);
        }catch(Exception ex){failPreparation(ex);}
    }
    private void startPreparedRaid(List<Player> admitted){if(state!=State.PREPARING||raidWorld==null)return;admitted=new ArrayList<>(admitted);try{
        admitted.removeIf(p->!p.isOnline());
        if(admitted.isEmpty())throw new IllegalStateException("Nenhum participante válido permaneceu na fila.");
        List<Location> spawns=findRandomRaidSpawns(admitted.size());if(spawns.size()!=admitted.size())throw new IllegalStateException("Não encontrei posições seguras suficientes na ilha. Nenhum participante foi movido.");
        for(int index=0;index<admitted.size();index++){Player p=admitted.get(index);UUID id=p.getUniqueId();Snapshot snap=snapshot(p);saveEscrow(id,raidId,snap);pendingSnapshots.put(id,snap);try(PreparedStatement q=db.prepareStatement("INSERT OR REPLACE INTO participants(raid_id,uuid,name,status) VALUES(?,?,?,'ACTIVE')")){q.setString(1,raidId);q.setString(2,id.toString());q.setString(3,p.getName());q.executeUpdate();}
            p.setFireTicks(0);p.setFallDistance(0);p.setHealth(Math.min(p.getMaxHealth(),20));p.setFoodLevel(20);p.setSaturation(20);p.setGameMode(GameMode.SURVIVAL);p.setAllowFlight(false);p.setFlying(false);
            if(!p.teleport(spawns.get(index)))throw new IllegalStateException("Falha ao teletransportar "+p.getName()+" para a instância da raid.");p.sendMessage(plugin.mm("<light_purple>Você entrou na raid <gray>"+element.label+" / "+danger.label+". <yellow>Seus itens e equipamentos atuais acompanham você; ao vencer, voltam ao seu local anterior. Se morrer, perde todos os itens levados à raid."));
        }
        if(activeParticipants()==0)throw new IllegalStateException("Nenhum participante conseguiu chegar à arena.");
        List<Player> raidPlayers=List.copyOf(admitted);dragonResolveTask=Bukkit.getScheduler().runTaskLater(plugin,()->activateRaidWhenDragonReady(raidPlayers,0),5L);
    }catch(Exception ex){failPreparation(ex);}}
    private void activateRaidWhenDragonReady(List<Player> admitted,int attempts){if(state!=State.PREPARING||raidWorld==null){cancelDragonResolveTask();return;}try{
        DragonBattle battle=raidWorld.getEnderDragonBattle();EnderDragon dragon=battle==null?null:battle.getEnderDragon();
        if(dragon==null){if(attempts>=120){failPreparation(new IllegalStateException("A batalha nativa do End não gerou o dragão após teletransportar os participantes."));return;}dragonResolveTask=Bukkit.getScheduler().runTaskLater(plugin,()->activateRaidWhenDragonReady(admitted,attempts+1),5L);return;}
        cancelDragonResolveTask();for(Entity entity:raidWorld.getEntities()){if(entity instanceof EnderCrystal)entity.remove();else if(entity instanceof EnderDragon other&&!other.getUniqueId().equals(dragon.getUniqueId()))other.remove();}
        hideVanillaBar(battle.getBossBar());dragon.setPhase(EnderDragon.Phase.CIRCLING);dragonId=dragon.getUniqueId();dragon.getPersistentDataContainer().set(raidDragonKey,org.bukkit.persistence.PersistentDataType.STRING,raidId);configureDragon(dragon,admitted.size(),gearFactor(admitted));
        try(PreparedStatement q=db.prepareStatement("UPDATE raid_worlds SET state='ATIVA' WHERE raid_id=?")){q.setString(1,raidId);q.executeUpdate();}
        if(intelligence!=null){intelligence.reset();intelligence.setGearFactor(gearFactor);}state=State.FIGHT;long duration=Math.max(1,plugin.getConfig().getLong("dragon-raids.battle.maximum-duration-minutes",35));battleEndsAt=System.currentTimeMillis()+duration*60_000L;writeMeta("active_started_at",Long.toString(System.currentTimeMillis()));victory=false;bossBar=Bukkit.createBossBar("",danger==Danger.COSMICO?BarColor.PURPLE:element.bossColor,BarStyle.SEGMENTED_12);for(Player p:admitted)if(inRaid(p))bossBar.addPlayer(p);broadcast("<green>A raid começou! <white>"+element.label+" • "+danger.label+" • "+activeParticipants()+" aventureiros. Construção e quebra estão liberadas dentro desta instância temporária.");
    }catch(Exception ex){failPreparation(ex);}}
    private void cancelDragonResolveTask(){if(dragonResolveTask!=null){dragonResolveTask.cancel();dragonResolveTask=null;}}
    private void failPreparation(Exception ex){if(state!=State.PREPARING)return;cancelDragonResolveTask();plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha preparando raid "+raidId+" ("+ex.getClass().getName()+"): "+String.valueOf(ex.getMessage()),ex);broadcast("<red>A raid foi cancelada por falha ao preparar a arena. Dados dos jogadores não foram alterados.");state=State.CLEANUP;for(Player p:Bukkit.getOnlinePlayers())if(pendingSnapshots.containsKey(p.getUniqueId()))restore(p,"<yellow>A raid não iniciou; seu estado foi restaurado.");cleanupWorld("PREPARACAO_FALHOU");}
    private void cancelPreparedRaid(String reason){cancelDragonResolveTask();if(arenaPasteTask!=null){arenaPasteTask.cancel();arenaPasteTask=null;}if(arenaPasteSession!=null){try{arenaPasteSession.close();}catch(Exception ex){plugin.getLogger().warning("Falha fechando sessão WorldEdit da raid: "+ex.getMessage());}arenaPasteSession=null;}state=State.CLEANUP;cleanupWorld(reason);}

    private double gearFactor=1.0;
    /** Nota 0..1 do equipamento médio do grupo (defesa 65%, ataque 35%); o dragão fica de 0,75x a 1,35x. Desligue em dragon-raids.scaling.gear-adaptation. */
    private double gearFactor(Collection<? extends Player> players){
        if(!plugin.getConfig().getBoolean("dragon-raids.scaling.gear-adaptation",true)||players.isEmpty())return 1.0;
        double sum=0;
        for(Player p:players){
            double armor=attributeValue(p,Attribute.ARMOR),toughness=attributeValue(p,Attribute.ARMOR_TOUGHNESS),attack=attributeValue(p,Attribute.ATTACK_DAMAGE);
            double defense=Math.min(1,(armor+toughness*0.5)/23.0),offense=Math.min(1,attack/11.0);
            sum+=defense*0.65+offense*0.35;
        }
        double average=sum/players.size();
        double factor=Math.max(0.75,Math.min(1.35,0.75+average*0.6));
        plugin.getLogger().info("Raid: equipamento médio do grupo "+Math.round(average*100)+"%; força do dragão x"+String.format(Locale.ROOT,"%.2f",factor)+".");
        return factor;
    }
    private static double attributeValue(Player p,Attribute attribute){org.bukkit.attribute.AttributeInstance instance=p.getAttribute(attribute);return instance==null?0:instance.getValue();}
    /** Limita o empurrão recebido do dragão para ninguém ser jogado para fora da arena. */
    private void capKnockback(Player p){
        if(!p.isOnline()||p.isDead())return;
        org.bukkit.util.Vector v=p.getVelocity();double horizontal=Math.hypot(v.getX(),v.getZ());
        if(horizontal>0.55){double scale=0.55/horizontal;v.setX(v.getX()*scale);v.setZ(v.getZ()*scale);}
        v.setY(Math.max(-0.8,Math.min(0.6,v.getY())));
        p.setVelocity(v);
    }
    private void configureDragon(EnderDragon dragon,int players,double gear){
        this.gearFactor=gear;
        double playerHealth=Math.min(plugin.getConfig().getDouble("dragon-raids.scaling.health-cap",3.0),1.0+Math.max(0,players-1)*plugin.getConfig().getDouble("dragon-raids.scaling.health-per-extra-player",0.25));
        double playerDamage=Math.min(plugin.getConfig().getDouble("dragon-raids.scaling.damage-cap",2.2),1.0+Math.max(0,players-1)*plugin.getConfig().getDouble("dragon-raids.scaling.damage-per-extra-player",0.1));
        double hp=plugin.getConfig().getDouble("dragon-raids.difficulty."+danger.name().toLowerCase(Locale.ROOT)+".health",danger.health)*playerHealth*200.0;
        hp*=gear;dragon.getAttribute(Attribute.MAX_HEALTH).setBaseValue(Math.max(200,Math.min(2048,hp)));dragon.setHealth(dragon.getMaxHealth());
        dragon.getPersistentDataContainer().set(raidDragonKey,org.bukkit.persistence.PersistentDataType.STRING,raidId);
        writeMeta("active_damage_multiplier",Double.toString(danger.damage*playerDamage*gear));
    }

    private void giveRaidLoadout(Player p){
        ItemStack sword=new ItemStack(Material.DIAMOND_SWORD);sword.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.SHARPNESS,2);
        ItemStack bow=new ItemStack(Material.BOW);bow.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.POWER,1);
        ItemStack helmet=new ItemStack(Material.DIAMOND_HELMET),chest=new ItemStack(Material.DIAMOND_CHESTPLATE),legs=new ItemStack(Material.DIAMOND_LEGGINGS),boots=new ItemStack(Material.DIAMOND_BOOTS);
        for(ItemStack armor:List.of(helmet,chest,legs,boots))armor.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.PROTECTION,1);
        p.getInventory().setItem(0,sword);p.getInventory().setItem(1,bow);p.getInventory().setItem(2,new ItemStack(Material.ARROW,64));p.getInventory().setItem(3,new ItemStack(Material.GOLDEN_APPLE,3));p.getInventory().setItem(4,new ItemStack(Material.COOKED_BEEF,32));p.getInventory().setItem(5,new ItemStack(Material.SHIELD));p.getInventory().setItem(6,new ItemStack(Material.WATER_BUCKET));p.getInventory().setArmorContents(new ItemStack[]{boots,legs,chest,helmet});p.updateInventory();
    }

    private Snapshot snapshot(Player p){try{return new Snapshot(encodeItems(p.getInventory().getStorageContents()),encodeItems(p.getInventory().getArmorContents()),encodeItems(new ItemStack[]{p.getInventory().getItemInOffHand()}),p.getWorld().getName(),p.getLocation().getX(),p.getLocation().getY(),p.getLocation().getZ(),p.getLocation().getYaw(),p.getLocation().getPitch(),p.getHealth(),p.getFoodLevel(),p.getSaturation(),p.getLevel(),p.getExp(),p.getGameMode(),p.getFireTicks(),p.getAllowFlight(),p.isFlying(),encodeEffects(p.getActivePotionEffects()));}catch(Exception e){throw new IllegalStateException("Não foi possível preparar inventário seguro de "+p.getName(),e);}}
    private void saveEscrow(UUID id,String raid,Snapshot s)throws SQLException{try(PreparedStatement p=db.prepareStatement("INSERT OR REPLACE INTO player_escrow(uuid,raid_id,inventory,armor,offhand,world,x,y,z,yaw,pitch,health,food,saturation,level,exp,gamemode,fire_ticks,allow_flight,flying,effects,created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")){int i=1;p.setString(i++,id.toString());p.setString(i++,raid);p.setBytes(i++,s.inventory);p.setBytes(i++,s.armor);p.setBytes(i++,s.offhand);p.setString(i++,s.world);p.setDouble(i++,s.x);p.setDouble(i++,s.y);p.setDouble(i++,s.z);p.setFloat(i++,s.yaw);p.setFloat(i++,s.pitch);p.setDouble(i++,s.health);p.setInt(i++,s.food);p.setFloat(i++,s.saturation);p.setInt(i++,s.level);p.setFloat(i++,s.exp);p.setString(i++,s.mode.name());p.setInt(i++,s.fireTicks);p.setInt(i++,s.allowFlight?1:0);p.setInt(i++,s.flying?1:0);p.setBytes(i++,s.effects);p.setLong(i,System.currentTimeMillis());p.executeUpdate();}}

    private void restore(Player p,String reason){removeElementPack(p);Snapshot s=pendingSnapshots.get(p.getUniqueId());if(s==null){try(PreparedStatement q=db.prepareStatement("SELECT raid_id,inventory,armor,offhand,world,x,y,z,yaw,pitch,health,food,saturation,level,exp,gamemode,fire_ticks,allow_flight,flying,effects FROM player_escrow WHERE uuid=?")){q.setString(1,p.getUniqueId().toString());try(ResultSet r=q.executeQuery()){if(r.next()){s=new Snapshot(r.getBytes(2),r.getBytes(3),r.getBytes(4),r.getString(5),r.getDouble(6),r.getDouble(7),r.getDouble(8),r.getFloat(9),r.getFloat(10),r.getDouble(11),r.getInt(12),r.getFloat(13),r.getInt(14),r.getFloat(15),GameMode.valueOf(r.getString(16)),r.getInt(17),r.getInt(18)!=0,r.getInt(19)!=0,r.getBytes(20));pendingSnapshots.put(p.getUniqueId(),s);}}}catch(Exception ex){plugin.getLogger().severe("Falha carregando estado de retorno de "+p.getName()+": "+ex.getMessage());return;}}
        if(s==null||!p.isOnline()||p.isDead())return;
        try{World w=Bukkit.getWorld(s.world);if(w==null&&plugin.isSmpWorld(s.world)&&Files.isDirectory(Bukkit.getWorldContainer().toPath().resolve(s.world)))w=new WorldCreator(s.world).createWorld();Location loc=w==null?null:new Location(w,s.x,s.y,s.z,s.yaw,s.pitch);if(loc==null||!safeDestination(loc)){loc=safeSmpSpawn();reason="<yellow>Seu local anterior não estava disponível; você voltou ao spawn seguro.";}
            if(loc==null)throw new IllegalStateException("Nenhum spawn seguro disponível para retorno.");p.setGameMode(s.mode);p.setAllowFlight(s.allowFlight);if(s.allowFlight&&s.flying)p.setFlying(true);if(!teleportOut(p,loc)){Location spawn=safeSmpSpawn();if(spawn==null||!teleportOut(p,spawn)){plugin.getLogger().warning("Retorno de "+p.getName()+" recusado pelo servidor; itens restaurados e novas tentativas de teleporte agendadas.");retryTeleportOut(p,spawn!=null?spawn:loc,10);}}p.setVelocity(new org.bukkit.util.Vector(0,0,0));p.setFallDistance(0);p.getInventory().clear();p.getInventory().setStorageContents(decodeItems(s.inventory));p.getInventory().setArmorContents(decodeItems(s.armor));ItemStack[] off=decodeItems(s.offhand);p.getInventory().setItemInOffHand(off.length==0?null:off[0]);p.setLevel(s.level);p.setExp(Math.max(0,Math.min(1,s.exp)));p.setFoodLevel(s.food);p.setSaturation(s.saturation);p.setFireTicks(Math.max(0,s.fireTicks));p.setAllowFlight(s.allowFlight);if(s.allowFlight&&s.flying)p.setFlying(true);for(PotionEffect effect:p.getActivePotionEffects())p.removePotionEffect(effect.getType());for(PotionEffect effect:decodeEffects(s.effects))p.addPotionEffect(effect);p.setHealth(Math.max(0.5,Math.min(p.getMaxHealth(),s.health)));
            p.saveData();try(PreparedStatement q=db.prepareStatement("DELETE FROM player_escrow WHERE uuid=?")){q.setString(1,p.getUniqueId().toString());q.executeUpdate();}pendingSnapshots.remove(p.getUniqueId());if(raidId!=null)try(PreparedStatement q=db.prepareStatement("UPDATE participants SET status='RETURNED' WHERE raid_id=? AND uuid=?")){q.setString(1,raidId);q.setString(2,p.getUniqueId().toString());q.executeUpdate();}p.sendMessage(plugin.mm(reason));
        }catch(Exception ex){plugin.getLogger().severe("Falha restaurando inventário de "+p.getName()+": "+ex.getMessage()+"; escrow persistido para recuperação futura.");try{p.getInventory().clear();p.getInventory().setArmorContents(new ItemStack[4]);p.getInventory().setItemInOffHand(null);p.setGameMode(GameMode.SURVIVAL);p.setAllowFlight(false);p.setFlying(false);Location fallback=safeSmpSpawn();if(fallback!=null&&teleportOut(p,fallback)){p.setVelocity(new org.bukkit.util.Vector(0,0,0));p.setFallDistance(0);}}catch(Exception ignored){}}
    }
    /** Desmonta o jogador de qualquer veículo e tenta o teleporte; veículo ou passageiro faz o servidor recusar. */
    private boolean teleportOut(Player p,Location loc){
        if(p==null||!p.isOnline()||loc==null||loc.getWorld()==null)return false;
        try{if(p.isInsideVehicle())p.leaveVehicle();for(Entity passenger:new ArrayList<>(p.getPassengers()))p.removePassenger(passenger);}catch(Exception ignored){}
        boolean moved=p.teleport(loc)||p.teleport(loc,PlayerTeleportEvent.TeleportCause.UNKNOWN);
        if(moved){p.setVelocity(new org.bukkit.util.Vector(0,0,0));p.setFallDistance(0);}
        return moved;
    }
    /** Nova tentativa a cada segundo enquanto o jogador continuar numa instância de raid. */
    private void retryTeleportOut(Player p,Location loc,int attempts){
        if(attempts<=0||loc==null)return;
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(p==null||!p.isOnline()||!p.getWorld().getName().startsWith("orbit_raid_"))return;
            Location target=safeSmpSpawn();if(target==null)target=loc;
            if(!teleportOut(p,target))retryTeleportOut(p,loc,attempts-1);
        },20L);
    }
    private Location locationForSnapshot(Snapshot s){World w=Bukkit.getWorld(s.world);Location loc=w==null?null:new Location(w,s.x,s.y,s.z,s.yaw,s.pitch);return loc!=null&&safeDestination(loc)?loc:safeSmpSpawn();}
    private Location safeSmpSpawn(){World w=firstSmpWorld();if(w==null&&!Bukkit.getWorlds().isEmpty())w=Bukkit.getWorlds().get(0);if(w==null)return null;Location spawn=w.getSpawnLocation();Location safe=findSafeSpawn(w,spawn.getBlockX(),spawn.getBlockZ());return safe!=null?safe:spawn.clone().add(0,1,0);}
    private boolean safeDestination(Location loc){return loc.getWorld()!=null&&loc.getY()>=loc.getWorld().getMinHeight()+8&&loc.getY()<loc.getWorld().getMaxHeight()-1&&loc.getBlock().isPassable()&&loc.clone().add(0,1,0).getBlock().isPassable();}
    private World firstSmpWorld(){for(World w:Bukkit.getWorlds())if(plugin.isSmpWorld(w.getName()))return w;return null;}

    private static byte[] encodeItems(ItemStack[] items)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(b);out.writeInt(items.length);for(ItemStack item:items){if(item==null||item.getType().isAir()){out.writeInt(-1);continue;}byte[] data=item.serializeAsBytes();out.writeInt(data.length);out.write(data);}out.flush();return b.toByteArray();}
    private static ItemStack[] decodeItems(byte[] bytes)throws IOException{DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));int n=in.readInt();if(n<0||n>128)throw new IOException("Tamanho inválido de inventário");ItemStack[] out=new ItemStack[n];for(int i=0;i<n;i++){int len=in.readInt();if(len<0)continue;if(len>2_000_000)throw new IOException("Item serializado grande demais");byte[] data=in.readNBytes(len);if(data.length!=len)throw new EOFException();out[i]=ItemStack.deserializeBytes(data);}return out;}
    private static byte[] encodeEffects(Collection<PotionEffect> effects)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(b);out.writeInt(effects.size());for(PotionEffect effect:effects){out.writeUTF(effect.getType().getKey().toString());out.writeInt(effect.getDuration());out.writeInt(effect.getAmplifier());out.writeBoolean(effect.isAmbient());out.writeBoolean(effect.hasParticles());out.writeBoolean(effect.hasIcon());}out.flush();return b.toByteArray();}
    private static List<PotionEffect> decodeEffects(byte[] bytes)throws IOException{DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));int n=in.readInt();if(n<0||n>64)throw new IOException("Efeitos inválidos");List<PotionEffect> out=new ArrayList<>();for(int i=0;i<n;i++){PotionEffectType type=Registry.EFFECT.get(NamespacedKey.fromString(in.readUTF()));int duration=in.readInt(),amp=in.readInt();boolean ambient=in.readBoolean(),particles=in.readBoolean(),icon=in.readBoolean();if(type!=null&&duration>0)out.add(new PotionEffect(type,duration,amp,ambient,particles,icon));}return out;}

    private void finish(boolean won,String reason){if(state!=State.FIGHT&&state!=State.PREPARING&&state!=State.QUEUE)return;if(closing)return;closing=true;endDragonPursuit();if(intelligence!=null)intelligence.reset();cancelDragonResolveTask();state=State.CLEANUP;victory=won;clearBossBar();fleeProgress.clear();bridgeProgress.clear();if(raidWorld!=null){for(Entity e:raidWorld.getEntities())if(e instanceof EnderDragon||e instanceof EnderCrystal||e instanceof AreaEffectCloud)e.remove();}
        for(UUID id:new ArrayList<>(pendingSnapshots.keySet())){Player p=Bukkit.getPlayer(id);if(p!=null&&p.isOnline()&&!p.isDead())restore(p,won?"<green>Dragão derrotado! Você voltou ao local anterior com seus itens.":"<yellow>Raid encerrada. Você voltou ao local anterior com seus itens.");}
        broadcast(won?"<green>DRAGÃO DERROTADO! <gray>Os aventureiros venceram a raid "+(element==null?"":element.label)+".":"<red>Raid encerrada: "+reason+".");
        if(won)for(Player player:Bukkit.getOnlinePlayers())player.playSound(player.getLocation(),Sound.ENTITY_ENDER_DRAGON_DEATH,0.55f,1.0f);
        try(PreparedStatement p=db.prepareStatement("INSERT INTO history(raid_id,element,danger,result,participants,started_at,ended_at) VALUES(?,?,?,?,?,?,?)")){p.setString(1,raidId);p.setString(2,element.name());p.setString(3,danger.name());p.setString(4,won?"VITORIA":"DERROTA");p.setInt(5,participantCount());p.setLong(6,readLong("active_started_at",System.currentTimeMillis()));p.setLong(7,System.currentTimeMillis());p.executeUpdate();}catch(SQLException ignored){}
        cleanupWorld(won?"VITORIA":"DERROTA");
    }
    private void cleanupWorld(String result){
        cancelDragonResolveTask();clearBossBar();if(raidWorld==null){resetState();return;}World old=raidWorld;String oldId=raidId;UUID oldUid=worldUid;
        evacuateRaidWorld(old);retryRaidWorldCleanup(old,oldId,oldUid,0);
    }
    private void evacuateRaidWorld(World old){for(Player p:new ArrayList<>(old.getPlayers())){if(p.isDead())continue;Snapshot snap=pendingSnapshots.get(p.getUniqueId());if(snap!=null)restore(p,"<yellow>A raid terminou; estado recuperado.");else{Location fallback=safeSmpSpawn();if(fallback!=null&&!teleportOut(p,fallback))retryTeleportOut(p,fallback,10);}}}
    private void retryRaidWorldCleanup(World old,String oldId,UUID oldUid,int attempts){if(old.getPlayers().isEmpty()&&Bukkit.unloadWorld(old,false)){Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{safeDeleteRegistered(oldId,old.getName(),oldUid);Bukkit.getScheduler().runTask(plugin,this::resetState);});return;}evacuateRaidWorld(old);if(attempts%6==0)plugin.getLogger().warning("Aguardando retirada segura dos jogadores da instância "+old.getName()+"; tentativa "+(attempts+1)+".");Bukkit.getScheduler().runTaskLater(plugin,()->retryRaidWorldCleanup(old,oldId,oldUid,attempts+1),20L);}
    private void clearBossBar(){if(bossBar==null)return;bossBar.setVisible(false);for(Player player:Bukkit.getOnlinePlayers())bossBar.removePlayer(player);bossBar.removeAll();bossBar=null;}
    private void suppressVanillaDragonBar(){if(raidWorld==null)return;DragonBattle battle=raidWorld.getEnderDragonBattle();if(battle!=null)hideVanillaBar(battle.getBossBar());}
    /** Esconde a barra vanilla e tira as flags que escurecem o céu e criam névoa; sem isso o céu do End pisca roxo e escuro. */
    private void hideVanillaBar(BossBar bar){bar.setVisible(false);bar.removeFlag(BarFlag.DARKEN_SKY);bar.removeFlag(BarFlag.CREATE_FOG);bar.removeFlag(BarFlag.PLAY_BOSS_MUSIC);}
    private void resetState(){for(UUID id:new HashSet<>(elementPackPlayers.keySet()))removeElementPack(id);raidWorld=null;raidId=null;worldName=null;worldUid=null;dragonId=null;danger=null;element=null;queue.clear();fleeProgress.clear();bridgeProgress.clear();pursuitTarget=null;pursuitUntil=0;closing=false;state=State.IDLE;}
    private void cancelQueue(){if(state==State.QUEUE||state==State.PREPARING){queue.clear();cancelPreparedRaid("CANCELADA_PELA_STAFF");broadcast("<gray>Fila/preparação da raid cancelada pela staff.");}else msg(Bukkit.getConsoleSender(),"<yellow>Nenhuma fila aberta.");}

    private void writeWorldMarker(String id,World world)throws IOException{Path folder=world.getWorldFolder().toPath().toRealPath();Path marker=folder.resolve(".orbit-raid-instance");Files.writeString(marker,id+"\n"+world.getUID()+"\n",StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);}
    private boolean safeDeleteRegistered(String id,String name,UUID uid){
        if(id==null||name==null||uid==null||!name.matches("orbit_raid_[0-9a-f]{32}")||!name.equals("orbit_raid_"+id.replace("-", "")))return false;
        World loaded=Bukkit.getWorld(name);if(loaded!=null){plugin.getLogger().warning("Instância "+name+" mantida: ainda está carregada.");return false;}
        try{Path root=Bukkit.getWorldContainer().toPath().toRealPath();Path folder=root.resolve(name).normalize();if(!folder.getParent().equals(root)||Files.isSymbolicLink(folder)||!Files.isDirectory(folder))return false;Path marker=folder.resolve(".orbit-raid-instance");if(Files.isSymbolicLink(marker)||!Files.isRegularFile(marker))return false;List<String> lines=Files.readAllLines(marker);if(lines.size()<2||!lines.get(0).equals(id)||!lines.get(1).equals(uid.toString()))return false;
            try(PreparedStatement q=db.prepareStatement("SELECT 1 FROM raid_worlds WHERE raid_id=? AND world_name=? AND world_uuid=?")){q.setString(1,id);q.setString(2,name);q.setString(3,uid.toString());try(ResultSet rs=q.executeQuery()){if(!rs.next())return false;}}
            try(var walk=Files.walk(folder)){walk.sorted(Comparator.reverseOrder()).forEach(path->{try{if(!Files.isSymbolicLink(path))Files.deleteIfExists(path);}catch(IOException e){throw new UncheckedIOException(e);}});}
            try(PreparedStatement q=db.prepareStatement("UPDATE raid_worlds SET state='LIMPO' WHERE raid_id=? AND world_uuid=?")){q.setString(1,id);q.setString(2,uid.toString());q.executeUpdate();}
            return true;
        }catch(Exception e){plugin.getLogger().warning("A instância da raid não foi excluída; validação ou sistema de arquivos recusou: "+e.getMessage());return false;}
    }

    private void updateBossBar(){Entity e=dragonId==null?null:Bukkit.getEntity(dragonId);if(!(e instanceof EnderDragon dragon)||bossBar==null)return;double ratio=Math.max(0,Math.min(1,dragon.getHealth()/dragon.getMaxHealth()));int pct=(int)Math.ceil(ratio*100);String phase=ratio>0.70?"Despertar":ratio>0.35?"Fúria":"Desespero";bossBar.setTitle("☠ "+element.label.toUpperCase(Locale.ROOT)+" • "+danger.label.toUpperCase(Locale.ROOT)+" • "+phase+" • "+pct+"%");bossBar.setProgress(ratio);}
    private void useElementAbility(){if(plugin.getConfig().getLong("dragon-raids.abilities.cooldown-seconds",24)<=0)return;long now=System.currentTimeMillis(),next=readLong("next_ability_at",now+20_000L);if(now<next)return;List<Player> targets=raidWorld.getPlayers().stream().filter(this::isActiveParticipant).toList();if(targets.isEmpty())return;writeMeta("next_ability_at",Long.toString(now+Math.max(8,plugin.getConfig().getLong("dragon-raids.abilities.cooldown-seconds",24))*1000L));Player target=targets.get(random.nextInt(targets.size()));broadcastRaid("<yellow>O Dragão "+element.label+" prepara um ataque elemental contra <white>"+target.getName()+"<yellow>!");Bukkit.getScheduler().runTaskLater(plugin,()->{if(state!=State.FIGHT||!target.isOnline()||!isActiveParticipant(target))return;Location impact=target.getLocation().clone();showElementImpact(impact);switch(element){case FIRE->{target.setFireTicks(Math.max(target.getFireTicks(),80));target.damage(4);broadcastRaid("<red>Sopro Incandescente atingiu "+target.getName()+"!");}case TOXIC->{target.damage(2);target.addPotionEffect(new PotionEffect(PotionEffectType.POISON,120,1));broadcastRaid("<green>Nuvem Tóxica atingiu "+target.getName()+"!");}case ICE->{target.damage(2);target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,100,2));broadcastRaid("<aqua>Rajada Glacial atingiu "+target.getName()+"!");}case SHADOW->{target.damage(2);target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER,80,1));broadcastRaid("<dark_purple>Sopro do Abismo atingiu "+target.getName()+"!");}case STORM->{for(Player p:raidWorld.getPlayers())if(isActiveParticipant(p)&&p.getLocation().distanceSquared(impact)<64){p.damage(3);p.getWorld().strikeLightningEffect(p.getLocation());}broadcastRaid("<blue>Pulso Elétrico! Afaste-se de "+target.getName()+".");}}},40L);}
    private Color elementColor(){return switch(element==null?Element.SHADOW:element){case FIRE->Color.fromRGB(255,75,25);case TOXIC->Color.fromRGB(65,230,75);case ICE->Color.fromRGB(90,220,255);case SHADOW->Color.fromRGB(155,55,255);case STORM->Color.fromRGB(255,240,90);};}
    private void styleDragonClouds(){if(raidWorld==null||element==null)return;for(AreaEffectCloud cloud:raidWorld.getEntitiesByClass(AreaEffectCloud.class))styleDragonCloud(cloud);}
    private void styleDragonCloud(AreaEffectCloud cloud){Particle particle=switch(element==null?Element.SHADOW:element){case FIRE->Particle.FLAME;case TOXIC->Particle.DUST;case ICE->Particle.SNOWFLAKE;case SHADOW->Particle.SOUL;case STORM->Particle.ELECTRIC_SPARK;};cloud.setParticle(particle);if(particle==Particle.DUST)cloud.setParticle(Particle.DUST,new Particle.DustOptions(elementColor(),1.5f));cloud.setColor(elementColor());}
    private void showElementImpact(Location location){World world=location.getWorld();if(world==null||element==null)return;Particle particle=switch(element){case FIRE->Particle.FLAME;case TOXIC->Particle.DUST;case ICE->Particle.SNOWFLAKE;case SHADOW->Particle.SOUL;case STORM->Particle.ELECTRIC_SPARK;};if(particle==Particle.DUST)world.spawnParticle(Particle.DUST,location.clone().add(0,1,0),45,0.8,0.7,0.8,0,new Particle.DustOptions(elementColor(),1.7f));else world.spawnParticle(particle,location.clone().add(0,1,0),45,0.8,0.7,0.8,0.03);world.playSound(location,element==Element.TOXIC?Sound.BLOCK_BREWING_STAND_BREW:element==Element.ICE?Sound.BLOCK_GLASS_BREAK:element==Element.FIRE?Sound.ENTITY_BLAZE_SHOOT:element==Element.STORM?Sound.ENTITY_LIGHTNING_BOLT_THUNDER:Sound.ENTITY_ENDERMAN_TELEPORT,1.0f,0.8f);}
    private boolean isActiveParticipant(Player p){if(!inRaid(p))return false;try(PreparedStatement q=db.prepareStatement("SELECT status FROM participants WHERE raid_id=? AND uuid=?")){q.setString(1,raidId);q.setString(2,p.getUniqueId().toString());try(ResultSet r=q.executeQuery()){return r.next()&&r.getString(1).equals("ACTIVE");}}catch(SQLException e){return false;}}
    private int activeParticipants(){int n=0;for(Player p:raidWorld==null?List.<Player>of():raidWorld.getPlayers())if(isActiveParticipant(p))n++;return n;}
    private int participantCount(){try(PreparedStatement q=db.prepareStatement("SELECT count(*) FROM participants WHERE raid_id=?")){q.setString(1,raidId);try(ResultSet r=q.executeQuery()){return r.next()?r.getInt(1):0;}}catch(SQLException e){return 0;}}
    private Danger selectDanger(){if(plugin.getConfig().isString("dragon-raids.next.difficulty")){Danger d=Danger.parse(plugin.getConfig().getString("dragon-raids.next.difficulty"));if(d!=null)return d;}int[] weights=new int[Danger.values().length];String[] paths={"latent","threatening","lethal","apocalyptic","cosmic"};int total=0;for(int i=0;i<paths.length;i++){weights[i]=Math.max(0,plugin.getConfig().getInt("dragon-raids.difficulty.weights."+paths[i],new int[]{35,30,20,12,3}[i]));total+=weights[i];}if(total<=0)return Danger.LATENTE;int pick=random.nextInt(total);for(int i=0;i<weights.length;i++){pick-=weights[i];if(pick<0)return Danger.values()[i];}return Danger.LATENTE;}
    private Element selectElement(){String forced=plugin.getConfig().getString("dragon-raids.next.element","");Element e=Element.parse(forced);if(e!=null)return e;return Element.values()[random.nextInt(Element.values().length)];}
    private Location findSafeSpawn(World w,int x,int z){for(int radius=0;radius<=24;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;int xx=x+dx,zz=z+dz;int y=w.getHighestBlockYAt(xx,zz);if(y<=w.getMinHeight()||y+2>=w.getMaxHeight())continue;var base=w.getBlockAt(xx,y,zz);if(!base.getType().isAir()&&!base.isLiquid()&&w.getBlockAt(xx,y+1,zz).isPassable()&&w.getBlockAt(xx,y+2,zz).isPassable())return new Location(w,xx+.5,y+1,zz+.5);}return null;}
    private List<Location> findRandomRaidSpawns(int count){List<Location> result=new ArrayList<>();if(raidWorld==null)return result;double borderRadius=raidWorld.getWorldBorder().getSize()/2.0-8.0;int radius=(int)Math.max(4,Math.min(plugin.getConfig().getInt("dragon-raids.spawns.radius",38),borderRadius));int attempts=Math.max(128,count*32);for(int attempt=0;attempt<attempts&&result.size()<count;attempt++){double angle=random.nextDouble()*Math.PI*2;double distance=Math.sqrt(random.nextDouble())*radius;int x=(int)Math.round(Math.cos(angle)*distance),z=(int)Math.round(Math.sin(angle)*distance);Location candidate=findSafeRaidSpawnAt(x,z,borderRadius);if(candidate==null)continue;boolean separated=true;for(Location other:result)if(other.distanceSquared(candidate)<25){separated=false;break;}if(separated)result.add(candidate);}return result;}
    private Location findSafeRaidSpawnAt(int x,int z,double borderRadius){if(Math.hypot(x,z)>borderRadius)return null;int y=raidWorld.getHighestBlockYAt(x,z);if(y<=raidWorld.getMinHeight()||y+2>=raidWorld.getMaxHeight())return null;var floor=raidWorld.getBlockAt(x,y,z);if(floor.getType().isAir()||floor.isLiquid()||!raidWorld.getBlockAt(x,y+1,z).isPassable()||!raidWorld.getBlockAt(x,y+2,z).isPassable())return null;return new Location(raidWorld,x+.5,y+1,z+.5);}

    private void checkFleeingPlayers() {
        if (raidWorld == null) return;
        long now = System.currentTimeMillis();
        Entity entity = dragonId == null ? null : Bukkit.getEntity(dragonId);
        EnderDragon dragon = entity instanceof EnderDragon d && !d.isDead() ? d : null;
        double centerRadius = plugin.getConfig().getDouble("dragon-raids.escape.center-radius", 185);
        double dragonRadius = plugin.getConfig().getDouble("dragon-raids.escape.dragon-radius", 100);
        double allyRadius = plugin.getConfig().getDouble("dragon-raids.escape.ally-radius", 70);
        double lowHealth = plugin.getConfig().getDouble("dragon-raids.escape.low-health-ratio", 0.4);
        int limit = Math.max(5, plugin.getConfig().getInt("dragon-raids.escape.warning-seconds", 30));
        int returnSeconds = Math.max(1, plugin.getConfig().getInt("dragon-raids.escape.return-confirm-seconds", 5));
        List<Player> active = raidWorld.getPlayers().stream().filter(this::isActiveParticipant).toList();
        Location center = new Location(raidWorld, raidWorld.getWorldBorder().getCenter().getX(), 0, raidWorld.getWorldBorder().getCenter().getZ());
        double groupX = active.stream().mapToDouble(p -> p.getLocation().getX()).average().orElse(0);
        double groupZ = active.stream().mapToDouble(p -> p.getLocation().getZ()).average().orElse(0);
        double groupCenterDistance = Math.hypot(groupX - center.getX(), groupZ - center.getZ());
        double groupDragonDistance = dragon == null ? groupCenterDistance : Math.hypot(groupX - dragon.getLocation().getX(), groupZ - dragon.getLocation().getZ());
        boolean wholeGroupFled = active.size() > 1 && groupCenterDistance > centerRadius && groupDragonDistance > dragonRadius;
        List<Player> fleeing = new ArrayList<>();
        for (Player player : active) {
            UUID id = player.getUniqueId();
            FleeProgress progress = fleeProgress.computeIfAbsent(id, ignored -> new FleeProgress());
            Location at = player.getLocation();
            double centerDistance = Math.hypot(at.getX() - center.getX(), at.getZ() - center.getZ());
            double dragonDistance = dragon == null ? centerDistance : at.distance(dragon.getLocation());
            double nearestAlly = active.stream().filter(other -> !other.equals(player)).mapToDouble(other -> at.distance(other.getLocation())).min().orElse(Double.POSITIVE_INFINITY);
            boolean returning = centerDistance <= plugin.getConfig().getDouble("dragon-raids.escape.return-center-radius", 160)
                    || dragonDistance <= plugin.getConfig().getDouble("dragon-raids.escape.return-dragon-radius", 75)
                    || nearestAlly <= plugin.getConfig().getDouble("dragon-raids.escape.return-ally-radius", 50);
            if (returning) {
                progress.secondsBackInFight++;
                if (progress.secondsBackInFight >= returnSeconds) {
                    fleeProgress.remove(id); bridgeProgress.remove(id); player.resetTitle();
                    if (id.equals(pursuitTarget)) endDragonPursuit();
                }
                continue;
            }
            progress.secondsBackInFight = 0;
            boolean isFleeing = wholeGroupFled || centerDistance > centerRadius && dragonDistance > dragonRadius && nearestAlly > allyRadius;
            if (!isFleeing) continue;
            fleeing.add(player);
            boolean recovering = player.getMaxHealth() > 0 && player.getHealth() / player.getMaxHealth() <= lowHealth;
            if (!recovering) progress.secondsAway++;
            int remaining = Math.max(0, limit - progress.secondsAway);
            String subtitle = recovering ? ChatColor.YELLOW + "Vida baixa: contagem pausada." : ChatColor.WHITE + "Volte ao combate em " + remaining + "s.";
            player.sendTitle(ChatColor.RED + "" + ChatColor.BOLD + "VOLTE À BATALHA", subtitle, 0, 30, 5);
            if (!recovering && progress.secondsAway >= limit) {
                player.setHealth(0.0); fleeProgress.remove(id); bridgeProgress.remove(id);
            }
        }
        Player target = fleeing.stream().max(Comparator.comparingDouble(p -> dragon == null
                ? p.getLocation().distanceSquared(center) : p.getLocation().distanceSquared(dragon.getLocation()))).orElse(null);
        if (target != null) beginDragonPursuit(target);
        else if (pursuitTarget != null && now < pursuitUntil) {
            Player current = Bukkit.getPlayer(pursuitTarget);
            if (current != null && isActiveParticipant(current)) steerDragonTo(current); else endDragonPursuit();
        } else if (pursuitTarget != null) endDragonPursuit();
        bridgeProgress.entrySet().removeIf(entry -> now - entry.getValue().lastPlacedAt > 30_000L && !entry.getKey().equals(pursuitTarget));
        fleeProgress.keySet().removeIf(id -> active.stream().noneMatch(p -> p.getUniqueId().equals(id)));
    }

    private void trackOutwardBridge(Player player, Block block) {
        if (state != State.FIGHT || !plugin.getConfig().getBoolean("dragon-raids.bridge-chase.enabled", true)) return;
        long now = System.currentTimeMillis();
        BridgeProgress progress = bridgeProgress.computeIfAbsent(player.getUniqueId(), ignored -> new BridgeProgress());
        double cx = raidWorld.getWorldBorder().getCenter().getX(), cz = raidWorld.getWorldBorder().getCenter().getZ();
        double radius = Math.hypot(block.getX() + 0.5 - cx, block.getZ() + 0.5 - cz);
        double start = plugin.getConfig().getDouble("dragon-raids.bridge-chase.start-distance", 48);
        int timeout = Math.max(2, plugin.getConfig().getInt("dragon-raids.bridge-chase.chain-timeout-seconds", 8));
        boolean adjacent = Math.abs(block.getX()-progress.lastX)<=1 && Math.abs(block.getY()-progress.lastY)<=1 && Math.abs(block.getZ()-progress.lastZ)<=1;
        boolean continuing = progress.lastPlacedAt > 0 && now-progress.lastPlacedAt <= timeout*1000L && adjacent && radius > progress.lastRadius+0.15;
        progress.outwardBlocks = radius > start ? (continuing ? progress.outwardBlocks+1 : 1) : 0;
        progress.lastX=block.getX(); progress.lastY=block.getY(); progress.lastZ=block.getZ();
        progress.lastRadius=radius; progress.lastPlacedAt=now;
        int required=Math.max(2,plugin.getConfig().getInt("dragon-raids.bridge-chase.blocks-to-detect",4));
        if(progress.outwardBlocks<required || now<progress.chaseReadyAt)return;
        progress.outwardBlocks=0;
        progress.chaseReadyAt=now+Math.max(5,plugin.getConfig().getInt("dragon-raids.bridge-chase.cooldown-seconds",15))*1000L;
        beginDragonPursuit(player);
        player.sendTitle(ChatColor.GOLD+"PONTE DETECTADA",ChatColor.WHITE+"O dragão está vindo atrás de você!",5,50,10);
    }

    private void beginDragonPursuit(Player player) {
        int seconds=Math.max(5,plugin.getConfig().getInt("dragon-raids.bridge-chase.pursuit-seconds",30));
        boolean changed=!player.getUniqueId().equals(pursuitTarget);
        pursuitTarget=player.getUniqueId(); pursuitUntil=System.currentTimeMillis()+seconds*1000L;
        if(intelligence!=null)intelligence.forceTarget(player,seconds*1000L);
        steerDragonTo(player);
        if(changed){player.sendActionBar(plugin.mm("<gold>O dragão percebeu sua fuga!"));player.getWorld().playSound(player.getLocation(),Sound.ENTITY_ENDER_DRAGON_GROWL,2f,.8f);}
    }

    private void steerDragonTo(Player player) {
        Entity entity=dragonId==null?null:Bukkit.getEntity(dragonId);
        if(!(entity instanceof EnderDragon dragon)||dragon.isDead()||!player.isOnline()||!player.getWorld().equals(raidWorld))return;
        if(dragon.getTarget()==null||!dragon.getTarget().getUniqueId().equals(player.getUniqueId()))dragon.setTarget(player);
        if(dragon.getPhase()!=EnderDragon.Phase.CHARGE_PLAYER)dragon.setPhase(EnderDragon.Phase.CHARGE_PLAYER);
    }

    private void endDragonPursuit() {
        UUID old=pursuitTarget; pursuitTarget=null; pursuitUntil=0;
        if(intelligence!=null)intelligence.clearForcedTarget(old);
        Entity entity=dragonId==null?null:Bukkit.getEntity(dragonId);
        if(entity instanceof EnderDragon dragon&&!dragon.isDead()){
            if(dragon.getTarget()!=null&&dragon.getTarget().getUniqueId().equals(old))dragon.setTarget(null);
            if(dragon.getPhase()==EnderDragon.Phase.CHARGE_PLAYER)dragon.setPhase(EnderDragon.Phase.CIRCLING);
        }
    }
    private void status(CommandSender s){msg(s,"<light_purple>Estado: <white>"+state+"<gray> • Elemento: <white>"+(element==null?"—":element.label)+"<gray> • Perigo: <white>"+(danger==null?"—":danger.label)+"<gray> • Fila: <white>"+queue.size()+"<gray> • Participantes ativos: <white>"+(raidWorld==null?0:activeParticipants()));}
    private void next(CommandSender s){if(state==State.QUEUE)msg(s,"<yellow>Fila aberta: <white>"+Math.max(0,(queueEndsAt-System.currentTimeMillis())/1000)+"s<yellow>, "+queue.size()+" inscritos.");else if(state==State.FIGHT)msg(s,"<red>Raid em combate agora: <white>"+element.label+" / "+danger.label);
        else{long ms=Math.max(0,nextRaidAt-System.currentTimeMillis());msg(s,"<light_purple>Próxima raid em: <white>"+(ms/3_600_000)+"h "+((ms/60_000)%60)+"min.");}}
    private void showParticipants(CommandSender s){if(state==State.QUEUE){msg(s,"<yellow>Na fila: <white>"+queue.size()+"<yellow> jogadores. <gray>"+String.join(", ",queue.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).map(Player::getName).toList()));}else if(raidWorld!=null){List<String> names=raidWorld.getPlayers().stream().filter(this::isActiveParticipant).map(Player::getName).toList();msg(s,"<yellow>Participantes ativos: <white>"+names.size()+"<gray> — "+String.join(", ",names));}else msg(s,"<gray>Nenhuma fila ou raid ativa.");}
    private void setNextDanger(CommandSender s,String value){Danger d=Danger.parse(value);if(d==null){msg(s,"<red>Nível inválido. Use Latente, Ameaçador, Letal, Apocalíptico ou Cósmico.");return;}plugin.getConfig().set("dragon-raids.next.difficulty",d.name());plugin.saveConfig();msg(s,"<green>Perigo da próxima raid definido: "+d.label+".");}
    private void setNextElement(CommandSender s,String value){Element e=Element.parse(value);if(e==null){msg(s,"<red>Tipo inválido. Use Ígneo, Tóxico, Glacial, Sombrio ou Tempestuoso.");return;}plugin.getConfig().set("dragon-raids.next.element",e.name());plugin.saveConfig();msg(s,"<green>Dragão da próxima raid definido: "+e.label+".");}
    private void setInterval(CommandSender s,String value){try{long n=Long.parseLong(value);if(n<5||n>10080)throw new NumberFormatException();plugin.getConfig().set("dragon-raids.scheduling.interval-minutes",n);plugin.saveConfig();nextRaidAt=System.currentTimeMillis()+n*60_000L;writeMeta("next_raid_at",Long.toString(nextRaidAt));msg(s,"<green>Intervalo definido para "+n+" minutos.");}catch(NumberFormatException ex){msg(s,"<red>Use intervalo entre 5 e 10080 minutos.");}}
    private void setDuration(CommandSender s,String value){try{long n=Long.parseLong(value);if(n<1||n>180)throw new NumberFormatException();plugin.getConfig().set("dragon-raids.battle.maximum-duration-minutes",n);plugin.saveConfig();msg(s,"<green>Limite da próxima raid definido para "+n+" minutos.");}catch(NumberFormatException ex){msg(s,"<red>Use duração entre 1 e 180 minutos.");}}
    private void reset(CommandSender s){if(state!=State.IDLE){msg(s,"<red>Não posso resetar enquanto existir fila ou raid ativa.");return;}List<String[]> rows=new ArrayList<>();try(Statement q=db.createStatement();ResultSet r=q.executeQuery("SELECT raid_id,world_name,world_uuid FROM raid_worlds WHERE state='RECUPERACAO'")){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3)});}catch(SQLException ex){msg(s,"<red>Falha consultando instâncias antigas.");return;}List<String[]> deletable=new ArrayList<>();int kept=0;for(String[] row:rows){try{UUID uid=UUID.fromString(row[2]);World loaded=Bukkit.getWorld(row[1]);if(loaded!=null){if(!loaded.getUID().equals(uid)||!loaded.getPlayers().isEmpty()||!Bukkit.unloadWorld(loaded,false)){kept++;continue;}}deletable.add(row);}catch(Exception ex){kept++;}}if(deletable.isEmpty()){msg(s,"<green>Verificação concluída. "+kept+" instância(s) preservada(s); End normal e mundos sem registro não foram tocados.");return;}msg(s,"<yellow>Verificação segura iniciada para "+deletable.size()+" instância(s) registrada(s); mundos com jogadores foram preservados.");final int keptCount=kept;Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{int removed=0;for(String[] row:deletable)try{if(safeDeleteRegistered(row[0],row[1],UUID.fromString(row[2])))removed++;}catch(Exception ex){plugin.getLogger().warning("Instância de raid preservada: "+ex.getMessage());}final int done=removed,preserved=keptCount+deletable.size()-removed;Bukkit.getScheduler().runTask(plugin,()->msg(s,"<green>Reset concluído: "+done+" instância(s) temporária(s) removida(s); "+preserved+" preservada(s). End normal intacto."));});}

    private void openAdminMenu(Player p){OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available()||!api.has("orbit_raid_admin")){adminHelp(p);return;}api.open(p,"orbit_raid_admin");}
    private void openLoot(Player p){if(!plugin.isSmpWorld(p.getWorld().getName())){msg(p,"<red>O baú de espólios só abre no SMP.");return;}OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available()){msg(p,"<red>CustomMenus indisponível; baú não aberto.");return;}try{UUID id=p.getUniqueId();String menu="orbit_raid_loot_"+id.toString().replace("-","");String action="orbit.raid.loot."+id.toString().replace("-","");if(!api.has(menu))api.create(menu,"<gradient:#8b35ff:#cf79ff><bold>Espólios da Raid</bold></gradient>",6);for(int i=0;i<54;i++)api.remove(menu,i);Map<Integer,ItemStack> items=readLoot(id);for(var entry:items.entrySet()){int slot=entry.getKey();if(slot<0||slot>=54)continue;api.setStack(menu,slot,entry.getValue(),"",List.of("<gray>Clique para retirar com segurança."),true);api.action(menu,slot,"left","CUSTOM",action+"|"+slot);}api.registerAction(action,(who,v)->{if(!who.getUniqueId().equals(id))return true;int slot;try{slot=Integer.parseInt(v);}catch(NumberFormatException ex){return true;}claimLoot(who,slot);return true;});api.registerClickHandler(menu,(who,event)->{event.setCancelled(true);return true;});api.open(p,menu);}catch(Exception ex){plugin.getLogger().warning("Falha abrindo espólios: "+ex.getMessage());msg(p,"<red>Não foi possível abrir o baú de espólios.");}}
    private Map<Integer,ItemStack> readLoot(UUID id)throws SQLException{Map<Integer,ItemStack> items=new LinkedHashMap<>();try(PreparedStatement q=db.prepareStatement("SELECT slot,item FROM loot WHERE uuid=? ORDER BY slot")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){while(r.next())items.put(r.getInt(1),ItemStack.deserializeBytes(r.getBytes(2)));}}return items;}
    private void claimLoot(Player p,int slot){try{Map<Integer,ItemStack> items=readLoot(p.getUniqueId());ItemStack item=items.get(slot);if(item==null)return;ItemStack[] old=p.getInventory().getContents().clone();Map<Integer,ItemStack> preview=p.getInventory().addItem(item.clone());if(!preview.isEmpty()){p.getInventory().setContents(old);msg(p,"<red>Inventário cheio; libere espaço antes de retirar.");return;}p.getInventory().setContents(old);db.setAutoCommit(false);try(PreparedStatement d=db.prepareStatement("DELETE FROM loot WHERE uuid=? AND slot=?")){d.setString(1,p.getUniqueId().toString());d.setInt(2,slot);if(d.executeUpdate()!=1){db.rollback();return;}db.commit();}finally{db.setAutoCommit(true);}Map<Integer,ItemStack> overflow=p.getInventory().addItem(item.clone());if(!overflow.isEmpty()){plugin.getLogger().severe("Espaço de inventário mudou durante retirada de espólio; operação ficou sem duplicação.");msg(p,"<red>Não foi possível concluir retirada. Avise a staff.");return;}p.saveData();msg(p,"<green>Espólio retirado com segurança.");openLoot(p);}catch(Exception e){try{db.setAutoCommit(true);}catch(SQLException ignored){}plugin.getLogger().warning("Falha retirando espólio: "+e.getMessage());msg(p,"<red>Não foi possível retirar o item.");}}
    private void storeLoot(Player p,Collection<ItemStack> drops){try{int slot;try(PreparedStatement q=db.prepareStatement("SELECT COALESCE(MAX(slot),-1)+1 FROM loot WHERE uuid=?")){q.setString(1,p.getUniqueId().toString());try(ResultSet r=q.executeQuery()){slot=r.next()?r.getInt(1):0;}}try(PreparedStatement q=db.prepareStatement("INSERT INTO loot(uuid,slot,item) VALUES(?,?,?)")){for(ItemStack item:drops){if(item==null||item.getType().isAir())continue;q.setString(1,p.getUniqueId().toString());q.setInt(2,slot++);q.setBytes(3,item.serializeAsBytes());q.addBatch();}q.executeBatch();}}catch(SQLException e){plugin.getLogger().warning("Falha registrando espólio de raid: "+e.getMessage());}}

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void damage(EntityDamageByEntityEvent e){if(!(e.getDamager() instanceof EnderDragon dragon)||!dragon.getUniqueId().equals(dragonId)||!(e.getEntity() instanceof Player))return;double mult=Double.parseDouble(readText("active_damage_multiplier","1"));e.setDamage(e.getDamage()*Math.max(0.6,mult));if(e.getEntity() instanceof Player hit)Bukkit.getScheduler().runTask(plugin,()->capKnockback(hit));}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void dragonThreat(EntityDamageByEntityEvent e){if(state!=State.FIGHT||intelligence==null||!(e.getEntity() instanceof EnderDragon dragon)||!dragon.getUniqueId().equals(dragonId))return;Player attacker=e.getDamager() instanceof Player p?p:e.getDamager() instanceof Projectile projectile&&projectile.getShooter() instanceof Player p?p:null;if(attacker!=null&&isActiveParticipant(attacker))intelligence.recordDamage(attacker,e.getFinalDamage());}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void dragonCloud(EntitySpawnEvent e){if(state==State.FIGHT&&raidWorld!=null&&e.getEntity().getWorld().equals(raidWorld)&&e.getEntity() instanceof AreaEffectCloud cloud)styleDragonCloud(cloud);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void dragonDeath(EntityDeathEvent e){if(!(e.getEntity() instanceof EnderDragon d)||!d.getUniqueId().equals(dragonId))return;victory=true;e.getDrops().clear();e.setDroppedExp(0);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void raidMobDamage(EntityDamageByEntityEvent e){if(state!=State.FIGHT||raidWorld==null||!e.getEntity().getWorld().equals(raidWorld)||e.getEntity() instanceof Player||e.getEntity() instanceof EnderDragon)return;Player attacker=e.getDamager() instanceof Player p?p:e.getDamager() instanceof Projectile projectile&&projectile.getShooter() instanceof Player p?p:null;if(attacker!=null&&isActiveParticipant(attacker))recentRaidDamage.put(e.getEntity().getUniqueId(),new RaidHit(attacker.getUniqueId(),System.currentTimeMillis()));}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void mobLoot(EntityDeathEvent e){if(state!=State.FIGHT||raidWorld==null||!e.getEntity().getWorld().equals(raidWorld)||e.getEntity() instanceof EnderDragon)return;Player killer=e.getEntity().getKiller();RaidHit hit=recentRaidDamage.remove(e.getEntity().getUniqueId());if(killer==null&&hit!=null&&System.currentTimeMillis()-hit.at()<=90_000L)killer=Bukkit.getPlayer(hit.attacker());if(killer==null||!isActiveParticipant(killer))return;List<ItemStack> drops=e.getDrops().stream().map(ItemStack::clone).toList();e.getDrops().clear();e.setDroppedExp(0);storeLoot(killer,drops);}
    private void forfeitRaidInventory(Player p){Snapshot old=pendingSnapshots.get(p.getUniqueId());if(old==null)return;try{Snapshot forfeited=new Snapshot(encodeItems(new ItemStack[36]),encodeItems(new ItemStack[4]),encodeItems(new ItemStack[1]),old.world,old.x,old.y,old.z,old.yaw,old.pitch,old.health,old.food,old.saturation,old.level,old.exp,old.mode,old.fireTicks,old.allowFlight,old.flying,old.effects);pendingSnapshots.put(p.getUniqueId(),forfeited);saveEscrow(p.getUniqueId(),raidId,forfeited);}catch(Exception ex){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha persistindo perda dos itens da raid de "+p.getName(),ex);}}
    @EventHandler(priority=EventPriority.HIGHEST) public void death(PlayerDeathEvent e){Player p=e.getEntity();if(!inRaid(p)||!participant(p))return;e.getDrops().clear();e.setDroppedExp(0);e.setKeepInventory(true);e.setKeepLevel(true);forfeitRaidInventory(p);p.getInventory().clear();p.getInventory().setArmorContents(new ItemStack[4]);p.getInventory().setItemInOffHand(null);fleeProgress.remove(p.getUniqueId());try(PreparedStatement q=db.prepareStatement("UPDATE participants SET status='ELIMINATED' WHERE raid_id=? AND uuid=?")){q.setString(1,raidId);q.setString(2,p.getUniqueId().toString());q.executeUpdate();}catch(SQLException ignored){}broadcastRaid("<red>"+p.getName()+" foi eliminado e perdeu os itens levados à raid.");}
    @EventHandler(priority=EventPriority.HIGHEST) public void respawn(PlayerRespawnEvent e){Player p=e.getPlayer();if(!pendingSnapshots.containsKey(p.getUniqueId()))return;Snapshot snap=pendingSnapshots.get(p.getUniqueId());Location destination=snap==null?null:locationForSnapshot(snap);if(destination==null)return;Location expected=destination.clone();e.setRespawnLocation(expected);Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline()&&!p.isDead())restore(p,"<yellow>Você foi eliminado, voltou ao local anterior e perdeu os itens levados à raid.");});Bukkit.getScheduler().runTaskLater(plugin,()->{if(!p.isOnline()||p.isDead())return;Location current=p.getLocation();if(current.getWorld()==null||!current.getWorld().equals(expected.getWorld())||current.distanceSquared(expected)>4){p.teleport(expected);p.setVelocity(new org.bukkit.util.Vector(0,0,0));p.setFallDistance(0);}},3L);}
    @EventHandler(priority=EventPriority.HIGHEST) public void quit(PlayerQuitEvent e){Player p=e.getPlayer();if(bossBar!=null)bossBar.removePlayer(p);fleeProgress.remove(p.getUniqueId());if(!pendingSnapshots.containsKey(p.getUniqueId())){queue.remove(p.getUniqueId());removeElementPack(p);return;}try(PreparedStatement q=db.prepareStatement("UPDATE participants SET status='DISCONNECTED' WHERE raid_id=? AND uuid=? AND status='ACTIVE'")){q.setString(1,raidId==null?readPlayerRaid(p.getUniqueId()):raidId);q.setString(2,p.getUniqueId().toString());q.executeUpdate();}catch(SQLException ignored){}}
    @EventHandler(priority=EventPriority.HIGHEST) public void join(PlayerJoinEvent e){if(pendingSnapshots.containsKey(e.getPlayer().getUniqueId()))restore(e.getPlayer(),"<yellow>Estado da raid recuperado antes de voltar ao jogo.");}
    @EventHandler(priority=EventPriority.HIGHEST) public void teleport(PlayerTeleportEvent e){if(raidWorld==null||e.getTo()==null)return;if(e.getTo().getWorld().equals(raidWorld)){if(participant(e.getPlayer()))e.setCancelled(false);else e.setCancelled(true);return;}if(inRaid(e.getPlayer())&&state==State.FIGHT&&!plugin.isAdminModeActive(e.getPlayer())&&isActiveParticipant(e.getPlayer()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void portal(PlayerPortalEvent e){if(inRaid(e.getPlayer()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void command(PlayerCommandPreprocessEvent e){if(inRaid(e.getPlayer())&&!plugin.isAdminModeActive(e.getPlayer())&&!e.getMessage().toLowerCase(Locale.ROOT).startsWith("/raid ")&&!e.getMessage().equalsIgnoreCase("/raid")){e.setCancelled(true);msg(e.getPlayer(),"<red>Comandos ficam bloqueados durante a raid.");}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void damagePlayer(EntityDamageByEntityEvent e){if(e.getEntity() instanceof Player p&&inRaid(p)){if(e.getDamager() instanceof Player attacker&&inRaid(attacker))e.setCancelled(true);}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void inventoryClick(InventoryClickEvent e){if(e.getWhoClicked() instanceof Player p&&inRaid(p)&&!isActiveParticipant(p))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST) public void raidBuild(BlockBreakEvent e){if(raidWorld!=null&&e.getBlock().getWorld().equals(raidWorld)&&isActiveParticipant(e.getPlayer()))e.setCancelled(false);}
    @EventHandler(priority=EventPriority.HIGHEST) public void raidBuild(BlockPlaceEvent e){if(raidWorld!=null&&e.getBlock().getWorld().equals(raidWorld)&&isActiveParticipant(e.getPlayer())){e.setCancelled(false);trackOutwardBridge(e.getPlayer(),e.getBlockPlaced());}}

    private String readPlayerRaid(UUID id){try(PreparedStatement q=db.prepareStatement("SELECT raid_id FROM player_escrow WHERE uuid=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){return r.next()?r.getString(1):"";}}catch(SQLException e){return "";}}
    @Override public void close(){ticker.cancel();if(intelligence!=null)intelligence.close();cancelDragonResolveTask();if(arenaPasteTask!=null){arenaPasteTask.cancel();arenaPasteTask=null;}if(arenaPasteSession!=null){arenaPasteSession.close();arenaPasteSession=null;}clearBossBar();try{db.close();}catch(SQLException ignored){}}
}
