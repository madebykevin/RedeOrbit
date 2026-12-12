package net.redeorbit.admin;

import org.bukkit.*;
import org.bukkit.ban.ProfileBanList;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import me.neznamy.tab.api.TabAPI;
import me.neznamy.tab.api.TabPlayer;
import me.neznamy.tab.api.event.plugin.TabLoadEvent;
import me.neznamy.tab.api.placeholder.PlaceholderManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import io.papermc.paper.chat.ChatRenderer;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.format.TextDecoration;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.File;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class OrbitAdmin extends JavaPlugin implements Listener, TabCompleter {
    private NamespacedKey starKey, preferenceKey, starStoredKey;
    private OrbitLobby lobby;
    private Suspects suspects;
    private ModeStats modeStats;
    private WorldInventories worldInventories;
    private WorldRules worldRules;
    private OrbitCommands orbitCommands;
    private FloatingNameplates nameplates;
    private OrbitEntrances entrances;
    private OrbitPromotions promotions;
    private AdminMode adminMode;
    private StaffHierarchy staffHierarchy;
    private ModerationService moderationService;
    private OrbitChat orbitChat;
    private ModeCommandGuard modeCommandGuard;
    private ResourcePackDelivery resourcePackDelivery;
    private WorldClouds worldClouds;
    private OrbitVoiceExpansion voiceExpansion;
    private FloatingDisplays floatingDisplays;
    private PlayerInventoryViewer inventoryViewer;
    private OrbiesLedger orbiesLedger;
    private File serverListFile;
    private org.bukkit.configuration.file.YamlConfiguration serverListConfig;
    private PlaceholderManager tabPlaceholderManager;
    private final Set<String> modePlaceholders = new LinkedHashSet<>();
    private me.neznamy.tab.api.event.EventHandler<TabLoadEvent> tabLoadHandler;
    private final Set<UUID> vanished = new HashSet<>();
    private final Set<UUID> afkPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Set<String> voicechatDisabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<UUID, org.bukkit.permissions.PermissionAttachment> voicechatRestrictions = new HashMap<>();
    private record Pending(String action, UUID target, String name, String reason, long expires) {}
    private record Button(String action, UUID target) {}
    private static final class Menu implements InventoryHolder {
        Inventory inventory;
        final UUID owner;
        final Map<Integer, Button> buttons = new HashMap<>();
        Menu(UUID owner) { this.owner = owner; }
        public Inventory getInventory() { return inventory; }
    }
    private static Component text(String s) {
        return Component.text(s, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
    }
    void tell(Player p, String message) { p.sendMessage(Component.text("Orbit » ", NamedTextColor.LIGHT_PURPLE).append(text(message))); }
    public Location getModeSpawnPoint(String modeId) { return lobby == null ? null : lobby.modeSpawnPoint(modeId); }
    public boolean setModeSpawnPoint(String modeId, Location location) { return lobby != null && lobby.saveModeSpawnPoint(modeId, location); }
    public String resolveGameMode(World world) { return lobby == null ? null : lobby.gameMode(world); }
    public List<String> getGameModeIds() { return lobby == null ? List.of() : lobby.modeIds(); }
    boolean queueAdminTeleport(Player player,Player destination){return lobby!=null&&lobby.queueAdminTeleport(player,destination);}
    private boolean allowed(Player p, String action) {
        if (staffHierarchy!=null&&staffHierarchy.authority(p)>0&&adminMode!=null&&adminMode.isActive(p)
                &&p.hasPermission("orbitadmin.open")&&p.hasPermission("orbitadmin."+action)) return true;
        tell(p, "Você não tem permissão para esta ação."); return false;
    }
    @Override public void onEnable() {
        saveDefaultConfig();
        serverListFile = new File(getDataFolder(), "server-list.yml");
        if (!serverListFile.exists()) saveResource("server-list.yml", false);
        reloadServerListConfig();
        orbiesLedger = new OrbiesLedger(this);
        orbiesLedger.start();
        getServer().getServicesManager().register(EthersService.class, orbiesLedger, this, org.bukkit.plugin.ServicePriority.Normal);
        getServer().getServicesManager().register(OrbiesService.class, orbiesLedger, this, org.bukkit.plugin.ServicePriority.Normal);
        Objects.requireNonNull(getCommand("eters")).setExecutor(new OrbiesCommand(orbiesLedger));
        voicechatDisabledWorlds.addAll(getConfig().getStringList("voicechat-disabled-worlds"));
        starKey = new NamespacedKey(this, "admin_star");
        preferenceKey = new NamespacedKey(this, "star_seen");
        starStoredKey = new NamespacedKey(this, "admin_star_stored");
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new DeathMessagesPtBr(this), this);
        suspects = new Suspects(this); suspects.enable();
        Objects.requireNonNull(getCommand("denunciar")).setExecutor(suspects);
        Objects.requireNonNull(getCommand("denunciar")).setTabCompleter(suspects);
        for(String name:List.of("admin","gm","kick","ban","tempban","unban","warn","advertir","mute","silenciar","unmute","tp","bring","fly","vanish","spawn","jogadores","bans","lobby","setlobby","modos","jogar","mundo","pvp","build","construirlobby","textura","operm","adminmode","god","flutuante","inventario","clouds","sb","afk","staff"))
            Objects.requireNonNull(getCommand(name)).setTabCompleter(this);
        getServer().getScheduler().runTaskTimer(this,()->afkPlayers.removeIf(id->{Player player=Bukkit.getPlayer(id);if(player==null)return true;player.resetIdleDuration();return false;}),20L*15,20L*15);
        adminMode = new AdminMode(this);
        resourcePackDelivery=new ResourcePackDelivery(this);
        resourcePackDelivery.start();
        worldClouds=new WorldClouds(this,resourcePackDelivery);
        Objects.requireNonNull(getCommand("clouds")).setExecutor(worldClouds);
        getCommand("clouds").setTabCompleter(worldClouds);
        lobby=new OrbitLobby(this);
        modeCommandGuard=new ModeCommandGuard(this,lobby);
        modeStats=new ModeStats(this,lobby);
        Objects.requireNonNull(getCommand("rkstats")).setExecutor(modeStats);
        getCommand("rkstats").setTabCompleter(modeStats);
        floatingDisplays=new FloatingDisplays(this);
        Objects.requireNonNull(getCommand("flutuante")).setExecutor(floatingDisplays);
        getCommand("flutuante").setTabCompleter(floatingDisplays);
        inventoryViewer=new PlayerInventoryViewer(this);
        Objects.requireNonNull(getCommand("inventario")).setExecutor(inventoryViewer);
        getCommand("inventario").setTabCompleter(inventoryViewer);
        worldInventories=new WorldInventories(this,lobby);
        worldRules=new WorldRules(this);
        orbitCommands=new OrbitCommands(this);
        for(String name:List.of("dar","speed","flyspeed","gfly","regra","fome","dano","luz","curar","comida","hora","clima","reparar","bauender","orbit")){
            Objects.requireNonNull(getCommand(name)).setExecutor(orbitCommands);
            getCommand(name).setTabCompleter(orbitCommands);
        }
        entrances=new OrbitEntrances(this);
        setupCustomMenuModeCounts();
        setupTabPlaceholders();
        getServer().getScheduler().runTaskTimer(this,()->{
            try {
                if (TabAPI.getInstance()!=null && TabAPI.getInstance().getPlaceholderManager().getPlaceholder("%orbit_category_sandbox%") == null)
                    setupTabPlaceholders();
            } catch (Throwable ignored) { }
        },40L,40L);
        if(Bukkit.getPluginManager().getPlugin("TAB")!=null){
            tabLoadHandler=event->setupTabPlaceholders();
            TabAPI.getInstance().getEventBus().register(TabLoadEvent.class,tabLoadHandler);
        }
        if(Bukkit.getPluginManager().getPlugin("LuckPerms")!=null)promotions=new OrbitPromotions(this);
        nameplates=new FloatingNameplates(this);
        if(Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")){
            voiceExpansion=new OrbitVoiceExpansion(this);
            voiceExpansion.register();
        }
        getServer().getScheduler().runTask(this, () -> {
            if (Bukkit.getPluginManager().isPluginEnabled("FancyHolograms") && RankingHolograms.seed(this))
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "fancyholograms reload");
            setupPermissions();
            setupStatsPermissions();
            setupRoleCommandsAndVoice();
            if(Bukkit.getPluginManager().getPlugin("LuckPerms")!=null){staffHierarchy=new StaffHierarchy(this);staffHierarchy.initialize();moderationService=new ModerationService(this,staffHierarchy);}
            orbitChat=new OrbitChat(this,lobby,moderationService);
            for(String name:List.of("g","tell","r","anunciar","anuncios","orbitchat")){
                Objects.requireNonNull(getCommand(name)).setExecutor(orbitChat);
                getCommand(name).setTabCompleter(orbitChat);
            }
            if(!getConfig().getBoolean("lobby-permissions-installed",false)&&Bukkit.getPluginManager().getPlugin("LuckPerms")!=null){
                // StaffHierarchy is the sole source of staff grants; Admin does not manage the lobby.
                getConfig().set("lobby-permissions-installed",true);saveConfig();
            }
            for (Player p : Bukkit.getOnlinePlayers()) { initialStar(p); updateVoicechatPermissions(p); }
        });
        // Build real Bukkit inventories at startup to verify every menu icon and metadata.
        Menu check = menu(UUID.randomUUID(), "Orbit: validação", 27);
        button(check, 0, Material.NETHER_STAR, "Painel", "open", null, "Clique direito para abrir");
        if (!isStar(star())) throw new IllegalStateException("Identificador da estrela inválido");
        getLogger().info("Painel e estrela inicializados. Estrela removível; slot 9 protegido contra substituição.");
    }
    WorldRules worldRules(){return worldRules;}
    ModeStats modeStats(){return modeStats;}
    String categoryOnline(String category){return lobby==null?"0":lobby.categoryOnline(category);}
    boolean voicechatDisabledFor(Player player){return voicechatDisabledWorlds.contains(player.getWorld().getName());}
    boolean worldModeProfilesChanged(List<World> worlds){return worldInventories==null||worldInventories.profilesChanged(worlds);}
    boolean runGameRule(CommandSender sender,String[] args){return orbitCommands.gamerule(sender,args);}
    private void setupPermissions() {
        if (getConfig().getBoolean("setup-luckperms", true)) {
            getConfig().set("setup-luckperms", false);
            saveConfig();
        }
    }
    private void setupStatsPermissions() {
        if (!getConfig().getBoolean("setup-rkstats-permission-v1", false)
                && Bukkit.getPluginManager().getPlugin("LuckPerms") != null) {
            for (String role : List.of("dono", "admin"))
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "lp group " + role + " permission set orbitadmin.stats.reset true");
            getConfig().set("setup-rkstats-permission-v1", true); saveConfig();
        }
    }
    private void setupRoleCommandsAndVoice(){
        if(Bukkit.getPluginManager().getPlugin("LuckPerms")==null)return;
        getConfig().set("setup-staff-permissions-v2",true);
        if(!getConfig().getBoolean("setup-nametag-permissions",false)){
            for(String role:List.of("dono","gerente","admin","mod","suporte","parceiro","oblivion","quasar","astral","eclipse"))
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"lp group "+role+" permission set orbit.nametag."+role+" true");
            getConfig().set("setup-nametag-permissions",true);
        }
        if(!getConfig().getBoolean("setup-gerente-nametag",false)){
            // Rank creation and permission nodes are configured by StaffHierarchy through the LuckPerms API.
            getConfig().set("setup-gerente-nametag",true);
            saveConfig();
        }
        if(!getConfig().getBoolean("setup-plugin-wildcard-admin-permissions",false)){
            getConfig().set("setup-plugin-wildcard-admin-permissions",true);
            getLogger().info("Permissoes amplas antigas desativadas; hierarquia gerenciada pela API do LuckPerms.");
        }
        if(!getConfig().getBoolean("setup-exclusive-nametag-ranks",false)){
            getConfig().set("setup-exclusive-nametag-ranks",true);
            getLogger().info("Negacoes antigas de nametag desativadas; cada cargo usa o proprio no visual.");
        }
        if(!getConfig().getBoolean("setup-vanilla-admin-commands",false)){
            getConfig().set("setup-vanilla-admin-commands",true);
            getLogger().info("Permissões de comandos vanilla configuradas para dono e admin.");
        }
        if(!getConfig().getBoolean("setup-suspeitos-permissions",false)){
            for(String role:List.of("dono","gerente","admin","mod","suporte"))
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"lp group "+role+" permission set orbitadmin.suspeitos true");
            for(String role:List.of("dono","gerente","admin","mod"))
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"lp group "+role+" permission set orbitadmin.suspeitos.arquivar true");
            getConfig().set("setup-suspeitos-permissions",true);
            getLogger().info("Permissões da lista de suspeitos configuradas para a equipe.");
        }
        if(!getConfig().getBoolean("setup-default-voicechat-permissions",false)){
            for(String node:List.of("voicechat.speak","voicechat.listen","voicechat.groups"))
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"lp group default permission set "+node+" true");
            getConfig().set("setup-default-voicechat-permissions",true);
            getLogger().info("Permissões de voz configuradas para o grupo default.");
        }
        saveConfig();
    }
    /** 999, 1k, 1,5k, 12,3m, 2b: corta (não arredonda) para nunca mostrar mais do que o jogador tem. */
    static String compactNumber(long value){
        long abs=Math.abs(value);
        if(abs<1000)return Long.toString(value);
        String[] suffix={"k","m","b","t"};
        int i=-1;double n=abs;
        while(n>=1000&&i<suffix.length-1){n/=1000;i++;}
        long tenths=(long)Math.floor(n*10);
        String text=tenths%10==0||tenths>=1000?Long.toString(tenths/10):(tenths/10)+","+(tenths%10);
        return (value<0?"-":"")+text+suffix[i];
    }
    private void setupTabPlaceholders(){
        if(Bukkit.getPluginManager().getPlugin("TAB")==null)return;
        try{
            if(tabPlaceholderManager!=null){
                try{
                    for(String placeholder:List.of("%orbit_kills%","%orbit_deaths%","%orbit_playtime%","%orbit_kd%","%orbit_killstreak%","%orbit_rk_level%","%orbit_rk_level_bar%","%orbit_rk_level_progress%","%orbit_orbies%","%orbit_ethers%"))tabPlaceholderManager.unregisterPlaceholder(placeholder);
                    for(String placeholder:modePlaceholders)tabPlaceholderManager.unregisterPlaceholder(placeholder);
                }catch(Throwable ignored){}
            }
            modePlaceholders.clear();
            tabPlaceholderManager=TabAPI.getInstance().getPlaceholderManager();
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_kills%",1000,p->modeStat(p,"kills"));
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_deaths%",1000,p->modeStat(p,"deaths"));
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_playtime%",1000,this::playtime);
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_kd%",1000,this::killDeathRatio);
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_killstreak%",500,this::killStreak);
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_rk_level%",1000,p->randomKitsStat(p,"getLevel"));
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_rk_level_bar%",1000,p->randomKitsStat(p,"getLevelBar"));
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_rk_level_progress%",1000,p->randomKitsStat(p,"getLevelProgress"));
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_ethers%",1000,p->compactNumber(orbiesLedger.balance(p.getUniqueId())));
            Set<String> modes=new LinkedHashSet<>(lobby.modeIds());modes.addAll(List.of("skywars","bedwars","arenapvp","randomkits"));
            for(String id:modes){String placeholder="%orbit_mode_"+id+"%";tabPlaceholderManager.registerPlayerPlaceholder(placeholder,1000,p->lobby.modeOnline(id));modePlaceholders.add(placeholder);}
             for(String category:List.of("sandbox","aventura","minigames")){
                 String placeholder="%orbit_category_"+category+"%";
                 tabPlaceholderManager.registerServerPlaceholder(placeholder,1000,()->lobby.categoryOnline(category));
                 modePlaceholders.add(placeholder);
             }
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_current_mode%",1000,this::currentMode);
            modePlaceholders.add("%orbit_current_mode%");
            tabPlaceholderManager.registerPlayerPlaceholder("%orbit_scoreboard_enabled%",1000,this::scoreboardEnabled);
            modePlaceholders.add("%orbit_scoreboard_enabled%");
        }catch(Throwable ex){getLogger().log(java.util.logging.Level.WARNING,"Não foi possível registrar stats do scoreboard TAB",ex);tabPlaceholderManager=null;}
    }
    private void reloadServerListConfig(){serverListConfig=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(serverListFile);}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void customizeServerListPing(ServerListPingEvent event){
        if(serverListConfig==null||!serverListConfig.getBoolean("enabled",true))return;
        long now=System.currentTimeMillis();long step=Math.max(50,serverListConfig.getLong("animation.frame-ms",180));
        boolean animationEnabled=serverListConfig.getBoolean("animation.enabled",true);long frame=animationEnabled?now/step:0;
        String title=renderPingValue(serverListConfig.getString("title.text","REDE ORBIT"),"title",frame,now,animationEnabled);
        String subtitle=renderPingValue(serverListConfig.getString("subtitle.text","SMP  •  RANDOM KITS  •  SANDBOX"),"subtitle",frame,now,animationEnabled);
        event.setMotd(title+"§r\n"+subtitle+"§r");
    }
    private String renderPingValue(String value,String style,long frame,long now,boolean animationEnabled){
        if(value!=null&&value.contains("%animation:"))return resolvePingAnimations(value,now,animationEnabled);
        return renderPingGradient(value==null?"":value,serverListConfig.getStringList(style+".colors"),frame,serverListConfig.getBoolean(style+".bold",true));
    }
    private String resolvePingAnimations(String value,long now,boolean animationEnabled){
        java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("%animation:([A-Za-z0-9_-]+)%").matcher(value);
        StringBuffer output=new StringBuffer();
        while(matcher.find()){
            String name=matcher.group(1);org.bukkit.configuration.ConfigurationSection animation=serverListConfig.getConfigurationSection(name);
            List<String> frames=animation==null?List.of():animation.getStringList("texts");String replacement=matcher.group();
            if(!frames.isEmpty()){
                long interval=Math.max(50,animation.getLong("change-interval",1000));int index=animationEnabled?(int)((now/interval)%frames.size()):0;
                replacement=pingLegacyText(frames.get(index));
            }
            matcher.appendReplacement(output,java.util.regex.Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(output);return output.toString();
    }
    private String pingLegacyText(String value){
        java.util.regex.Matcher hex=java.util.regex.Pattern.compile("(?i)&#([0-9a-f]{6})").matcher(value);StringBuffer output=new StringBuffer();
        while(hex.find()){
            String digits=hex.group(1);StringBuilder code=new StringBuilder("§x");for(char digit:digits.toCharArray())code.append('§').append(digit);
            hex.appendReplacement(output,java.util.regex.Matcher.quoteReplacement(code.toString()));
        }
        hex.appendTail(output);return org.bukkit.ChatColor.translateAlternateColorCodes('&',output.toString());
    }
    private String renderPingGradient(String value,List<String> stops,long frame,boolean bold){
        int[] points=value.codePoints().toArray();if(points.length==0)return "";
        List<Integer> colors=new ArrayList<>();for(String stop:stops)try{String hex=stop.startsWith("#")?stop.substring(1):stop;if(hex.matches("(?i)[0-9a-f]{6}"))colors.add(Integer.parseInt(hex,16));}catch(NumberFormatException ignored){}
        if(colors.isEmpty())colors.add(0xFFFFFF);if(colors.size()==1)colors.add(colors.getFirst());
        double phase=(frame%Math.max(1,points.length))/(double)Math.max(1,points.length);
        StringBuilder output=new StringBuilder(points.length*16);if(bold)output.append('§').append('l');
        for(int i=0;i<points.length;i++){
            double position=((points.length==1?0:(double)i/(points.length-1))+phase)%1.0;
            double scaled=position*colors.size();int segment=(int)scaled;double fraction=scaled-segment;
            int first=colors.get(segment%colors.size()),second=colors.get((segment+1)%colors.size());
            int red=(int)(((first>>16)&255)*(1-fraction)+((second>>16)&255)*fraction);
            int green=(int)(((first>>8)&255)*(1-fraction)+((second>>8)&255)*fraction);
            int blue=(int)((first&255)*(1-fraction)+(second&255)*fraction);
            String hex=String.format(Locale.ROOT,"%06X",(red<<16)|(green<<8)|blue);
            output.append('§').append('x');for(char digit:hex.toCharArray())output.append('§').append(digit);
            output.appendCodePoint(points[i]);
        }
        return output.append('§').append('r').toString();
    }
    private void setupCustomMenuModeCounts(){
        org.bukkit.plugin.Plugin menus=Bukkit.getPluginManager().getPlugin("CustomMenus");
        if(menus==null||!menus.isEnabled())return;
        try{
            java.lang.reflect.Method register=menus.getClass().getMethod("registerPlaceholder",String.class,java.util.function.Function.class);
            Set<String> modes=new LinkedHashSet<>(lobby.modeIds());modes.addAll(List.of("survival","smp","randomkits","skywars","bedwars","arenapvp","factions","prisonop"));
            for(String id:modes){java.util.function.Function<Player,String> count=player->lobby.modePlayerCount(id);register.invoke(menus,"orbit_mode_"+id,count);}
        }catch(ReflectiveOperationException|RuntimeException error){getLogger().log(java.util.logging.Level.WARNING,"Não foi possível disponibilizar contagem de jogadores nos menus.",error);}
    }
    private String modeStat(TabPlayer tabPlayer,String stat){
        Player player=Bukkit.getPlayer(tabPlayer.getUniqueId());
        return player==null||modeStats==null?"0":Integer.toString(modeStats.total(player.getUniqueId(),stat,player.getWorld()));
    }
    private String currentMode(TabPlayer tabPlayer){Player player=Bukkit.getPlayer(tabPlayer.getUniqueId());if(player==null)return "lobby";String mode=lobby.gameMode(player.getWorld());return mode==null?"lobby":mode;}
    private String scoreboardEnabled(TabPlayer tabPlayer){Player player=Bukkit.getPlayer(tabPlayer.getUniqueId());return player==null||scoreboardEnabled(player) ? "true" : "false";}
    private boolean scoreboardEnabled(Player player){return !getConfig().getStringList("scoreboard-hidden."+player.getUniqueId()).contains(player.getWorld().getName());}
    private boolean scoreboardCommand(CommandSender sender,String[] args){
        if(!(sender instanceof Player player)){sender.sendMessage("Use este comando dentro do jogo.");return true;}
        if(args.length>1||args.length==1&&!Set.of("on","off","toggle").contains(args[0].toLowerCase(Locale.ROOT))){tell(player,"Uso: /sb [on|off|toggle]. A preferência vale só neste mundo.");return true;}
        boolean enabled=args.length==0||args[0].equalsIgnoreCase("toggle")?!scoreboardEnabled(player):args[0].equalsIgnoreCase("on");
        String path="scoreboard-hidden."+player.getUniqueId();
        List<String> hidden=new ArrayList<>(getConfig().getStringList(path));
        String world=player.getWorld().getName();
        hidden.removeIf(world::equalsIgnoreCase);
        if(!enabled)hidden.add(world);
        getConfig().set(path,hidden);saveConfig();
        tell(player,"Scoreboard "+(enabled?"ativada":"ocultada")+" neste mundo. Sua escolha nos outros mundos continua igual.");
        return true;
    }
    private boolean afkCommand(CommandSender sender){
        if(!(sender instanceof Player player)){sender.sendMessage("Use este comando dentro do jogo.");return true;}
        UUID id=player.getUniqueId();
        if(afkPlayers.remove(id))tell(player,"Você não está mais AFK.");
        else{afkPlayers.add(id);tell(player,"Você está AFK. O servidor manterá sua conexão ativa; mova-se, converse ou use /afk para voltar.");}
        return true;
    }
    private void clearAfk(Player player){if(afkPlayers.remove(player.getUniqueId()))tell(player,"AFK desativado.");}
    private String killDeathRatio(TabPlayer tabPlayer){Player player=Bukkit.getPlayer(tabPlayer.getUniqueId());if(player==null||modeStats==null)return "0.00";int kills=modeStats.total(player.getUniqueId(),"kills",player.getWorld()),deaths=modeStats.total(player.getUniqueId(),"deaths",player.getWorld());return String.format(Locale.ROOT,"%.2f",kills/(double)Math.max(1,deaths));}
    public void recordRandomKitsKill(UUID playerId){if(modeStats!=null)modeStats.recordRandomKitsKill(playerId);}
    public void recordRandomKitsKill(UUID playerId,int streak){if(modeStats!=null)modeStats.recordRandomKitsKill(playerId,streak);}
    public void recordMinigameVictory(UUID playerId){if(modeStats!=null)modeStats.recordMinigameVictory(playerId);}
    boolean isAdminInventoryMode(Player player){return adminMode!=null&&adminMode.isActive(player);}
    boolean switchAdminModeInventory(Player player,boolean enabled){return worldInventories==null||worldInventories.switchAdminMode(player,enabled);}
    void adminModeStarOn(Player player){player.getPersistentDataContainer().remove(starStoredKey);giveStar(player);}
    void adminModeStarOff(Player player){removeStar(player);}
    private String killStreak(TabPlayer tabPlayer){
        org.bukkit.plugin.Plugin randomKits=Bukkit.getPluginManager().getPlugin("RandomKits");if(randomKits==null||!randomKits.isEnabled())return "0";
        try{return String.valueOf(randomKits.getClass().getMethod("getKillStreak",UUID.class).invoke(randomKits,tabPlayer.getUniqueId()));}catch(ReflectiveOperationException ignored){return "0";}
    }
    private String randomKitsStat(TabPlayer tabPlayer,String method){
        org.bukkit.plugin.Plugin randomKits=Bukkit.getPluginManager().getPlugin("RandomKits");if(randomKits==null||!randomKits.isEnabled())return method.equals("getLevel")?"1":method.equals("getLevelProgress")?"0/145 XP":"§8■■■■■■■■■■";
        try{return String.valueOf(randomKits.getClass().getMethod(method,UUID.class).invoke(randomKits,tabPlayer.getUniqueId()));}catch(ReflectiveOperationException ignored){return method.equals("getLevel")?"1":method.equals("getLevelProgress")?"0/145 XP":"§8■■■■■■■■■■";}
    }
    private String playtime(TabPlayer tabPlayer){
        Player player=Bukkit.getPlayer(tabPlayer.getUniqueId());if(player==null)return "00:00:00";
        long seconds=Math.max(0,player.getStatistic(Statistic.PLAY_ONE_MINUTE)/20L);
        return String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600L,(seconds/60L)%60L,seconds%60L);
    }
    private ItemStack star() {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Painel administrativo", NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(text("Clique direito para abrir"), text("/admin guardar — tirar para o x1"), text("/admin item — recuperar")));
        meta.getPersistentDataContainer().set(starKey, PersistentDataType.BYTE, (byte)1);
        item.setItemMeta(meta); return item;
    }
    private boolean isStar(ItemStack item) {
        return item != null && item.getType() == Material.NETHER_STAR && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(starKey, PersistentDataType.BYTE);
    }
    private void initialStar(Player p) {
        if (!p.hasPermission("orbitadmin.open") || adminMode==null || adminMode.isDisabled(p.getUniqueId()) || !getConfig().getBoolean("give-star-on-first-join", true)) { removeStar(p); return; }
        if (!p.getPersistentDataContainer().has(starStoredKey, PersistentDataType.BYTE)) giveStar(p);
    }
    private void giveStar(Player p) {
        int existing=-1;for(int i=0;i<36;i++)if(isStar(p.getInventory().getItem(i))){if(existing<0)existing=i;else p.getInventory().setItem(i,null);}
        if(existing==8){p.getInventory().setItem(8,star());return;}
        ItemStack current=p.getInventory().getItem(8);
        if(current!=null&&!current.getType().isAir()){
            int empty=-1;for(int i=0;i<36;i++)if(i!=8&&(p.getInventory().getItem(i)==null||p.getInventory().getItem(i).getType().isAir())){empty=i;break;}
            if(empty<0){tell(p,"Libere um espaço no inventário para receber a estrela no slot 9.");return;}
            p.getInventory().setItem(empty,current);
        }
        if(existing>=0)p.getInventory().setItem(existing,null);
        p.getInventory().setItem(8, star());
        p.getPersistentDataContainer().set(preferenceKey, PersistentDataType.BYTE, (byte)1);
        tell(p, "Estrela no slot 9. Pode mover, guardar ou dropar; /admin continua disponível.");
    }
    private void removeStar(Player p){
        for(int i=0;i<p.getInventory().getSize();i++)if(isStar(p.getInventory().getItem(i)))p.getInventory().setItem(i,null);
        if(isStar(p.getItemOnCursor()))p.setItemOnCursor(null);
    }
    private void storeStar(Player p) {
        removeStar(p);
        p.getPersistentDataContainer().set(preferenceKey, PersistentDataType.BYTE, (byte)1);
        p.getPersistentDataContainer().set(starStoredKey, PersistentDataType.BYTE, (byte)1);
        tell(p, "Estrela retirada. Ela não volta ao reconectar. Use /admin item quando quiser.");
    }
    @EventHandler public void join(PlayerJoinEvent e) {
        Player joining = e.getPlayer();
        for (UUID id : vanished) { Player hidden = Bukkit.getPlayer(id); if (hidden != null && !e.getPlayer().hasPermission("orbitadmin.vanish")) e.getPlayer().hidePlayer(this, hidden); }
        Bukkit.getScheduler().runTask(this,()->{if(e.getPlayer().isOnline())initialStar(e.getPlayer());});
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (joining.isOnline() && resourcePackDelivery != null) resourcePackDelivery.send(joining);
        }, 1L);
        updateVoicechatPermissions(e.getPlayer());
    }
    @EventHandler public void quit(PlayerQuitEvent e) {
        e.quitMessage(null);
        afkPlayers.remove(e.getPlayer().getUniqueId());
        pending.remove(e.getPlayer().getUniqueId());
        removeVoicechatRestriction(e.getPlayer());
        if(vanished.remove(e.getPlayer().getUniqueId()))for(Player viewer:Bukkit.getOnlinePlayers())viewer.showPlayer(this,e.getPlayer());
    }
    @EventHandler(ignoreCancelled=true) public void afkMovement(PlayerMoveEvent e){
        Location to=e.getTo();
        if(to!=null&&(e.getFrom().getWorld()!=to.getWorld()||e.getFrom().distanceSquared(to)>0.0025))clearAfk(e.getPlayer());
    }
    @EventHandler public void afkChat(AsyncChatEvent e){
        Player player=e.getPlayer();
        if(afkPlayers.remove(player.getUniqueId()))Bukkit.getScheduler().runTask(this,()->tell(player,"AFK desativado."));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void afkCommandActivity(PlayerCommandPreprocessEvent e){
        if(!e.getMessage().trim().split("\\s+")[0].equalsIgnoreCase("/afk"))clearAfk(e.getPlayer());
    }
    @EventHandler public void changedWorld(PlayerChangedWorldEvent e) { updateVoicechatPermissions(e.getPlayer()); }
    @EventHandler(priority=EventPriority.HIGHEST) public void voicechatCommand(PlayerCommandPreprocessEvent e) {
        String[] args=e.getMessage().trim().split("\\s+");
        String command=args[0].toLowerCase(Locale.ROOT);
        if(!command.equals("/voicechat")&&!command.equals("/voicechat:voicechat"))return;
        if(args.length<2)return;
        String action=args[1].toLowerCase(Locale.ROOT);
        if(!Set.of("on","off","status").contains(action))return;
        e.setCancelled(true);
        Player p=e.getPlayer();
        if(!p.hasPermission("orbitlobby.manage")){tell(p,"Só Dono e Admin podem alterar voz por mundo.");return;}
        if(args.length>3){tell(p,"Use /voicechat <on|off|status> [mundo].");return;}
        World world=p.getWorld();
        if(args.length==3){world=Bukkit.getWorlds().stream().filter(w->w.getName().equalsIgnoreCase(args[2])).findFirst().orElse(null);}
        if(world==null){tell(p,"Mundo não encontrado ou não carregado.");return;}
        String name=world.getName();
        if(action.equals("status")){tell(p,"Voicechat em "+name+": "+(voicechatDisabledWorlds.contains(name)?"desligado":"ligado")+".");return;}
        boolean disabled=action.equals("off");
        if(disabled)voicechatDisabledWorlds.add(name);else voicechatDisabledWorlds.remove(name);
        getConfig().set("voicechat-disabled-worlds",voicechatDisabledWorlds.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList());
        saveConfig();
        for(Player player:world.getPlayers())updateVoicechatPermissions(player);
        tell(p,"Voicechat "+(disabled?"desligado":"ligado")+" no mundo "+name+".");
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void scoreboardAlias(PlayerCommandPreprocessEvent e){
        String[] parts=e.getMessage().trim().split("\\s+");
        if(parts.length==0||!parts[0].equalsIgnoreCase("/scoreboard"))return;
        e.setCancelled(true);
        scoreboardCommand(e.getPlayer(),Arrays.copyOfRange(parts,1,parts.length));
    }
    private void updateVoicechatPermissions(Player player){
        removeVoicechatRestriction(player);
        org.bukkit.permissions.PermissionAttachment attachment=player.addAttachment(this);
        boolean enabled=!voicechatDisabledWorlds.contains(player.getWorld().getName());
        attachment.setPermission("voicechat.speak",enabled);
        attachment.setPermission("voicechat.listen",enabled);
        attachment.setPermission("voicechat.groups",enabled);
        voicechatRestrictions.put(player.getUniqueId(),attachment);
    }
    private void removeVoicechatRestriction(Player player){
        org.bukkit.permissions.PermissionAttachment attachment=voicechatRestrictions.remove(player.getUniqueId());
        if(attachment!=null)attachment.remove();
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void interact(PlayerInteractEvent e) {
        if ((e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) || !isStar(e.getItem())) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND && allowed(e.getPlayer(), "open")) main(e.getPlayer());
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if(command.getName().equalsIgnoreCase("orbit")&&args.length>0&&args[0].equalsIgnoreCase("anuncios")&&orbitChat!=null)
            return orbitChat.onCommand(sender,command,label,args);
        if(command.getName().equalsIgnoreCase("staff"))return staffHierarchy!=null&&staffHierarchy.command(sender,args);
        if(List.of("warn","advertir","mute","silenciar","unmute").contains(command.getName().toLowerCase(Locale.ROOT)))return moderationService!=null&&moderationService.command(sender,command.getName(),args);
        if(command.getName().equalsIgnoreCase("discord")){
            if(!(sender instanceof Player player)){sender.sendMessage("Use este comando dentro do jogo.");return true;}
            Component invite=Component.text("Acesse nosso discord clicando ",NamedTextColor.LIGHT_PURPLE)
                .append(Component.text("AQUI",NamedTextColor.AQUA).decorate(TextDecoration.UNDERLINED)
                    .clickEvent(ClickEvent.openUrl("https://discord.gg/yu5Pv4wNB8")));
            player.sendMessage(invite);
            return true;
        }
        if(command.getName().equalsIgnoreCase("afk"))return afkCommand(sender);
        if(command.getName().equalsIgnoreCase("sb"))return scoreboardCommand(sender,args);
        if(command.getName().equalsIgnoreCase("flutuante"))return floatingDisplays.onCommand(sender,command,label,args);
        if(command.getName().equalsIgnoreCase("inventario"))return inventoryViewer.onCommand(sender,command,label,args);
        if(command.getName().equalsIgnoreCase("adminmode")||command.getName().equalsIgnoreCase("god"))return adminMode.handle(sender,command.getName(),args);
        if(List.of("dar","speed","flyspeed","gfly","regra","fome","dano","luz","curar","comida","hora","clima","worldbarrier","reparar","encantar","bauender","orbit").contains(command.getName().toLowerCase(Locale.ROOT)))return orbitCommands.onCommand(sender,command,label,args);
        if(command.getName().equals("operm")){
            if(sender instanceof Player){sender.sendMessage("Use /operm no console do servidor.");return true;}
            if(Bukkit.getPluginManager().getPlugin("LuckPerms")==null){sender.sendMessage("LuckPerms não está instalado ou carregado.");return true;}
            if(args.length<3||args.length>4){sender.sendMessage("Uso: operm <user|group> <nome> <permissao> [true|false]");return true;}
            String type=args[0].toLowerCase(Locale.ROOT), name=args[1], node=args[2];
            String value=args.length==4?args[3].toLowerCase(Locale.ROOT):"true";
            if(!Set.of("user","group").contains(type)||!name.matches("[A-Za-z0-9_-]{1,32}")||!node.matches("[A-Za-z0-9.*:_-]{1,160}")||!Set.of("true","false").contains(value)){
                sender.sendMessage("Argumentos inválidos. Tipo: user/group; valor: true/false; permissão: ex. minecraft.command.give ou worldedit.*");return true;
            }
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"lp "+type+" "+name+" permission set "+node+" "+value);
            sender.sendMessage("Permissão "+node+" = "+value+" aplicada a "+type+" "+name+".");
            return true;
        }
        if(command.getName().equals("textura")){
            if(sender instanceof Player p){resourcePackDelivery.send(p);p.sendMessage(Component.text("Solicitei o pacote de recursos da Rede Orbit.",NamedTextColor.LIGHT_PURPLE));}
            else sender.sendMessage("Use /textura dentro do jogo.");
            return true;
        }
        if(command.getName().equals("construirlobby")){
            if(sender instanceof Player p&&!p.hasPermission("orbitlobby.manage")){p.sendMessage("Sem permissão.");return true;}
            World world=Bukkit.getWorld("lobby");
            if(world==null){sender.sendMessage("Mundo lobby não está carregado.");return true;}
            try{Location spawn=LobbyBuilder.build(world);lobby.setLobbyLocation(spawn);sender.sendMessage("Lobby Orbit construído em "+world.getName()+"; entrada atualizada para "+spawn.getBlockX()+", "+spawn.getBlockY()+", "+spawn.getBlockZ()+".");}
            catch(Exception ex){getLogger().log(java.util.logging.Level.SEVERE,"Falha construindo lobby",ex);sender.sendMessage("Falha ao construir lobby. Consulte logs/latest.log.");}
            return true;
        }
        if(command.getName().equals("mundo"))return lobby.worldCommand(sender,args);
        if(List.of("pvp","build").contains(command.getName()))return worldRules.command(sender,command.getName(),args);
        if(lobby.onCommand(sender,command.getName(),args))return true;
        if (!(sender instanceof Player p)) { sender.sendMessage("Use /admin dentro do jogo."); return true; }
        if (!allowed(p, "open")) return true;
        if (!command.getName().equalsIgnoreCase("admin")) { direct(p, command.getName(), label, args); return true; }
        if (args.length == 0) { main(p); return true; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "item" -> giveStar(p);
            case "guardar" -> storeStar(p);
            case "confirmar" -> confirm(p);
            case "ajuda", "help" -> help(p);
            case "cancelar" -> { pending.remove(p.getUniqueId()); p.closeInventory(); tell(p, "Ação cancelada."); }
            case "motivo" -> {
                Pending action = pending.get(p.getUniqueId());
                if (action == null || action.expires < System.currentTimeMillis()) { pending.remove(p.getUniqueId()); tell(p, "Selecione uma punição no painel primeiro."); break; }
                String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
                if (reason.isEmpty() || reason.length() > 160 || reason.chars().anyMatch(Character::isISOControl)) { tell(p, "Informe um motivo de 1 a 160 caracteres."); break; }
                Pending ready = new Pending(action.action, action.target, action.name, reason, expires());
                pending.put(p.getUniqueId(), ready); confirmation(p, ready);
            }
            case "suspeitos", "suspects" -> { if (allowed(p, "suspeitos") && suspects != null) suspects.open(p, 0); }
            case "reload" -> { if (allowed(p, "reload")) { reloadConfig(); reloadServerListConfig(); entrances.reload(); if(promotions!=null)promotions.reload(); tell(p, "Configuração, lista do servidor, entradas e promoções recarregadas."); } }
            default -> help(p);
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if(cmd.getName().equalsIgnoreCase("orbit")&&args.length==1){
            List<String> suggestions=new ArrayList<>(orbitCommands.onTabComplete(sender,cmd,alias,args));
            if(orbitChat!=null&&sender.hasPermission("orbitchat.announce.manage")&&"anuncios".startsWith(args[0].toLowerCase(Locale.ROOT)))suggestions.add("anuncios");
            return suggestions.stream().distinct().toList();
        }
        if(cmd.getName().equalsIgnoreCase("orbit")&&args.length>0&&args[0].equalsIgnoreCase("anuncios")&&orbitChat!=null)
            return orbitChat.onTabComplete(sender,getCommand("anuncios"),alias,java.util.Arrays.copyOfRange(args,1,args.length));
        if(cmd.getName().equalsIgnoreCase("staff"))return staffHierarchy==null?List.of():staffHierarchy.complete(sender,args);
        if(List.of("warn","advertir","mute","silenciar","unmute").contains(cmd.getName().toLowerCase(Locale.ROOT))&&args.length==1&&sender instanceof Player player&&player.hasPermission("orbitadmin."+(cmd.getName().equalsIgnoreCase("warn")||cmd.getName().equalsIgnoreCase("advertir")?"warn":"mute")))return Bukkit.getOnlinePlayers().stream().map(Player::getName).sorted().toList();
        if(List.of("mute","silenciar").contains(cmd.getName().toLowerCase(Locale.ROOT))&&args.length==2)return List.of("5m","15m","30m","1h","24h");
        if(cmd.getName().equalsIgnoreCase("flutuante"))return floatingDisplays.onTabComplete(sender,cmd,alias,args);
        if(cmd.getName().equalsIgnoreCase("inventario"))return inventoryViewer.onTabComplete(sender,cmd,alias,args);
        if(List.of("modos","jogar","lobby","spawn","setlobby","mundo").contains(cmd.getName()))return lobby.complete(sender,cmd.getName(),args);
        if(List.of("pvp","build").contains(cmd.getName()))return worldRules.complete(sender,cmd.getName(),args);
        if (!(sender instanceof Player p) || !p.hasPermission("orbitadmin.open") || !cmd.testPermissionSilent(p) || args.length == 0) return List.of();
        List<String> options=List.of();
        if(args.length==1)options=switch(cmd.getName()){
            case "admin"->List.of("item","guardar","motivo","confirmar","cancelar","ajuda","reload");
            case "gm"->Set.of("gmc","gms","gma","gmsp").contains(alias.toLowerCase(Locale.ROOT).replaceFirst("^orbitadmin:",""))
                ?Bukkit.getOnlinePlayers().stream().filter(p::canSee).map(Player::getName).sorted().toList()
                :List.of("survival","criativo","aventura","espectador","0","1","2","3");
            case "tp","bring","kick","ban","tempban"->Bukkit.getOnlinePlayers().stream().filter(p::canSee).map(Player::getName).sorted().toList();
            case "unban"->banEntries().stream().filter(e->e.getExpiration()==null||e.getExpiration().after(new Date())).map(e->e.getBanTarget().getName()).filter(Objects::nonNull).sorted().toList();
            default->List.of();
        };
        if(cmd.getName().equals("gm")&&args.length==2)options=Bukkit.getOnlinePlayers().stream().filter(p::canSee).map(Player::getName).sorted().toList();
        if(cmd.getName().equals("tp")&&args.length==2)options=Bukkit.getOnlinePlayers().stream().filter(p::canSee).map(Player::getName).sorted().toList();
        if(cmd.getName().equals("fly")&&args.length==1)options=List.of("on","off");
        if(cmd.getName().equals("vanish")&&args.length==1)options=List.of("on","off","status");
        if(cmd.getName().equals("voicechat")&&args.length==1)options=List.of("on","off","status");
        if(cmd.getName().equals("voicechat")&&args.length==2)options=Bukkit.getWorlds().stream().map(World::getName).sorted().toList();
        if(cmd.getName().equals("tempban")&&args.length==2)options=List.of("1h","1d","7d");
        if(cmd.getName().equals("admin")&&args.length==2&&args[0].equalsIgnoreCase("motivo"))options=List.of("texto_do_motivo");
        if(cmd.getName().equals("operm")&&args.length==1)options=List.of("user","group");
        if(cmd.getName().equals("operm")&&args.length==2)options=List.of();
        if(cmd.getName().equals("operm")&&args.length==4)options=List.of("true","false");
        String typed=args[args.length-1].toLowerCase(Locale.ROOT);
        return options.stream().filter(s->s.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
    private void help(Player p){
        tell(p,"Comandos da Rede Orbit (exigem a permissão correspondente):");
        tell(p,"/gm <modo> [nick] ou /gms|/gmc|/gma|/gmsp [nick] — altera seu modo ou o de outro jogador");
        tell(p,"/jogadores • /tp <nick> • /bring <nick> • /fly • /vanish • /spawn (mundo atual) • /lobby");
        tell(p,"/kick <nick> <motivo> • /ban <nick> <motivo> • /tempban <nick> <1h|1d|7d> <motivo>");
        tell(p,"/bans • /unban <nick|UUID> • /admin confirmar • /admin cancelar");
        tell(p,"/voicechat <on|off|status> [mundo] — Dono/Admin controlam voz por mundo");
        tell(p,"/flutuante ajuda — displays de item clicáveis, editáveis por Dono/Admin/OP");
        tell(p,"/admin item • /admin guardar • /admin reload");
    }
    private GameMode parseMode(String value){
        return switch(value.toLowerCase(Locale.ROOT)){
            case "0","s","survival","sobrevivencia","sobrevivência"->GameMode.SURVIVAL;
            case "1","c","creative","criativo"->GameMode.CREATIVE;
            case "2","a","adventure","aventura"->GameMode.ADVENTURE;
            case "3","sp","spectator","espectador"->GameMode.SPECTATOR;
            default->null;
        };
    }
    private void direct(Player p,String command,String label,String[] args){
        String node=switch(command){case "gm"->"gamemode";case "tp","bring"->"teleport";case "tempban"->"ban";case "bans"->"unban";case "jogadores"->"open";default->command;};
        if(!allowed(p,node))return;
        switch(command){
            case "gm"->{
                String shortcut=switch(label.toLowerCase(Locale.ROOT).replaceFirst("^orbitadmin:","")){case "gmc"->"1";case "gms"->"0";case "gma"->"2";case "gmsp"->"3";default->null;};
                int targetIndex=shortcut==null?1:0;
                if(args.length<targetIndex||args.length>targetIndex+1){tell(p,"Use /gm <modo> [nick] ou /gms|/gmc|/gma|/gmsp [nick].");return;}
                GameMode mode=parseMode(shortcut==null?args[0]:shortcut);
                if(mode==null){tell(p,"Modo inválido. Use /gm 0, 1, 2 ou 3.");return;}
                if(args.length==targetIndex){handle(p,new Button("mode:"+mode.name(),null),false);return;}
                Player target=Bukkit.getPlayerExact(args[targetIndex]);
                if(target==null||!p.canSee(target)){tell(p,"Jogador não encontrado online.");return;}
                target.setGameMode(mode);
                audit(p,"gamemode",target.getName(),mode.name());
                tell(p,"Modo de "+target.getName()+" alterado para "+mode.name()+".");
                if(target!=p)tell(target,"Seu modo de jogo foi alterado para "+mode.name()+".");
            }
            case "fly"->{if(args.length==0)handle(p,new Button(command,null),false);else orbitCommands.flyFromAdmin(p,args);}
            case "vanish","spawn"->{if(args.length!=0){tell(p,"Use /"+command+" sem argumentos.");return;}handle(p,new Button(command,null),false);}
            case "tp","bring"->{
                if(command.equals("tp")&&args.length==2){orbitCommands.teleport(p,args);return;}
                if(args.length!=1){tell(p,"Use /"+command+" <nick exato>. Para teleporte por coordenadas, use /minecraft:tp.");return;}
                Player target=Bukkit.getPlayerExact(args[0]);
                if(target==null||!p.canSee(target)){tell(p,"Jogador não encontrado online.");return;}
                handle(p,new Button(command,target.getUniqueId()),false);
            }
            case "kick","ban","tempban","unban"->directPunishment(p,command,args);
            case "jogadores"->{
                if(args.length!=0){tell(p,"Use /jogadores sem argumentos.");return;}
                tell(p,"Online: "+String.join(", ",Bukkit.getOnlinePlayers().stream().filter(p::canSee).map(Player::getName).sorted().toList()));
            }
            case "bans"->{
                if(args.length!=0){tell(p,"Use /bans sem argumentos.");return;}
                var entries=banEntries().stream().filter(e->e.getExpiration()==null||e.getExpiration().after(new Date())).toList();
                tell(p,"Banimentos ativos: "+entries.size());
                for(var entry:entries)tell(p,Objects.toString(entry.getBanTarget().getName(),entry.getBanTarget().getId().toString())+" — "+entry.getReason()+" — "+(entry.getExpiration()==null?"permanente":entry.getExpiration()));
            }
        }
    }
    private void directPunishment(Player p,String command,String[] args){
        pending.remove(p.getUniqueId());
        if(command.equals("unban")){
            if(args.length!=1){tell(p,"Use /unban <nick exato|UUID>.");return;}
            for(var entry:banEntries()){
                var profile=entry.getBanTarget();
                if((entry.getExpiration()==null||entry.getExpiration().after(new Date()))&&profile.getId()!=null
                    &&(args[0].equalsIgnoreCase(profile.getName())||args[0].equalsIgnoreCase(profile.getId().toString()))){
                    Pending a=new Pending("unban",profile.getId(),Objects.toString(profile.getName(),profile.getId().toString()),"Desbanimento administrativo",expires());
                    pending.put(p.getUniqueId(),a);promptConfirmation(p,a);return;
                }
            }
            tell(p,"Banimento ativo não encontrado. Consulte /bans.");return;
        }
        int reasonStart=command.equals("tempban")?2:1;
        if(args.length<=reasonStart){tell(p,"Use /"+command+" <nick> "+(reasonStart==2?"<1h|1d|7d> ":"")+"<motivo>.");return;}
        String action=command;
        if(command.equals("tempban")){
            action=switch(args[1].toLowerCase(Locale.ROOT)){case "1h"->"ban1h";case "1d"->"ban1d";case "7d"->"ban7d";default->null;};
            if(action==null){tell(p,"Duração inválida: use 1h, 1d ou 7d.");return;}
        }
        String reason=String.join(" ",Arrays.copyOfRange(args,reasonStart,args.length)).trim();
        if(reason.isBlank()||reason.length()>160||reason.chars().anyMatch(Character::isISOControl)){tell(p,"Informe um motivo de 1 a 160 caracteres.");return;}
        Player target=Bukkit.getPlayerExact(args[0]);
        if(target==null||!p.canSee(target)){tell(p,"Jogador não encontrado online. Selecione um jogador conectado.");return;}
        if(!targetAllowed(p,target,action))return;
        Pending a=new Pending(action,target.getUniqueId(),target.getName(),reason,expires());pending.put(p.getUniqueId(),a);promptConfirmation(p,a);
    }
    private void promptConfirmation(Player p,Pending a){
        tell(p,"Confirmar "+a.action+" em "+a.name+". Motivo: "+a.reason);
        tell(p,"Digite /admin confirmar para aplicar ou /admin cancelar para desistir. Expira em "+Math.max(0,(a.expires-System.currentTimeMillis())/1000)+"s.");
    }
    private Menu menu(UUID owner, String title, int size) {
        Menu m = new Menu(owner); m.inventory = Bukkit.createInventory(m, size, text(title)); return m;
    }
    private void button(Menu m, int slot, Material material, String name, String action, UUID target, String... lore) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta(); meta.displayName(text(name));
        meta.lore(Arrays.stream(lore).map(OrbitAdmin::text).toList()); item.setItemMeta(meta);
        m.inventory.setItem(slot, item); m.buttons.put(slot, new Button(action, target));
    }
    private void main(Player p) {
        Menu m = menu(p.getUniqueId(), "Rede Orbit • Administração", 27);
        if(p.hasPermission("orbitadmin.gamemode")) button(m,10,Material.GRASS_BLOCK,"Modo de jogo","modes",null);
        button(m,12,Material.PLAYER_HEAD,"Jogadores online","players:0",null);
        if(p.hasPermission("orbitadmin.unban")) button(m,14,Material.IRON_BARS,"Desbanir jogador","bans:0",null);
        if(p.hasPermission("orbitadmin.fly")) button(m,16,Material.FEATHER,"Voar: "+(p.getAllowFlight()?"ligado":"desligado"),"fly",null);
        if(p.hasPermission("orbitadmin.vanish")) button(m,19,Material.ENDER_EYE,"Vanish: "+(vanished.contains(p.getUniqueId())?"ligado":"desligado"),"vanish",null);
        if(p.hasPermission("orbitlobby.use")) button(m,21,Material.COMPASS,"Voltar ao lobby","spawn",null);
        button(m,23,Material.CHEST,"Guardar sua estrela","store",null,"Pegue de novo com /admin item");
        if(p.hasPermission("orbitadmin.suspeitos")) button(m,13,Material.SPYGLASS,"Jogadores suspeitos","suspeitos:0",null,"Denúncias e alertas do anticheat","Clique na cabeça para ir até ele");
        if(p.hasPermission("orbitadmin.open")) button(m,25,Material.BOOK,"Auditoria de modos","mode-audit",null,"Comandos disponíveis e bloqueados por modo");
        button(m,26,Material.BARRIER,"Fechar","close",null); p.openInventory(m.inventory);
    }
    private void modes(Player p) {
        Menu m = menu(p.getUniqueId(), "Seu modo de jogo", 27);
        int slot=10; for(GameMode mode:List.of(GameMode.SURVIVAL,GameMode.CREATIVE,GameMode.ADVENTURE,GameMode.SPECTATOR)) {
            Material icon=switch(mode){case SURVIVAL->Material.IRON_SWORD;case CREATIVE->Material.GRASS_BLOCK;case ADVENTURE->Material.MAP;case SPECTATOR->Material.ENDER_EYE;};
            button(m,slot++,icon,switch(mode){case SURVIVAL->"Survival";case CREATIVE->"Criativo";case ADVENTURE->"Aventura";case SPECTATOR->"Espectador";},"mode:"+mode.name(),null);
        }
        button(m,22,Material.ARROW,"Voltar","main",null); p.openInventory(m.inventory);
    }
    private void players(Player p,int page) {
        List<? extends Player> online=Bukkit.getOnlinePlayers().stream().filter(p::canSee).sorted(Comparator.comparing(Player::getName)).toList();
        page=Math.max(0,Math.min(page,Math.max(0,(online.size()-1)/45)));
        Menu m=menu(p.getUniqueId(),"Jogadores • "+(page+1),54);
        for(int i=page*45;i<Math.min(online.size(),page*45+45);i++){Player target=online.get(i);button(m,i%45,Material.PLAYER_HEAD,target.getName(),"target",target.getUniqueId());}
        navigation(m,page,online.size(),"players"); p.openInventory(m.inventory);
    }
    private void navigation(Menu m,int page,int count,String type) {
        if(page>0)button(m,45,Material.ARROW,"Anterior",type+":"+(page-1),null);
        button(m,49,Material.NETHER_STAR,"Painel principal","main",null);
        if((page+1)*45<count)button(m,53,Material.ARROW,"Próxima",type+":"+(page+1),null);
    }
    private ProfileBanList banList(){return Bukkit.getBanList(BanList.Type.PROFILE);}
    private Set<org.bukkit.BanEntry<com.destroystokyo.paper.profile.PlayerProfile>> banEntries(){return banList().getEntries();}
    private void bans(Player p,int page){
        List<org.bukkit.BanEntry<com.destroystokyo.paper.profile.PlayerProfile>> entries=new ArrayList<>(banList().getEntries());
        entries.removeIf(e->e.getExpiration()!=null && e.getExpiration().before(new Date()));
        entries.sort(Comparator.comparing(e->String.valueOf(e.getBanTarget().getName())));
        page=Math.max(0,Math.min(page,Math.max(0,(entries.size()-1)/45)));
        Menu m=menu(p.getUniqueId(),"Banimentos • "+(page+1),54);
        for(int i=page*45;i<Math.min(entries.size(),page*45+45);i++){var entry=entries.get(i);var profile=entry.getBanTarget();if(profile.getId()!=null)button(m,i%45,Material.PAPER,String.valueOf(profile.getName()),"unban",profile.getId(),"Motivo: "+entry.getReason(),"Clique para confirmar desbanimento");}
        navigation(m,page,entries.size(),"bans");p.openInventory(m.inventory);
    }
    private void target(Player p,UUID id){
        Player t=Bukkit.getPlayer(id);if(t==null){tell(p,"Jogador desconectou.");players(p,0);return;}
        Menu m=menu(p.getUniqueId(),"Jogador: "+t.getName(),27);
        if(p.hasPermission("orbitadmin.teleport")){button(m,10,Material.ENDER_PEARL,"Ir até o jogador","tp",id);button(m,11,Material.FISHING_ROD,"Trazer jogador","bring",id);}
        if(p.hasPermission("orbitadmin.kick"))button(m,13,Material.IRON_BOOTS,"Expulsar (kick)","kick",id,"Pede motivo e confirmação");
        if(p.hasPermission("orbitadmin.tempban")){button(m,14,Material.CLOCK,"Banir por 1 hora","ban1h",id);button(m,15,Material.CLOCK,"Banir por 1 dia","ban1d",id);button(m,16,Material.CLOCK,"Banir por 7 dias","ban7d",id);}
        if(p.hasPermission("orbitadmin.ban"))button(m,17,Material.IRON_BARS,"Banir permanentemente","ban",id);
        button(m,22,Material.ARROW,"Voltar","players:0",null);p.openInventory(m.inventory);
    }
    private String permission(String action){return switch(action){case "ban"->"ban";case "ban1h","ban1d","ban7d"->"tempban";case "tp","bring"->"teleport";default->action;};}
    private boolean targetAllowed(Player p,Player t,String action){
        return staffHierarchy!=null&&staffHierarchy.canPunish(p,t,action);
    }
    private long expires(){return System.currentTimeMillis()+Math.clamp(getConfig().getInt("confirmation-seconds",60),10,300)*1000L;}
    private void prepare(Player p,String action,UUID id){
        if(!allowed(p,permission(action)))return;
        Player t=Bukkit.getPlayer(id);
        if(!action.equals("unban")&&(t==null||!targetAllowed(p,t,action))){if(t==null)tell(p,"Jogador desconectou; selecione novamente.");return;}
        String name=t==null?Objects.toString(Bukkit.getOfflinePlayer(id).getName(),id.toString()):t.getName();
        Pending a=new Pending(action,id,name,action.equals("unban")?"Desbanimento administrativo":"",expires());pending.put(p.getUniqueId(),a);
        if(action.equals("unban"))confirmation(p,a);
        else {p.closeInventory();tell(p,"Para "+action+" em "+name+", digite /admin motivo <motivo>. Para desistir: /admin cancelar.");}
    }
    private void confirmation(Player p,Pending a){
        promptConfirmation(p,a);
        Menu m=menu(p.getUniqueId(),"Confirmar: "+a.action+" • "+a.name,27);
        button(m,11,Material.LIME_CONCRETE,"Confirmar "+a.action,"confirm",a.target,"Jogador: "+a.name,"Motivo: "+a.reason);
        button(m,15,Material.RED_CONCRETE,"Cancelar","cancel",null);p.openInventory(m.inventory);
    }
    private void confirm(Player p){
        Pending a=pending.remove(p.getUniqueId());p.closeInventory();
        if(a==null||a.expires<System.currentTimeMillis()){tell(p,"Confirmação expirou. Selecione novamente.");return;}
        if(!allowed(p,permission(a.action)))return;
        Player t=Bukkit.getPlayer(a.target);
        if(!a.action.equals("unban")&&(t==null||!targetAllowed(p,t,a.action))){if(t==null)tell(p,"Jogador desconectou. Nenhuma punição aplicada.");return;}
        if(a.reason.isBlank()){tell(p,"Informe um motivo primeiro.");return;}
        try{
            if(a.action.equals("unban")){
                var profile=Bukkit.createPlayerProfile(a.target,a.name);
                if(!banList().isBanned(profile)){tell(p,"Este jogador não está banido.");return;}
                banList().pardon(profile);
            }else if(a.action.equals("kick")) t.kick(text("Expulso da Rede Orbit: "+a.reason));
            else {
                Date until=switch(a.action){case "ban1h"->new Date(System.currentTimeMillis()+3600000L);case "ban1d"->new Date(System.currentTimeMillis()+86400000L);case "ban7d"->new Date(System.currentTimeMillis()+604800000L);default->null;};
                banList().addBan(t.getPlayerProfile(),a.reason,until,p.getName());
                t.kick(text("Banido da Rede Orbit"+(until==null?" permanentemente":" até "+until)+": "+a.reason));
            }
            audit(p,a.action,a.target+"/"+a.name,a.reason);tell(p,"Ação concluída: "+a.action+" em "+a.name+".");
        }catch(Exception ex){getLogger().log(java.util.logging.Level.SEVERE,"Falha ao aplicar punição",ex);tell(p,"Não foi possível concluir. Consulte o console.");}
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p)||!m.owner.equals(p.getUniqueId())||!p.hasPermission("orbitadmin.open"))return;
        Button b=m.buttons.get(e.getRawSlot());if(b==null)return;
        // Never change/close an inventory from inside InventoryClickEvent.
        Bukkit.getScheduler().runTask(this,()->{if(p.isOnline()&&p.getOpenInventory().getTopInventory()==m.inventory&&allowed(p,"open"))handle(p,b);});
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    private void handle(Player p,Button b){
        handle(p,b,true);
    }
    private void handle(Player p,Button b,boolean showMenu){
        String a=b.action;
        if(a.startsWith("players:")){players(p,Integer.parseInt(a.substring(8)));return;}
        if(a.startsWith("suspeitos:")){if(allowed(p,"suspeitos")&&suspects!=null)suspects.open(p,Integer.parseInt(a.substring(10)));return;}
        if(a.startsWith("bans:")){if(allowed(p,"unban"))bans(p,Integer.parseInt(a.substring(5)));return;}
        if(a.startsWith("mode:")){if(allowed(p,"gamemode")){p.setGameMode(GameMode.valueOf(a.substring(5)));audit(p,"gamemode",p.getName(),a.substring(5));tell(p,"Modo alterado: "+a.substring(5));p.closeInventory();}return;}
        switch(a){
            case "main"->main(p);
            case "mode-audit"->{if(orbitChat!=null)orbitChat.showModeAudit(p);else tell(p,"Auditoria de modos indisponível.");}
            case "modes"->{if(allowed(p,"gamemode"))modes(p);}
            case "target"->target(p,b.target);
            case "kick","ban","ban1h","ban1d","ban7d","unban"->prepare(p,a,b.target);
            case "confirm"->confirm(p);
            case "cancel"->{pending.remove(p.getUniqueId());main(p);}
            case "close"->p.closeInventory();
            case "store"->{storeStar(p);p.closeInventory();}
            case "tp","bring"->{if(!allowed(p,"teleport"))return;Player t=Bukkit.getPlayer(b.target);if(t==null){tell(p,"Jogador desconectou.");return;}boolean ok=a.equals("tp")?p.teleport(t.getLocation()):t.teleport(p.getLocation());if(ok)audit(p,a,t.getName(),"");tell(p,ok?"Teleporte concluído.":"Teleporte cancelado.");p.closeInventory();}
            case "spawn"->lobby.goLobby(p);
            case "fly"->{if(allowed(p,"fly")){if(p.getGameMode()==GameMode.CREATIVE||p.getGameMode()==GameMode.SPECTATOR){tell(p,"Neste modo o voo é controlado pelo Minecraft.");return;}boolean enabled=!p.getAllowFlight();if(!enabled)p.setFlying(false);p.setAllowFlight(enabled);audit(p,"fly",p.getName(),String.valueOf(enabled));tell(p,enabled?"Voo ligado.":"Voo desligado.");if(showMenu)main(p);}}
            case "vanish"->{if(allowed(p,"vanish")){boolean enabled=vanished.add(p.getUniqueId());if(!enabled)vanished.remove(p.getUniqueId());for(Player viewer:Bukkit.getOnlinePlayers()){if(enabled&&!viewer.hasPermission("orbitadmin.vanish"))viewer.hidePlayer(this,p);else viewer.showPlayer(this,p);}lobby.refreshPlayerVisibility();audit(p,"vanish",p.getName(),String.valueOf(enabled));tell(p,enabled?"Vanish ligado. Equipe ainda pode ver você.":"Vanish desligado.");if(showMenu)main(p);}}
        }
    }
    void audit(Player actor,String action,String target,String reason){
        String role=staffHierarchy==null?"desconhecido":staffHierarchy.role(actor);
        String mode=adminMode!=null&&adminMode.isActive(actor)?"ativo":"inativo";
        String line=Instant.now()+" | "+actor.getUniqueId()+"/"+actor.getName()+" | cargo="+role+" | adminmode="+mode+" | origem=comando | "+action+" | "+target+" | "+reason.replace('\n',' ').replace('\r',' ')+System.lineSeparator();
        try{Files.writeString(getDataFolder().toPath().resolve("historico.log"),line,java.nio.charset.StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(Exception ex){getLogger().log(java.util.logging.Level.SEVERE,"Não foi possível gravar histórico: "+line,ex);}
    }
    /** Mesma checagem dos botões do painel: cargo da equipe, modo admin ativo e a permissão orbitadmin.<ação>. */
    boolean staffAllowed(Player player,String action){return allowed(player,action);}
    void openAdminPanel(Player player){if(allowed(player,"open"))main(player);}
    boolean staffModeActive(Player player){return adminMode!=null&&adminMode.isActive(player);}
    List<String> modeCommandAudit(){return modeCommandGuard==null?List.of("Bloqueio de comandos por modo não inicializado."):modeCommandGuard.auditSummary();}
    boolean isVanished(UUID playerId){return vanished.contains(playerId);}
    void adminModeVanishOff(Player player){
        if(vanished.remove(player.getUniqueId())){
            for(Player viewer:Bukkit.getOnlinePlayers())viewer.showPlayer(this,player);
            if(lobby!=null)lobby.refreshPlayerVisibility();
        }
    }
    @Override public void onDisable(){
        if(suspects!=null)suspects.disable();
        if(orbiesLedger!=null)orbiesLedger.stop();
        if(floatingDisplays!=null)floatingDisplays.shutdown();
        if(voiceExpansion!=null)voiceExpansion.unregister();
        if(nameplates!=null)nameplates.close();
        try{if(tabLoadHandler!=null&&TabAPI.getInstance()!=null)TabAPI.getInstance().getEventBus().unregister(tabLoadHandler);}catch(Throwable ignored){}
        try{if(tabPlaceholderManager!=null){for(String placeholder:List.of("%orbit_kills%","%orbit_deaths%","%orbit_playtime%","%orbit_kd%","%orbit_killstreak%","%orbit_rk_level%","%orbit_rk_level_bar%","%orbit_rk_level_progress%"))tabPlaceholderManager.unregisterPlaceholder(placeholder);for(String placeholder:modePlaceholders)tabPlaceholderManager.unregisterPlaceholder(placeholder);}}catch(Throwable ignored){}
        if(promotions!=null)promotions.close();
        if(worldInventories!=null)worldInventories.close();
        if(lobby!=null)lobby.close();
        if(resourcePackDelivery!=null)resourcePackDelivery.stop();
        for(Player p:Bukkit.getOnlinePlayers()){
            removeVoicechatRestriction(p);
            if(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu)p.closeInventory();
            for(Player hidden:Bukkit.getOnlinePlayers())p.showPlayer(this,hidden);
        }
        pending.clear();vanished.clear();
    }
}
