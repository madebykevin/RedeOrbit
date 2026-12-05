import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.java.JavaPlugin;
import java.lang.reflect.*;
import java.util.*;

public class OrbitAdminProbe extends JavaPlugin {
    private static final UUID PROBE_UUID=UUID.fromString("0b1d6a00-e514-4ad5-8a49-96cceac481f1");
    Object plugin;
    int assertions;
    private final ItemStack[] slots=new ItemStack[41];
    private final Set<String> permissions=new HashSet<>();
    private Inventory opened;
    private GameMode mode=GameMode.SURVIVAL;
    private boolean flying;
    private World currentWorld;
    private Location currentLocation;
    private int teleports;
    private boolean teleportResult=true;
    private int kills;
    private net.kyori.adventure.title.Title shownTitle;
    private int sounds;
    private Object call(Object instance,String name,Class<?>[] types,Object... args)throws Exception{
        Method m=instance.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(instance,args);
    }
    private void command(Player p,String name,String label,String... args){
        JavaPlugin target=(JavaPlugin)plugin;
        target.onCommand(p,Objects.requireNonNull(target.getCommand(name)),label,args);
    }
    private Object invoke(String name,Class<?>[] types,Object... args)throws Exception{
        Method m=plugin.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(plugin,args);
    }
    private void check(boolean ok,String what){if(!ok)throw new AssertionError(what);assertions++;}
    private Object fallback(Class<?> type){if(type==boolean.class)return false;if(type==int.class)return 0;if(type==long.class)return 0L;if(type==double.class)return 0d;if(type==float.class)return 0f;return null;}
    @Override public void onEnable(){Bukkit.getScheduler().runTaskLater(this,()->{try{test();}catch(Throwable e){getLogger().log(java.util.logging.Level.SEVERE,"ORBIT_PROBE_FAIL",e);}},40L);}
    private void test()throws Exception{
        plugin=Bukkit.getPluginManager().getPlugin("OrbitAdmin");
        currentWorld=Bukkit.getWorlds().getFirst();currentLocation=currentWorld.getSpawnLocation();
        adminPermissionTests();
        PersistentDataContainer data=new ItemStack(Material.PAPER).getItemMeta().getPersistentDataContainer();
        UUID id=PROBE_UUID;
        PlayerInventory inventory=(PlayerInventory)Proxy.newProxyInstance(getClassLoader(),new Class[]{PlayerInventory.class},(proxy,m,a)->switch(m.getName()){
            case "getContents"->slots.clone();case "getSize"->41;case "getItem"->slots[(int)a[0]];
            case "setItem"->{slots[(int)a[0]]=(ItemStack)a[1];yield null;}
            default->fallback(m.getReturnType());
        });
        Player player=(Player)Proxy.newProxyInstance(getClassLoader(),new Class[]{Player.class},(proxy,m,a)->switch(m.getName()){
            case "getUniqueId"->id;case "getName"->"OrbitProbe";case "getInventory"->inventory;
            case "getPersistentDataContainer"->data;case "hasPermission"->permissions.contains(String.valueOf(a[0]));
            case "openInventory"->{opened=(Inventory)a[0];yield null;}
            case "getGameMode"->mode;
            case "getWorld"->currentWorld;
            case "getLocation"->currentLocation.clone();
            case "teleport"->{if(teleportResult){currentLocation=((Location)a[0]).clone();currentWorld=currentLocation.getWorld();teleports++;}yield teleportResult;}
            case "setGameMode"->{mode=(GameMode)a[0];yield null;}
            case "getAllowFlight"->flying;
            case "setAllowFlight"->{flying=(boolean)a[0];yield null;}
            case "getStatistic"->{if(a[0]!=Statistic.PLAYER_KILLS)throw new AssertionError("Usar somente abates de jogadores");yield kills;}
            case "showTitle"->{shownTitle=(net.kyori.adventure.title.Title)a[0];yield null;}
            case "playSound"->{check(a[1]==Sound.ENTITY_ENDER_DRAGON_GROWL,"Som do dragao correto");sounds++;yield null;}
            default->fallback(m.getReturnType());
        });
        Class<?>[] p={Player.class};
        check(!(boolean)invoke("allowed",new Class[]{Player.class,String.class},player,"open"),"Normal bloqueado");
        permissions.add("orbitadmin.open");
        check(!(boolean)invoke("allowed",new Class[]{Player.class,String.class},player,"ban"),"Abrir nao concede ban");
        slots[8]=new ItemStack(Material.DIAMOND_SWORD);
        invoke("giveStar",p,player);check(slots[0].getType()==Material.DIAMOND_SWORD&&(boolean)invoke("isStar",new Class[]{ItemStack.class},slots[8]),"Preservar item antigo e mover estrela para slot 9");
        slots[8]=null;invoke("giveStar",p,player);
        check((boolean)invoke("isStar",new Class[]{ItemStack.class},slots[8]),"Estrela marcada no slot 9");
        invoke("giveStar",p,player);int starCount=0;for(ItemStack item:slots)if((boolean)invoke("isStar",new Class[]{ItemStack.class},item))starCount++;check(starCount==1,"Nao duplicar estrela carregada");
        slots[0]=new ItemStack(Material.NETHER_STAR,3);invoke("storeStar",p,player);
        check(slots[8]==null,"Guardar remove estrela administrativa");check(slots[0].getAmount()==3,"Preservar estrelas naturais");
        invoke("initialStar",p,player);check(slots[8]==null,"Nao devolver estrela guardada");
        invoke("main",p,player);check(opened.getSize()==27,"Menu principal real criado");
        check(opened.getItem(10)==null&&opened.getItem(14)==null,"Ocultar modo e ban sem permissao");
        permissions.addAll(List.of("orbitadmin.gamemode","orbitadmin.unban","orbitadmin.fly","orbitadmin.vanish","orbitadmin.spawn"));
        invoke("main",p,player);check(opened.getItem(10)!=null&&opened.getItem(14)!=null,"Exibir ferramentas autorizadas");
        invoke("modes",p,player);check(opened.getItem(10).getType()==Material.IRON_SWORD&&opened.getItem(13).getType()==Material.ENDER_EYE,"Quatro modos disponiveis");
        invoke("bans",new Class[]{Player.class,int.class},player,0);check(opened.getSize()==54,"Lista de bans real criada");
        Field hierarchyField=plugin.getClass().getDeclaredField("staffHierarchy");hierarchyField.setAccessible(true);Object hierarchy=hierarchyField.get(plugin);
        check(!(boolean)call(hierarchy,"canPunish",new Class[]{Player.class,Player.class,String.class},player,player,"kick"),"Impedir autopunicao");
        for(String name:List.of("gm","kick","ban","tempban","unban","warn","advertir","mute","silenciar","unmute","staff","tp","bring","fly","vanish","spawn","jogadores","bans"))
            check(Bukkit.getPluginCommand(name)!=null&&Bukkit.getPluginCommand(name).getPlugin()==plugin,"Comando registrado: "+name);
        permissions.remove("orbitadmin.gamemode");
        command(player,"gm","gmc");check(mode==GameMode.SURVIVAL,"Atalho respeita permissao");
        permissions.add("orbitadmin.gamemode");
        command(player,"gm","gmc");check(mode==GameMode.CREATIVE,"Atalho gmc");
        command(player,"gm","gm","espectador");check(mode==GameMode.SPECTATOR,"Modo por nome portugues");
        command(player,"gm","gm","2");check(mode==GameMode.ADVENTURE,"Modo numerico");
        command(player,"gm","gm","invalido");check(mode==GameMode.ADVENTURE,"Modo invalido sem efeito");
        command(player,"gm","gms");check(mode==GameMode.SURVIVAL,"Atalho gms");
        opened=null;command(player,"fly","fly");check(flying&&opened==null,"Voo por texto sem abrir menu");
        command(player,"fly","fly");check(!flying,"Desligar voo por texto");
        var banList=(org.bukkit.ban.ProfileBanList)Bukkit.getBanList(BanList.Type.PROFILE);
        var profile=Bukkit.createPlayerProfile(UUID.randomUUID(),"OrbitTestBan");
        try{
            banList.addBan(profile,"Teste isolado",(Date)null,"OrbitAdminProbe");
            opened=null;command(player,"unban","unban","OrbitTestBan");
            check(banList.isBanned(profile)&&opened==null,"Desbanimento espera confirmacao textual");
            permissions.remove("orbitadmin.unban");command(player,"admin","admin","confirmar");
            check(banList.isBanned(profile),"Permissao revalidada na confirmacao");
            permissions.add("orbitadmin.unban");command(player,"unban","unban","OrbitTestBan");
            command(player,"admin","admin","cancelar");command(player,"admin","admin","confirmar");
            check(banList.isBanned(profile),"Cancelamento impede desbanimento");
            command(player,"unban","unban",profile.getUniqueId().toString());command(player,"admin","admin","confirmar");
            check(!banList.isBanned(profile),"Desbanimento por UUID e confirmacao aplica API real");
        }finally{banList.pardon(profile);}
        permissions.remove("orbitadmin.open");command(player,"gm","gmc");
        check(mode==GameMode.SURVIVAL,"Permissao de ferramenta sozinha nao concede acesso");
        lobbyTests(player);
        entranceTests(player);
        promotionTests(player);
    }
    private void adminPermissionTests() throws Exception{
        var lp=net.luckperms.api.LuckPermsProvider.get();
        var admin=lp.getGroupManager().getGroup("admin");
        check(admin!=null,"Grupo admin existente no teste isolado");
        var manager=lp.getGroupManager().getGroup("gerente");
        var support=lp.getGroupManager().getGroup("suporte");
        var mod=lp.getGroupManager().getGroup("mod");
        check(manager!=null&&support!=null&&mod!=null,"Grupos da hierarquia carregados");
        java.util.function.BiPredicate<net.luckperms.api.model.group.Group,String> has=(group,node)->group.getNodes().stream()
            .anyMatch(n->n instanceof net.luckperms.api.node.types.PermissionNode p&&p.getPermission().equals(node)&&p.getValue());
        java.util.function.BiPredicate<net.luckperms.api.model.group.Group,String> inherits=(group,parentGroup)->group.getNodes().stream()
            .anyMatch(n->n instanceof net.luckperms.api.node.types.InheritanceNode i&&i.getGroupName().equals(parentGroup));
        check(inherits.test(admin,"default")&&inherits.test(manager,"default")&&inherits.test(support,"default"),"Herança Default preservada nos staffs");
        check(has.test(support,"orbitadmin.warn")&&has.test(support,"orbitadmin.mute")&&!has.test(support,"orbitadmin.kick"),"Suporte limitado a advertir e silenciar");
        check(has.test(mod,"orbitadmin.kick")&&has.test(mod,"orbitadmin.tempban")&&!has.test(mod,"orbitadmin.ban"),"Moderador recebe kick e ban temporario, sem ban permanente");
        check(has.test(admin,"orbitadmin.ban")&&!has.test(admin,"orbitadmin.staff.manage")&&!has.test(admin,"orbitlobby.manage"),"Admin modera sem gerir cargos ou lobby");
        check(has.test(manager,"orbitadmin.staff.manage")&&has.test(manager,"orbitlobby.manage"),"Gerente gere equipe e lobby");
        for(var group:List.of(admin,manager,support,mod))
            check(group.getNodes().stream().noneMatch(n->n instanceof net.luckperms.api.node.types.PermissionNode p&&(p.getPermission().equals("*")||p.getPermission().endsWith(".*")||p.getPermission().equals("minecraft.command.*"))),"Sem wildcard no grupo "+group.getName());
        var user=lp.getUserManager().loadUser(PROBE_UUID,"OrbitModeProbe").join();
        var parent=net.luckperms.api.node.types.InheritanceNode.builder("admin").build();
        user.data().add(parent);
        String commandPermission="orbitadmin.open";
        var grant=net.luckperms.api.node.types.PermissionNode.builder("*").value(true).build();
        var off=net.luckperms.api.node.types.PermissionNode.builder(commandPermission).value(false).withContext("orbit-admin-mode","off").build();
        var wildcardOff=net.luckperms.api.node.types.PermissionNode.builder("*").value(false).withContext("orbit-admin-mode","off").build();
        try{
            user.data().add(grant);user.data().add(parent);
            check(user.getCachedData().getPermissionData(user.getQueryOptions()).checkPermission(commandPermission)==net.luckperms.api.util.Tristate.TRUE,"Permissao de staff ativa antes do Admin Mode off");
            user.transientData().add(off);user.transientData().add(wildcardOff);
            var context=lp.getContextManager().getContextSetFactory().immutableOf("orbit-admin-mode","off");
            var options=net.luckperms.api.query.QueryOptions.contextual(context);
            check(user.getCachedData().getPermissionData(options).checkPermission(commandPermission)==net.luckperms.api.util.Tristate.FALSE,"Negacao contextual bloqueia permissao de staff");
            check(user.getCachedData().getPermissionData(options).checkPermission("orbit.plugin.nao.registrado")==net.luckperms.api.util.Tristate.FALSE,"Negacao contextual bloqueia permissao arbitraria do wildcard");
            user.transientData().remove(off);user.transientData().remove(wildcardOff);
            check(user.getCachedData().getPermissionData(user.getQueryOptions()).checkPermission(commandPermission)==net.luckperms.api.util.Tristate.TRUE,"Retirar contexto nao altera permissao global do grupo");
            getLogger().info("ADMIN_MODE_PERMISSION_PROBE_PASS");
        }finally{
            user.transientData().remove(off);user.transientData().remove(wildcardOff);user.data().remove(grant);
            lp.getUserManager().saveUser(user).join();
        }
    }
    private void promotionTests(Player player)throws Exception{
        Field f=plugin.getClass().getDeclaredField("promotions");f.setAccessible(true);Object promotions=f.get(plugin);
        var eclipse=net.luckperms.api.node.types.InheritanceNode.builder("eclipse").build();
        var admin=net.luckperms.api.node.types.InheritanceNode.builder("admin").build();
        Object low=call(promotions,"highest",new Class[]{Collection.class},List.of(eclipse));
        Object high=call(promotions,"highest",new Class[]{Collection.class},List.of(eclipse,admin));
        Class<?> rank=low.getClass();
        check((boolean)call(promotions,"upward",new Class[]{rank,rank},null,low),"Default para ECLIPSE anuncia");
        check((boolean)call(promotions,"upward",new Class[]{rank,rank},low,high),"ECLIPSE para Admin anuncia");
        check(!(boolean)call(promotions,"upward",new Class[]{rank,rank},high,low),"Rebaixamento nao anuncia");
        check(!(boolean)call(promotions,"upward",new Class[]{rank,rank},high,high),"Cargo repetido nao anuncia");
        var local=net.luckperms.api.node.types.InheritanceNode.builder("admin").withContext("world","test").build();
        check(call(promotions,"highest",new Class[]{Collection.class},List.of(local))==null,"Cargo contextual nao vira promocao global");
        var title=(net.kyori.adventure.title.Title)call(promotions,"title",new Class[]{String.class,rank},"OrbitProbe",high);
        var plain=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        check(plain.serialize(title.title()).equals("OrbitProbe"),"Nick em destaque");
        check(plain.serialize(title.subtitle()).equals("se tornou "+(char)0xe002),"Subtitulo usa tag Admin do pack");
        check(title.title().color().asHexString().equalsIgnoreCase("#FF7A00"),"Cor do cargo no nick");
        call(promotions,"show",new Class[]{Player.class,net.kyori.adventure.title.Title.class},player,title);
        check(shownTitle==title&&sounds==1,"Titulo e som entregues ao destinatario");
        // Exercise actual LuckPerms node events, including clear/add used by parent set.
        var user=net.luckperms.api.LuckPermsProvider.get().getUserManager().loadUser(UUID.randomUUID(),"OrbitPromProbe").join();
        List<String> announcements=new ArrayList<>();
        var logger=((JavaPlugin)plugin).getLogger();
        var handler=new java.util.logging.Handler(){
            public void publish(java.util.logging.LogRecord record){if(record.getMessage().contains("Promoção anunciada: OrbitPromProbe"))announcements.add(record.getMessage());}
            public void flush(){}public void close(){}
        };
        logger.addHandler(handler);user.data().add(eclipse);
        Bukkit.getScheduler().runTaskLater(this,()->{
            try{check(announcements.size()==1,"Evento real LuckPerms anuncia ECLIPSE uma vez");user.data().clear();user.data().add(eclipse);
                Bukkit.getScheduler().runTaskLater(this,()->{
                    try{check(announcements.size()==1,"Parent set repetido nao duplica anuncio");user.data().clear();user.data().add(admin);
                        Bukkit.getScheduler().runTaskLater(this,()->{
                            try{check(announcements.size()==2,"Promocao real para Admin anuncia");user.data().clear();user.data().add(eclipse);
                                Bukkit.getScheduler().runTaskLater(this,()->{
                                    try{check(announcements.size()==2,"Rebaixamento real nao anuncia");getLogger().info("ORBIT_PROBE_PASS: "+assertions+" verificacoes");}
                                    catch(Throwable e){getLogger().log(java.util.logging.Level.SEVERE,"ORBIT_PROBE_FAIL",e);}
                                    finally{logger.removeHandler(handler);user.data().clear();}
                                },15L);
                            }catch(Throwable e){logger.removeHandler(handler);getLogger().log(java.util.logging.Level.SEVERE,"ORBIT_PROBE_FAIL",e);}
                        },15L);
                    }catch(Throwable e){logger.removeHandler(handler);getLogger().log(java.util.logging.Level.SEVERE,"ORBIT_PROBE_FAIL",e);}
                },15L);
            }catch(Throwable e){logger.removeHandler(handler);getLogger().log(java.util.logging.Level.SEVERE,"ORBIT_PROBE_FAIL",e);}
        },15L);
    }
    private void entranceTests(Player player)throws Exception{
        Field f=plugin.getClass().getDeclaredField("entrances");f.setAccessible(true);Object entrances=f.get(plugin);
        Field c=entrances.getClass().getDeclaredField("config");c.setAccessible(true);
        var config=(org.bukkit.configuration.file.YamlConfiguration)c.get(entrances);
        for(int count:new int[]{0,99,100,499,500,999,1000,10000}){
            String section=count>=1000?"tiers.lenda.messages":count>=500?"tiers.veterano.messages":count>=100?"tiers.combatente.messages":"normal";
            String chosen=(String)call(entrances,"select",new Class[]{int.class},count);
            check(config.getStringList(section).contains(chosen),"Faixa correta para "+count+" abates");
        }
        kills=1000;long now=1_000_000L;
        var component=(net.kyori.adventure.text.Component)call(entrances,"announcement",new Class[]{Player.class,long.class},player,now);
        String plain=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(component);
        check(plain.contains("OrbitProbe")&&!plain.contains("{player}")&&!plain.contains("{kills}"),"Substituir nick e contagem reais");
        check(call(entrances,"announcement",new Class[]{Player.class,long.class},player,now+1)==null,"Reentrada imediata silenciada");
        call(entrances,"reload",new Class[]{});
        check(call(entrances,"announcement",new Class[]{Player.class,long.class},player,now+599_999L)==null,"Reload preserva cooldown no jogador");
        check(call(entrances,"announcement",new Class[]{Player.class,long.class},player,now+600_000L)!=null,"Mensagem liberada ao terminar intervalo");
        var hidden=new org.bukkit.event.player.PlayerJoinEvent(player,(net.kyori.adventure.text.Component)null);
        call(entrances,"join",new Class[]{org.bukkit.event.player.PlayerJoinEvent.class},hidden);check(hidden.joinMessage()==null,"Respeitar mensagem silenciada por outro plugin");
        config=(org.bukkit.configuration.file.YamlConfiguration)c.get(entrances);config.set("enabled",false);
        var original=net.kyori.adventure.text.Component.text("Original");var disabled=new org.bukkit.event.player.PlayerJoinEvent(player,original);
        call(entrances,"join",new Class[]{org.bukkit.event.player.PlayerJoinEvent.class},disabled);check(disabled.joinMessage().equals(original),"Desativado preserva mensagem original");
        config.set("enabled",true);config.set("cooldown-seconds",0);
        var event=new org.bukkit.event.player.PlayerJoinEvent(player,original);call(entrances,"join",new Class[]{org.bukkit.event.player.PlayerJoinEvent.class},event);
        check(event.joinMessage()!=null&&!event.joinMessage().equals(original),"Evento substitui mensagem padrao");
        config.set("normal",List.of());config.set("tiers",null);
        check(call(entrances,"select",new Class[]{int.class},0).equals("{player} chegou à Orbit."),"Configuracao vazia tem frase de reserva");
        call(entrances,"reload",new Class[]{});
    }
    private void lobbyTests(Player player)throws Exception{
        Field field=plugin.getClass().getDeclaredField("lobby");field.setAccessible(true);Object lobby=field.get(plugin);
        var path=((JavaPlugin)plugin).getDataFolder().toPath().resolve("lobby.yml");byte[] original=java.nio.file.Files.readAllBytes(path);
        World hub=Bukkit.getWorlds().getFirst();World other=Bukkit.getWorld("orbit-probe-world");
        if(other==null)other=Bukkit.createWorld(new WorldCreator("orbit-probe-world").type(WorldType.FLAT));
        if(other==null||other.getEnvironment()!=World.Environment.NORMAL)throw new IllegalStateException("Mundo normal isolado indisponivel para teste");
        Class<?>[] playerFlag={Player.class,boolean.class};Class<?>[] item={ItemStack.class};
        try{
            Field queuedField=lobby.getClass().getDeclaredField("queuedTeleports");queuedField.setAccessible(true);
            Map<?,?> queued=(Map<?,?>)queuedField.get(lobby);
            for(String name:List.of("lobby","spawn","setlobby","modos"))check(Bukkit.getPluginCommand(name).getPlugin()==plugin,"Comando lobby registrado: "+name);
            permissions.clear();permissions.add("orbitlobby.use");
            opened=null;command(player,"modos","modos");check(opened!=null&&opened.getSize()==54,"Jogador normal abre seletor sem admin");
            check(!(boolean)call(lobby,"ready",new Class[]{String.class},"survival"),"Survival sem destino indisponivel");
            int before=teleports;command(player,"modos","modos","ir","survival");check(teleports==before,"Em breve nao teleporta");
            currentWorld=other;currentLocation=other.getSpawnLocation();command(player,"setlobby","setlobby");
            check(((Location)call(lobby,"location",new Class[]{String.class},"lobby")).getWorld().equals(hub),"Normal nao altera lobby");
            Arrays.fill(slots,null);slots[0]=new ItemStack(Material.DIAMOND_SWORD);currentWorld=hub;currentLocation=hub.getSpawnLocation();
            call(lobby,"syncCompass",playerFlag,player,true);check(slots[0].getType()==Material.DIAMOND_SWORD,"Bussola nao sobrescreve slot ocupado");
            slots[0]=null;call(lobby,"syncCompass",playerFlag,player,true);check((boolean)call(lobby,"isCompass",item,slots[4]),"Seletor marcado no centro da hotbar");
            ItemStack originalCompass=slots[4];call(lobby,"syncCompass",playerFlag,player,true);int compassCount=0;for(ItemStack value:slots)if((boolean)call(lobby,"isCompass",item,value))compassCount++;check(compassCount==1&&(boolean)call(lobby,"isCompass",item,slots[4]),"Entrada repetida nao duplica seletor");
            slots[2]=originalCompass.clone();call(lobby,"syncCompass",playerFlag,player,false);check(slots[2]==null,"Limpeza de duplicata marcada");
            slots[1]=new ItemStack(Material.COMPASS);currentWorld=other;call(lobby,"syncCompass",playerFlag,player,false);
            check(slots[4]==null&&slots[1].getType()==Material.COMPASS,"Saida remove somente bussola de lobby");
            currentLocation=other.getSpawnLocation();command(player,"spawn","spawn");check(queued.containsKey(player.getUniqueId()),"Spawn publico agenda teleporte na fila");
            call(lobby,"cancelQueuedTeleport",new Class[]{Player.class},player);currentWorld=hub;currentLocation=hub.getSpawnLocation();call(lobby,"syncCompass",playerFlag,player,true);
            check((boolean)call(lobby,"isCompass",item,slots[4]),"Seletor reaparece ao chegar no lobby");
            currentWorld=other;currentLocation=other.getSpawnLocation();command(player,"lobby","lobby");
            check(queued.containsKey(player.getUniqueId())&&currentWorld.equals(other),"Lobby usa fila sem teleportar fora dela");call(lobby,"cancelQueuedTeleport",new Class[]{Player.class},player);
            permissions.add("orbitlobby.manage");currentWorld=hub;currentLocation=hub.getSpawnLocation();
            command(player,"modos","modos","set","survival");check(!(boolean)call(lobby,"ready",new Class[]{String.class},"survival"),"Modo nao pode usar mundo do lobby");
            currentWorld=other;currentLocation=other.getSpawnLocation();command(player,"modos","modos","set","survival");
            check((boolean)call(lobby,"ready",new Class[]{String.class},"survival"),"Modo em outro mundo ativado");
            command(player,"setlobby","setlobby");check(((Location)call(lobby,"location",new Class[]{String.class},"lobby")).getWorld().equals(hub),"Lobby nao pode usar mundo de modo cadastrado");
            command(player,"modos","modos","reload");check((boolean)call(lobby,"ready",new Class[]{String.class},"survival"),"Destino persiste apos recarregar arquivo");
            currentWorld=hub;currentLocation=hub.getSpawnLocation();command(player,"modos","modos","ir","survival");
            check(queued.containsKey(player.getUniqueId()),"Entrar no modo agenda teleporte");call(lobby,"cancelQueuedTeleport",new Class[]{Player.class},player);
            command(player,"modos","modos","desativar","survival");before=teleports;command(player,"modos","modos","ir","survival");check(teleports==before,"Modo desativado nao teleporta");
            command(player,"modos","modos","adicionar","probe_mode","Modo teste");
            check(((List<?>)call(lobby,"modeIds",new Class[]{})).contains("probe_mode"),"Cadastro de modo em breve");
            command(player,"modos","modos","adicionar","../bad","Invalido");check(!((List<?>)call(lobby,"modeIds",new Class[]{})).contains("../bad"),"ID invalido rejeitado");
            permissions.remove("orbitlobby.use");opened=null;command(player,"modos","modos");check(opened!=null,"Acesso normal ao seletor continua disponivel para cargos administrativos");
        }finally{java.nio.file.Files.write(path,original);permissions.add("orbitlobby.use");permissions.add("orbitlobby.manage");command(player,"modos","modos","reload");}
    }
}
