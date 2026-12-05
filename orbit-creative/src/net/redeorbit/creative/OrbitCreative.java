package net.redeorbit.creative;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.redeorbit.custommenus.api.CustomMenusAPI;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.io.IOException;
import java.nio.file.*;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class OrbitCreative extends JavaPlugin implements Listener, TabExecutor {
    private final MiniMessage mini=MiniMessage.miniMessage();
    private String worldName;
    private World world;
    private PlotStore store;
    private WorldEditGate worldEditGate;
    private CustomMenusAPI menus;
    private LuckPerms luckPerms;
    private final Map<UUID,Long> pendingMerge=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingMergeSelection=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingMergeSelectionExpiry=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingUnmerge=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingClear=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingAbandon=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingAbandonExpiry=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingAdminReset=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingAdminResetExpiry=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingResetClaims=new ConcurrentHashMap<>();
    private final Map<UUID,Long> pendingSelectedPlot=new ConcurrentHashMap<>();
    private final Map<UUID,Integer> priorGameMode=new ConcurrentHashMap<>();
    private final Map<UUID,Boolean> priorFlight=new ConcurrentHashMap<>();
    private NamespacedKey previousModeKey,previousFlightKey;

    @Override public void onEnable(){
        saveDefaultConfig();
        worldName=getConfig().getString("world.name","creative");
        previousModeKey=new NamespacedKey(this,"creative_previous_mode");
        previousFlightKey=new NamespacedKey(this,"creative_previous_flight");
        try { store=new PlotStore(getDataFolder().toPath().resolve(getConfig().getString("database.file","creative.db"))); }
        catch(Exception ex){getLogger().severe("Banco Creative não abriu: "+ex.getMessage());getServer().getPluginManager().disablePlugin(this);return;}
        ensureWorld();
        if(world==null){getLogger().severe("Mundo Creative não carregou; modo permanece indisponível.");}
        Bukkit.getPluginManager().registerEvents(this,this);
        if(world!=null)for(Chunk chunk:world.getLoadedChunks())registerSignsInChunk(chunk.getX(),chunk.getZ());
        Objects.requireNonNull(getCommand("creative")).setExecutor(this);Objects.requireNonNull(getCommand("creative")).setTabCompleter(this);
        Objects.requireNonNull(getCommand("plot")).setExecutor(this);Objects.requireNonNull(getCommand("plot")).setTabCompleter(this);
        try{if(Bukkit.getPluginManager().isPluginEnabled("LuckPerms"))luckPerms=LuckPermsProvider.get();}catch(IllegalStateException ignored){}
        setupMenus();
        worldEditGate=new WorldEditGate(this);worldEditGate.register();
        recoverRoads();
        Bukkit.getScheduler().runTaskTimerAsynchronously(this,this::backupDatabase,20L*60*60,20L*60*60*getConfig().getLong("database.backup-interval-minutes",60));
        getLogger().info("OrbitCreative ativo; mundo="+worldName+", terrenos="+safePlotCount()+", WorldEdit="+(worldEditGate!=null?"com filtro por terreno":"indisponível"));
    }

    @Override public void onDisable(){
        if(worldEditGate!=null)worldEditGate.unregister();
        if(store!=null)try{store.close();}catch(SQLException ex){getLogger().warning("Falha fechando banco: "+ex.getMessage());}
    }

    String worldName(){return worldName;}
    World creativeWorld(){return world;}

    private void ensureWorld(){
        world=Bukkit.getWorld(worldName);
        if(world==null){
            int surface=getConfig().getInt("world.surface-y",63),size=getConfig().getInt("plots.size",64),street=getConfig().getInt("plots.road-width",7);
            Material floor=material("world.floor-block","GRASS_BLOCK"),road=material("world.road-block","LIGHT_GRAY_CONCRETE"),line=material("world.road-line-block","YELLOW_CONCRETE");
            ChunkGenerator generator=new CreativeChunkGenerator(surface,size,street,floor,road,line,material("world.plot-border-block","OAK_SLAB"),getConfig().getInt("world.road-line-every",8));
            try{world=new WorldCreator(worldName).environment(World.Environment.NORMAL).generator(generator).generateStructures(false).createWorld();}
            catch(Throwable error){getLogger().severe("Falha criando mundo Creative: "+error.getMessage());return;}
        }else if(world.getEnvironment()!=World.Environment.NORMAL){getLogger().severe("Mundo configurado não é Overworld; preservado e modo desativado.");world=null;return;}
        if(world==null)return;
        world.setDifficulty(Difficulty.PEACEFUL);
        world.setGameRule(GameRule.DO_MOB_SPAWNING,false);
        world.setGameRule(GameRule.DO_FIRE_TICK,false);
        world.setGameRule(GameRule.KEEP_INVENTORY,true);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE,false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE,false);
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS,false);
        world.setTime(getConfig().getLong("world.fixed-time",6000));
        world.setStorm(false);world.setThundering(false);
        int spawnX=getConfig().getInt("plots.size",64)/2,spawnZ=spawnX;
        world.setSpawnLocation(spawnX,getConfig().getInt("world.surface-y",63)+1,spawnZ);
        world.getChunkAt(spawnX>>4,spawnZ>>4).load(true);
    }

    private Material material(String path,String fallback){Material m=Material.matchMaterial(getConfig().getString(path,fallback));return m!=null&&m.isBlock()?m:Material.matchMaterial(fallback);}

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(command.getName().equalsIgnoreCase("creative")&&label.equalsIgnoreCase("criativo")&&args.length==0&&sender instanceof Player player){Bukkit.dispatchCommand(player,"jogar creative");return true;}
        if(command.getName().equalsIgnoreCase("creative"))return creativeCommand(sender,args);
        if(!(sender instanceof Player p)){sender.sendMessage("Use este comando dentro do jogo.");return true;}
        if(args.length==0){openMain(p);return true;}
        String action=fold(args[0]);
        switch(action){
            case "help","ajuda" -> help(p);
            case "auto" -> autoClaim(p);
            case "claim","reivindicar","pegar" -> claimHere(p);
            case "list","listar","plots","terrenos" -> {if(args.length>1&&isAdmin(p))adminList(p);else openMyPlots(p);}
            case "home","casa" -> home(p,args.length>1?args[1]:null);
            case "visit","visitar" -> {if(args.length<2)message(p,"Use /plot visitar <jogador>.");else visitPlayer(p,args[1]);}
            case "tp" -> {if(args.length<2)message(p,"Use /plot tp <id>.");else visitId(p,args[1]);}
            case "info","informacao","informacoes" -> infoHere(p);
            case "merge","mesclar" -> mergeCommand(p,args);
            case "unmerge","separar" -> unmergeCommand(p,args);
            case "trust","confiar" -> trustCommand(p,args);
            case "untrust","removeracesso","desconfiar" -> untrustCommand(p,args);
            case "members","membros" -> membersCommand(p);
            case "rename","renomear" -> renameCommand(p,args);
            case "public","publico","aberto" -> accessCommand(p,true);
            case "private","privado" -> accessCommand(p,false);
            case "sethome","entrada" -> setEntry(p);
            case "clear","reset","limpar","resetar" -> clearCommand(p,args);
            case "abandon","abandonar","desistir" -> abandonCommand(p,args);
            case "settings","configuracoes","config" -> settingsMenu(p);
            case "confirm","confirmar" -> confirmAny(p);
            default -> help(p);
        }
        return true;
    }

    private boolean creativeCommand(CommandSender sender,String[] args){
        if(args.length==0||fold(args[0]).matches("help|ajuda")){if(sender instanceof Player p)help(p);else sender.sendMessage("/creative admin status|plots|inspect <id>|transfer <id> <jogador>|reset <id> confirmar");return true;}
        if(args.length>0&&(fold(args[0]).equals("resetclaims")||fold(args[0]).equals("zerarplots"))&&!(sender instanceof Player)){
            if(args.length<2||!fold(args[1]).equals("confirmar")){sender.sendMessage("Confirme no console com: creative zerarplots confirmar");return true;}
            resetAllClaimedPlots(sender);return true;
        }
        if(!(sender instanceof Player p)||!isAdmin(p)){sender.sendMessage("Sem permissão: orbitcreative.admin");return true;}
        String sub=fold(args[0]);
        if(sub.equals("resetclaims")||sub.equals("zerarplots")){
            UUID id=p.getUniqueId();Long expiry=pendingResetClaims.remove(id);
            if(args.length<2||!fold(args[1]).equals("confirmar")){pendingResetClaims.put(id,System.currentTimeMillis()+30000);message(p,"Isso apagará construções de todas as plots reivindicadas e liberará os terrenos. Confirme com /creative zerarplots confirmar em 30 segundos.");return true;}
            if(expiry==null||System.currentTimeMillis()>expiry){message(p,"Confirmação ausente ou expirada. Nenhum terreno foi alterado.");return true;}
            resetAllClaimedPlots(p);return true;
        }
        if(sub.equals("status")){message(p,"Mundo: "+(world==null?"indisponível":world.getName())+"; terrenos registrados: "+safePlotCount()+"; WorldEdit: "+(Bukkit.getPluginManager().isPluginEnabled("WorldEdit")?"instalado":"indisponível")+".");return true;}
        if(sub.equals("plots")||sub.equals("terrenos")){adminList(p);return true;}
        if(sub.equals("inspect")||sub.equals("inspecionar")){if(args.length<2){message(p,"Use /creative inspect <id>.");return true;}inspectAdmin(p,args[1]);return true;}
        if(sub.equals("transfer")||sub.equals("transferir")){if(args.length<3){message(p,"Use /creative transfer <id> <jogador>.");return true;}adminTransfer(p,args[1],args[2]);return true;}
        if(sub.equals("reset")||sub.equals("resetar")){if(args.length<2){message(p,"Use /creative reset <id> [confirmar].");return true;}if(args.length<3||!fold(args[2]).equals("confirmar")){long id=parseLong(args[1],-1);if(id<1||getPlot(id)==null){message(p,"Terreno não encontrado.");return true;}pendingAdminReset.put(p.getUniqueId(),id);pendingAdminResetExpiry.put(p.getUniqueId(),System.currentTimeMillis()+30000);message(p,"Isso apagará a construção do terreno. Repita /creative reset "+id+" confirmar em 30 segundos.");return true;}Long id=pendingAdminReset.remove(p.getUniqueId()),expiry=pendingAdminResetExpiry.remove(p.getUniqueId());if(id==null||expiry==null||System.currentTimeMillis()>expiry||id!=parseLong(args[1],-2)){message(p,"Confirmação ausente ou expirada.");return true;}PlotStore.Plot plot=getPlot(id);if(plot==null){message(p,"Terreno não encontrado.");return true;}startClear(p,group(plot));return true;}
        if(sub.equals("merge")||sub.equals("mesclagem")){if(args.length<3){message(p,"Use /creative merge inspect <id>.");return true;}inspectAdmin(p,args[2]);return true;}
        message(p,"Admin: /creative status|plots|inspect <id>|transfer <id> <jogador>|reset <id> confirmar.");return true;
    }

    private void help(Player p){message(p,"/plot abre menu • auto • reivindicar • casa [id] • visitar <jogador> • tp <id> • info • listar");message(p,"Para mesclar: /plot mesclar em um terreno e /plot mesclar aqui no outro; depois confirme.");message(p,"/plot separar confirmar • confiar <jogador> [builder|editor|manager] • removeracesso <jogador>");message(p,"/plot renomear <nome> • publico • privado • entrada • limpar confirmar • abandonar confirmar • /creative help");}
    private void message(CommandSender sender,String text){sender.sendMessage(Component.text("Orbit Creative » ",NamedTextColor.LIGHT_PURPLE).append(mini.deserialize("<white>"+escapeMini(text))));}
    private String escapeMini(String text){return text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
    private String fold(String s){return s.toLowerCase(Locale.ROOT).replace("ç","c").replace("ã","a").replace("õ","o").replace("á","a").replace("é","e").replace("í","i").replace("ó","o").replace("ú","u");}

    private boolean inCreative(Player p){return world!=null&&p.getWorld().getUID().equals(world.getUID());}
    private boolean isAdmin(Player p){return p.hasPermission("orbitcreative.admin");}
    boolean isCreativeAdmin(Player p){return isAdmin(p);}
    private long safePlotCount(){try{return store.count();}catch(Exception ex){return -1;}}

    private int claimLimit(Player p){
        int limit=getConfig().getInt("plots.max-claims.default",1);
        ConfigurationSection section=getConfig().getConfigurationSection("plots.max-claims");
        if(section!=null)for(String role:section.getKeys(false)){
            if(role.equalsIgnoreCase("default"))continue;
            boolean has=p.hasPermission("orbitcreative.claim.limit."+role)||p.hasPermission("orbitcreative.claim.extra."+role);
            if(!has&&luckPerms!=null)try{User user=luckPerms.getPlayerAdapter(Player.class).getUser(p);has=user.getInheritedGroups(user.getQueryOptions()).stream().map(Group::getName).anyMatch(role::equalsIgnoreCase);}catch(RuntimeException ignored){}
            if(has)limit=Math.max(limit,section.getInt(role,limit));
        }
        return Math.max(1,limit);
    }

    private boolean withinLimit(Player p){try{int count=store.countOwned(p.getUniqueId()),limit=claimLimit(p);if(count>=limit){message(p,"Seu limite é "+limit+" unidades de terreno. Você já possui "+count+".");return false;}return true;}catch(SQLException ex){message(p,"Não foi possível consultar seu limite. Tente novamente.");return false;}}

    private void claimHere(Player p){
        if(!inCreative(p)){message(p,"Use este comando dentro do mundo Creative.");return;}
        int size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7);
        if(!CreativeGeometry.insideCell(p.getLocation().getBlockX(),p.getLocation().getBlockZ(),size,pitch)){message(p,"Fique no centro de um terreno livre. Ruas não podem ser reivindicadas.");return;}
        CreativeGeometry.Cell cell=CreativeGeometry.cellFor(p.getLocation().getBlockX(),p.getLocation().getBlockZ(),pitch);
        claim(p,cell.x(),cell.z());
    }

    private void autoClaim(Player p){
        if(!inCreative(p)){message(p,"Use /plot auto dentro do mundo Creative.");return;}if(!withinLimit(p))return;
        try{
            CreativeGeometry.Cell free=nextFreeCell();if(free==null){message(p,"Não encontrei terreno livre agora. Tente novamente.");return;}
            PlotStore.Plot plot=store.claim(free.x(),free.z(),p.getUniqueId(),"");saveDefaultEntry(plot);updatePlotSign(plot);
            store.audit(p.getUniqueId(),"claim-auto",Long.toString(plot.id()));message(p,"Terreno #"+plot.id()+" reivindicado.");teleportHome(p,plot);
        }catch(SQLException ex){getLogger().warning("Falha em auto claim: "+ex.getMessage());message(p,"Não consegui registrar o terreno. Nada foi reivindicado.");}
    }

    private CreativeGeometry.Cell nextFreeCell() throws SQLException {
        for(int ring=0;ring<100000;ring++){
            if(ring==0&&freeCell(0,0))return new CreativeGeometry.Cell(0,0);
            for(int x=-ring;x<=ring;x++){
                if(freeCell(x,-ring))return new CreativeGeometry.Cell(x,-ring);
                if(ring>0&&freeCell(x,ring))return new CreativeGeometry.Cell(x,ring);
            }
            for(int z=-ring+1;z<ring;z++){
                if(freeCell(-ring,z))return new CreativeGeometry.Cell(-ring,z);
                if(freeCell(ring,z))return new CreativeGeometry.Cell(ring,z);
            }
        }
        return null;
    }

    private boolean freeCell(int gx,int gz) throws SQLException {PlotStore.Plot plot=store.at(gx,gz);return plot==null||plot.owner()==null;}

    private void claim(Player p,int gx,int gz){
        if(!inCreative(p)){message(p,"Use este comando dentro do mundo Creative.");return;}if(!withinLimit(p))return;
        try{
            PlotStore.Plot existing=store.at(gx,gz);if(existing!=null&&existing.owner()!=null){message(p,"Esse terreno já tem proprietário.");return;}
            PlotStore.Plot plot=store.claim(gx,gz,p.getUniqueId(),"");saveDefaultEntry(plot);updatePlotSign(plot);store.audit(p.getUniqueId(),"claim",Long.toString(plot.id()));message(p,"Terreno #"+plot.id()+" reivindicado.");teleportHome(p,plot);
        }catch(SQLException ex){message(p,"Não consegui registrar o terreno. Tente novamente.");getLogger().warning("Falha em claim: "+ex.getMessage());}
    }

    private void home(Player p,String rawId){
        try{
            PlotStore.Plot plot=rawId==null?currentPlot(p):getPlot(parseLong(rawId,-1));
            if(plot==null){List<PlotStore.Plot> own=store.owned(p.getUniqueId());plot=own.isEmpty()?null:own.getFirst();}
            if(plot==null){message(p,"Você ainda não tem terreno. Use /plot auto.");return;}
            if(!canVisit(p,plot)){message(p,"Você não tem acesso a esse terreno.");return;}teleportHome(p,plot);
        }catch(SQLException ex){message(p,"Não consegui localizar seus terrenos.");}
    }

    private void visitPlayer(Player p,String rawName){
        OfflinePlayer target=Bukkit.getOfflinePlayer(rawName);
        if(target.getUniqueId()==null||(!target.hasPlayedBefore()&&target.getName()==null)){message(p,"Jogador não encontrado.");return;}
        try{List<PlotStore.Plot> own=store.owned(target.getUniqueId());if(own.isEmpty()){message(p,"Esse jogador não tem terreno.");return;}visitId(p,Long.toString(own.getFirst().id()));}catch(SQLException ex){message(p,"Não consegui localizar o terreno.");}
    }

    private void visitId(Player p,String rawId){
        long id=parseLong(rawId,-1);if(id<1){message(p,"ID de terreno inválido.");return;}
        try{PlotStore.Plot plot=store.byId(id);if(plot==null||plot.owner()==null){message(p,"Terreno não encontrado.");return;}if(!canVisit(p,plot)){message(p,"Esse terreno é privado ou você não tem convite.");return;}teleportHome(p,plot);}catch(SQLException ex){message(p,"Falha consultando o terreno.");}
    }

    private boolean canVisit(Player p,PlotStore.Plot plot){
        if(isAdmin(p)||Objects.equals(plot.owner(),p.getUniqueId())||plot.isPublic())return true;
        try{return store.memberRole(plot.id(),p.getUniqueId())!=null;}catch(SQLException ex){return false;}
    }

    private void teleportHome(Player p,PlotStore.Plot plot){
        if(world==null){message(p,"Mundo Creative indisponível.");return;}
        List<PlotStore.Plot> cells=group(plot);CreativeGeometry.Bounds b=bounds(cells);
        double x=plot.entryX(),y=plot.entryY(),z=plot.entryZ();float yaw=plot.yaw(),pitch=plot.pitch();
        if(x==0&&z==0){x=(b.minX()+b.maxX()+1)/2.0;z=(b.minZ()+b.maxZ()+1)/2.0;y=world.getHighestBlockYAt((int)Math.floor(x),(int)Math.floor(z))+1;}
        Location loc=new Location(world,x,y,z,yaw,pitch);
        int cx=loc.getBlockX()>>4,cz=loc.getBlockZ()>>4;world.getChunkAt(cx,cz).load(true);
        p.teleportAsync(loc).thenAccept(ok->{if(ok)message(p,"Você chegou ao terreno #"+plot.id()+".");});
    }

    private void saveDefaultEntry(PlotStore.Plot plot) throws SQLException {
        int size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7),surface=getConfig().getInt("world.surface-y",63);
        double x=(double)plot.gx()*pitch+size/2.0+0.5,z=(double)plot.gz()*pitch+size/2.0+0.5;
        store.setEntry(List.of(plot),x,surface+1,z,0,0);
    }

    private PlotStore.Plot currentPlot(Player p){
        if(!inCreative(p))return null;
        try{return plotAt(p.getLocation().getBlockX(),p.getLocation().getBlockZ());}catch(SQLException ex){return null;}
    }

    private PlotStore.Plot plotAt(int x,int z) throws SQLException {
        int size=getConfig().getInt("plots.size",64),street=getConfig().getInt("plots.road-width",7),pitch=size+street;
        int gx=Math.floorDiv(x,pitch),gz=Math.floorDiv(z,pitch);
        boolean roadX=Math.floorMod(x,pitch)>=size,roadZ=Math.floorMod(z,pitch)>=size;
        int[] xs=roadX?new int[]{gx,gx-1}:new int[]{gx};int[] zs=roadZ?new int[]{gz,gz-1}:new int[]{gz};
        for(int px:xs)for(int pz:zs){PlotStore.Plot cell=store.at(px,pz);if(cell==null||cell.owner()==null)continue;
            if(cell.mergeId()!=null){List<PlotStore.Plot> cells=store.merged(cell.mergeId());if(bounds(cells).contains(x,z))return cell;}
            else if(!roadX&&!roadZ)return cell;
        }
        return null;
    }

    boolean canBuildAt(Player p,int x,int y,int z,boolean forWorldEdit){
        if(!inCreative(p)||y<world.getMinHeight()||y>=world.getMaxHeight())return false;
        if(isAdmin(p))return true;
        if(isReservedMarker(x,y,z))return false;
        try{
            PlotStore.Plot plot=plotAt(x,z);if(plot==null)return false;
            List<PlotStore.Plot> cells=group(plot);if(Objects.equals(plot.owner(),p.getUniqueId()))return true;
            String needed=forWorldEdit?"editor":"builder";
            for(PlotStore.Plot cell:cells){String role=store.memberRole(cell.id(),p.getUniqueId());if(!roleAtLeast(role,needed))return false;}
            return true;
        }catch(SQLException ex){return false;}
    }

    private boolean isReservedMarker(int x,int y,int z){
        int surface=getConfig().getInt("world.surface-y",63),size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7);
        boolean signSpot=Math.floorMod(x,pitch)==pitch-1&&Math.floorMod(z,pitch)>=1&&Math.floorMod(z,pitch)<size-1;
        if((y==surface||y==surface+1)&&signSpot)return true;
        if(y==surface||y==surface+1){
            int rx=Math.floorMod(x,pitch),rz=Math.floorMod(z,pitch);if(rx>=size||rz>=size)return false;
            boolean edgeX=rx==0||rx==size-1,edgeZ=rz==0||rz==size-1;if(!edgeX&&!edgeZ)return false;
            try{
                PlotStore.Plot plot=store.at(Math.floorDiv(x,pitch),Math.floorDiv(z,pitch));
                if(plot!=null&&plot.mergeId()!=null){CreativeGeometry.Bounds b=bounds(store.merged(plot.mergeId()));
                    if(rx==0&&x>b.minX()||rx==size-1&&x<b.maxX()||rz==0&&z>b.minZ()||rz==size-1&&z<b.maxZ())return false;
                }
            }catch(SQLException ignored){}
            return rx==0||rx==size-1||rz==0||rz==size-1;
        }
        return false;
    }

    @EventHandler public void creativeChunkLoad(ChunkLoadEvent event){
        if(world==null||!event.getWorld().getUID().equals(world.getUID()))return;
        int chunkX=event.getChunk().getX(),chunkZ=event.getChunk().getZ();
        Bukkit.getScheduler().runTask(this,()->registerSignsInChunk(chunkX,chunkZ));
    }

    private void registerSignsInChunk(int chunkX,int chunkZ){
        int pitch=getConfig().getInt("plots.size",64)+getConfig().getInt("plots.road-width",7);
        int minX=chunkX<<4,maxX=minX+15,minZ=chunkZ<<4,maxZ=minZ+15;
        try{
            refreshChunkDecoration(chunkX,chunkZ,pitch);
            for(int gx=Math.floorDiv(minX+1,pitch)-1;gx<=Math.floorDiv(maxX+1,pitch)+1;gx++)
                for(int gz=Math.floorDiv(minZ+2,pitch)-1;gz<=Math.floorDiv(maxZ+2,pitch)+1;gz++){
                    int signX=gx*pitch-1,signZ=gz*pitch+2;
                    if((signX>>4)!=chunkX||(signZ>>4)!=chunkZ)continue;
                    updatePlotSign(store.ensureCell(gx,gz));
                }
        }catch(SQLException ex){getLogger().warning("Falha registrando placas de terrenos: "+ex.getMessage());}
    }

    private void refreshChunkDecoration(int chunkX,int chunkZ,int pitch){
        int size=getConfig().getInt("plots.size",64),surface=getConfig().getInt("world.surface-y",63);
        Material border=material("world.plot-border-block","OAK_SLAB"),floor=material("world.floor-block","GRASS_BLOCK");
        for(int x=chunkX<<4;x<(chunkX<<4)+16;x++)for(int z=chunkZ<<4;z<(chunkZ<<4)+16;z++){
            int rx=Math.floorMod(x,pitch),rz=Math.floorMod(z,pitch);
            if(rx<size&&rz<size&&(rx==0||rx==size-1||rz==0||rz==size-1)){
                Block edge=world.getBlockAt(x,surface,z),raised=world.getBlockAt(x,surface+1,z);
                if(edge.getType()==Material.OAK_PLANKS||edge.getType()==Material.OAK_SLAB)edge.setType(floor,false);
                if(raised.isEmpty()||raised.getType()==Material.OAK_PLANKS||raised.getType()==Material.OAK_SLAB)raised.setType(border,false);
            }
            if(Math.floorMod(x-1,pitch)==0&&Math.floorMod(z-1,pitch)==0){
                Block old=world.getBlockAt(x,surface+1,z);
                if(old.getState() instanceof org.bukkit.block.Sign sign&&sign.getLine(0).startsWith(ChatColor.DARK_PURPLE+"Terreno #"))old.setType(Material.AIR,false);
            }
        }
    }

    private void updatePlotSign(PlotStore.Plot plot){
        if(world==null||plot==null)return;
        int pitch=getConfig().getInt("plots.size",64)+getConfig().getInt("plots.road-width",7),surface=getConfig().getInt("world.surface-y",63);
        int x=plot.gx()*pitch-1,z=plot.gz()*pitch+2,y=surface+1;
        if(plot.mergeId()!=null)try{if(store.merged(plot.mergeId()).stream().anyMatch(cell->cell.gx()==plot.gx()-1&&cell.gz()==plot.gz())){Block internal=world.getBlockAt(x,y,z);if(internal.getState() instanceof org.bukkit.block.Sign sign&&sign.getLine(0).startsWith(ChatColor.DARK_PURPLE+"Terreno #")){internal.setType(Material.AIR,false);world.getBlockAt(x,surface,z).setType(roadMaterialAt(x,z),false);}return;}}catch(SQLException ignored){}
        Block oldGround=world.getBlockAt(x,surface,z);
        if(oldGround.getState() instanceof org.bukkit.block.Sign oldSign&&oldSign.getLine(0).startsWith(ChatColor.DARK_PURPLE+"Terreno #"))oldGround.setType(roadMaterialAt(x,z),false);
        else if(oldGround.isEmpty()||oldGround.getType()==Material.DIRT||oldGround.getType()==Material.GRASS_BLOCK)oldGround.setType(roadMaterialAt(x,z),false);
        Block block=world.getBlockAt(x,y,z);Material signType=material("world.plot-sign-block","OAK_WALL_SIGN");
        if(block.getType()!=signType){Material road=material("world.road-block","STONE_BRICKS"),line=material("world.road-line-block","YELLOW_CONCRETE");if(!block.isEmpty()&&block.getType()!=road&&block.getType()!=line)return;block.setType(signType,false);}
        org.bukkit.block.BlockState state=block.getState();if(!(state instanceof org.bukkit.block.Sign))return;
        org.bukkit.block.data.BlockData data=block.getBlockData();if(data instanceof org.bukkit.block.data.Directional directional){directional.setFacing(BlockFace.WEST);block.setBlockData(directional,false);state=block.getState();if(!(state instanceof org.bukkit.block.Sign))return;}
        org.bukkit.block.Sign sign=(org.bukkit.block.Sign)state;
        sign.setLine(0,ChatColor.DARK_PURPLE+"Terreno #"+plot.id());
        if(plot.owner()==null){sign.setLine(1,ChatColor.GREEN+"Livre");sign.setLine(2,ChatColor.YELLOW+"Pronto para");sign.setLine(3,ChatColor.YELLOW+"reivindicar");}
        else{String owner=Objects.toString(Bukkit.getOfflinePlayer(plot.owner()).getName(),"Proprietário");sign.setLine(1,ChatColor.WHITE+owner);sign.setLine(2,ChatColor.GRAY+"Propriedade");sign.setLine(3,ChatColor.LIGHT_PURPLE+"Orbit Creative");}
        sign.update(true,false);
    }

    private Material roadMaterialAt(int x,int z){
        int size=getConfig().getInt("plots.size",64),roadWidth=getConfig().getInt("plots.road-width",7),pitch=size+roadWidth,middle=size+roadWidth/2,every=Math.max(2,getConfig().getInt("world.road-line-every",8));
        Material road=material("world.road-block","STONE_BRICKS"),line=material("world.road-line-block","YELLOW_CONCRETE");
        int rx=Math.floorMod(x,pitch),rz=Math.floorMod(z,pitch);
        if(rx>=size&&rz<size&&rx==middle&&Math.floorMod(z,every)<Math.max(1,every/2))return line;
        if(rz>=size&&rx<size&&rz==middle&&Math.floorMod(x,every)<Math.max(1,every/2))return line;
        return road;
    }

    private boolean roleAtLeast(String role,String needed){
        if(role==null)return false;List<String> order=List.of("visitor","builder","editor","manager");return order.indexOf(role.toLowerCase(Locale.ROOT))>=order.indexOf(needed);
    }

    private boolean sameProperty(Location first,Location second){
        if(first.getWorld()==null||second.getWorld()==null||!first.getWorld().getUID().equals(second.getWorld().getUID()))return false;
        try{PlotStore.Plot a=plotAt(first.getBlockX(),first.getBlockZ()),b=plotAt(second.getBlockX(),second.getBlockZ());if(a==null||b==null)return false;return Objects.equals(propertyKey(a),propertyKey(b));}catch(SQLException ex){return false;}
    }
    private String propertyKey(PlotStore.Plot p){return p.mergeId()==null?"cell:"+p.id():"merge:"+p.mergeId();}

    private List<PlotStore.Plot> group(PlotStore.Plot plot){
        try{return plot.mergeId()==null?List.of(plot):store.merged(plot.mergeId());}catch(SQLException ex){return List.of(plot);}
    }
    private CreativeGeometry.Bounds bounds(List<PlotStore.Plot> cells){
        int size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7);
        return CreativeGeometry.plotBounds(cells.stream().map(p->new CreativeGeometry.Cell(p.gx(),p.gz())).toList(),size,pitch);
    }
    private PlotStore.Plot getPlot(long id){try{return store.byId(id);}catch(SQLException ex){return null;}}

    private void infoHere(Player p){
        if(!inCreative(p)){message(p,"Use /plot info no mundo Creative.");return;}PlotStore.Plot plot=currentPlot(p);if(plot==null){message(p,"Este espaço é rua ou terreno livre.");return;}
        List<PlotStore.Plot> cells=group(plot);String ownerName=plot.owner()==null?"Livre":Bukkit.getOfflinePlayer(plot.owner()).getName();
        message(p,"Terreno #"+plot.id()+" • "+(plot.name().isBlank()?"Sem nome":plot.name())+" • dono: "+Objects.toString(ownerName,"desconhecido")+" • unidades: "+cells.size()+" • "+(plot.isPublic()?"público":"privado"));
    }

    private void mergeCommand(Player p,String[] args){
        if(args.length==2&&fold(args[1]).equals("confirmar")){confirmMerge(p);return;}
        if(!inCreative(p)){message(p,"Mesclagem só funciona no mundo Creative.");return;}
        if(args.length<2||args.length==2&&fold(args[1]).equals("aqui")){selectPlotForMerge(p);return;}
        if(args.length==2&&fold(args[1]).equals("cancelar")){pendingMergeSelection.remove(p.getUniqueId());pendingMergeSelectionExpiry.remove(p.getUniqueId());message(p,"Seleção de mesclagem cancelada.");return;}
        beginMerge(p,String.join(" ",Arrays.copyOfRange(args,1,args.length)));
    }

    private void selectPlotForMerge(Player p){
        if(!inCreative(p)){message(p,"Mesclagem só funciona no mundo Creative.");return;}
        PlotStore.Plot plot=currentPlot(p);if(plot==null||!Objects.equals(plot.owner(),p.getUniqueId())){message(p,"Fique em um terreno seu para selecionar a mesclagem.");return;}
        UUID id=p.getUniqueId();long now=System.currentTimeMillis();Long first=pendingMergeSelection.get(id),expires=pendingMergeSelectionExpiry.get(id);
        if(first==null||expires==null||now>expires){pendingMergeSelection.put(id,plot.id());pendingMergeSelectionExpiry.put(id,now+300000);message(p,"Primeiro terreno selecionado. Vá para outro terreno seu e use /plot mesclar aqui em até 5 minutos. /plot mesclar cancelar cancela.");return;}
        if(first==plot.id()){message(p,"Este é o primeiro terreno. Vá para outro terreno seu.");return;}
        pendingMergeSelection.remove(id);pendingMergeSelectionExpiry.remove(id);beginMerge(p,first+","+plot.id());
    }

    private void beginMerge(Player p,String list){
        try{
            String[] raw=list.replace(';',',').replace(' ',',').split(",");LinkedHashMap<Long,PlotStore.Plot> selected=new LinkedHashMap<>();
            for(String token:raw){if(token.isBlank())continue;long id=parseLong(token.trim(),-1);PlotStore.Plot cell=id<1?null:store.byId(id);if(cell==null||!Objects.equals(cell.owner(),p.getUniqueId())){message(p,"Terreno #"+token.trim()+" não é seu ou não existe.");return;}selected.put(cell.id(),cell);}
            if(selected.size()<2||selected.size()>9){message(p,"Escolha de 2 a 9 unidades. Exemplo: /plot mesclar 12,13,14,15.");return;}
            for(PlotStore.Plot cell:new ArrayList<>(selected.values()))if(cell.mergeId()!=null)for(PlotStore.Plot existing:store.merged(cell.mergeId()))selected.put(existing.id(),existing);
            List<PlotStore.Plot> cells=new ArrayList<>(selected.values());Set<CreativeGeometry.Cell> coords=new HashSet<>();for(PlotStore.Plot c:cells)coords.add(new CreativeGeometry.Cell(c.gx(),c.gz()));
            if(!CreativeGeometry.rectangular(coords)){message(p,"Mesclagem precisa formar um retângulo completo, sem lacunas ou diagonais.");return;}
            String formation=CreativeGeometry.formation(coords);if(!getConfig().getStringList("merge.allowed-formations").contains(formation)){message(p,"Forma "+formation+" não está liberada na configuração.");return;}
            if(!store.membersEqual(cells)){message(p,"Os terrenos têm colaboradores diferentes. Iguale a lista de acessos antes de mesclar; nenhum acesso será ampliado automaticamente.");return;}
            String ids=cells.stream().map(c->Long.toString(c.id())).reduce((a,b)->a+","+b).orElse("");
            pendingSelectedPlot.put(p.getUniqueId(),System.currentTimeMillis()+getConfig().getLong("merge.confirmation-seconds",30)*1000L);
            // Store the confirmed cell IDs in the selected-plot map; confirmation revalidates all cells.
            pendingMerge.put(p.getUniqueId(),System.currentTimeMillis()+getConfig().getLong("merge.confirmation-seconds",30)*1000L);
            selectedCells.put(p.getUniqueId(),ids);
            message(p,"Prévia: "+cells.size()+" unidades, formato "+formation+". Ruas internas entram na área; ruas externas ficam protegidas.");
            message(p,"Limite continua contando "+cells.size()+" terrenos. Confirme com /plot mesclar confirmar em até 30 segundos.");
        }catch(SQLException ex){message(p,"Não consegui validar a mesclagem.");getLogger().warning("merge validate: "+ex.getMessage());}
    }

    private final Map<UUID,String> selectedCells=new ConcurrentHashMap<>();
    private void confirmMerge(Player p){
        Long expires=pendingMerge.remove(p.getUniqueId());String ids=selectedCells.remove(p.getUniqueId());pendingSelectedPlot.remove(p.getUniqueId());
        if(expires==null||ids==null||System.currentTimeMillis()>expires){message(p,"Prévia ausente ou expirada.");return;}
        try{
            List<PlotStore.Plot> cells=new ArrayList<>();for(String token:ids.split(",")){PlotStore.Plot cell=store.byId(parseLong(token,-1));if(cell==null||!Objects.equals(cell.owner(),p.getUniqueId())){message(p,"Mesclagem cancelada: propriedade mudou.");return;}cells.add(cell);}
            if(!store.membersEqual(cells)){message(p,"Colaboradores mudaram; mesclagem cancelada.");return;}
            String mergeId=UUID.randomUUID().toString();String form=CreativeGeometry.formation(cells.stream().map(c->new CreativeGeometry.Cell(c.gx(),c.gz())).toList());
            store.merge(cells,mergeId,form);store.audit(p.getUniqueId(),"merge",mergeId);
            removeInternalPlotSigns(cells);flattenInternalRoads(cells);message(p,"Terrenos mesclados com segurança. Ruas e bordas internas removidas; IDs originais e contagem preservados.");
        }catch(Exception ex){message(p,"Falha na mesclagem. Verifique o console; dados não foram removidos.");getLogger().warning("merge failed: "+ex.getMessage());}
    }

    private void flattenInternalRoads(List<PlotStore.Plot> cells){
        if(world==null)return;CreativeGeometry.Bounds b=bounds(cells);int pitch=getConfig().getInt("plots.size",64)+getConfig().getInt("plots.road-width",7),size=getConfig().getInt("plots.size",64),surface=getConfig().getInt("world.surface-y",63);Material grass=material("world.floor-block","GRASS_BLOCK"),border=material("world.plot-border-block","OAK_SLAB"),road=material("world.road-block","STONE_BRICKS"),line=material("world.road-line-block","YELLOW_CONCRETE");Set<CreativeGeometry.Cell> included=new HashSet<>();for(PlotStore.Plot cell:cells)included.add(new CreativeGeometry.Cell(cell.gx(),cell.gz()));
        new BukkitRunnable(){int x=b.minX(),z=b.minZ();public void run(){int work=0;while(work<1200&&x<=b.maxX()){
            int rx=Math.floorMod(x,pitch),rz=Math.floorMod(z,pitch),gx=Math.floorDiv(x,pitch),gz=Math.floorDiv(z,pitch);Block block=world.getBlockAt(x,surface,z);Material type=block.getType();
            boolean horizontalStreet=rx>=size&&rz<size&&included.contains(new CreativeGeometry.Cell(gx,gz))&&included.contains(new CreativeGeometry.Cell(gx+1,gz));
            boolean verticalStreet=rz>=size&&rx<size&&included.contains(new CreativeGeometry.Cell(gx,gz))&&included.contains(new CreativeGeometry.Cell(gx,gz+1));
            boolean crossing=rx>=size&&rz>=size&&included.contains(new CreativeGeometry.Cell(gx,gz))&&included.contains(new CreativeGeometry.Cell(gx+1,gz))&&included.contains(new CreativeGeometry.Cell(gx,gz+1))&&included.contains(new CreativeGeometry.Cell(gx+1,gz+1));
            boolean internal=horizontalStreet||verticalStreet||crossing;
            if(internal&&(type==road||type==line||type==Material.DIRT_PATH||type==Material.DIRT||type==Material.COARSE_DIRT||type==Material.GRASS_BLOCK))block.setType(grass,false);
            boolean internalEdge=(rx==0&&included.contains(new CreativeGeometry.Cell(gx-1,gz)))||(rx==size-1&&included.contains(new CreativeGeometry.Cell(gx+1,gz)))||(rz==0&&included.contains(new CreativeGeometry.Cell(gx,gz-1)))||(rz==size-1&&included.contains(new CreativeGeometry.Cell(gx,gz+1)));
            if(internalEdge){if(type==border||type==Material.OAK_PLANKS)block.setType(grass,false);Block raised=world.getBlockAt(x,surface+1,z);if(raised.getType()==border||raised.getType()==Material.OAK_PLANKS)raised.setType(Material.AIR,false);}
            work++;z++;if(z>b.maxZ()){z=b.minZ();x++;}
        }if(x>b.maxX())cancel();}}.runTaskTimer(this,1L,1L);
    }

    private void removeInternalPlotSigns(List<PlotStore.Plot> cells){
        if(world==null)return;int size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7),surface=getConfig().getInt("world.surface-y",63);Set<CreativeGeometry.Cell> included=new HashSet<>();for(PlotStore.Plot cell:cells)included.add(new CreativeGeometry.Cell(cell.gx(),cell.gz()));
        for(PlotStore.Plot cell:cells)if(included.contains(new CreativeGeometry.Cell(cell.gx()-1,cell.gz()))){int x=cell.gx()*pitch-1,z=cell.gz()*pitch+2;Block sign=world.getBlockAt(x,surface+1,z);if(sign.getState() instanceof org.bukkit.block.Sign state&&state.getLine(0).startsWith(ChatColor.DARK_PURPLE+"Terreno #")){sign.setType(Material.AIR,false);world.getBlockAt(x,surface,z).setType(roadMaterialAt(x,z),false);}}
    }

    private void unmergeCommand(Player p,String[] args){
        if(args.length>1&&fold(args[1]).equals("confirmar")){confirmUnmerge(p);return;}
        if(!inCreative(p)){message(p,"Use este comando no mundo Creative.");return;}
        PlotStore.Plot plot=currentPlot(p);if(plot==null||plot.mergeId()==null){message(p,"Fique em um terreno mesclado primeiro.");return;}
        if(!Objects.equals(plot.owner(),p.getUniqueId())&&!isAdmin(p)){message(p,"Só o proprietário pode separar esse terreno.");return;}
        List<PlotStore.Plot> cells=group(plot);if(!unmergeRoadsClear(cells)){message(p,"Não dá para separar: há blocos na antiga rua interna. Limpe a rua ou peça à administração; nada foi alterado.");return;}
        pendingUnmerge.put(p.getUniqueId(),System.currentTimeMillis()+30000);selectedCells.put(p.getUniqueId(),plot.mergeId());message(p,"Separação não apagará construções. Confirme com /plot separar confirmar em 30 segundos.");
    }

    private void confirmUnmerge(Player p){
        Long expires=pendingUnmerge.remove(p.getUniqueId());String mergeId=selectedCells.remove(p.getUniqueId());if(expires==null||mergeId==null||System.currentTimeMillis()>expires){message(p,"Confirmação ausente ou expirada.");return;}
        try{List<PlotStore.Plot> cells=store.merged(mergeId);if(cells.isEmpty()||(!isAdmin(p)&&!Objects.equals(cells.getFirst().owner(),p.getUniqueId()))){message(p,"Propriedade mudou; separação cancelada.");return;}if(!unmergeRoadsClear(cells)){message(p,"A antiga rua recebeu blocos; separação cancelada para preservar construção.");return;}store.unmerge(mergeId);store.audit(p.getUniqueId(),"unmerge",mergeId);restoreInternalRoads(cells);message(p,"Mesclagem removida. Construções e IDs originais preservados.");}
        catch(Exception ex){message(p,"Falha ao separar. Nenhum bloco foi sobrescrito.");getLogger().warning("unmerge failed: "+ex.getMessage());}
    }

    private boolean unmergeRoadsClear(List<PlotStore.Plot> cells){
        if(world==null)return false;CreativeGeometry.Bounds b=bounds(cells);int size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7),surface=getConfig().getInt("world.surface-y",63);Material grass=material("world.floor-block","GRASS_BLOCK");
        for(int x=b.minX();x<=b.maxX();x++)for(int z=b.minZ();z<=b.maxZ();z++)if(Math.floorMod(x,pitch)>=size||Math.floorMod(z,pitch)>=size){
            if(world.getBlockAt(x,surface,z).getType()!=grass)return false;
            for(int y=surface+1;y<world.getMaxHeight();y++)if(!world.getBlockAt(x,y,z).isEmpty())return false;
        }
        return true;
    }

    private void restoreInternalRoads(List<PlotStore.Plot> cells){
        if(world==null)return;CreativeGeometry.Bounds b=bounds(cells);int size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7),surface=getConfig().getInt("world.surface-y",63);Material grass=material("world.floor-block","GRASS_BLOCK"),road=material("world.road-block","LIGHT_GRAY_CONCRETE"),line=material("world.road-line-block","YELLOW_CONCRETE");
        new BukkitRunnable(){int x=b.minX(),z=b.minZ();public void run(){int work=0;while(work<1200&&x<=b.maxX()){
            if(Math.floorMod(x,pitch)>=size||Math.floorMod(z,pitch)>=size){Block block=world.getBlockAt(x,surface,z);if(block.getType()==grass){boolean stripe=(Math.floorMod(x,pitch)==size+getConfig().getInt("plots.road-width",7)/2&&Math.floorMod(z,8)<4)||(Math.floorMod(z,pitch)==size+getConfig().getInt("plots.road-width",7)/2&&Math.floorMod(x,8)<4);block.setType(stripe?line:road,false);}}
            work++;z++;if(z>b.maxZ()){z=b.minZ();x++;}
        }if(x>b.maxX()){redrawPlotBorders(cells);cancel();}}}.runTaskTimer(this,1L,1L);
    }

    private void redrawPlotBorders(List<PlotStore.Plot> cells){
        int size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7),surface=getConfig().getInt("world.surface-y",63);Material grass=material("world.floor-block","GRASS_BLOCK"),border=material("world.plot-border-block","OAK_SLAB");Set<CreativeGeometry.Cell> included=new HashSet<>();for(PlotStore.Plot cell:cells)included.add(new CreativeGeometry.Cell(cell.gx(),cell.gz()));
        for(PlotStore.Plot cell:cells){int minX=cell.gx()*pitch,minZ=cell.gz()*pitch;for(int i=0;i<size;i++)for(int[] point:new int[][]{{minX,minZ+i},{minX+size-1,minZ+i},{minX+i,minZ},{minX+i,minZ+size-1}}){int x=point[0],z=point[1],rx=Math.floorMod(x,pitch),rz=Math.floorMod(z,pitch),gx=Math.floorDiv(x,pitch),gz=Math.floorDiv(z,pitch);Block base=world.getBlockAt(x,surface,z),slab=world.getBlockAt(x,surface+1,z);base.setType(grass,false);boolean internal=(rx==0&&included.contains(new CreativeGeometry.Cell(gx-1,gz)))||(rx==size-1&&included.contains(new CreativeGeometry.Cell(gx+1,gz)))||(rz==0&&included.contains(new CreativeGeometry.Cell(gx,gz-1)))||(rz==size-1&&included.contains(new CreativeGeometry.Cell(gx,gz+1)));if(internal){if(slab.getType()==border||slab.getType()==Material.OAK_PLANKS)slab.setType(Material.AIR,false);}else if(slab.isEmpty()||slab.getType()==Material.OAK_PLANKS||slab.getType()==border)slab.setType(border,false);}updatePlotSign(cell);}
    }

    private void recoverRoads(){
        if(world==null)return;
        try{
            String inactive=store.inactiveMerges();for(String row:inactive.split("\n")){if(row.isBlank())continue;String[] parts=row.split("\\|",2);List<PlotStore.Plot> cells=parseCells(parts[1]);if(cells.stream().noneMatch(cell->cell.mergeId()!=null))restoreInternalRoads(cells);}
            String active=store.activeMerges();for(String row:active.split("\n")){if(row.isBlank())continue;String[] parts=row.split("\\|",2);List<PlotStore.Plot> cells=parseCells(parts[1]);removeInternalPlotSigns(cells);flattenInternalRoads(cells);}
        }catch(Exception ex){getLogger().warning("Não consegui recuperar ruas de mesclagens: "+ex.getMessage());}
    }
    private List<PlotStore.Plot> parseCells(String ids) throws SQLException{List<PlotStore.Plot> out=new ArrayList<>();for(String id:ids.split(",")){PlotStore.Plot cell=store.byId(parseLong(id,-1));if(cell!=null)out.add(cell);}return out;}

    private void trustCommand(Player p,String[] args){
        if(args.length<2){message(p,"Use /plot confiar <jogador> [builder|editor|manager].");return;}PlotStore.Plot plot=currentPlot(p);if(plot==null){message(p,"Fique no seu terreno primeiro.");return;}if(!Objects.equals(plot.owner(),p.getUniqueId())&&!canManage(p,plot)){message(p,"Sem permissão para gerenciar colaboradores.");return;}
        String role=args.length>2?fold(args[2]):"builder";if(!List.of("visitor","builder","editor","manager","visitante","construtor","gerente").contains(role)){message(p,"Acesso: visitante, builder, editor ou manager.");return;}
        role=switch(role){case "visitante"->"visitor";case "construtor"->"builder";case "gerente"->"manager";default->role;};
        OfflinePlayer target=Bukkit.getOfflinePlayer(args[1]);if(target.getUniqueId()==null||(!target.hasPlayedBefore()&&target.getName()==null)){message(p,"Jogador não encontrado.");return;}if(target.getUniqueId().equals(plot.owner())){message(p,"Proprietário já tem acesso completo.");return;}
        try{store.trust(group(plot),target.getUniqueId(),role);message(p,"Acesso "+role+" concedido a "+Objects.toString(target.getName(),args[1])+" em todas as unidades da propriedade.");}catch(SQLException ex){message(p,"Não consegui salvar o acesso.");}
    }

    private void untrustCommand(Player p,String[] args){
        if(args.length<2){message(p,"Use /plot removeracesso <jogador>.");return;}PlotStore.Plot plot=currentPlot(p);if(plot==null){message(p,"Fique no seu terreno primeiro.");return;}if(!Objects.equals(plot.owner(),p.getUniqueId())&&!canManage(p,plot)){message(p,"Sem permissão para remover colaboradores.");return;}
        OfflinePlayer target=Bukkit.getOfflinePlayer(args[1]);try{store.untrust(group(plot),target.getUniqueId());message(p,"Acesso removido.");}catch(SQLException ex){message(p,"Não consegui remover o acesso.");}
    }

    private boolean canManage(Player p,PlotStore.Plot plot){if(Objects.equals(plot.owner(),p.getUniqueId())||isAdmin(p))return true;try{return roleAtLeast(store.memberRole(plot.id(),p.getUniqueId()),"manager");}catch(SQLException ex){return false;}}
    private void membersCommand(Player p){PlotStore.Plot plot=currentPlot(p);if(plot==null){message(p,"Fique em uma propriedade primeiro.");return;}try{Set<UUID> ids=store.members(plot.id());if(ids.isEmpty()){message(p,"Nenhum colaborador definido.");return;}message(p,"Colaboradores:");for(UUID id:ids)message(p,Objects.toString(Bukkit.getOfflinePlayer(id).getName(),id.toString())+" — "+Objects.toString(store.memberRole(plot.id(),id),"sem acesso"));}catch(SQLException ex){message(p,"Falha listando colaboradores.");}}

    private void renameCommand(Player p,String[] args){if(args.length<2){message(p,"Use /plot renomear <nome>.");return;}PlotStore.Plot plot=currentPlot(p);if(plot==null||!canManage(p,plot)){message(p,"Fique em propriedade sua ou gerenciada.");return;}String name=String.join(" ",Arrays.copyOfRange(args,1,args.length));if(name.length()>32){message(p,"Nome pode ter até 32 caracteres.");return;}try{store.rename(group(plot),name);message(p,"Propriedade renomeada para "+name+".");}catch(SQLException ex){message(p,"Falha salvando nome.");}}
    private void accessCommand(Player p,boolean open){PlotStore.Plot plot=currentPlot(p);if(plot==null||!canManage(p,plot)){message(p,"Fique em propriedade sua ou gerenciada.");return;}try{store.setPublic(group(plot),open);message(p,open?"Visitas públicas ativadas.":"Propriedade privada.");}catch(SQLException ex){message(p,"Falha salvando acesso.");}}
    private void setEntry(Player p){PlotStore.Plot plot=currentPlot(p);if(plot==null||!canManage(p,plot)){message(p,"Fique em propriedade sua ou gerenciada.");return;}Location l=p.getLocation();try{store.setEntry(group(plot),l.getX(),l.getY(),l.getZ(),l.getYaw(),l.getPitch());message(p,"Ponto de entrada salvo.");}catch(SQLException ex){message(p,"Falha salvando entrada.");}}

    private void clearCommand(Player p,String[] args){
        if(!inCreative(p)){message(p,"Use este comando dentro do Creative.");return;}PlotStore.Plot plot=currentPlot(p);if(plot==null||(!Objects.equals(plot.owner(),p.getUniqueId())&&!isAdmin(p))){message(p,"Você precisa ser proprietário do terreno.");return;}
        if(args.length<2||!fold(args[1]).equals("confirmar")){pendingClear.put(p.getUniqueId(),plot.id());message(p,"Limpeza apagará blocos e entidades da propriedade, preservando ruas externas e limites. Repita /plot limpar confirmar em 30 segundos.");return;}
        Long id=pendingClear.remove(p.getUniqueId());if(id==null||id!=plot.id()){message(p,"Confirmação ausente ou expirou.");return;}startClear(p,group(plot));
    }

    private void abandonCommand(Player p,String[] args){
        if(!inCreative(p)){message(p,"Use este comando dentro do Creative.");return;}
        PlotStore.Plot plot=currentPlot(p);if(plot==null||!Objects.equals(plot.owner(),p.getUniqueId())){message(p,"Fique no seu terreno para abandoná-lo.");return;}
        UUID id=p.getUniqueId();
        if(args.length<2||!fold(args[1]).equals("confirmar")){pendingAbandon.put(id,plot.id());pendingAbandonExpiry.put(id,System.currentTimeMillis()+30000);message(p,"Isso apagará as construções e liberará "+group(plot).size()+" terreno(s) para outras pessoas. Confirme com /plot abandonar confirmar em 30 segundos.");return;}
        Long pending=pendingAbandon.remove(id),expiry=pendingAbandonExpiry.remove(id);
        if(pending==null||expiry==null||System.currentTimeMillis()>expiry||pending!=plot.id()){message(p,"Confirmação ausente, expirada ou terreno alterado.");return;}
        startClear(p,group(plot),true);
    }

    private void startClear(CommandSender actor,List<PlotStore.Plot> cells){
        startClear(actor,cells,false,null);
    }

    private void startClear(CommandSender actor,List<PlotStore.Plot> cells,boolean release){
        startClear(actor,cells,release,null);
    }

    private void startClear(CommandSender actor,List<PlotStore.Plot> cells,boolean release,java.util.function.Consumer<Boolean> completion){
        if(world==null||cells.isEmpty()){message(actor,"Propriedade inválida.");if(completion!=null)completion.accept(false);return;}CreativeGeometry.Bounds b=bounds(cells);int surface=getConfig().getInt("world.surface-y",63),size=getConfig().getInt("plots.size",64),pitch=size+getConfig().getInt("plots.road-width",7);Material floor=material("world.floor-block","GRASS_BLOCK"),border=material("world.plot-border-block","OAK_SLAB");message(actor,"Limpeza segura iniciada em lotes.");
        world.getEntities().stream().filter(e->!(e instanceof Player)).filter(e->e.getLocation().getBlockX()>=b.minX()&&e.getLocation().getBlockX()<=b.maxX()&&e.getLocation().getBlockZ()>=b.minZ()&&e.getLocation().getBlockZ()<=b.maxZ()).forEach(Entity::remove);
        new BukkitRunnable(){int x=b.minX(),z=b.minZ(),y=surface+1;public void run(){int changed=0;while(changed<5000&&x<=b.maxX()){
            Block block=world.getBlockAt(x,y,z);if(!block.isEmpty())block.setType(Material.AIR,false);changed++;y++;if(y>=world.getMaxHeight()){y=surface+1;z++;if(z>b.maxZ()){z=b.minZ();x++;}}
        }if(x>b.maxX()){int ix=b.minX(),iz=b.minZ();while(ix<=b.maxX()){int rx=Math.floorMod(ix,pitch),rz=Math.floorMod(iz,pitch);if(rx<size&&rz<size)world.getBlockAt(ix,surface,iz).setType(floor,false);iz++;if(iz>b.maxZ()){iz=b.minZ();ix++;}}redrawPlotBorders(cells);boolean success=true;if(release){try{store.release(cells);for(PlotStore.Plot cell:cells)updatePlotSign(store.byId(cell.id()));store.audit(actor instanceof Player ? ((Player)actor).getUniqueId() : new UUID(0L,0L),"abandon",cells.stream().map(cell->Long.toString(cell.id())).reduce((a,b)->a+","+b).orElse(""));message(actor,"Terreno limpo e liberado para outros jogadores.");}catch(SQLException ex){success=false;message(actor,"Terreno foi limpo, mas não consegui liberar a propriedade. Avise a administração.");getLogger().warning("Falha liberando terrenos: "+ex.getMessage());}}else message(actor,"Terreno limpo; propriedade e mesclagem foram preservadas.");if(completion!=null)completion.accept(success);cancel();}}
        }.runTaskTimer(this,1L,1L);
    }

    private void resetAllClaimedPlots(CommandSender actor){
        if(world==null){message(actor,"Mundo Creative não está carregado.");return;}
        try{
            Map<String,List<PlotStore.Plot>> groups=new LinkedHashMap<>();
            for(PlotStore.Plot plot:store.all())groups.computeIfAbsent(plot.mergeId()==null?"plot:"+plot.id():"merge:"+plot.mergeId(),key->new ArrayList<>()).add(plot);
            List<List<PlotStore.Plot>> batches=new ArrayList<>(groups.values());
            if(batches.isEmpty()){message(actor,"Nenhum terreno reivindicado. Nada foi alterado.");return;}
            message(actor,"Reset iniciado: "+batches.size()+" propriedade(s). Fique online até concluir.");
            resetClaimBatch(actor,batches,0,0);
        }catch(SQLException ex){message(actor,"Falha lendo reivindicações. Nenhum terreno foi alterado.");getLogger().warning("Falha no reset de plots: "+ex.getMessage());}
    }

    private void resetClaimBatch(CommandSender actor,List<List<PlotStore.Plot>> batches,int index,int failures){
        if(index>=batches.size()){message(actor,"Reset concluído: "+(batches.size()-failures)+" propriedade(s) liberadas; "+failures+" falharam.");return;}
        startClear(actor,batches.get(index),true,success->resetClaimBatch(actor,batches,index+1,failures+(success?0:1)));
    }

    private void confirmAny(Player p){if(pendingMerge.containsKey(p.getUniqueId()))confirmMerge(p);else if(pendingUnmerge.containsKey(p.getUniqueId()))confirmUnmerge(p);else if(pendingAbandon.containsKey(p.getUniqueId()))abandonCommand(p,new String[]{"abandonar","confirmar"});else message(p,"Nenhuma operação pendente.");}

    private void settingsMenu(Player p){if(!inCreative(p)){message(p,"Use o menu dentro do mundo Creative.");return;}if(menus!=null&&menus.openMenu(p,"orbitcreative_main"))return;help(p);}
    private void openMain(Player p){if(menus!=null&&menus.openMenu(p,"orbitcreative_main"))return;message(p,"/plot auto para obter terreno; /plot listar para consultar terrenos.");}
    private void openMyPlots(Player p){if(menus!=null&&menus.openMenu(p,"orbitcreative_plots"))return;try{List<PlotStore.Plot> plots=store.owned(p.getUniqueId());if(plots.isEmpty()){message(p,"Você ainda não tem terrenos.");return;}for(PlotStore.Plot plot:plots)message(p,"#"+plot.id()+" "+plot.name()+" — /plot tp "+plot.id());}catch(SQLException ex){message(p,"Falha listando terrenos.");}}
    private void openMergeMenu(Player p){selectPlotForMerge(p);}

    private void setupMenus(){
        RegisteredServiceProvider<CustomMenusAPI> service=Bukkit.getServicesManager().getRegistration(CustomMenusAPI.class);if(service==null){getLogger().warning("CustomMenus não publicou API; comandos seguem disponíveis.");return;}
        menus=service.getProvider();
        menus.registerAction("orbitcreative.main",(p,v)->{if(v.equals("plots"))openMyPlots(p);else if(v.equals("merge"))openMergeMenu(p);else if(v.equals("auto"))autoClaim(p);else if(v.equals("claim"))claimHere(p);else if(v.equals("help"))help(p);return true;});
        menus.registerAction("orbitcreative.merge.input",(p,v)->{beginMerge(p,v);return true;});
        menus.registerAction("orbitcreative.plot.item",(p,v)->true);
        menus.registerDynamicItem("orbitcreative.plot.item",(p,v)->{
            int index=(int)parseLong(v,-1);try{List<PlotStore.Plot> plots=store.owned(p.getUniqueId());if(index<0||index>=plots.size())return new ItemStack(Material.AIR);PlotStore.Plot plot=plots.get(index);ItemStack item=new ItemStack(Material.PLAYER_HEAD);SkullMeta meta=(SkullMeta)item.getItemMeta();meta.setOwningPlayer(Bukkit.getOfflinePlayer(plot.owner()));meta.displayName(mini.deserialize("<light_purple>"+(plot.name().isBlank()?"Terreno #"+plot.id():plot.name())));meta.lore(List.of(mini.deserialize("<gray>ID: #"+plot.id()),mini.deserialize("<gray>Unidades: "+group(plot).size()),mini.deserialize("<yellow>Clique para visitar")));item.setItemMeta(meta);return item;}catch(Exception ex){return new ItemStack(Material.AIR);}
        });
        menus.registerAction("orbitcreative.plot.select",(p,v)->{int index=(int)parseLong(v,-1);try{List<PlotStore.Plot> plots=store.owned(p.getUniqueId());if(index<0||index>=plots.size())return true;teleportHome(p,plots.get(index));}catch(SQLException ignored){}return true;});
        menus.registerAction("orbitcreative.merge.start",(p,v)->{selectPlotForMerge(p);return true;});
        createMenu("orbitcreative_main","<dark_purple>Orbit Creative",3,new Object[][]{{10,"GRASS_BLOCK","Obter terreno","auto"},{12,"OAK_SIGN","Reivindicar onde estou","claim"},{14,"PLAYER_HEAD","Meus terrenos","plots"},{16,"MAP","Mesclar terrenos","merge"},{22,"BOOK","Ajuda","help"}});
        createMenu("orbitcreative_plots","<dark_purple>Meus terrenos",6,new Object[][]{});
        for(int slot=0;slot<45;slot++){menus.setItem("orbitcreative_plots",slot,"PAPER",1,"",List.of());menus.addItemAction("orbitcreative_plots",slot,"left","CUSTOM","orbitcreative.plot.item|"+slot);menus.addItemAction("orbitcreative_plots",slot,"left","CUSTOM","orbitcreative.plot.select|"+slot);}
        createMenu("orbitcreative_merge","<dark_purple>Mesclar terrenos",3,new Object[][]{{13,"MAP","Selecionar unidades","merge"},{22,"ARROW","Voltar","back"}});
        menus.registerAction("orbitcreative.main",(p,v)->{if(v.equals("back"))openMain(p);else if(v.equals("plots"))openMyPlots(p);else if(v.equals("merge"))openMergeMenu(p);else if(v.equals("auto"))autoClaim(p);else if(v.equals("claim"))claimHere(p);else if(v.equals("help"))help(p);return true;});
        for(String id:List.of("orbitcreative_main","orbitcreative_plots","orbitcreative_merge")){
            // Hide unused cells so empty menu areas are transparent and have no hover target.
            int total=id.equals("orbitcreative_plots")?54:27;for(int slot=0;slot<total;slot++)menus.setItemHidden(id,slot,true);
        }
        for(Object[] row:new Object[][]{{10,"GRASS_BLOCK","Obter terreno","auto"},{12,"OAK_SIGN","Reivindicar onde estou","claim"},{14,"PLAYER_HEAD","Meus terrenos","plots"},{16,"MAP","Mesclar terrenos","merge"},{22,"BOOK","Ajuda","help"}}){int slot=(int)row[0];menus.setItem("orbitcreative_main",slot,(String)row[1],1,"<light_purple>"+row[2],List.of("<gray>Clique para abrir"));menus.setItemHidden("orbitcreative_main",slot,false);menus.addItemAction("orbitcreative_main",slot,"left","CUSTOM","orbitcreative.main|"+row[3]);}
        menus.setItem("orbitcreative_merge",13,"MAP",1,"<light_purple>Selecionar terrenos",List.of("<gray>Digite IDs separados por vírgula","<yellow>Prévia e confirmação obrigatórias"));menus.setItemHidden("orbitcreative_merge",13,false);menus.addItemAction("orbitcreative_merge",13,"left","CUSTOM","orbitcreative.merge.start|open");
        menus.setItem("orbitcreative_merge",22,"ARROW",1,"<gray>Voltar",List.of());menus.setItemHidden("orbitcreative_merge",22,false);menus.addItemAction("orbitcreative_merge",22,"left","CUSTOM","orbitcreative.main|back");
    }

    private void createMenu(String id,String title,int rows,Object[][] items){
        if(!menus.hasMenu(id))menus.createMenu(id,title,rows);menus.setMenuTitle(id,title);
        for(Object[] row:items){int slot=(int)row[0];menus.setItem(id,slot,(String)row[1],1,"<light_purple>"+row[2],List.of("<gray>Clique para abrir"));menus.addItemAction(id,slot,"left","CUSTOM","orbitcreative.main|"+row[3]);}
    }

    private void backupDatabase(){
        try{
            Path source=getDataFolder().toPath().resolve(getConfig().getString("database.file","creative.db"));Path dir=getDataFolder().toPath().resolve("backups");Files.createDirectories(dir);
            // SQLite WAL is checkpointed before copy; no world or player state is touched.
            try(java.sql.Connection connection=java.sql.DriverManager.getConnection("jdbc:sqlite:"+source.toAbsolutePath());java.sql.Statement statement=connection.createStatement()){statement.execute("PRAGMA wal_checkpoint(FULL)");}
            Files.copy(source,dir.resolve("creative-"+Instant.now().toString().replace(':','-')+".db"),StandardCopyOption.REPLACE_EXISTING);
        }catch(Exception ex){getLogger().warning("Backup Creative falhou: "+ex.getMessage());}
    }

    private void adminList(Player p){try{for(PlotStore.Plot plot:store.all())message(p,"#"+plot.id()+" "+plot.gx()+","+plot.gz()+" dono="+Objects.toString(Bukkit.getOfflinePlayer(plot.owner()).getName(),"livre")+" merge="+Objects.toString(plot.mergeId(),"-"));}catch(SQLException ex){message(p,"Falha consultando terrenos.");}}
    private void inspectAdmin(Player p,String raw){PlotStore.Plot plot=getPlot(parseLong(raw,-1));if(plot==null){message(p,"Terreno não encontrado.");return;}List<PlotStore.Plot> cells=group(plot);message(p,"#"+plot.id()+" dono="+Objects.toString(Bukkit.getOfflinePlayer(plot.owner()).getName(),"desconhecido")+" unidades="+cells.size()+" forma="+(cells.size()>1?CreativeGeometry.formation(cells.stream().map(c->new CreativeGeometry.Cell(c.gx(),c.gz())).toList()):"1x1")+" merge="+Objects.toString(plot.mergeId(),"-"));}
    private void adminTransfer(Player admin,String rawId,String playerName){PlotStore.Plot plot=getPlot(parseLong(rawId,-1));if(plot==null){message(admin,"Terreno não encontrado.");return;}OfflinePlayer target=Bukkit.getOfflinePlayer(playerName);if(target.getUniqueId()==null||(!target.hasPlayedBefore()&&target.getName()==null)){message(admin,"Jogador não encontrado.");return;}try{List<PlotStore.Plot> cells=group(plot);store.transfer(cells,target.getUniqueId());for(PlotStore.Plot cell:cells)updatePlotSign(new PlotStore.Plot(cell.id(),cell.gx(),cell.gz(),target.getUniqueId(),cell.mergeId(),cell.name(),cell.description(),cell.isPublic(),cell.entryX(),cell.entryY(),cell.entryZ(),cell.yaw(),cell.pitch()));store.audit(admin.getUniqueId(),"transfer",rawId+":"+target.getUniqueId());message(admin,"Propriedade transferida para "+Objects.toString(target.getName(),playerName)+".");}catch(SQLException ex){message(admin,"Falha transferindo terreno.");}}

    private void onJoinCreative(Player p){if(!inCreative(p)){restoreGameMode(p);return;}enterCreative(p);}
    private void enterCreative(Player p){
        var data=p.getPersistentDataContainer();
        if(!data.has(previousModeKey,PersistentDataType.INTEGER))data.set(previousModeKey,PersistentDataType.INTEGER,p.getGameMode().getValue());
        if(!data.has(previousFlightKey,PersistentDataType.BYTE))data.set(previousFlightKey,PersistentDataType.BYTE,(byte)(p.getAllowFlight()?1:0));
        p.setGameMode(GameMode.CREATIVE);p.setAllowFlight(true);p.setFlying(false);
    }
    private void restoreGameMode(Player p){
        var data=p.getPersistentDataContainer();Integer mode=data.get(previousModeKey,PersistentDataType.INTEGER);Byte flight=data.get(previousFlightKey,PersistentDataType.BYTE);
        if(mode==null)return;GameMode old=GameMode.getByValue(mode);if(old==null)old=GameMode.SURVIVAL;p.setGameMode(old);p.setAllowFlight(flight!=null&&flight!=0);p.setFlying(false);data.remove(previousModeKey);data.remove(previousFlightKey);
    }
    @EventHandler(priority=EventPriority.MONITOR) public void join(PlayerJoinEvent e){onJoinCreative(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void worldChange(PlayerChangedWorldEvent e){Player p=e.getPlayer();if(p.getWorld().getName().equalsIgnoreCase(worldName)){
        enterCreative(p);
    }else if(e.getFrom().getName().equalsIgnoreCase(worldName)){
        restoreGameMode(p);
    }}

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void breakBlock(BlockBreakEvent e){if(inCreative(e.getPlayer())&&!canBuildAt(e.getPlayer(),e.getBlock().getX(),e.getBlock().getY(),e.getBlock().getZ(),false)){e.setCancelled(true);message(e.getPlayer(),"Você não pode quebrar blocos fora dos seus terrenos autorizados.");}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void placeBlock(BlockPlaceEvent e){if(inCreative(e.getPlayer())&&!canBuildAt(e.getPlayer(),e.getBlock().getX(),e.getBlock().getY(),e.getBlock().getZ(),false)){e.setCancelled(true);message(e.getPlayer(),"Você não pode construir fora dos seus terrenos autorizados.");}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void interact(PlayerInteractEvent e){if(!inCreative(e.getPlayer())||e.getClickedBlock()==null)return;Block b=e.getClickedBlock();if(!canBuildAt(e.getPlayer(),b.getX(),b.getY(),b.getZ(),false)){e.setCancelled(true);message(e.getPlayer(),"Esse terreno não permite interação.");}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void bucketEmpty(PlayerBucketEmptyEvent e){Block b=e.getBlockClicked().getRelative(e.getBlockFace());if(inCreative(e.getPlayer())&&!canBuildAt(e.getPlayer(),b.getX(),b.getY(),b.getZ(),false)){e.setCancelled(true);message(e.getPlayer(),"Balde bloqueado fora do seu terreno.");}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void bucketFill(PlayerBucketFillEvent e){Block b=e.getBlockClicked();if(inCreative(e.getPlayer())&&!canBuildAt(e.getPlayer(),b.getX(),b.getY(),b.getZ(),false)){e.setCancelled(true);message(e.getPlayer(),"Balde bloqueado fora do seu terreno.");}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void entityInteract(PlayerInteractEntityEvent e){if(inCreative(e.getPlayer())&&!canBuildAt(e.getPlayer(),e.getRightClicked().getLocation().getBlockX(),e.getRightClicked().getLocation().getBlockY(),e.getRightClicked().getLocation().getBlockZ(),false)){e.setCancelled(true);message(e.getPlayer(),"Você não pode alterar entidades neste terreno.");}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void hangingPlace(HangingPlaceEvent e){if(e.getEntity().getWorld().getName().equalsIgnoreCase(worldName)&&!canBuildAt(e.getPlayer(),e.getBlock().getX(),e.getBlock().getY(),e.getBlock().getZ(),false))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void hangingBreak(HangingBreakByEntityEvent e){if(e.getRemover() instanceof Player p&&inCreative(p)&&!canBuildAt(p,e.getEntity().getLocation().getBlockX(),e.getEntity().getLocation().getBlockY(),e.getEntity().getLocation().getBlockZ(),false))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void fluid(BlockFromToEvent e){if(e.getBlock().getWorld().getName().equalsIgnoreCase(worldName)&&!sameProperty(e.getBlock().getLocation(),e.getToBlock().getLocation()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void piston(BlockPistonExtendEvent e){if(e.getBlock().getWorld().getName().equalsIgnoreCase(worldName)&&getConfig().getBoolean("protection.deny-pistons",true))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void piston(BlockPistonRetractEvent e){if(e.getBlock().getWorld().getName().equalsIgnoreCase(worldName)&&getConfig().getBoolean("protection.deny-pistons",true))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void entityExplosion(EntityExplodeEvent e){if(e.getLocation().getWorld().getName().equalsIgnoreCase(worldName)&&getConfig().getBoolean("protection.deny-explosions",true))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void blockExplosion(BlockExplodeEvent e){if(e.getBlock().getWorld().getName().equalsIgnoreCase(worldName)&&getConfig().getBoolean("protection.deny-explosions",true))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void fire(BlockIgniteEvent e){if(e.getBlock().getWorld().getName().equalsIgnoreCase(worldName))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void spread(BlockSpreadEvent e){if(e.getBlock().getWorld().getName().equalsIgnoreCase(worldName))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void burn(BlockBurnEvent e){if(e.getBlock().getWorld().getName().equalsIgnoreCase(worldName))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void spawn(CreatureSpawnEvent e){if(e.getLocation().getWorld().getName().equalsIgnoreCase(worldName))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void damage(EntityDamageEvent e){if(e.getEntity().getWorld().getName().equalsIgnoreCase(worldName))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void commandFilter(PlayerCommandPreprocessEvent e){
        if(!inCreative(e.getPlayer())||isAdmin(e.getPlayer()))return;String raw=e.getMessage().toLowerCase(Locale.ROOT).trim();
        if(raw.matches("^/(schem|schematic)(\\s|$).*$")){e.setCancelled(true);message(e.getPlayer(),"Importação e exportação de Schematics estão bloqueadas.");return;}
        if(!raw.startsWith("//")&&!raw.startsWith("/we ")&&!raw.startsWith("/worldedit "))return;
        String cmd=raw.startsWith("//")?raw.substring(2).split("\\s+",2)[0]:raw.substring(1).split("\\s+",3).length>=2?raw.substring(1).split("\\s+",3)[1]:"";
        if(getConfig().getStringList("worldedit.always-block-commands").stream().anyMatch(x->cmd.equalsIgnoreCase(x)||cmd.startsWith(x+":"))){e.setCancelled(true);message(e.getPlayer(),"Schematics, clipboard e ferramentas não seguras estão bloqueados no Creative.");return;}
        Set<String> safe=Set.of("wand","pos1","pos2","hpos1","hpos2","expand","contract","sel","desel","chunk","size","count","distr","limit","help","version","undo","redo","set","replace","walls","outline","hollow","sphere","hsphere","cyl","hcyl","pyramid","hpyramid","overlay","naturalize","smooth");
        if(!safe.contains(cmd)){e.setCancelled(true);message(e.getPlayer(),"Comando WorldEdit não liberado neste mundo.");}
    }

    int worldEditLimit(Player p){
        int limit=getConfig().getInt("worldedit.permission-limits.default",getConfig().getInt("worldedit.default-block-limit",10000));
        ConfigurationSection limits=getConfig().getConfigurationSection("worldedit.permission-limits");if(limits==null)return limit;
        for(String role:limits.getKeys(false)){
            if(role.equalsIgnoreCase("default"))continue;
            boolean has=p.hasPermission("orbitcreative.we.limit."+role);
            if(!has&&luckPerms!=null)try{User user=luckPerms.getPlayerAdapter(Player.class).getUser(p);has=user.getInheritedGroups(user.getQueryOptions()).stream().map(Group::getName).anyMatch(role::equalsIgnoreCase);}catch(RuntimeException ignored){}
            if(has)limit=Math.max(limit,limits.getInt(role,limit));
        }
        return limit;
    }

    private void adminResetMessage(Player p,long id){pendingAdminReset.put(p.getUniqueId(),id);message(p,"Repita /creative reset "+id+" confirmar em 30 segundos para apagar esse terreno.");}
    private List<String> groupNames(Player p){if(luckPerms==null)return List.of();try{User u=luckPerms.getPlayerAdapter(Player.class).getUser(p);return u.getInheritedGroups(u.getQueryOptions()).stream().map(Group::getName).map(s->s.toLowerCase(Locale.ROOT)).toList();}catch(RuntimeException ex){return List.of();}}
    private long parseLong(String s,long fallback){try{return Long.parseLong(s);}catch(Exception ex){return fallback;}}

    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
        if(command.getName().equalsIgnoreCase("creative")&&alias.equalsIgnoreCase("criativo")&&sender instanceof Player player&&!inCreative(player))return List.of();
        if(!command.testPermissionSilent(sender))return List.of();
        if(command.getName().equalsIgnoreCase("creative")){if(args.length==1){List<String> options=new ArrayList<>(List.of("help"));if(sender.hasPermission("orbitcreative.admin")||sender.isOp())options.addAll(List.of("status","plots","inspect","transfer","reset","zerarplots","resetclaims"));return starts(options,args[0]);}if((sender.hasPermission("orbitcreative.admin")||sender.isOp())&&args.length==2&&List.of("zerarplots","resetclaims").contains(fold(args[0])))return starts(List.of("confirmar"),args[1]);return List.of();}
        if(args.length==1)return starts(List.of("auto","claim","reivindicar","list","listar","home","casa","visit","visitar","tp","info","merge","mesclar","unmerge","separar","trust","confiar","untrust","removeracesso","members","membros","rename","renomear","public","private","sethome","clear","limpar","abandon","abandonar","desistir","settings","confirmar","help"),args[0]);
        if(args.length==2&&List.of("merge","mesclar").contains(fold(args[0]))){List<String> choices=new ArrayList<>(List.of("aqui","cancelar","confirmar"));if(sender instanceof Player player)try{choices.addAll(store.owned(player.getUniqueId()).stream().map(p->Long.toString(p.id())).toList());}catch(Exception ignored){}return starts(choices,args[1]);}
        if(args.length==2&&List.of("trust","confiar","untrust","removeracesso","visit","visitar").contains(fold(args[0])))return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(x->x.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
    private List<String> starts(List<String> values,String prefix){return values.stream().filter(v->v.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))).toList();}
}
