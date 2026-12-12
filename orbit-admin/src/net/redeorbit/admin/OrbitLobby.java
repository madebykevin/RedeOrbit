package net.redeorbit.admin;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSoundEffect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import net.kyori.adventure.text.minimessage.MiniMessage;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

final class OrbitLobby implements Listener {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private final JavaPlugin plugin;
    private final NamespacedKey key;
    private final NamespacedKey visibilityKey;
    private final NamespacedKey rulesKey;
    private final NamespacedKey gravityKey;
    private final File file;
    private PacketListenerAbstract portalSoundListener;
    private YamlConfiguration config;
    private volatile Location initialLobbySpawn;
    private volatile boolean joinAtLobby=true;
    private boolean proxyRoutingEnabled;
    private String proxyChannel="BungeeCord";
    private final Map<UUID,Location> initialSmpSpawns=new java.util.concurrent.ConcurrentHashMap<>();
    private static final class TeleportRequest {
        final UUID player;
        Location destination;
        TeleportRequest(UUID player,Location destination){this.player=player;this.destination=destination;}
    }
    private final ArrayDeque<TeleportRequest> teleportQueue=new ArrayDeque<>();
    private final Map<UUID,TeleportRequest> queuedTeleports=new HashMap<>();
    private final Map<UUID,Location> expectedTeleports=new HashMap<>();
    private BukkitTask teleportQueueTask;
    private boolean teleportInProgress;
    private static final class Selector implements InventoryHolder {
        final UUID owner;
        final Map<Integer,String> destinations=new HashMap<>();
        Inventory inventory;
        Selector(UUID owner){this.owner=owner;}
        public Inventory getInventory(){return inventory;}
    }
    OrbitLobby(JavaPlugin plugin){
        this.plugin=plugin;key=new NamespacedKey(plugin,"lobby_compass");visibilityKey=new NamespacedKey(plugin,"lobby_player_visibility");rulesKey=new NamespacedKey(plugin,"lobby_rules");gravityKey=new NamespacedKey(plugin,"lobby_original_gravity");file=new File(plugin.getDataFolder(),"lobby.yml");
        config=YamlConfiguration.loadConfiguration(file);
        proxyRoutingEnabled=config.getBoolean("proxy-routing.enabled",false);
        proxyChannel=config.getString("proxy-routing.channel","BungeeCord");
        if(proxyRoutingEnabled) plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin,proxyChannel);
        if(!config.contains("teleport-queue.interval-ticks")){config.set("teleport-queue.interval-ticks",4);try{config.save(file);}catch(Exception ignored){}}
        boolean created=!file.exists();
        if(created){
            config.set("join-at-lobby",true);
            saveLocation("lobby",Bukkit.getWorlds().getFirst().getSpawnLocation());
            config.set("modes.survival.name","Survival");config.set("modes.survival.icon","GRASS_BLOCK");config.set("modes.survival.enabled",false);
        }
        if(ensureBuiltinModes()||created)save();
        loadConfiguredWorlds();
        if(migrateModeDestinations())save();
        refreshInitialSpawnCache();
        Bukkit.getPluginManager().registerEvents(this,plugin);
        registerPortalSoundFilter();
        for(Player p:Bukkit.getOnlinePlayers())syncCompass(p,false);
    }
    private void registerPortalSoundFilter(){
        if(Bukkit.getPluginManager().getPlugin("packetevents")==null)return;
        try{
            portalSoundListener=new PacketListenerAbstract(PacketListenerPriority.NORMAL){
                @Override public void onPacketSend(PacketSendEvent event){
                    if(event.getPacketType()!=PacketType.Play.Server.SOUND_EFFECT)return;
                    Object recipient=event.getPlayer();
                    if(!(recipient instanceof Player player)||!isLobbyWorld(player.getWorld()))return;
                    WrapperPlayServerSoundEffect sound=new WrapperPlayServerSoundEffect(event);
                    if(sound.getSound()!=null&&sound.getSound().getSoundId().toString().startsWith("minecraft:block.portal."))event.setCancelled(true);
                }
            };
            PacketEvents.getAPI().getEventManager().registerListener(portalSoundListener);
            plugin.getLogger().info("Sons de portal desativados no mundo do lobby.");
        }catch(Throwable error){
            portalSoundListener=null;
            plugin.getLogger().log(java.util.logging.Level.WARNING,"N\u00e3o foi poss\u00edvel filtrar sons de portal no lobby.",error);
        }
    }
    private boolean isLobbyWorld(World world){
        String lobbyName=config.getString("lobby.world-name");
        if(lobbyName!=null&&world.getName().equalsIgnoreCase(lobbyName))return true;
        Location lobbyLocation=location("lobby");
        return lobbyLocation!=null&&world.getUID().equals(lobbyLocation.getWorld().getUID());
    }
    private void loadConfiguredWorlds(){
        Set<String> names=new LinkedHashSet<>();
        Set<String> dimensionChildren=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        ConfigurationSection dimensions=config.getConfigurationSection("world-dimensions");
        if(dimensions!=null)for(String parent:dimensions.getKeys(false))for(String dimension:List.of("nether","end")){
            String name=config.getString("world-dimensions."+parent+"."+dimension);
            if(name!=null&&!name.isBlank())dimensionChildren.add(name);
        }
        String lobbyName=config.getString("lobby.world-name");
        if(lobbyName!=null&&!lobbyName.isBlank()&&!dimensionChildren.contains(lobbyName))names.add(lobbyName);
        ConfigurationSection modes=config.getConfigurationSection("modes");
        if(modes!=null)for(String id:modes.getKeys(false)){
            String name=config.getString("modes."+id+".destination.world-name");
            if(name!=null&&!name.isBlank()&&!dimensionChildren.contains(name))names.add(name);
        }
        ConfigurationSection hierarchy=config.getConfigurationSection("world-hierarchy");
        if(hierarchy!=null)for(String name:hierarchy.getKeys(false)){
            String environment=config.getString("world-hierarchy."+name+".environment","NORMAL");
            if(environment.equalsIgnoreCase("NORMAL")&&!dimensionChildren.contains(name))names.add(name);
        }
        for(String name:names){
            // Worlds owned by a mode plugin must be created by that plugin so its generator is used.
            if(config.getBoolean("external-world-generators."+name,false))continue;
            try{
                NamespacedKey worldKey=NamespacedKey.fromString(name);
                if(worldKey==null)worldKey=NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT));
                World world=Bukkit.getWorld(name);
                if(world==null)world=Bukkit.getWorld(worldKey);
                if(world==null)world=Bukkit.createWorld(WorldCreator.ofKey(worldKey));
                if(world==null)plugin.getLogger().warning("N\u00e3o foi poss\u00edvel carregar o mundo configurado: "+name);
                else plugin.getLogger().info("Mundo configurado carregado: "+world.getName()+" ("+world.getKey()+")");
            }catch(Exception ex){
                plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha carregando mundo configurado: "+name,ex);
            }
        }
        boolean changed=false;
        if(dimensions!=null)for(String parent:dimensions.getKeys(false))for(String dimension:List.of("nether","end")){
            String name=config.getString("world-dimensions."+parent+"."+dimension);
            if(name==null||name.isBlank())continue;
            try{
                NamespacedKey worldKey=NamespacedKey.fromString(name);
                if(worldKey==null)worldKey=NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT));
                World.Environment environment=dimension.equals("nether")?World.Environment.NETHER:World.Environment.THE_END;
                World world=Bukkit.getWorld(name);
                if(world==null)world=Bukkit.getWorld(worldKey);
                if(world==null)world=Bukkit.createWorld(WorldCreator.ofKey(worldKey).environment(environment));
                if(world==null)plugin.getLogger().warning("N\u00e3o foi poss\u00edvel carregar dimens\u00e3o configurada: "+name);
                else {
                    plugin.getLogger().info("Dimens\u00e3o carregada: "+world.getName()+" ("+world.getEnvironment()+")");
                    if(config.getString("world-hierarchy."+world.getName()+".parent")==null){config.set("world-hierarchy."+world.getName()+".parent",parent);changed=true;}
                    if(!config.getString("world-hierarchy."+world.getName()+".environment","").equals(environment.name())){config.set("world-hierarchy."+world.getName()+".environment",environment.name());changed=true;}
                }
            }catch(Exception ex){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha carregando dimens\u00e3o: "+name,ex);}
        }
        for(String name:names){
            World world=Bukkit.getWorld(name);
            if(world!=null&&world.getEnvironment()==World.Environment.NORMAL&&!world.getKey().equals(NamespacedKey.minecraft("overworld"))&&!config.contains("world-dimensions."+world.getName()+".managed")){
                config.set("world-dimensions."+world.getName()+".managed",true);changed=true;
            }
        }
        if(changed)save();
    }
    private static Component text(String s){return Component.text(s,NamedTextColor.WHITE).decoration(TextDecoration.ITALIC,false);}
    private void tell(Player p,String s){p.sendMessage(Component.text("Orbit » ",NamedTextColor.LIGHT_PURPLE).append(text(s)));}
    private boolean save(){try{config.save(file);return true;}catch(Exception ex){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Não foi possível salvar lobby.yml",ex);return false;}}
    private void saveLocation(String path,Location l){
        config.set(path+".world",l.getWorld().getUID().toString());config.set(path+".world-name",l.getWorld().getName());
        config.set(path+".x",l.getX());config.set(path+".y",l.getY());config.set(path+".z",l.getZ());config.set(path+".yaw",l.getYaw());config.set(path+".pitch",l.getPitch());
    }
    void setLobbyLocation(Location location){saveLocation("lobby",location);if(!save())throw new IllegalStateException("Não foi possível salvar plugins/OrbitAdmin/lobby.yml");initialLobbySpawn=location.clone();}
    private void refreshInitialSpawnCache(){joinAtLobby=config.getBoolean("join-at-lobby",true);initialLobbySpawn=location("lobby");initialSmpSpawns.clear();ConfigurationSection savedLocations=config.getConfigurationSection("player-last-smp");if(savedLocations==null)return;for(String raw:savedLocations.getKeys(false))try{UUID id=UUID.fromString(raw);Location saved=location("player-last-smp."+raw);if(saved!=null&&"smp".equals(gameMode(saved.getWorld())))initialSmpSpawns.put(id,saved);}catch(IllegalArgumentException ignored){}}
    private Location location(String path){
        String id=config.getString(path+".world");if(id==null)return null;
        World w;try{w=Bukkit.getWorld(UUID.fromString(id));}catch(IllegalArgumentException ex){return null;}
        if(w==null)return null;
        return new Location(w,config.getDouble(path+".x"),config.getDouble(path+".y"),config.getDouble(path+".z"),(float)config.getDouble(path+".yaw"),(float)config.getDouble(path+".pitch"));
    }
    Location modeSpawnPoint(String modeId){
        if(modeId==null)return null;
        String canonical=modeIds().stream().filter(id->id.equalsIgnoreCase(modeId)).findFirst().orElse(null);
        if(canonical==null)return null;
        Location saved=location("modes."+canonical+".spawnpoint");
        return saved==null?null:saved.clone();
    }
    private String resolveModeId(String requested){
        if(requested==null)return null;
        return modeIds().stream().filter(id->id.equalsIgnoreCase(requested)
            ||foldMode(config.getString("modes."+id+".name",id)).equals(foldMode(requested)))
            .findFirst().orElse(null);
    }
    boolean saveModeSpawnPoint(String requested,Location destination){
        String mode=resolveModeId(requested);
        if(mode==null||destination==null||destination.getWorld()==null)return false;
        Location previous=location("modes."+mode+".spawnpoint");
        saveLocation("modes."+mode+".spawnpoint",destination);
        if(!save()){
            if(previous==null)config.set("modes."+mode+".spawnpoint",null);else saveLocation("modes."+mode+".spawnpoint",previous);
            return false;
        }
        return true;
    }
    private boolean setModeSpawnPoint(Player player,String requested){
        String mode=resolveModeId(requested);
        if(mode==null){World requestedWorld=Bukkit.getWorld(requested);if(requestedWorld!=null)mode=gameMode(requestedWorld);}
        if(mode==null){tell(player,"Modo não reconhecido. Opções: "+String.join(", ",modeIds())+".");return true;}
        String current=gameMode(player.getWorld());
        if(!mode.equalsIgnoreCase(Objects.toString(current,""))){tell(player,"Vá para um mundo associado ao modo "+mode+" para definir o ponto de retorno.");return true;}
        if(!saveModeSpawnPoint(mode,player.getLocation())){tell(player,"Não foi possível salvar o ponto de retorno; nada foi alterado.");return true;}
        tell(player,"Ponto de retorno do modo "+mode+" definido em "+player.getWorld().getName()+".");
        return true;
    }
    private boolean inLobby(Player p){Location l=location("lobby");return l!=null&&p.getWorld().getUID().equals(l.getWorld().getUID());}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void queueCrossModeTeleport(PlayerTeleportEvent event){
        Player player=event.getPlayer();Location destination=event.getTo();if(destination==null||destination.getWorld()==null)return;
        Location expected=expectedTeleports.get(player.getUniqueId());if(expected!=null&&sameLocation(expected,destination))return;
        if(event.getFrom().getWorld().equals(destination.getWorld())){cancelQueuedTeleport(player);return;}
        String fromGroup=travelGroup(event.getFrom().getWorld()),toGroup=travelGroup(destination.getWorld());
        if(fromGroup.equals(toGroup)||(!isManagedTravelGroup(fromGroup)&&!isManagedTravelGroup(toGroup))){cancelQueuedTeleport(player);return;}
        event.setCancelled(true);enqueueTeleport(player,destination);
    }
    private boolean isManagedTravelGroup(String group){return group.equals("lobby")||group.startsWith("mode:");}
    private String travelGroup(World world){
        String root=hierarchyRoot(world.getName());Location lobbyLocation=location("lobby");
        if(lobbyLocation!=null&&root.equalsIgnoreCase(hierarchyRoot(lobbyLocation.getWorld().getName())))return "lobby";
        String mode=config.getString("world-game-modes."+root);if(mode!=null&&!mode.isBlank())return "mode:"+mode.toLowerCase(Locale.ROOT);
        return "world:"+root.toLowerCase(Locale.ROOT);
    }
    String chatGroup(World world){return world==null?"world:unknown":travelGroup(world);}
    private boolean sameLocation(Location first,Location second){return first.getWorld()!=null&&second.getWorld()!=null&&first.getWorld().getUID().equals(second.getWorld().getUID())&&first.distanceSquared(second)<0.01;}
    private void enqueueTeleport(Player player,Location destination){
        if(destination.getWorld()==null){tell(player,"Destino indisponível.");return;}
        player.closeInventory();TeleportRequest existing=queuedTeleports.get(player.getUniqueId());
        if(existing!=null){existing.destination=destination.clone();tell(player,"Destino atualizado na fila. Posição: "+(new ArrayList<>(teleportQueue).indexOf(existing)+1)+".");return;}
        TeleportRequest request=new TeleportRequest(player.getUniqueId(),destination.clone());teleportQueue.addLast(request);queuedTeleports.put(request.player,request);
        tell(player,"Você entrou na fila de teleporte. Posição: "+(teleportQueue.size()+(teleportInProgress?1:0))+".");scheduleTeleportPump(1L);
    }
    private void cancelQueuedTeleport(Player player){TeleportRequest request=queuedTeleports.remove(player.getUniqueId());if(request!=null){teleportQueue.remove(request);tell(player,"Fila de teleporte cancelada.");}}
    private void scheduleTeleportPump(long delay){if(teleportQueueTask==null&&!teleportInProgress&&!teleportQueue.isEmpty())teleportQueueTask=Bukkit.getScheduler().runTaskLater(plugin,()->{teleportQueueTask=null;pumpTeleportQueue();},Math.max(1,delay));}
    private void pumpTeleportQueue(){
        if(teleportInProgress)return;TeleportRequest request=teleportQueue.pollFirst();if(request==null)return;queuedTeleports.remove(request.player);
        Player player=Bukkit.getPlayer(request.player);if(player==null||!player.isOnline()){scheduleTeleportPump(1L);return;}
        Location destination=request.destination.clone();expectedTeleports.put(request.player,destination);teleportInProgress=true;
        try{
            player.teleportAsync(destination).whenComplete((success,error)->Bukkit.getScheduler().runTask(plugin,()->{
                expectedTeleports.remove(request.player);teleportInProgress=false;
                if(player.isOnline()){
                    if(error==null&&Boolean.TRUE.equals(success)){syncCompass(player,true);tell(player,"Você chegou ao destino.");}
                    else tell(player,"Não foi possível concluir o teleporte. Tente novamente.");
                }
                scheduleTeleportPump(Math.max(1,config.getLong("teleport-queue.interval-ticks",4)));
            }));
        }catch(Throwable error){expectedTeleports.remove(request.player);teleportInProgress=false;plugin.getLogger().log(java.util.logging.Level.WARNING,"Falha no teleporte enfileirado para "+player.getName(),error);tell(player,"Não foi possível iniciar o teleporte.");scheduleTeleportPump(Math.max(1,config.getLong("teleport-queue.interval-ticks",4)));}
    }
    @EventHandler public void removeQueuedTeleportOnQuit(PlayerQuitEvent event){UUID id=event.getPlayer().getUniqueId();TeleportRequest request=queuedTeleports.remove(id);if(request!=null)teleportQueue.remove(request);}
    private void updateGravity(Player p){
        AttributeInstance gravity=p.getAttribute(Attribute.GRAVITY);if(gravity==null)return;
        if(inLobby(p)&&p.hasPermission("orbitlobby.use")){
            if(!p.getPersistentDataContainer().has(gravityKey,PersistentDataType.DOUBLE))p.getPersistentDataContainer().set(gravityKey,PersistentDataType.DOUBLE,gravity.getBaseValue());
            gravity.setBaseValue(0.025);
        }else restoreGravity(p);
    }
    private void restoreGravity(Player p){
        AttributeInstance gravity=p.getAttribute(Attribute.GRAVITY);Double original=p.getPersistentDataContainer().get(gravityKey,PersistentDataType.DOUBLE);
        if(gravity!=null&&original!=null)gravity.setBaseValue(original);
        p.getPersistentDataContainer().remove(gravityKey);
    }
    String inventoryGroup(World world){
        String root=hierarchyRoot(world.getName());
        String mode=config.getString("world-game-modes."+root);
        if(mode!=null&&!mode.isBlank()){
            String shared=config.getString("mode-inventory-profiles."+mode);
            if(shared!=null&&!shared.isBlank())return shared;
        }
        return rawInventoryGroup(root);
    }
    private String hierarchyRoot(String world){
        String root=world;Set<String> seen=new HashSet<>();
        while(seen.add(root)){
            String parent=config.getString("world-hierarchy."+root+".parent");
            if(parent==null||parent.isBlank())break;
            root=parent;
        }
        return root;
    }
    private String rawInventoryGroup(String root){
        World rootWorld=Bukkit.getWorld(root);
        String key=rootWorld==null?root:rootWorld.getKey().toString();
        return key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]","_");
    }
    private boolean ensureBuiltinModes(){
        Map<String,String> builtins=new LinkedHashMap<>();
        builtins.put("survival","Survival");builtins.put("smp","SMP");builtins.put("skywars","SkyWars");
        builtins.put("bedwars","BedWars");builtins.put("arenapvp","Arena PvP");builtins.put("randomkits","Random Kits");
        boolean changed=false;
        for(Map.Entry<String,String> entry:builtins.entrySet()){
            String path="modes."+entry.getKey();
            if(config.isConfigurationSection(path))continue;
            config.set(path+".name",entry.getValue());
            config.set(path+".icon",switch(entry.getKey()){
                case "bedwars"->"RED_BED";case "arenapvp"->"DIAMOND_SWORD";case "randomkits"->"IRON_SWORD";case "skywars"->"FEATHER";default->"GRASS_BLOCK";
            });
            config.set(path+".enabled",false);
            changed=true;
        }
        return changed;
    }
    private boolean migrateModeDestinations(){
        boolean changed=false;
        Location lobby=location("lobby");
        for(String mode:modeIds()){
            Location destination=location("modes."+mode+".destination");
            if(destination==null||destination.getWorld().getEnvironment()!=World.Environment.NORMAL
                ||(lobby!=null&&destination.getWorld().equals(lobby.getWorld())))continue;
            String root=hierarchyRoot(destination.getWorld().getName());
            String existing=config.getString("world-game-modes."+root);
            if(existing!=null&&!existing.equalsIgnoreCase(mode))continue;
            if(!config.contains("mode-inventory-profiles."+mode)){
                config.set("mode-inventory-profiles."+mode,rawInventoryGroup(root));changed=true;
            }
            if(existing==null){config.set("world-game-modes."+root,mode);changed=true;}
        }
        return changed;
    }
    private boolean ready(String id){
        Location dest=location("modes."+id+".destination"),hub=location("lobby");
        if(config.getBoolean("modes."+id+".destination.use-world-spawn",false)){
            String worldName=config.getString("modes."+id+".destination.world-name");World world=worldName==null?null:Bukkit.getWorld(worldName);
            return config.getBoolean("modes."+id+".enabled")&&world!=null&&hub!=null&&!world.equals(hub.getWorld());
        }
        return config.getBoolean("modes."+id+".enabled")&&dest!=null&&hub!=null&&!dest.getWorld().getUID().equals(hub.getWorld().getUID());
    }
    private ItemStack compass(){
        ItemStack item=new ItemStack(Material.CLOCK);ItemMeta meta=item.getItemMeta();
        NamespacedKey controllerModel=NamespacedKey.fromString("orbit:controller");
        if(controllerModel!=null)meta.setItemModel(controllerModel);
        meta.displayName(MINI.deserialize("<gradient:#B273FF:#F0ABFC><bold>Selecionar modo</bold></gradient>").decoration(TextDecoration.ITALIC,false));
        meta.lore(List.of(text("Clique direito para abrir"),text("Ou use /modos")));
        meta.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);item.setItemMeta(meta);return item;
    }
    private boolean playersHidden(Player p){return config.getBoolean("player-visibility."+p.getUniqueId(),true);}
    private ItemStack visibilityItem(Player p){
        boolean hidden=playersHidden(p);ItemStack item=new ItemStack(hidden?Material.LIME_DYE:Material.GRAY_DYE);ItemMeta meta=item.getItemMeta();
        meta.displayName(Component.text(hidden?"Jogadores ocultos":"Jogadores visíveis",hidden?NamedTextColor.GREEN:NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false));
        meta.displayName(MINI.deserialize("<gradient:#B273FF:#F0ABFC><bold>"+(hidden?"Jogadores ocultos":"Jogadores visíveis")+"</bold></gradient>").decoration(TextDecoration.ITALIC,false));
        meta.displayName(MINI.deserialize((hidden?"<gray>":"<green>")+"<bold>"+(hidden?"Jogadores ocultos":"Jogadores visíveis")+"</bold></"+(hidden?"gray":"green")+">").decoration(TextDecoration.ITALIC,false));
        meta.lore(List.of(text("Clique para "+(hidden?"mostrar":"esconder")+" os jogadores")));
        meta.getPersistentDataContainer().set(visibilityKey,PersistentDataType.BYTE,(byte)1);item.setItemMeta(meta);return item;
    }
    private ItemStack rulesItem(){
        ItemStack item=new ItemStack(Material.WRITTEN_BOOK);BookMeta meta=(BookMeta)item.getItemMeta();
        meta.setTitle("Regras da Rede Orbit");meta.setAuthor("Rede Orbit");
        meta.setPages(List.of("§5§lREGRAS DA ORBIT\n\n§0• Respeite jogadores e equipe.\n\n§0• Não use hacks ou vantagens externas.\n\n§0• Não abuse de bugs ou exploits.","§5§lBOA CONVIVÊNCIA\n\n§0• Evite spam e ofensas no chat.\n\n§0• Siga as regras específicas de cada modo e as orientações da equipe.\n\n§0Divirta-se e bom jogo!"));
        meta.displayName(MINI.deserialize("<gradient:#B273FF:#F0ABFC><bold>Regras</bold></gradient>").decoration(TextDecoration.ITALIC,false));
        meta.lore(List.of(text("Clique para consultar as regras da rede")));
        meta.getPersistentDataContainer().set(rulesKey,PersistentDataType.BYTE,(byte)1);item.setItemMeta(meta);return item;
    }
    private boolean isCompass(ItemStack item){return item!=null&&item.hasItemMeta()&&item.getItemMeta().getPersistentDataContainer().has(key,PersistentDataType.BYTE);}
    private boolean isVisibilityItem(ItemStack item){return item!=null&&(item.getType()==Material.LIME_DYE||item.getType()==Material.GRAY_DYE)&&item.hasItemMeta()&&item.getItemMeta().getPersistentDataContainer().has(visibilityKey,PersistentDataType.BYTE);}
    private boolean isRulesItem(ItemStack item){return item!=null&&item.hasItemMeta()&&item.getItemMeta().getPersistentDataContainer().has(rulesKey,PersistentDataType.BYTE);}
    private boolean isReservedLobbySlot(int slot){return slot==2||slot==4||slot==6;}
    private int firstFreeLobbyInventorySlot(Player p){
        for(int slot=0;slot<36;slot++)if(!isReservedLobbySlot(slot)){
            ItemStack item=p.getInventory().getItem(slot);
            if(item==null||item.getType().isAir())return slot;
        }
        return -1;
    }
    private boolean movePinnedSlotItem(Player p,int slot,boolean notify){
        ItemStack current=p.getInventory().getItem(slot);
        if(current==null||current.getType().isAir())return true;
        int empty=firstFreeLobbyInventorySlot(p);
        if(empty<0){if(notify)tell(p,"Libere um espaço no inventário para organizar os itens do lobby.");return false;}
        p.getInventory().setItem(empty,current);return true;
    }
    private void removeCompass(Player p){
        for(int i=0;i<p.getInventory().getSize();i++)if(isCompass(p.getInventory().getItem(i)))p.getInventory().setItem(i,null);
        if(isCompass(p.getItemOnCursor()))p.setItemOnCursor(null);
    }
    private void removeVisibilityItem(Player p){
        for(int i=0;i<p.getInventory().getSize();i++)if(isVisibilityItem(p.getInventory().getItem(i)))p.getInventory().setItem(i,null);
        if(isVisibilityItem(p.getItemOnCursor()))p.setItemOnCursor(null);
    }
    private void removeRulesItem(Player p){
        for(int i=0;i<p.getInventory().getSize();i++)if(isRulesItem(p.getInventory().getItem(i)))p.getInventory().setItem(i,null);
        if(isRulesItem(p.getItemOnCursor()))p.setItemOnCursor(null);
    }
    private void syncVisibilityItem(Player p,boolean notify){
        if(!inLobby(p)||!p.hasPermission("orbitlobby.use")){removeVisibilityItem(p);return;}
        int target=6,found=-1;for(int i=0;i<36;i++)if(isVisibilityItem(p.getInventory().getItem(i))){if(found<0)found=i;else p.getInventory().setItem(i,null);}
        if(found!=target&&!movePinnedSlotItem(p,target,notify))return;
        if(found>=0&&found!=target)p.getInventory().setItem(found,null);
        p.getInventory().setItem(target,visibilityItem(p));
    }
    private void syncRulesItem(Player p,boolean notify){
        if(!inLobby(p)||!p.hasPermission("orbitlobby.use")){removeRulesItem(p);return;}
        int target=2,found=-1;for(int i=0;i<36;i++)if(isRulesItem(p.getInventory().getItem(i))){if(found<0)found=i;else p.getInventory().setItem(i,null);}
        if(found!=target&&!movePinnedSlotItem(p,target,notify))return;
        if(found>=0&&found!=target)p.getInventory().setItem(found,null);
        p.getInventory().setItem(target,rulesItem());
    }
    private boolean targetVanished(Player target){return plugin instanceof OrbitAdmin admin&&admin.isVanished(target.getUniqueId());}
    private void applyVisibility(Player viewer,Player target){
        if(viewer.equals(target))return;
        boolean shouldHide=(inLobby(viewer)&&playersHidden(viewer))||(targetVanished(target)&&!viewer.hasPermission("orbitadmin.vanish"));
        if(shouldHide){if(viewer.canSee(target))viewer.hidePlayer(plugin,target);}
        else if(!viewer.canSee(target))viewer.showPlayer(plugin,target);
    }
    void refreshPlayerVisibility(){for(Player viewer:Bukkit.getOnlinePlayers())for(Player target:Bukkit.getOnlinePlayers())applyVisibility(viewer,target);}
    private void refreshViewer(Player viewer){for(Player target:Bukkit.getOnlinePlayers())applyVisibility(viewer,target);}
    private void toggleVisibility(Player p){
        boolean hidden=!playersHidden(p);config.set("player-visibility."+p.getUniqueId(),hidden);save();syncVisibilityItem(p,false);refreshViewer(p);
    }
    private void syncCompass(Player p,boolean notify){
        updateGravity(p);
        if(!inLobby(p)||!p.hasPermission("orbitlobby.use")){removeCompass(p);removeVisibilityItem(p);removeRulesItem(p);refreshViewer(p);return;}
        int found=-1;
        for(int i=0;i<p.getInventory().getSize();i++)if(isCompass(p.getInventory().getItem(i))){if(found<0)found=i;else p.getInventory().setItem(i,null);}
        syncVisibilityItem(p,notify);syncRulesItem(p,notify);refreshViewer(p);
        final int selectorSlot=4;
        ItemStack center=p.getInventory().getItem(selectorSlot);
        if(center!=null&&!center.getType().isAir()&&!isCompass(center)){
            int empty=-1;
            for(int slot=0;slot<p.getInventory().getSize();slot++){
                if(isReservedLobbySlot(slot))continue;
                ItemStack candidate=p.getInventory().getItem(slot);
                if(candidate==null||candidate.getType().isAir()){empty=slot;break;}
            }
            if(empty<0){if(notify)tell(p,"Libere um espaço no inventário para mover o seletor ao centro da hotbar.");return;}
            p.getInventory().setItem(empty,center);
        }
        if(found>=0&&found!=selectorSlot)p.getInventory().setItem(found,null);
        p.getInventory().setItem(selectorSlot,compass());
    }
    private boolean use(Player p){return true;}
    private boolean manage(Player p){if(p.hasPermission("orbitlobby.manage"))return true;tell(p,"Apenas a administração pode configurar os destinos.");return false;}
    void goLobby(Player p){if(!use(p))return;if(connectProxy(p,"lobby"))return;Location l=location("lobby");if(l==null){tell(p,"Lobby indisponível: o mundo não está carregado. Avise a equipe.");return;}teleport(p,l);}
    private void teleport(Player p,Location l){
        enqueueTeleport(p,l);
    }
    boolean queueAdminTeleport(Player player,Player destination){
        if(player==null||!player.isOnline()||destination==null||!destination.isOnline()||destination.getWorld()==null)return false;
        enqueueTeleport(player,destination.getLocation());
        return true;
    }
    private void goMode(Player p,String id){
        if(!use(p))return;
        if(!config.isConfigurationSection("modes."+id)){tell(p,"Modo não encontrado. Use /modos listar.");return;}
        if(connectProxy(p,id))return;
        if(!ready(id)){tell(p,config.getString("modes."+id+".name",id)+": Em breve. Destino ainda não disponível.");return;}
        Location destination=id.equalsIgnoreCase("smp")?initialSmpSpawns.get(p.getUniqueId()):null;
        if(destination==null)destination=modeSpawnPoint(id);
        if(destination==null&&config.getBoolean("modes."+id+".destination.use-world-spawn",false)){
            String worldName=config.getString("modes."+id+".destination.world-name");World world=worldName==null?null:Bukkit.getWorld(worldName);
            if(world!=null)destination=world.getSpawnLocation();
        }
        if(destination==null)destination=location("modes."+id+".destination");
        if(destination==null){tell(p,"Destino do modo indisponível.");return;}
        teleport(p,destination.clone());
    }
    private boolean connectProxy(Player player,String modeId){
        if(!proxyRoutingEnabled)return false;
        String server=config.getString("proxy-routing.servers."+modeId,"").trim();
        if(server.isEmpty())return false;
        try(ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream output=new DataOutputStream(bytes)){
            output.writeUTF("Connect");output.writeUTF(server);output.flush();
            player.sendPluginMessage(plugin,proxyChannel,bytes.toByteArray());
            return true;
        }catch(IOException error){plugin.getLogger().warning("Não foi possível conectar "+player.getName()+" ao servidor Velocity "+server+": "+error.getMessage());tell(player,"Não foi possível abrir esse modo agora.");return true;}
    }
    boolean joinMode(Player player,String requested){
        if(player==null||requested==null)return false;
        String normalized=foldMode(requested).replace("_","-");
        String alias=switch(normalized){
            case "rk","random-kit","random-kits" -> "randomkits";
            case "criativo" -> "creative";
            case "bed-wars" -> "bedwars";
            case "sky-wars" -> "skywars";
            case "arena-pvp" -> "arenapvp";
            default -> normalized;
        };
        String mode=resolveModeId(alias);
        if(mode==null){tell(player,"Modo não encontrado. Use /modos listar para ver opções.");return false;}
        goMode(player,mode);
        return true;
    }
    List<String> modeIds(){ConfigurationSection section=config.getConfigurationSection("modes");return section==null?List.of():new ArrayList<>(section.getKeys(false));}
    String gameMode(World world){
        if(world==null)return null;
        Location lobbyLocation=location("lobby");
        String root=hierarchyRoot(world.getName());
        if(lobbyLocation!=null&&root.equalsIgnoreCase(hierarchyRoot(lobbyLocation.getWorld().getName())))return null;
        String mode=config.getString("world-game-modes."+root);
        return mode==null||mode.isBlank()?null:mode.toLowerCase(Locale.ROOT);
    }
    String modeOnline(String id){
        String path="modes."+id;
        if(!config.getBoolean(path+".enabled",false))return "EM BREVE";
        String worldName=config.getString(path+".destination.world-name");World modeWorld=worldName==null?null:Bukkit.getWorld(worldName);
        if(modeWorld==null)return "EM BREVE";
        String group=inventoryGroup(modeWorld);long count=Bukkit.getOnlinePlayers().stream().filter(p->!targetVanished(p)&&inventoryGroup(p.getWorld()).equals(group)).count();
        return Long.toString(count);
    }
    String modePlayerCount(String id){
        String worldName=config.getString("modes."+id+".destination.world-name");World modeWorld=worldName==null?null:Bukkit.getWorld(worldName);
        if(modeWorld==null)for(World candidate:Bukkit.getWorlds())if(id.equalsIgnoreCase(Objects.toString(gameMode(candidate),""))){modeWorld=candidate;break;}
        if(modeWorld==null)return "0";
        String group=inventoryGroup(modeWorld);long count=Bukkit.getOnlinePlayers().stream().filter(p->!targetVanished(p)&&inventoryGroup(p.getWorld()).equals(group)).count();
        return Long.toString(count);
    }
    String categoryOnline(String category){
        Set<String> modes=switch(category.toLowerCase(Locale.ROOT)){
            case "sandbox"->Set.of("creative");
            case "aventura"->Set.of("survival","smp");
            case "minigames"->Set.of("skywars","bedwars","arenapvp","randomkits");
            default->Set.of();
        };
        return Long.toString(Bukkit.getOnlinePlayers().stream()
                .filter(p->!targetVanished(p)&&modes.contains(gameMode(p.getWorld())))
                .count());
    }
    private void open(Player p){
        Selector menu=new Selector(p.getUniqueId());menu.inventory=Bukkit.createInventory(menu,54,text("Rede Orbit • Modos"));
        int slot=0;for(String id:modeIds()){
            if(slot>=45)break;
            Material icon=Material.matchMaterial(config.getString("modes."+id+".icon","GRASS_BLOCK"));if(icon==null||!icon.isItem()||icon.isAir())icon=Material.GRASS_BLOCK;
            ItemStack item=new ItemStack(icon);ItemMeta meta=item.getItemMeta();meta.displayName(text(config.getString("modes."+id+".name",id)));
            meta.lore(List.of(Component.text("Jogando agora: "+modePlayerCount(id),NamedTextColor.AQUA).decoration(TextDecoration.ITALIC,false),Component.text(ready(id)?"Clique para entrar":"Em breve",ready(id)?NamedTextColor.GREEN:NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false),text("/modos ir "+id)));
            item.setItemMeta(meta);menu.inventory.setItem(slot,item);menu.destinations.put(slot++,id);
        }
        ItemStack close=new ItemStack(Material.BARRIER);ItemMeta m=close.getItemMeta();m.displayName(text("Fechar"));close.setItemMeta(m);menu.inventory.setItem(49,close);p.openInventory(menu.inventory);
    }
    /** Abre o draw orbit:modos do DialogEngine (clientes 1.21.6+). Falso: o chamador usa o menu de inventário. */
    private boolean openDialogModes(Player p){return openDialog(p,"orbit:modos");}
    /** Abre um diálogo do DialogEngine por id (ex.: orbit:rules). Falso: o chamador usa a alternativa (inventário ou livro). */
    private boolean openDialog(Player p,String dialogId){
        org.bukkit.plugin.Plugin engine=Bukkit.getPluginManager().getPlugin("DialogEngine");
        if(engine==null||!engine.isEnabled()||!clientSupportsDialogs(p))return false;
        try{
            ClassLoader loader=engine.getClass().getClassLoader();
            Object api=Class.forName("ai.resourcepack.dialogs.api.DialogEngine",true,loader).getMethod("api").invoke(null);
            if(api==null)return false;
            Class<?> apiType=Class.forName("ai.resourcepack.dialogs.api.DialogEngineAPI",true,loader);
            return Boolean.TRUE.equals(apiType.getMethod("open",Player.class,String.class,java.util.Map.class).invoke(api,p,dialogId,new java.util.HashMap<String,String>()));
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){plugin.getLogger().warning("Diálogo "+dialogId+" indisponível; usando a alternativa: "+ex.getMessage());return false;}
    }
    /** Diálogos nativos existem a partir do 1.21.6 (protocolo 771). Sem ViaVersion, presume que o cliente aceita. */
    private boolean clientSupportsDialogs(Player p){
        org.bukkit.plugin.Plugin via=Bukkit.getPluginManager().getPlugin("ViaVersion");
        if(via==null||!via.isEnabled())return true;
        try{
            Object api=Class.forName("com.viaversion.viaversion.api.Via",true,via.getClass().getClassLoader()).getMethod("getAPI").invoke(null);
            Object version=api.getClass().getMethod("getPlayerVersion",java.util.UUID.class).invoke(api,p.getUniqueId());
            return version instanceof Integer v?v>=771:true;
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){return true;}
    }
    private boolean openCustomModeMenu(Player p){
        org.bukkit.plugin.Plugin menus=Bukkit.getPluginManager().getPlugin("CustomMenus");
        if(menus==null||!menus.isEnabled())return false;
        try{return Boolean.TRUE.equals(menus.getClass().getMethod("openMenu",Player.class,String.class).invoke(menus,p,"modos"));}
        catch(ReflectiveOperationException|LinkageError ex){plugin.getLogger().warning("CustomMenus indisponivel; usando seletor antigo: "+ex.getMessage());return false;}
    }

    boolean onCommand(CommandSender sender,String name,String[] args){
        if(!List.of("lobby","spawn","setlobby","modos","jogar").contains(name))return false;
        if(!(sender instanceof Player p)){sender.sendMessage("Use este comando dentro do jogo.");return true;}
        if(!use(p))return true;
        if(name.equals("jogar")){
            if(args.length!=1){tell(p,"Use /jogar <modo>. Opções: "+String.join(", ",modeIds())+".");return true;}
            joinMode(p,args[0]);return true;
        }
        if(name.equals("spawn")){if(args.length!=0)tell(p,"Use /spawn sem argumentos.");else{String mode=gameMode(p.getWorld());Location destination=modeSpawnPoint(mode);if(destination==null)destination=p.getWorld().getSpawnLocation();teleport(p,destination);}return true;}
        if(name.equals("lobby")){if(args.length!=0)tell(p,"Use /lobby sem argumentos.");else goLobby(p);return true;}
        if(name.equals("setlobby")){
            if(!manage(p))return true;
            if(args.length!=0){tell(p,"Use /setlobby no ponto de chegada.");return true;}
            for(String id:modeIds()){Location dest=location("modes."+id+".destination");if(dest!=null&&dest.getWorld().equals(p.getWorld())){tell(p,"Este mundo já é destino de um modo. Escolha um mundo exclusivo para o lobby.");return true;}}
            saveLocation("lobby",p.getLocation());if(save()){tell(p,"Lobby salvo neste mundo e posição.");for(Player online:Bukkit.getOnlinePlayers())syncCompass(online,true);}return true;
        }
        if(args.length==0){if(!openDialogModes(p)&&!openCustomModeMenu(p))open(p);return true;}
        String action=args[0].toLowerCase(Locale.ROOT);
        if(action.equals("ir")&&args.length==2){if(validId(args[1]))goMode(p,args[1]);else tell(p,"ID de modo inválido.");return true;}
        if(action.equals("bussola")&&args.length==1){if(!inLobby(p))tell(p,"A bússola é entregue apenas no lobby. Use /lobby.");else syncCompass(p,true);return true;}
        if(action.equals("listar")&&args.length==1){for(String id:modeIds())tell(p,id+" — "+config.getString("modes."+id+".name",id)+" — "+(ready(id)?"Disponível":"Em breve"));return true;}
        if(!List.of("set","adicionar","desativar","reload").contains(action)){help(p);return true;}
        if(!manage(p))return true;
        if(action.equals("reload")&&args.length==1){config=YamlConfiguration.loadConfiguration(file);for(Player online:Bukkit.getOnlinePlayers())syncCompass(online,true);tell(p,"Configuração do lobby recarregada.");return true;}
        if(args.length<2||!validId(args[1])){help(p);return true;}
        String id=args[1],path="modes."+id;
        if(action.equals("adicionar")&&args.length>=3){
            if(config.isConfigurationSection(path)){tell(p,"Esse modo já existe.");return true;}
            if(modeIds().size()>=45){tell(p,"O seletor aceita até 45 modos.");return true;}
            String title=String.join(" ",Arrays.copyOfRange(args,2,args.length));if(title.length()>40){tell(p,"Use um nome com até 40 caracteres.");return true;}
            config.set(path+".name",title);config.set(path+".icon","GRASS_BLOCK");config.set(path+".enabled",false);if(save())tell(p,"Modo adicionado como Em breve.");return true;
        }
        if(!config.isConfigurationSection(path)){tell(p,"Modo não existe. Use /modos adicionar <id> <nome>.");return true;}
        if(action.equals("set")&&args.length==2){
            if(inLobby(p)){tell(p,"O modo precisa ficar em outro mundo, separado do lobby.");return true;}
            String root=hierarchyRoot(p.getWorld().getName());
            if(!config.getString("world-game-modes."+root,"").equalsIgnoreCase(id)){
                setWorldGameMode(p,new String[]{root,"setarmodojogo",id});
                if(!config.getString("world-game-modes."+root,"").equalsIgnoreCase(id))return true;
            }
            saveLocation(path+".destination",p.getLocation());config.set(path+".enabled",true);if(save())tell(p,"Destino de "+id+" salvo e ativado.");return true;
        }
        if(action.equals("desativar")&&args.length==2){config.set(path+".enabled",false);if(save())tell(p,"Modo marcado como Em breve.");return true;}
        help(p);return true;
    }
    private boolean validId(String id){return id.matches("[a-z0-9_-]{1,32}");}
    private void help(Player p){tell(p,"/modos • /modos ir <id> • /modos listar • /modos bussola • /lobby");if(p.hasPermission("orbitlobby.manage"))tell(p,"/setlobby • /modos adicionar <id> <nome> • /modos set <id> • /modos desativar <id> • /modos reload • /mundo <mundo> setarmodojogo <modo> • /mundo <modo> spawnpoint");}
    boolean worldCommand(CommandSender sender,String[] args){
        if(!(sender instanceof Player p)){sender.sendMessage("Use este comando dentro do jogo.");return true;}
        if(!manage(p))return true;
        if(args.length==2&&args[1].equalsIgnoreCase("spawnpoint"))return setModeSpawnPoint(p,args[0]);
        if(args.length>=3&&List.of("regra","gamerule").contains(args[0].toLowerCase(Locale.ROOT)))return ((OrbitAdmin)plugin).runGameRule(sender,Arrays.copyOfRange(args,1,args.length));
        if(args.length==4&&Bukkit.getWorld(args[0])!=null&&List.of("regra","gamerule").contains(args[1].toLowerCase(Locale.ROOT)))return ((OrbitAdmin)plugin).runGameRule(sender,new String[]{args[2],args[3],args[0]});
        if(args.length==3&&Bukkit.getWorld(args[0])!=null&&args[1].equalsIgnoreCase("luz"))return ((OrbitAdmin)plugin).worldRules().command(sender,"luz",new String[]{args[2],args[0]});
        if(args.length>=3&&args[1].equalsIgnoreCase("setarmodojogo"))return setWorldGameMode(p,args);
        if(args.length>=1&&args[0].equalsIgnoreCase("listar"))return listWorlds(p,args);
        if(args.length>=2&&args[0].equalsIgnoreCase("deletar"))return deleteWorld(p,args);
        if(args.length>=2&&args[0].equalsIgnoreCase("dimensao"))return deleteDimension(p,args);
        if(args.length>=2&&args[0].equalsIgnoreCase("sub"))return createSubworld(p,args);
        if(args.length==3&&args[0].equalsIgnoreCase("vincular"))return linkWorld(p,args[1],args[2]);
        if(args.length>=3&&args[0].equalsIgnoreCase("dimensoes"))return addDimensions(p,args);
        String destination=null;
        if(args.length==2&&args[0].equalsIgnoreCase("tp"))destination=args[1];
        else if(args.length==2&&args[1].equalsIgnoreCase("tp"))destination=args[0];
        else if(args.length==1&&!List.of("listar","criarnovo","dimensoes","deletar","sub","vincular").contains(args[0].toLowerCase(Locale.ROOT)))destination=args[0];
        if(destination!=null){
            World world=Bukkit.getWorld(destination);
            if(world==null){tell(p,"Mundo não carregado. Consulte /mundo listar.");return true;}
            teleport(p,world.getSpawnLocation());return true;
        }
        if(args.length<3||!args[0].equalsIgnoreCase("criarnovo")){tell(p,"Use /mundo listar, /mundo <modo> spawnpoint, /mundo <mundo> setarmodojogo <modo>, /mundo <mundo> luz <on|off|status>, /mundo gamerule <regra> <valor> [mundo], /mundo sub criar <pai> <nome> <tipo>, /mundo vincular <pai> <filho> ou /mundo deletar <mundo>.");return true;}
        String id=args[1].toLowerCase(Locale.ROOT),type=args[2].toLowerCase(Locale.ROOT);
        if(!validId(id)){tell(p,"Nome inválido. Use letras minúsculas, números, _ ou -; máximo 32 caracteres.");return true;}
        File folder=new File(plugin.getDataFolder().getParentFile().getParentFile(),id);
        if(Bukkit.getWorld(id)!=null||folder.exists()){tell(p,"Já existe mundo ou pasta com esse nome. Nada foi sobrescrito.");return true;}
        WorldType worldType=switch(type){case "normal"->WorldType.NORMAL;case "amplified","amplificado"->WorldType.AMPLIFIED;case "flat","plano"->WorldType.FLAT;case "vazio","void"->WorldType.NORMAL;default->null;};
        if(worldType==null){tell(p,"Tipo aceito: normal, amplified, flat ou vazio.");return true;}
        Set<String> requested=new LinkedHashSet<>();
        for(int i=3;i<args.length;i++){
            String option=args[i].toLowerCase(Locale.ROOT);
            if(!List.of("nether","end").contains(option)){tell(p,"Dimensões aceitas: nether e end. Exemplo: /mundo criarnovo survival normal nether end.");return true;}
            if(!requested.add(option)){tell(p,"Parâmetro repetido: "+option+".");return true;}
        }
        if(dimensionExists(id)){tell(p,"Já existe mundo ou pasta com esse nome. Nada foi sobrescrito.");return true;}
        for(String dimension:requested){String child=dimensionName(id,dimension);if(dimensionExists(child)){tell(p,"Já existe mundo ou pasta para a dimensão "+child+". Nada foi sobrescrito.");return true;}}
        tell(p,"Criando mundo "+id+" ("+type+"). A criação pode levar alguns minutos.");
        try{
            WorldCreator creator=WorldCreator.ofKey(NamespacedKey.minecraft(id)).type(worldType).generateStructures(true);
            if(type.equals("vazio")||type.equals("void"))creator.generator(new EmptyGenerator());
            World created=Bukkit.createWorld(creator);
            if(created==null){tell(p,"Paper não conseguiu criar o mundo. Consulte o console.");return true;}
            config.set("world-dimensions."+id+".managed",true);
            config.set("world-hierarchy."+id+".environment",World.Environment.NORMAL.name());
            for(String dimension:requested){
                World child=createDimension(id,dimension);
                if(child==null){tell(p,"Mundo principal criado, mas dimensão "+dimension+" falhou. Consulte o console; o mundo não foi apagado.");save();return true;}
                config.set("world-dimensions."+id+"."+dimension,child.getName());
                registerChild(id,child);
            }
            if(id.equals("lobby")){
                saveLocation("lobby",created.getSpawnLocation());config.set("join-at-lobby",true);initialLobbySpawn=created.getSpawnLocation().clone();joinAtLobby=true;
                tell(p,"Mundo lobby criado e definido como entrada do servidor.");
            }else if(id.equals("survival")){
                config.set("modes.survival.name","Survival");config.set("modes.survival.icon","GRASS_BLOCK");
                if(!config.contains("mode-inventory-profiles.survival"))config.set("mode-inventory-profiles.survival",initialModeProfile("survival",created));
                config.set("world-game-modes."+id,"survival");
                saveLocation("modes.survival.destination",created.getSpawnLocation());config.set("modes.survival.enabled",true);
                tell(p,"Mundo Survival criado e ativado no seletor.");
            }else{
                tell(p,"Mundo criado sem modo associado. Vincule com /mundo "+id+" setarmodojogo <modo>.");
            }
            if(!save())tell(p,"Erro ao salvar lobby.yml. Consulte o console antes de reiniciar.");
            else tell(p,requested.isEmpty()?"Portais do mundo ficarão desativados.":"Dimensões vinculadas: "+String.join(", ",requested)+".");
            teleport(p,created.getSpawnLocation());return true;
        }catch(Exception ex){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha criando mundo "+id,ex);tell(p,"Falha criando mundo. Consulte o console.");return true;}
    }
    private boolean setWorldGameMode(Player player,String[] args){
        if(args.length<3){tell(player,"Use /mundo <mundo> setarmodojogo <modo>.");return true;}
        World world=Bukkit.getWorld(args[0]);
        if(world==null){tell(player,"Mundo não carregado: "+args[0]+".");return true;}
        if(world.getEnvironment()!=World.Environment.NORMAL){tell(player,"Associe o modo ao mundo principal Overworld; Nether e End herdam o modo dele.");return true;}
        String root=hierarchyRoot(world.getName());
        if(!root.equalsIgnoreCase(world.getName())){tell(player,"Esse mundo já é submundo de "+root+". Associe o modo ao mundo principal.");return true;}
        Location lobby=location("lobby");
        if(isLobbyWorld(world)||(lobby!=null&&lobby.getWorld().equals(world))){tell(player,"O mundo do lobby não pode receber um modo de jogo.");return true;}
        String requested=String.join(" ",Arrays.copyOfRange(args,2,args.length)).trim();
        String mode=modeIds().stream().filter(id->id.equalsIgnoreCase(requested)
            ||foldMode(config.getString("modes."+id+".name",id)).equals(foldMode(requested)))
            .findFirst().orElse(null);
        if(mode==null){tell(player,"Modo não reconhecido. Opções: "+String.join(", ",modeIds())+".");return true;}

        String assignmentPath="world-game-modes."+world.getName();
        String profilePath="mode-inventory-profiles."+mode;
        String modePath="modes."+mode;
        Object oldAssignment=config.get(assignmentPath),oldProfile=config.get(profilePath),oldEnabled=config.get(modePath+".enabled");
        boolean hadEnabled=config.contains(modePath+".enabled");
        Location oldDestination=location(modePath+".destination");
        String destinationRoot=oldDestination==null?null:hierarchyRoot(oldDestination.getWorld().getName());
        String destinationMode=destinationRoot==null?null:config.getString("world-game-modes."+destinationRoot);
        boolean destinationConflict=destinationMode!=null&&!destinationMode.equalsIgnoreCase(mode);
        boolean assignDestination=!ready(mode)||destinationConflict;
        String sharedProfile=(String)oldProfile;
        if(sharedProfile==null||sharedProfile.isBlank())sharedProfile=initialModeProfile(mode,world);

        config.set(assignmentPath,mode);
        if(oldProfile==null||String.valueOf(oldProfile).isBlank())config.set(profilePath,sharedProfile);
        if(assignDestination){
            saveLocation(modePath+".destination",world.getSpawnLocation());
            config.set(modePath+".enabled",true);
        }
        if(!save()){
            restoreWorldModeConfig(assignmentPath,oldAssignment,profilePath,oldProfile,modePath,oldDestination,oldEnabled,hadEnabled,assignDestination);
            tell(player,"Não foi possível salvar a associação. Nenhuma alteração foi aplicada.");return true;
        }

        List<World> affected=Bukkit.getWorlds().stream().filter(w->hierarchyRoot(w.getName()).equalsIgnoreCase(root)).toList();
        if(!((OrbitAdmin)plugin).worldModeProfilesChanged(affected)){
            restoreWorldModeConfig(assignmentPath,oldAssignment,profilePath,oldProfile,modePath,oldDestination,oldEnabled,hadEnabled,assignDestination);
            if(!save())plugin.getLogger().severe("Falha revertendo associação de modo para "+world.getName()+"; verifique lobby.yml.");
            tell(player,"Associação cancelada: não foi possível salvar todos os inventários online. Itens foram mantidos.");return true;
        }
        tell(player,"Mundo "+world.getName()+" associado ao modo "+config.getString(modePath+".name",mode)+". Inventários serão compartilhados entre os mundos desse modo.");
        if(assignDestination)tell(player,"Esse mundo também virou a entrada do modo no seletor.");
        else {
            Location destination=location(modePath+".destination");
            if(destination!=null&&!destination.getWorld().equals(world))tell(player,"Entrada do seletor continua em "+destination.getWorld().getName()+". Para trocar, vá ao novo ponto e use /modos set "+mode+".");
        }
        return true;
    }
    private String initialModeProfile(String mode,World target){
        for(World candidate:Bukkit.getWorlds()){
            String candidateRoot=hierarchyRoot(candidate.getName());
            if(config.getString("world-game-modes."+candidateRoot,"").equalsIgnoreCase(mode))return inventoryGroup(candidate);
        }
        Location destination=location("modes."+mode+".destination");
        if(destination!=null){
            String destinationRoot=hierarchyRoot(destination.getWorld().getName());
            String destinationMode=config.getString("world-game-modes."+destinationRoot);
            if(destinationMode==null||destinationMode.equalsIgnoreCase(mode))return inventoryGroup(destination.getWorld());
        }
        return rawInventoryGroup(hierarchyRoot(target.getName()));
    }
    private void restoreWorldModeConfig(String assignmentPath,Object oldAssignment,String profilePath,Object oldProfile,
                                        String modePath,Location oldDestination,Object oldEnabled,boolean hadEnabled,boolean restoreDestination){
        config.set(assignmentPath,oldAssignment);config.set(profilePath,oldProfile);
        if(restoreDestination){
            config.set(modePath+".destination",null);
            if(oldDestination!=null)saveLocation(modePath+".destination",oldDestination);
            config.set(modePath+".enabled",hadEnabled?oldEnabled:null);
        }
    }
    private String foldMode(String value){return value.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_-]+","");}
    private void registerChild(String parent,World child){
        config.set("world-hierarchy."+child.getName()+".parent",parent);
        config.set("world-hierarchy."+child.getName()+".environment",child.getEnvironment().name());
        if(child.getEnvironment()==World.Environment.NORMAL)config.set("world-dimensions."+child.getName()+".managed",true);
    }
    private String parentOf(String world){
        String parent=config.getString("world-hierarchy."+world+".parent");
        if(parent!=null)return parent;
        for(String type:List.of("nether","end")){parent=parentForDimension(world,type);if(parent!=null)return parent;}
        return null;
    }
    private List<String> childrenOf(String parent){
        ConfigurationSection hierarchy=config.getConfigurationSection("world-hierarchy");
        if(hierarchy==null)return List.of();
        List<String> children=new ArrayList<>();
        for(String candidate:hierarchy.getKeys(false))if(parent.equals(config.getString("world-hierarchy."+candidate+".parent")))children.add(candidate);
        children.sort(String.CASE_INSENSITIVE_ORDER);return children;
    }
    private boolean listWorlds(Player p,String[] args){
        if(args.length==1){
            List<World> roots=Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL&&parentOf(w.getName())==null).sorted(Comparator.comparing(World::getName,String.CASE_INSENSITIVE_ORDER)).toList();
            if(roots.isEmpty()){tell(p,"Nenhum mundo principal carregado.");return true;}
            tell(p,"Mundos principais:");for(World world:roots)tell(p,"• "+world.getName()+" ("+world.getEnvironment()+")");
            tell(p,"Use /mundo listar <mundo> para ver submundos.");return true;
        }
        if(args.length!=2){tell(p,"Use /mundo listar [mundo].");return true;}
        World root=Bukkit.getWorld(args[1]);if(root==null){tell(p,"Mundo não carregado: "+args[1]+".");return true;}
        Set<String> visited=new HashSet<>();tell(p,"Grupo de mundos: "+root.getName());listWorldTree(p,root.getName(),0,visited);return true;
    }
    private void listWorldTree(Player p,String name,int depth,Set<String> visited){
        if(!visited.add(name))return;
        World world=Bukkit.getWorld(name);String state=world==null?"descarregado":world.getEnvironment().name();
        tell(p,"  ".repeat(depth)+"- "+name+" ("+state+")");
        for(String child:childrenOf(name))listWorldTree(p,child,depth+1,visited);
    }
    private boolean createSubworld(Player p,String[] args){
        if(args.length<5||!args[1].equalsIgnoreCase("criar")){tell(p,"Use /mundo sub criar <pai> <nome> <tipo> [nether] [end].");return true;}
        String parent=args[2].toLowerCase(Locale.ROOT),id=args[3].toLowerCase(Locale.ROOT),type=args[4].toLowerCase(Locale.ROOT);
        World parentWorld=Bukkit.getWorld(parent);
        if(parentWorld==null||parentWorld.getEnvironment()!=World.Environment.NORMAL){tell(p,"Mundo pai precisa estar carregado e ser um Overworld.");return true;}
        if(!validId(id)){tell(p,"Nome inválido. Use letras minúsculas, números, _ ou -; máximo 32 caracteres.");return true;}
        if(dimensionExists(id)){tell(p,"Já existe mundo ou pasta com esse nome. Nada foi sobrescrito.");return true;}
        WorldType worldType=switch(type){case "normal"->WorldType.NORMAL;case "amplified","amplificado"->WorldType.AMPLIFIED;case "flat","plano"->WorldType.FLAT;case "vazio","void"->WorldType.NORMAL;default->null;};
        if(worldType==null){tell(p,"Tipo aceito: normal, amplified, flat ou vazio.");return true;}
        Set<String> requested=new LinkedHashSet<>();
        for(int i=5;i<args.length;i++){
            String option=args[i].toLowerCase(Locale.ROOT);
            if(!List.of("nether","end").contains(option)){tell(p,"Dimensões aceitas: nether e end.");return true;}
            if(!requested.add(option)){tell(p,"Parâmetro repetido: "+option+".");return true;}
        }
        for(String dimension:requested)if(dimensionExists(dimensionName(id,dimension))){tell(p,"Já existe mundo ou pasta para "+dimensionName(id,dimension)+".");return true;}
        try{
            WorldCreator creator=WorldCreator.ofKey(NamespacedKey.minecraft(id)).type(worldType).generateStructures(true);
            if(type.equals("vazio")||type.equals("void"))creator.generator(new EmptyGenerator());
            World child=Bukkit.createWorld(creator);if(child==null){tell(p,"Paper não conseguiu criar submundo. Consulte o console.");return true;}
            config.set("world-dimensions."+id+".managed",true);config.set("world-hierarchy."+id+".parent",parent);config.set("world-hierarchy."+id+".environment",World.Environment.NORMAL.name());
            for(String dimension:requested){World sub=createDimension(id,dimension);if(sub==null){save();tell(p,"Submundo criado, mas dimensão "+dimension+" falhou. Consulte o console.");return true;}config.set("world-dimensions."+id+"."+dimension,sub.getName());registerChild(id,sub);}
            if(save()){tell(p,"Submundo "+id+" vinculado a "+parent+".");if(!requested.isEmpty())tell(p,"Dimensões: "+String.join(", ",requested)+".");teleport(p,child.getSpawnLocation());}
            else tell(p,"Submundo criado, mas configuração não salvou. Consulte o console.");
        }catch(Exception ex){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha criando submundo "+id,ex);tell(p,"Falha criando submundo. Consulte o console.");}
        return true;
    }
    private boolean linkWorld(Player p,String parent,String child){
        parent=parent.toLowerCase(Locale.ROOT);child=child.toLowerCase(Locale.ROOT);World parentWorld=Bukkit.getWorld(parent),childWorld=Bukkit.getWorld(child);
        if(parentWorld==null||childWorld==null||parentWorld.getEnvironment()!=World.Environment.NORMAL||childWorld.getEnvironment()!=World.Environment.NORMAL){tell(p,"Pai e submundo precisam estar carregados e ser Overworlds.");return true;}
        if(parent.equals(child)){tell(p,"Um mundo não pode ser submundo dele mesmo.");return true;}
        String existing=parentOf(child);if(existing!=null&&!existing.equals(parent)){tell(p,"Esse mundo já pertence ao grupo "+existing+". Desvincule antes de mover.");return true;}
        String ancestor=parent;Set<String> visited=new HashSet<>();
        while(ancestor!=null&&visited.add(ancestor)){if(ancestor.equals(child)){tell(p,"Vínculo criaria um ciclo. Operação cancelada.");return true;}ancestor=parentOf(ancestor);}
        config.set("world-hierarchy."+child+".parent",parent);config.set("world-hierarchy."+child+".environment",World.Environment.NORMAL.name());config.set("world-dimensions."+child+".managed",true);
        if(save())tell(p,child+" agora é submundo de "+parent+".");return true;
    }
    private Set<String> groupNames(String root){
        Set<String> names=new LinkedHashSet<>();collectGroup(root,names);return names;
    }
    private void collectGroup(String name,Set<String> names){if(!names.add(name))return;for(String child:childrenOf(name))collectGroup(child,names);}
    private boolean deleteWorld(Player p,String[] args){
        String root=args[1].toLowerCase(Locale.ROOT);World rootWorld=Bukkit.getWorld(root);
        if(rootWorld==null){tell(p,"Mundo não carregado: "+root+".");return true;}
        if(args.length==2){Set<String> names=groupNames(root);tell(p,"Grupo que será apagado: "+String.join(", ",names));tell(p,"Isso apaga os mapas e dados listados. Confirme com /mundo deletar "+root+" confirmar.");return true;}
        if(args.length!=3||!args[2].equalsIgnoreCase("confirmar")){tell(p,"Use /mundo deletar <mundo> e depois /mundo deletar <mundo> confirmar.");return true;}
        Set<String> names=groupNames(root);String lobbyId=config.getString("lobby.world");
        List<World> worlds=new ArrayList<>();
        for(String name:names){
            World world=Bukkit.getWorld(name);if(world==null){tell(p,"Grupo contém mundo descarregado: "+name+". Nada foi apagado.");return true;}
            if(world.getKey().equals(NamespacedKey.minecraft("overworld"))||world.getKey().equals(NamespacedKey.minecraft("the_nether"))||world.getKey().equals(NamespacedKey.minecraft("the_end"))){tell(p,"Mundos padrão do servidor são protegidos.");return true;}
            if(lobbyId!=null&&world.getUID().toString().equals(lobbyId)){tell(p,"Lobby atual é protegido. Mude o lobby antes de apagar esse grupo.");return true;}
            if(!world.getPlayers().isEmpty()||p.getWorld().equals(world)){tell(p,"Mova todos os jogadores para fora de "+name+" antes de apagar.");return true;}
            Path folder=dimensionFolder(world);
            if(folder==null||Files.isSymbolicLink(folder)){tell(p,"Caminho do mundo fora da pasta segura. Nada foi apagado.");return true;}
            worlds.add(world);
        }
        Collections.reverse(worlds);
        for(World world:worlds)if(!Bukkit.unloadWorld(world,true)){tell(p,"Paper não conseguiu descarregar "+world.getName()+". Nenhum arquivo foi removido.");return true;}
        try{
            for(World world:worlds)deleteWorldFolder(dimensionFolder(world));
        }catch(IOException ex){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha apagando grupo de mundos "+root,ex);tell(p,"Falha ao apagar arquivos; consulte o console antes de reiniciar.");return true;}
        for(String name:names){
            ConfigurationSection owners=config.getConfigurationSection("world-dimensions");
            if(owners!=null)for(String owner:new ArrayList<>(owners.getKeys(false)))for(String dimension:List.of("nether","end"))if(name.equals(config.getString("world-dimensions."+owner+"."+dimension)))config.set("world-dimensions."+owner+"."+dimension,null);
            config.set("world-hierarchy."+name,null);config.set("world-dimensions."+name,null);config.set("world-game-modes."+name,null);
            ConfigurationSection modes=config.getConfigurationSection("modes");if(modes!=null)for(String id:modes.getKeys(false))if(name.equals(config.getString("modes."+id+".destination.world-name"))){config.set("modes."+id+".enabled",false);config.set("modes."+id+".destination",null);}
        }
        if(save())tell(p,"Grupo "+root+" e seus submundos foram apagados.");else tell(p,"Mundos apagados, mas configuração não salvou. Consulte o console.");return true;
    }
    private Path dimensionFolder(World world){
        Path dimensions=dimensionsRoot();
        NamespacedKey key=world.getKey();Path target=dimensions.resolve(key.getNamespace()).resolve(key.getKey()).normalize();
        if(!target.startsWith(dimensions)||target.equals(dimensions)||target.getParent()==null||!target.getParent().getParent().equals(dimensions))return null;
        return target;
    }
    private Path dimensionsRoot(){
        Properties properties=new Properties();File serverRoot=Bukkit.getWorldContainer();
        try(FileInputStream input=new FileInputStream(new File(serverRoot,"server.properties"))){properties.load(input);}catch(Exception ignored){}
        return new File(new File(serverRoot,properties.getProperty("level-name","world")),"dimensions").toPath().toAbsolutePath().normalize();
    }
    private void deleteWorldFolder(Path folder)throws IOException{
        if(folder==null)throw new IOException("Caminho de mundo recusado.");
        Path target=folder.toAbsolutePath().normalize();
        Path dimensions=dimensionsRoot();
        if(!target.startsWith(dimensions)||target.equals(dimensions)||target.getParent()==null||!target.getParent().getParent().equals(dimensions)||Files.isSymbolicLink(target))throw new IOException("Caminho recusado: "+target);
        if(!Files.exists(target))return;
        Files.walkFileTree(target,new SimpleFileVisitor<>(){
            @Override public FileVisitResult visitFile(Path file,BasicFileAttributes attrs)throws IOException{Files.delete(file);return FileVisitResult.CONTINUE;}
            @Override public FileVisitResult postVisitDirectory(Path dir,IOException error)throws IOException{if(error!=null)throw error;Files.delete(dir);return FileVisitResult.CONTINUE;}
        });
    }
    private boolean deleteDimension(Player p,String[] args){
        if(args.length<4||args.length>5||!args[1].equalsIgnoreCase("deletar")){tell(p,"Use /mundo dimensao deletar <mundo> <nether|end>.");return true;}
        String parent=args[2].toLowerCase(Locale.ROOT),dimension=args[3].toLowerCase(Locale.ROOT);
        if(!validId(parent)||!List.of("nether","end").contains(dimension)){tell(p,"Informe um mundo válido e a dimensão nether ou end.");return true;}
        World parentWorld=Bukkit.getWorld(parent);
        if(parentWorld==null||parentWorld.getEnvironment()!=World.Environment.NORMAL){tell(p,"O mundo principal precisa estar carregado e ser Overworld.");return true;}
        String childName=config.getString("world-dimensions."+parent+"."+dimension);
        if(childName==null||childName.isBlank()){tell(p,"Esse mundo não tem dimensão "+dimension+" vinculada.");return true;}
        World child=Bukkit.getWorld(childName);
        if(child==null){tell(p,"A dimensão "+childName+" não está carregada. Nada foi apagado.");return true;}
        World.Environment expected=dimension.equals("nether")?World.Environment.NETHER:World.Environment.THE_END;
        if(child.getEnvironment()!=expected||child.getKey().equals(NamespacedKey.minecraft("overworld"))||child.getKey().equals(NamespacedKey.minecraft("the_nether"))||child.getKey().equals(NamespacedKey.minecraft("the_end"))){tell(p,"Essa dimensão não corresponde ao vínculo ou é protegida.");return true;}
        if(!childrenOf(childName).isEmpty()){tell(p,"A dimensão tem submundos vinculados: "+String.join(", ",childrenOf(childName))+". Remova esses vínculos primeiro.");return true;}
        String lobbyId=config.getString("lobby.world");
        if(lobbyId!=null&&child.getUID().toString().equals(lobbyId)){tell(p,"Essa dimensão contém o lobby atual. Mude o lobby antes de apagá-la.");return true;}
        ConfigurationSection modes=config.getConfigurationSection("modes");
        if(modes!=null)for(String id:modes.getKeys(false))if(childName.equals(config.getString("modes."+id+".destination.world-name"))){tell(p,"A dimensão é destino do modo "+id+". Atualize esse destino antes de apagá-la.");return true;}
        if(!child.getPlayers().isEmpty()){tell(p,"Mova todos os jogadores para fora de "+childName+" antes de apagá-la.");return true;}
        Path folder=dimensionFolder(child);
        if(folder==null||Files.isSymbolicLink(folder)){tell(p,"Caminho da dimensão fora da pasta segura. Nada foi apagado.");return true;}
        if(args.length==4){tell(p,"Dimensão que será apagada: "+childName+" ("+folder+"). Isso remove o mapa e os dados dela.");tell(p,"Confirme com /mundo dimensao deletar "+parent+" "+dimension+" confirmar.");return true;}
        if(!args[4].equalsIgnoreCase("confirmar")){tell(p,"Confirme com /mundo dimensao deletar "+parent+" "+dimension+" confirmar.");return true;}
        if(!Bukkit.unloadWorld(child,true)){tell(p,"O servidor não conseguiu descarregar "+childName+". Nada foi apagado.");return true;}
        try{deleteWorldFolder(folder);}
        catch(IOException error){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha apagando dimensão "+childName,error);tell(p,"Falha ao apagar os arquivos da dimensão; consulte o console antes de recriá-la.");return true;}
        config.set("world-dimensions."+parent+"."+dimension,null);
        config.set("world-hierarchy."+childName,null);config.set("world-dimensions."+childName,null);
        if(save())tell(p,"Dimensão "+childName+" apagada. Para recriá-la, use /mundo dimensoes "+parent+" "+dimension+".");
        else tell(p,"Mapa apagado, mas a configuração não salvou. Consulte o console antes de reiniciar.");
        return true;
    }
    private String dimensionName(String parent,String dimension){return parent+(dimension.equals("nether")?"_nether":"_the_end");}
    private boolean dimensionExists(String name){
        if(Bukkit.getWorld(name)!=null)return true;
        File serverRoot=Bukkit.getWorldContainer();
        if(new File(serverRoot,name).exists())return true;
        Properties properties=new Properties();
        try(FileInputStream input=new FileInputStream(new File(serverRoot,"server.properties"))){properties.load(input);}catch(Exception ignored){}
        String level=properties.getProperty("level-name","world");
        return new File(new File(new File(new File(serverRoot,level),"dimensions"),"minecraft"),name).exists();
    }
    private World createDimension(String parent,String dimension){
        String name=dimensionName(parent,dimension);
        World.Environment environment=dimension.equals("nether")?World.Environment.NETHER:World.Environment.THE_END;
        try{return Bukkit.createWorld(WorldCreator.ofKey(NamespacedKey.minecraft(name)).environment(environment).type(WorldType.NORMAL));}
        catch(Exception ex){plugin.getLogger().log(java.util.logging.Level.SEVERE,"Falha criando dimensão "+name,ex);return null;}
    }
    private boolean addDimensions(Player p,String[] args){
        if(args.length<3){tell(p,"Use /mundo dimensoes <mundo> [nether] [end].");return true;}
        String parent=args[1].toLowerCase(Locale.ROOT);World world=Bukkit.getWorld(parent);
        if(world==null||world.getEnvironment()!=World.Environment.NORMAL){tell(p,"Mundo principal não carregado ou não é Overworld: "+parent+".");return true;}
        Set<String> requested=new LinkedHashSet<>();
        for(int i=2;i<args.length;i++){
            String option=args[i].toLowerCase(Locale.ROOT);
            if(!List.of("nether","end").contains(option)){tell(p,"Dimensões aceitas: nether e end.");return true;}
            if(!requested.add(option)){tell(p,"Parâmetro repetido: "+option+".");return true;}
        }
        for(String dimension:requested){
            String existing=config.getString("world-dimensions."+parent+"."+dimension);
            if(existing!=null){tell(p,"Essa dimensão já está vinculada: "+existing+".");return true;}
            String name=dimensionName(parent,dimension);
            if(dimensionExists(name)){tell(p,"Já existe mundo ou pasta para "+name+". Nada foi sobrescrito.");return true;}
        }
        config.set("world-dimensions."+parent+".managed",true);
        for(String dimension:requested){
            World child=createDimension(parent,dimension);
            if(child==null){save();tell(p,"Falha criando "+dimension+". Consulte o console; dimensões já criadas foram preservadas.");return true;}
            config.set("world-dimensions."+parent+"."+dimension,child.getName());
            registerChild(parent,child);
        }
        if(save())tell(p,"Dimensões criadas e vinculadas a "+parent+": "+String.join(", ",requested)+".");
        else tell(p,"Dimensões carregadas, mas falhou ao salvar lobby.yml. Consulte o console.");
        return true;
    }
    private String parentForDimension(String name,String dimension){
        ConfigurationSection worlds=config.getConfigurationSection("world-dimensions");if(worlds==null)return null;
        for(String parent:worlds.getKeys(false))if(name.equals(config.getString("world-dimensions."+parent+"."+dimension)))return parent;
        return null;
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void routeDimensionPortal(PlayerPortalEvent e){
        if(isLobbyWorld(e.getFrom().getWorld())){e.setCancelled(true);return;}
        PlayerTeleportEvent.TeleportCause cause=e.getCause();String dimension=cause==PlayerTeleportEvent.TeleportCause.NETHER_PORTAL?"nether":cause==PlayerTeleportEvent.TeleportCause.END_PORTAL?"end":null;
        if(dimension==null)return;
        World source=e.getFrom().getWorld();String sourceName=source.getName();
        String parent=parentForDimension(sourceName,dimension);String targetName;
        if(parent!=null)targetName=parent;
        else if(config.getBoolean("world-dimensions."+sourceName+".managed",false))targetName=config.getString("world-dimensions."+sourceName+"."+dimension);
        else return;
        if(targetName==null){e.setCancelled(true);tell(e.getPlayer(),"Este mundo não possui "+(dimension.equals("nether")?"Nether":"End")+".");return;}
        World target=Bukkit.getWorld(targetName);Location to=e.getTo();
        if(target==null||to==null){e.setCancelled(true);plugin.getLogger().warning("Destino de portal não carregado: "+targetName);return;}
        e.setTo(new Location(target,to.getX(),to.getY(),to.getZ(),to.getYaw(),to.getPitch()));
    }
    private static final class EmptyGenerator extends ChunkGenerator {
        @Override public ChunkData generateChunkData(World world,Random random,int x,int z,BiomeGrid biomes){
            ChunkData data=createChunkData(world);
            if(x==0&&z==0)for(int bx=5;bx<=10;bx++)for(int bz=5;bz<=10;bz++)data.setBlock(bx,79,bz,Material.STONE);
            return data;
        }
        @Override public Location getFixedSpawnLocation(World world,Random random){return new Location(world,8.5,80,8.5);}
    }
    List<String> complete(CommandSender sender,String name,String[] args){
        if(name.equals("mundo")){
            if(!(sender instanceof Player p)||!p.hasPermission("orbitlobby.manage"))return List.of();
            if(args.length==1){List<String> options=new ArrayList<>(List.of("listar","criarnovo","dimensoes","dimensao","sub","vincular","deletar","tp","gamerule","regra"));options.addAll(modeIds());for(World w:Bukkit.getWorlds())options.add(w.getName());return options.stream().filter(s->s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();}
            if(args.length==2&&List.of("gamerule","regra").contains(args[0].toLowerCase(Locale.ROOT)))return Arrays.stream(org.bukkit.GameRule.values()).map(org.bukkit.GameRule::getName).filter(s->s.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==3&&List.of("gamerule","regra").contains(args[0].toLowerCase(Locale.ROOT)))return List.of("true","false","on","off","sim","não").stream().filter(s->s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length==4&&List.of("gamerule","regra").contains(args[0].toLowerCase(Locale.ROOT)))return Bukkit.getWorlds().stream().map(World::getName).filter(s->s.toLowerCase(Locale.ROOT).startsWith(args[3].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&resolveModeId(args[0])!=null)return List.of("spawnpoint").stream().filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&Bukkit.getWorld(args[0])!=null)return List.of("gamerule","regra","setarmodojogo","luz").stream().filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==3&&Bukkit.getWorld(args[0])!=null&&args[1].equalsIgnoreCase("luz"))return List.of("on","off","status").stream().filter(s->s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length==3&&Bukkit.getWorld(args[0])!=null&&args[1].equalsIgnoreCase("setarmodojogo"))return modeIds().stream().filter(s->s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length==3&&Bukkit.getWorld(args[0])!=null&&List.of("gamerule","regra").contains(args[1].toLowerCase(Locale.ROOT)))return Arrays.stream(org.bukkit.GameRule.values()).map(org.bukkit.GameRule::getName).filter(s->s.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length==4&&Bukkit.getWorld(args[0])!=null&&List.of("gamerule","regra").contains(args[1].toLowerCase(Locale.ROOT)))return List.of("true","false","on","off","sim","não").stream().filter(s->s.startsWith(args[3].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&args[0].equalsIgnoreCase("listar"))return Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL).map(World::getName).filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&args[0].equalsIgnoreCase("deletar"))return Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL).map(World::getName).filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==3&&args[0].equalsIgnoreCase("deletar"))return List.of("confirmar");
            if(args.length==2&&args[0].equalsIgnoreCase("dimensao"))return List.of("deletar");
            if(args.length==3&&args[0].equalsIgnoreCase("dimensao")&&args[1].equalsIgnoreCase("deletar"))return Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL).map(World::getName).filter(s->s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length==4&&args[0].equalsIgnoreCase("dimensao")&&args[1].equalsIgnoreCase("deletar"))return List.of("nether","end").stream().filter(s->s.startsWith(args[3].toLowerCase(Locale.ROOT))).toList();
            if(args.length==5&&args[0].equalsIgnoreCase("dimensao")&&args[1].equalsIgnoreCase("deletar"))return List.of("confirmar");
            if(args.length==2&&args[0].equalsIgnoreCase("sub"))return List.of("criar");
            if(args.length==3&&args[0].equalsIgnoreCase("sub")&&args[1].equalsIgnoreCase("criar"))return Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL).map(World::getName).filter(s->s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length==4&&args[0].equalsIgnoreCase("sub")&&args[1].equalsIgnoreCase("criar"))return List.of("prisma","ilha","arena").stream().filter(s->s.startsWith(args[3].toLowerCase(Locale.ROOT))).toList();
            if(args.length==5&&args[0].equalsIgnoreCase("sub")&&args[1].equalsIgnoreCase("criar"))return List.of("normal","amplified","flat","vazio").stream().filter(s->s.startsWith(args[4].toLowerCase(Locale.ROOT))).toList();
            if(args.length==6&&args[0].equalsIgnoreCase("sub")&&args[1].equalsIgnoreCase("criar"))return List.of("nether","end").stream().filter(s->s.startsWith(args[5].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&args[0].equalsIgnoreCase("vincular"))return Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL).map(World::getName).filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==3&&args[0].equalsIgnoreCase("vincular"))return Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL).map(World::getName).filter(s->s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&args[0].equalsIgnoreCase("criarnovo"))return List.of("lobby","survival","skywars").stream().filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&args[0].equalsIgnoreCase("tp"))return Bukkit.getWorlds().stream().map(World::getName).filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&args[1].equalsIgnoreCase("tp"))return Bukkit.getWorlds().stream().map(World::getName).filter(s->s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
            if(args.length==3&&args[0].equalsIgnoreCase("criarnovo"))return List.of("normal","amplified","flat","vazio").stream().filter(s->s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            if(args.length>=4&&args[0].equalsIgnoreCase("criarnovo"))return List.of("nether","end").stream().filter(s->s.startsWith(args[args.length-1].toLowerCase(Locale.ROOT))).toList();
            if(args.length==2&&args[0].equalsIgnoreCase("dimensoes"))return Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL).map(World::getName).filter(s->s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if(args.length>=3&&args[0].equalsIgnoreCase("dimensoes"))return List.of("nether","end").stream().filter(s->s.startsWith(args[args.length-1].toLowerCase(Locale.ROOT))).toList();
            return List.of();
        }
        if(!(sender instanceof Player p)||args.length==0)return List.of();
        if(name.equals("jogar")&&args.length==1){List<String> options=new ArrayList<>(modeIds());options.addAll(List.of("random-kits","criativo","bed-wars","sky-wars","arena-pvp"));return options.stream().distinct().filter(s->s.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))).toList();}
        if(!name.equals("modos"))return List.of();
        List<String> options=new ArrayList<>();
        if(args.length==1){options.addAll(List.of("ir","listar","bussola"));if(p.hasPermission("orbitlobby.manage"))options.addAll(List.of("set","adicionar","desativar","reload"));}
        if(args.length==2&&(args[0].equals("ir")||(p.hasPermission("orbitlobby.manage")&&List.of("set","desativar").contains(args[0]))))options.addAll(modeIds());
        return options.stream().filter(s->s.startsWith(args[args.length-1].toLowerCase(Locale.ROOT))).toList();
    }
    @EventHandler public void initialSpawn(AsyncPlayerSpawnLocationEvent event){
        if(!joinAtLobby)return;
        if(initialLobbySpawn!=null)event.setSpawnLocation(initialLobbySpawn.clone());
    }
    @EventHandler public void join(PlayerJoinEvent e){Bukkit.getScheduler().runTask(plugin,()->{Player p=e.getPlayer();if(p.isOnline())syncCompass(p,true);});}
    @EventHandler public void saveLastSmpOnQuit(PlayerQuitEvent event){saveLastSmpLocation(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void rememberSmpExit(PlayerTeleportEvent event){Location from=event.getFrom(),to=event.getTo();if(to!=null&&to.getWorld()!=null&&"smp".equals(gameMode(from.getWorld()))&&!"smp".equals(gameMode(to.getWorld())))saveSmpLocation(event.getPlayer().getUniqueId(),from);}
    private void saveLastSmpLocation(Player player){if("smp".equals(gameMode(player.getWorld())))saveSmpLocation(player.getUniqueId(),player.getLocation());}
    private void saveSmpLocation(UUID playerId,Location saved){if(saved==null||saved.getWorld()==null||!"smp".equals(gameMode(saved.getWorld())))return;String id=playerId.toString();saveLocation("player-last-smp."+id,saved);config.set("player-last-mode."+id,"smp");initialSmpSpawns.put(playerId,saved.clone());save();}
    @EventHandler public void changed(PlayerChangedWorldEvent e){syncCompass(e.getPlayer(),true);refreshPlayerVisibility();}
    @EventHandler(priority=EventPriority.HIGHEST) public void respawn(PlayerRespawnEvent e){
        Player player=e.getPlayer();
        Location modeSpawn=modeSpawnPoint(gameMode(player.getWorld()));
        if(modeSpawn!=null&&modeSpawn.getWorld()!=null)e.setRespawnLocation(modeSpawn);
        Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline())syncCompass(player,true);});
    }
    @EventHandler public void death(PlayerDeathEvent e){e.getDrops().removeIf(item->isCompass(item)||isVisibilityItem(item)||isRulesItem(item));}
    @EventHandler public void drop(PlayerDropItemEvent e){if(isCompass(e.getItemDrop().getItemStack())||isVisibilityItem(e.getItemDrop().getItemStack())||isRulesItem(e.getItemDrop().getItemStack()))e.setCancelled(true);}
    @EventHandler public void swap(PlayerSwapHandItemsEvent e){if(isCompass(e.getMainHandItem())||isCompass(e.getOffHandItem())||isVisibilityItem(e.getMainHandItem())||isVisibilityItem(e.getOffHandItem())||isRulesItem(e.getMainHandItem())||isRulesItem(e.getOffHandItem()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST) public void interact(PlayerInteractEvent e){
        if(isVisibilityItem(e.getItem())&&(e.getAction()==Action.RIGHT_CLICK_AIR||e.getAction()==Action.RIGHT_CLICK_BLOCK)){
            e.setCancelled(true);if(e.getHand()==EquipmentSlot.HAND&&inLobby(e.getPlayer()))toggleVisibility(e.getPlayer());return;
        }
        if(isRulesItem(e.getItem())){if(e.getAction()==Action.RIGHT_CLICK_AIR||e.getAction()==Action.RIGHT_CLICK_BLOCK){e.setCancelled(true);if(e.getHand()==EquipmentSlot.HAND&&!openDialog(e.getPlayer(),"orbit:rules"))e.getPlayer().openBook(e.getItem());}return;}
        if(!isCompass(e.getItem())||(e.getAction()!=Action.RIGHT_CLICK_AIR&&e.getAction()!=Action.RIGHT_CLICK_BLOCK))return;
        e.setCancelled(true);if(e.getHand()==EquipmentSlot.HAND&&use(e.getPlayer())){if(inLobby(e.getPlayer())){if(!openDialogModes(e.getPlayer())&&!openCustomModeMenu(e.getPlayer()))open(e.getPlayer());}else removeCompass(e.getPlayer());}
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;
        if(e.getView().getTopInventory().getHolder() instanceof Selector menu){
            e.setCancelled(true);if(!menu.owner.equals(p.getUniqueId()))return;
            int slot=e.getRawSlot();String id=menu.destinations.get(slot);
            Bukkit.getScheduler().runTask(plugin,()->{if(!p.isOnline()||p.getOpenInventory().getTopInventory()!=menu.inventory)return;if(slot==49)p.closeInventory();else if(id!=null)goMode(p,id);});return;
        }
        boolean protectedItem=isCompass(e.getCurrentItem())||isCompass(e.getCursor())||isVisibilityItem(e.getCurrentItem())||isVisibilityItem(e.getCursor())||isRulesItem(e.getCurrentItem())||isRulesItem(e.getCursor());
        if(e.getHotbarButton()>=0){ItemStack hotbar=p.getInventory().getItem(e.getHotbarButton());protectedItem|=isCompass(hotbar)||isVisibilityItem(hotbar)||isRulesItem(hotbar);}
        if(protectedItem)e.setCancelled(true);
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Selector||isCompass(e.getOldCursor())||isVisibilityItem(e.getOldCursor())||isRulesItem(e.getOldCursor()))e.setCancelled(true);}
    void close(){
        for(Player p:Bukkit.getOnlinePlayers())saveLastSmpLocation(p);
        if(portalSoundListener!=null&&PacketEvents.getAPI()!=null){try{PacketEvents.getAPI().getEventManager().unregisterListener(portalSoundListener);}catch(Throwable ignored){}portalSoundListener=null;}
        for(Player p:Bukkit.getOnlinePlayers())restoreGravity(p);
        for(Player p:Bukkit.getOnlinePlayers())if(p.getOpenInventory().getTopInventory().getHolder() instanceof Selector)p.closeInventory();
    }
}
