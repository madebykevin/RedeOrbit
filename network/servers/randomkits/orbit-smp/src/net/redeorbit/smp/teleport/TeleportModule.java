package net.redeorbit.smp.teleport;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.redeorbit.smp.OrbitSMP;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.CompletionException;

/** SMP-only homes, spawn, RTP, TPA and combat-tag. */
public final class TeleportModule implements Listener, CommandExecutor {
    private final OrbitSMP plugin;
    private final TeleportStore store;
    private final java.io.File settingsFile;
    private final FileConfiguration settings;
    private final Map<UUID,Request> requestsByReceiver=new HashMap<>();
    private final Map<UUID,Long> combatUntil=new HashMap<>();
    private final Map<UUID,UUID> pendingByMover=new HashMap<>();
    private final Set<UUID> entryRtpPending=new HashSet<>();
    private final Map<UUID,List<String>> homeMenuData=new HashMap<>();
    private final Map<UUID,String> homeDeletionPending=new HashMap<>();
    private final Random random=new Random();
    private final String rootWorld;
    private final BukkitTask cleanup;

    public TeleportModule(OrbitSMP plugin)throws Exception{
        this.plugin=plugin;this.store=new TeleportStore(new java.io.File(plugin.getDataFolder(),"teleports.db"));
        settingsFile=new java.io.File(plugin.getDataFolder(),"teleport.yml");
        plugin.saveResource("teleport.yml",false);settings=YamlConfiguration.loadConfiguration(settingsFile);
        rootWorld=settings.getString("teleport.root-world","smp");
        for(String name:List.of("orbitsmpspawn","setspawn","setrtp","sethome","home","homes","delhome","rtp","tpa","tpaccept","tpdeny","tpahere","tpacancel","tpauto"))
            Objects.requireNonNull(plugin.getCommand(name),"command "+name).setExecutor(this);
        setupHomesMenu();
        Bukkit.getPluginManager().registerEvents(this,plugin);
        cleanup=Bukkit.getScheduler().runTaskTimer(plugin,this::cleanExpired,20L,20L);
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        String name=command.getName().toLowerCase(Locale.ROOT);
        if(!(sender instanceof Player player)){sender.sendMessage("Este comando deve ser usado por um jogador.");return true;}
        if(!plugin.isSmpWorld(player.getWorld().getName())&&!name.equals("setspawn")&&!name.equals("orbitsmpspawn")&&!(name.equals("rtp")&&isRtpEntryWorld(player.getWorld().getName()))){plugin.tell(player,"<red>Este comando só funciona no modo SMP.");return true;}
        UUID id=plugin.accountId(player);if(id==null){plugin.tell(player,"<red>Entre com sua conta antes de usar teletransportes.");return true;}
        switch(name){
            case "orbitsmpspawn"->spawn(player);
            case "setspawn"->setSpawn(player);
            case "setrtp"->setRtp(player);
            case "sethome"->setHome(player,id,args);
            case "home"->home(player,id,args);
            case "homes"->{if(args.length==0&&openHomesMenu(player,id)){}else homes(player,id);}
            case "delhome"->deleteHome(player,id,args);
            case "rtp"->rtp(player,id);
            case "tpa"->request(player,id,args,false);
            case "tpahere"->request(player,id,args,true);
            case "tpaccept"->accept(player,id);
            case "tpdeny"->deny(player);
            case "tpacancel"->cancelBySender(player);
            case "tpauto"->toggleAuto(player,id);
            default->plugin.tell(player,"<red>Comando de teleporte desconhecido.");
        }
        return true;
    }

    private void setupHomesMenu(){var api=plugin.customMenus();if(api==null||!api.available())return;
        api.registerAction("orbit.smp.home",(p,value)->{if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Homes só funcionam nos mundos do SMP.");return true;}int index;try{index=Integer.parseInt(value);}catch(NumberFormatException ex){return true;}List<String> names=homeMenuData.getOrDefault(p.getUniqueId(),List.of());if(index<0||index>=names.size()){plugin.tell(p,"<gray>Esse espaço não tem uma home.");return true;}UUID account=plugin.accountId(p);if(account!=null)home(p,account,new String[]{names.get(index)});return true;});
        api.registerItemRenderer("orbit.smp.home",(p,value)->{int index;try{index=Integer.parseInt(value);}catch(NumberFormatException ex){return new ItemStack(Material.BARRIER);}List<String> names=homeMenuData.getOrDefault(p.getUniqueId(),List.of());if(index<0||index>=names.size())return new ItemStack(Material.GRAY_STAINED_GLASS_PANE);ItemStack item=new ItemStack(Material.ENDER_PEARL);var meta=item.getItemMeta();meta.displayName(plugin.mm("<light_purple>"+names.get(index)));meta.lore(List.of(plugin.mm("<gray>Clique para teleportar")));item.setItemMeta(meta);return item;});
        api.registerAction("orbit.smp.home.create",(p,value)->{if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Homes só funcionam nos mundos do SMP.");return true;}if(!api.prompt(p,"Digite o nome da home que deseja criar","orbit.smp.home.input"))plugin.tell(p,"<red>Não foi possível iniciar a criação da home.");return true;});
        api.registerAction("orbit.smp.home.delete",(p,value)->{if(!plugin.isSmpWorld(p.getWorld().getName()))return true;int index;try{index=Integer.parseInt(value);}catch(NumberFormatException ex){return true;}List<String> names=homeMenuData.getOrDefault(p.getUniqueId(),List.of());if(index<0||index>=names.size())return true;String name=names.get(index);homeDeletionPending.put(p.getUniqueId(),name);if(!api.prompt(p,"Confirme exclusão digitando EXCLUIR "+name,"orbit.smp.home.input"))homeDeletionPending.remove(p.getUniqueId());return true;});
        api.registerAction("orbit.smp.home.input",(p,value)->{if(!plugin.isSmpWorld(p.getWorld().getName()))return true;UUID account=plugin.accountId(p);if(account==null)return true;String deleting=homeDeletionPending.remove(p.getUniqueId());if(deleting!=null){if(value.equalsIgnoreCase("EXCLUIR "+deleting))deleteHome(p,account,new String[]{deleting});else plugin.tell(p,"<gray>Exclusão cancelada.");return true;}setHome(p,account,new String[]{value});return true;});
        if(api.has("smp_homes")||!api.create("smp_homes","<dark_purple>Minhas Homes",6))return;
        for(int slot=0;slot<45;slot++){api.set("smp_homes",slot,"ENDER_PEARL",1,"",List.of());api.action("smp_homes",slot,"left","CUSTOM","orbit.smp.home|"+slot);api.action("smp_homes",slot,"right","CUSTOM","orbit.smp.home.delete|"+slot);}
        api.set("smp_homes",49,"OAK_SIGN",1,"<green>Criar Home",List.of("<gray>Salvar posição atual"));api.action("smp_homes",49,"left","CUSTOM","orbit.smp.home.create|new");
    }
    private boolean openHomesMenu(Player p,UUID account){var api=plugin.customMenus();if(api==null||!api.available()||!api.has("smp_homes"))return false;store.homes(account).whenComplete((names,error)->main(p,()->{if(error!=null){failure(p,error);return;}homeMenuData.put(p.getUniqueId(),List.copyOf(names));if(!api.open(p,"smp_homes"))plugin.tell(p,"<red>Não foi possível abrir Minhas Homes.");}));return true;}

    private void spawn(Player p){if(blocked(p))return;Location dest=spawnLocation();if(dest==null){plugin.tell(p,"<red>Spawn do SMP não está disponível.");return;}teleport(p,dest,"<green>Você voltou ao spawn do SMP.");}
    private void setSpawn(Player p){
        if(!p.hasPermission("orbitsmp.teleport.manage")){plugin.tell(p,"<red>Sem permissao para definir o spawn.");return;}
        if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Defina o spawn do SMP dentro de um mundo do modo SMP.");return;}
        if(!safe(p.getLocation(),p)){plugin.tell(p,"<red>Esse ponto nao e seguro ou esta bloqueado pelo WorldGuard.");return;}
        Boolean shared=saveSharedModeSpawn(p.getLocation());
        if(Boolean.TRUE.equals(shared)){plugin.tell(p,"<green>Ponto de retorno do modo SMP atualizado.");return;}
        if(Boolean.FALSE.equals(shared)){plugin.tell(p,"<red>Nao foi possivel salvar o ponto de retorno do SMP.");return;}
        if(!p.hasPermission("orbitsmp.teleport.manage")){plugin.tell(p,"<red>Você não tem permissão para definir o spawn.");return;}
        if(!safe(p.getLocation(),p)){plugin.tell(p,"<red>Esse ponto não é seguro ou está bloqueado pelo WorldGuard.");return;}
        settings.set("teleport.spawn.world",p.getWorld().getName());settings.set("teleport.spawn.use-world-spawn",false);settings.set("teleport.spawn.x",p.getLocation().getX());settings.set("teleport.spawn.y",p.getLocation().getY());settings.set("teleport.spawn.z",p.getLocation().getZ());settings.set("teleport.spawn.yaw",p.getLocation().getYaw());settings.set("teleport.spawn.pitch",p.getLocation().getPitch());try{settings.save(settingsFile);}catch(java.io.IOException e){failure(p,e);return;}plugin.tell(p,"<green>Spawn do SMP atualizado neste ponto.");
    }
    private Boolean saveSharedModeSpawn(Location location){
        org.bukkit.plugin.Plugin admin=Bukkit.getPluginManager().getPlugin("OrbitAdmin");
        if(admin==null||!admin.isEnabled())return null;
        try{Object result=admin.getClass().getMethod("setModeSpawnPoint",String.class,Location.class).invoke(admin,"smp",location.clone());return result instanceof Boolean value?value:null;}
        catch(NoSuchMethodException ex){return null;}
        catch(ReflectiveOperationException|LinkageError ex){plugin.getLogger().warning("Nao foi possivel atualizar o ponto universal do SMP: "+ex.getMessage());return false;}
    }
    private Location sharedModeSpawn(){
        org.bukkit.plugin.Plugin admin=Bukkit.getPluginManager().getPlugin("OrbitAdmin");
        if(admin==null||!admin.isEnabled())return null;
        try{Object result=admin.getClass().getMethod("getModeSpawnPoint",String.class).invoke(admin,"smp");return result instanceof Location location?location.clone():null;}
        catch(ReflectiveOperationException|LinkageError ex){plugin.getLogger().warning("Nao foi possivel consultar o ponto universal do SMP: "+ex.getMessage());return null;}
    }
    private void setRtp(Player p){
        if(!p.hasPermission("orbitsmp.teleport.manage")){plugin.tell(p,"<red>Você não tem permissão para definir o centro do RTP.");return;}
        if(!plugin.isSmpWorld(p.getWorld().getName())){plugin.tell(p,"<red>Defina o centro do RTP dentro de um mundo SMP.");return;}
        String path="teleport.rtp-origins."+p.getWorld().getName();Location l=p.getLocation();
        settings.set(path+".x",l.getX());settings.set(path+".z",l.getZ());
        try{settings.save(settingsFile);}catch(java.io.IOException e){failure(p,e);return;}
        plugin.tell(p,"<green>Centro do RTP definido em <white>"+p.getWorld().getName()+"<green>, X <white>"+(int)l.getX()+"<green>, Z <white>"+(int)l.getZ()+"<green>.");
    }

    private void setHome(Player p,UUID id,String[] args){
        if(blocked(p))return;if(args.length!=1||!validName(args[0])){plugin.tell(p,"<red>Uso: /sethome <nome> — nome: até 16 letras, números, _ ou -.");return;}
        if(!plugin.worldRule(p.getWorld().getName(),"homes",true)){plugin.tell(p,"<red>Casas estão desativadas neste mundo.");return;}
        if(!safe(p.getLocation(),p)){plugin.tell(p,"<red>Não dá para salvar casa em um local inseguro ou bloqueado.");return;}
        Location l=p.getLocation();TeleportStore.Home h=new TeleportStore.Home(args[0],l.getWorld().getName(),l.getX(),l.getY(),l.getZ(),l.getYaw(),l.getPitch());
        store.setHome(id,h,homeLimit(p)).whenComplete((ok,e)->main(p,()->{if(e!=null){failure(p,e);return;}if(ok==0)plugin.tell(p,"<red>Você atingiu seu limite de casas (<white>"+homeLimit(p)+"<red>).");else plugin.tell(p,"<green>Casa <white>"+args[0]+"<green> salva.");}));
    }
    private void home(Player p,UUID id,String[] args){
        if(blocked(p))return;if(args.length!=1||!validName(args[0])){plugin.tell(p,"<red>Uso: /home <nome>.");return;}
        store.home(id,args[0]).whenComplete((result,e)->main(p,()->{if(e!=null){failure(p,e);return;}if(result.isEmpty()){plugin.tell(p,"<red>Casa não encontrada. Use /homes para ver suas casas.");return;}
            TeleportStore.Home h=result.get();World w=Bukkit.getWorld(h.world());if(w==null||!plugin.isSmpWorld(w.getName())){plugin.tell(p,"<red>O mundo dessa casa não está disponível no SMP.");return;}if(!plugin.worldRule(w.getName(),"homes",true)){plugin.tell(p,"<red>Casas estão desativadas no mundo dessa casa.");return;}
            Location loc=new Location(w,h.x(),h.y(),h.z(),h.yaw(),h.pitch());if(!safe(loc,p)){plugin.tell(p,"<red>O local da casa não está seguro ou está bloqueado; atualize com /sethome.");return;}
            int cooldown=Math.max(0,settings.getInt("teleport.home-cooldown-seconds",0));store.reserveCooldown(id,"home",cooldown).whenComplete((remaining,cooldownError)->main(p,()->{if(cooldownError!=null)failure(p,cooldownError);else if(remaining>0)plugin.tell(p,"<red>Aguarde "+remaining+"s para usar outra casa.");else teleport(p,loc,"<green>Você foi para casa <white>"+h.name()+"<green>.");}));
        }));
    }
    private void homes(Player p,UUID id){store.homes(id).whenComplete((list,e)->main(p,()->{if(e!=null){failure(p,e);return;}plugin.tell(p,list.isEmpty()?"<gray>Você ainda não tem casas.":"<light_purple>Suas casas (<white>"+list.size()+"<light_purple>/<white>"+homeLimit(p)+"<light_purple>): <white>"+String.join("<gray>, <white>",list));}));}
    public java.util.concurrent.CompletableFuture<Integer> homesUsed(UUID id){return store.homes(id).thenApply(List::size);}
    private void deleteHome(Player p,UUID id,String[] args){if(args.length!=1||!validName(args[0])){plugin.tell(p,"<red>Uso: /delhome <nome>.");return;}store.deleteHome(id,args[0]).whenComplete((ok,e)->main(p,()->{if(e!=null)failure(p,e);else plugin.tell(p,ok?"<green>Casa removida.":"<red>Casa não encontrada.");}));}

    private void rtp(Player p,UUID id){
        if(blocked(p))return;String targetName=settings.getString("teleport.rtp-target-world",rootWorld);World world=Bukkit.getWorld(targetName);
        if(world==null){plugin.tell(p,"<red>Mundo de destino do RTP não está carregado: <white>"+targetName+"<red>.");return;}
        boolean legacyAllowed=settings.getStringList("teleport.rtp-worlds").stream().anyMatch(name->name.equalsIgnoreCase(world.getName()));
        if(!plugin.worldRule(world.getName(),"rtp",legacyAllowed)){plugin.tell(p,"<red>RTP está desativado neste mundo.");return;}
        int cooldown=settings.getInt("teleport.rtp-cooldown-seconds",300),attempts=settings.getInt("teleport.rtp-attempts",16);
        store.reserveCooldown(id,"rtp",cooldown).whenComplete((remaining,error)->main(p,()->{
            if(error!=null){failure(p,error);return;}if(remaining>0){plugin.tell(p,"<red>Espere "+remaining+"s para usar RTP novamente.");return;}
            plugin.tell(p,"<gray>Procurando local seguro<gray>...");findRtp(p,world,attempts,false);
        }));
    }
    private boolean isRtpEntryWorld(String world){return settings.getStringList("teleport.rtp-entry-worlds").stream().anyMatch(name->name.equalsIgnoreCase(world));}
    private void startEntryRtp(Player p){
        UUID id=p.getUniqueId();if(!entryRtpPending.add(id))return;
        String targetName=settings.getString("teleport.rtp-target-world",rootWorld);World world=Bukkit.getWorld(targetName);
        if(world==null){entryRtpPending.remove(id);plugin.getLogger().warning("RTP automatico cancelado: mundo nao carregado: "+targetName);return;}
        plugin.tell(p,"<gray>Buscando local seguro...");
        findRtp(p,world,Math.max(1,settings.getInt("teleport.rtp-attempts",16)),true);
    }
    private void findRtp(Player p,World w,int remaining,boolean entry){
        if(!p.isOnline()||(!plugin.isSmpWorld(p.getWorld().getName())&&!isRtpEntryWorld(p.getWorld().getName()))){if(entry)entryRtpPending.remove(p.getUniqueId());return;}
        if(remaining<=0){if(entry)entryRtpPending.remove(p.getUniqueId());plugin.tell(p,"<red>Não encontrei local seguro. Tente novamente.");return;}
        int min=Math.max(1,settings.getInt("teleport.rtp-min-distance",500)),max=Math.max(min+1,settings.getInt("teleport.rtp-max-distance",3500));
        double angle=random.nextDouble()*Math.PI*2, radius=Math.sqrt(random.nextDouble()*((double)max*max-(double)min*min)+(double)min*min);
        String originPath="teleport.rtp-origins."+w.getName();Location worldSpawn=w.getSpawnLocation();
        double originX=settings.getDouble(originPath+".x",worldSpawn.getX()),originZ=settings.getDouble(originPath+".z",worldSpawn.getZ());
        int x=(int)Math.round(originX+Math.cos(angle)*radius),z=(int)Math.round(originZ+Math.sin(angle)*radius);
        Location check=new Location(w,x, w.getMinHeight()+1,z);if(!w.getWorldBorder().isInside(check)){findRtp(p,w,remaining-1,entry);return;}
        w.getChunkAtAsync(x>>4,z>>4,true,false).whenComplete((chunk,error)->main(p,()->{
            if(error!=null||chunk==null){findRtp(p,w,remaining-1,entry);return;}
            int y=w.getHighestBlockYAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES)+1;Location dest=new Location(w,x+0.5,y,z+0.5,p.getLocation().getYaw(),0);
            if(!safe(dest,p)){findRtp(p,w,remaining-1,entry);return;}teleportRtp(p,dest,entry);
        }));
    }

    private void request(Player p,UUID id,String[] args,boolean here){
        if(blocked(p))return;if(args.length!=1){plugin.tell(p,"<red>Uso: /"+(here?"tpahere <jogador>":"tpa <jogador>")+".");return;}
        Player target=Bukkit.getPlayerExact(args[0]);if(target==null||target.equals(p)||!plugin.isSmpWorld(target.getWorld().getName())||plugin.accountId(target)==null){plugin.tell(p,"<red>Jogador SMP autenticado não encontrado.");return;}
        if(!settings.getBoolean("teleport.allow-cross-world-tpa",true)&&!target.getWorld().equals(p.getWorld())){plugin.tell(p,"<red>Pedidos de teleporte entre mundos estão desativados.");return;}
        if(inCombat(target)){plugin.tell(p,"<red>Esse jogador está em combate e não pode receber pedidos de teleporte.");return;}
        UUID mover=here?target.getUniqueId():p.getUniqueId();int cd=settings.getInt("teleport.tpa-cooldown-seconds",15);
        store.reserveCooldown(id,"tpa",cd).whenComplete((remaining,error)->main(p,()->{
            if(error!=null){failure(p,error);return;}if(remaining>0){plugin.tell(p,"<red>Aguarde "+remaining+"s para enviar outro pedido.");return;}
            store.tpaAuto(plugin.accountId(target)).whenComplete((auto,autoError)->main(p,()->{
                if(autoError!=null){failure(p,autoError);return;}
                Request req=new Request(p.getUniqueId(),target.getUniqueId(),here,System.currentTimeMillis()+settings.getInt("teleport.tpa-expiry-seconds",60)*1000L,mover);
                cancelParticipant(p);cancelParticipant(target);
                if(auto&&settings.getBoolean("teleport.allow-tpa-auto",false)){requestsByReceiver.put(target.getUniqueId(),req);accept(target,plugin.accountId(target));return;}
                requestsByReceiver.put(target.getUniqueId(),req);pendingByMover.put(mover,target.getUniqueId());
                String who=here?"<white>"+p.getName()+" <gray>pediu para você ir até ele.":"<white>"+p.getName()+" <gray>quer se teleportar até você.";
                target.sendMessage(plugin.prefix().append(plugin.mm(who)));
                target.sendMessage(plugin.prefix().append(Component.text("[ACEITAR]",NamedTextColor.GREEN).clickEvent(ClickEvent.runCommand("/tpaccept")).append(Component.text("  ",NamedTextColor.DARK_GRAY)).append(Component.text("[RECUSAR]",NamedTextColor.RED).clickEvent(ClickEvent.runCommand("/tpdeny")))));
                plugin.tell(p,"<green>Pedido enviado para <white>"+target.getName()+"<green>. Expira em "+settings.getInt("teleport.tpa-expiry-seconds",60)+"s.");
            }));
        }));
    }
    private void accept(Player receiver,UUID receiverId){
        Request req=requestsByReceiver.remove(receiver.getUniqueId());if(req==null){plugin.tell(receiver,"<red>Você não tem pedido de teleporte pendente.");return;}
        pendingByMover.remove(req.mover,receiver.getUniqueId());Player requester=Bukkit.getPlayer(req.requester);
        if(System.currentTimeMillis()>req.expiresAt||requester==null||!plugin.isSmpWorld(requester.getWorld().getName())||!plugin.isSmpWorld(receiver.getWorld().getName())){cancelRequest(req,"<red>Pedido expirou ou jogador saiu do SMP.");plugin.tell(receiver,"<red>Esse pedido não está mais válido.");return;}
        if(inCombat(requester)||inCombat(receiver)){cancelRequest(req,"<red>Pedido cancelado: alguém entrou em combate.");return;}
        Player mover=req.here?receiver:requester;Player destination=req.here?requester:receiver;
        if(!safe(destination.getLocation(),mover)){plugin.tell(receiver,"<red>O destino não é seguro ou está protegido pelo WorldGuard.");cancelRequest(req,"<red>Destino indisponível; pedido cancelado.");return;}
        teleport(mover,destination.getLocation(),"<green>Pedido aceito. Teleportando...");plugin.tell(receiver,"<green>Pedido de <white>"+requester.getName()+"<green> aceito.");
    }
    private void deny(Player p){Request req=requestsByReceiver.remove(p.getUniqueId());if(req==null){plugin.tell(p,"<red>Você não tem pedido pendente.");return;}pendingByMover.remove(req.mover,p.getUniqueId());Player requester=Bukkit.getPlayer(req.requester);if(requester!=null)plugin.tell(requester,"<red>"+p.getName()+" recusou seu pedido.");plugin.tell(p,"<gray>Pedido recusado.");}
    private void cancelBySender(Player p){Request found=null;UUID receiverId=null;for(var entry:requestsByReceiver.entrySet())if(entry.getValue().requester.equals(p.getUniqueId())){found=entry.getValue();receiverId=entry.getKey();break;}
        if(found==null){plugin.tell(p,"<red>Você não tem pedido enviado pendente.");return;}requestsByReceiver.remove(receiverId);pendingByMover.remove(found.mover,receiverId);cancelRequest(found,"<gray>Pedido cancelado.");plugin.tell(p,"<gray>Pedido cancelado.");}
    private void cancelRequest(Request req,String msg){Player a=Bukkit.getPlayer(req.requester),b=Bukkit.getPlayer(req.receiver);if(a!=null)plugin.tell(a,msg);if(b!=null)plugin.tell(b,msg);}
    private void toggleAuto(Player p,UUID id){if(!settings.getBoolean("teleport.allow-tpa-auto",false)){plugin.tell(p,"<red>Autoaceite está desativado pela administração.");return;}store.toggleTpaAuto(id).whenComplete((enabled,error)->main(p,()->{if(error!=null)failure(p,error);else plugin.tell(p,enabled?"<green>Autoaceite de TPA ativado.":"<yellow>Autoaceite de TPA desativado.");}));}

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void worldPvp(EntityDamageByEntityEvent e){if(!(e.getEntity() instanceof Player victim)||!plugin.isSmpWorld(victim.getWorld().getName()))return;Player attacker=e.getDamager() instanceof Player p?p:e.getDamager() instanceof Projectile projectile&&projectile.getShooter() instanceof Player p?p:null;if(attacker!=null&&!plugin.worldRule(victim.getWorld().getName(),"pvp",true))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void onDamage(EntityDamageByEntityEvent e){
        if(!(e.getEntity() instanceof Player victim))return;Player attacker=null;Entity damager=e.getDamager();
        if(damager instanceof Player p)attacker=p;else if(damager instanceof Projectile projectile&&projectile.getShooter() instanceof Player p)attacker=p;
        if(attacker==null||attacker.equals(victim)||!plugin.isSmpWorld(attacker.getWorld().getName())||!plugin.isSmpWorld(victim.getWorld().getName()))return;
        boolean newAttacker=!inCombat(attacker),newVictim=!inCombat(victim);int seconds=settings.getInt("teleport.combat-tag-seconds",15);long expiry=System.currentTimeMillis()+seconds*1000L;combatUntil.put(victim.getUniqueId(),expiry);combatUntil.put(attacker.getUniqueId(),expiry);
        if(newAttacker)plugin.tell(attacker,"<red>Combate iniciado. Teletransportes bloqueados por "+seconds+"s.");if(newVictim)plugin.tell(victim,"<red>Combate iniciado. Teletransportes bloqueados por "+seconds+"s.");
        cancelParticipant(victim);cancelParticipant(attacker);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void onSpawnCommand(PlayerCommandPreprocessEvent e){
        String[] parts=e.getMessage().substring(1).split("\\s+",2);if(parts.length==0||!parts[0].equalsIgnoreCase("spawn")||!plugin.isSmpWorld(e.getPlayer().getWorld().getName()))return;
        e.setCancelled(true);if(parts.length>1)plugin.tell(e.getPlayer(),"<red>Uso: /spawn.");else spawn(e.getPlayer());
    }
    @EventHandler public void onMove(PlayerMoveEvent e){
        if(e.getTo()==null)return;
        Player player=e.getPlayer();
        String entryRegion=settings.getString("teleport.rtp-entry-region","rtp_hole");
        if(!entryRegion.isBlank()&&e.getFrom().getWorld()==e.getTo().getWorld()
                &&(e.getFrom().getBlockX()!=e.getTo().getBlockX()||e.getFrom().getBlockY()!=e.getTo().getBlockY()||e.getFrom().getBlockZ()!=e.getTo().getBlockZ())
                &&isRtpEntryWorld(player.getWorld().getName())
                &&!insideRegion(e.getFrom(),entryRegion)&&insideRegion(e.getTo(),entryRegion))startEntryRtp(player);
        UUID receiver=pendingByMover.get(player.getUniqueId());if(receiver==null)return;
        if(e.getFrom().getWorld()!=e.getTo().getWorld()||e.getFrom().distanceSquared(e.getTo())>settings.getDouble("teleport.tpa-move-cancel-distance-squared",0.25)){
            Request req=requestsByReceiver.remove(receiver);pendingByMover.remove(e.getPlayer().getUniqueId(),receiver);if(req!=null)cancelRequest(req,"<red>Pedido cancelado porque o jogador que seria teleportado se moveu.");}
    }
    private boolean insideRegion(Location location,String regionId){
        if(!Bukkit.getPluginManager().isPluginEnabled("WorldGuard"))return false;
        try{return WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery().getApplicableRegions(BukkitAdapter.adapt(location)).getRegions().stream().anyMatch(region->region.getId().equalsIgnoreCase(regionId));}
        catch(Exception ex){plugin.getLogger().warning("Falha ao consultar regiao de RTP: "+ex.getMessage());return false;}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void protectEntryRtpFall(EntityDamageEvent e){
        if(e.getEntity() instanceof Player player&&entryRtpPending.contains(player.getUniqueId())&&e.getCause()==EntityDamageEvent.DamageCause.FALL)e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void onAnyDamage(EntityDamageEvent e){if(e.getEntity() instanceof Player p)cancelParticipant(p);}
    @EventHandler public void onQuit(PlayerQuitEvent e){Player p=e.getPlayer();entryRtpPending.remove(p.getUniqueId());homeMenuData.remove(p.getUniqueId());homeDeletionPending.remove(p.getUniqueId());if(inCombat(p)&&settings.getBoolean("teleport.combat-logout-kill",false)&&p.getHealth()>0)p.setHealth(0);cancelParticipant(p);}
    @EventHandler public void onDeath(PlayerDeathEvent e){clearCombat(e.getEntity().getUniqueId());cancelParticipant(e.getEntity());}
    @EventHandler public void onJoin(PlayerJoinEvent e){long expiry=combatUntil.getOrDefault(e.getPlayer().getUniqueId(),0L);if(expiry>System.currentTimeMillis())plugin.tell(e.getPlayer(),"<red>Você ainda está em combate por "+((expiry-System.currentTimeMillis()+999)/1000)+"s.");}

    private boolean blocked(Player p){long until=combatUntil.getOrDefault(p.getUniqueId(),0L);if(until<=System.currentTimeMillis()){combatUntil.remove(p.getUniqueId());return false;}plugin.tell(p,"<red>Você está em combate. Aguarde "+((until-System.currentTimeMillis()+999)/1000)+"s antes de se teleportar.");return true;}
    private boolean inCombat(Player p){return combatUntil.getOrDefault(p.getUniqueId(),0L)>System.currentTimeMillis();}
    private void cleanExpired(){long now=System.currentTimeMillis();combatUntil.entrySet().removeIf(e->e.getValue()<=now);requestsByReceiver.entrySet().removeIf(e->{if(e.getValue().expiresAt>now)return false;cancelRequest(e.getValue(),"<gray>Pedido de teleporte expirou.");pendingByMover.remove(e.getValue().mover,e.getKey());return true;});}
    private void cancelParticipant(Player p){UUID id=p.getUniqueId();Iterator<Map.Entry<UUID,Request>> iterator=requestsByReceiver.entrySet().iterator();while(iterator.hasNext()){var e=iterator.next();Request req=e.getValue();if(e.getKey().equals(id)||req.requester.equals(id)){iterator.remove();pendingByMover.remove(req.mover,e.getKey());cancelRequest(req,"<red>Pedido de teleporte cancelado após dano ou saída.");}}}
    private void clearCombat(UUID id){combatUntil.remove(id);}

    private boolean safe(Location l,Player player){
        if(l==null||l.getWorld()==null||l.getY()<=l.getWorld().getMinHeight()||l.getY()+1>=l.getWorld().getMaxHeight()||!l.getWorld().getWorldBorder().isInside(l))return false;
        Block floor=l.clone().subtract(0,1,0).getBlock(),feet=l.getBlock(),head=l.clone().add(0,1,0).getBlock();
        if(!floor.getType().isSolid()||floor.isLiquid()||!feet.isPassable()||feet.isLiquid()||!head.isPassable()||head.isLiquid())return false;
        if(hazard(floor.getType())||hazard(feet.getType())||hazard(head.getType()))return false;
        if(Bukkit.getPluginManager().isPluginEnabled("WorldGuard"))try{
            StateFlag.State entry=WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery().queryState(BukkitAdapter.adapt(l),WorldGuardPlugin.inst().wrapPlayer(player),Flags.ENTRY);
            if(entry==StateFlag.State.DENY)return false;
        }catch(Exception ex){plugin.getLogger().warning("WorldGuard recusou validar destino: "+ex.getMessage());return false;}
        return true;
    }
    private boolean hazard(Material m){return m==Material.LAVA||m==Material.FIRE||m==Material.SOUL_FIRE||m==Material.CAMPFIRE||m==Material.SOUL_CAMPFIRE||m==Material.MAGMA_BLOCK||m==Material.CACTUS||m==Material.POWDER_SNOW||m==Material.SWEET_BERRY_BUSH||m==Material.WITHER_ROSE||m==Material.POINTED_DRIPSTONE;}
    public Location configuredSpawnLocation(){return spawnLocation();}
    private Location spawnLocation(){Location shared=sharedModeSpawn();if(shared!=null)return shared;String worldName=settings.getString("teleport.spawn.world",rootWorld);World w=Bukkit.getWorld(worldName);if(w==null)return null;if(settings.getBoolean("teleport.spawn.use-world-spawn",false))return w.getSpawnLocation();Location fallback=w.getSpawnLocation();return new Location(w,settings.getDouble("teleport.spawn.x",fallback.getX()),settings.getDouble("teleport.spawn.y",fallback.getY()),settings.getDouble("teleport.spawn.z",fallback.getZ()),(float)settings.getDouble("teleport.spawn.yaw",fallback.getYaw()),(float)settings.getDouble("teleport.spawn.pitch",fallback.getPitch()));}
    private void teleportRtp(Player p,Location l,boolean entry){
        if(!canLeave(p)){if(entry)entryRtpPending.remove(p.getUniqueId());plugin.tell(p,"<red>O WorldGuard bloqueia sua saída desta região por teleporte.");return;}
        p.teleportAsync(l).whenComplete((ok,error)->main(p,()->{
            if(entry)entryRtpPending.remove(p.getUniqueId());
            if(error!=null||!Boolean.TRUE.equals(ok))plugin.tell(p,"<red>Não foi possível concluir o teleporte.");
            else{p.setFallDistance(0);plugin.tell(p,"<green>Você chegou a um local seguro no SMP.");}
        }));
    }
    private void teleport(Player p,Location l,String message){if(inCombat(p)){blocked(p);return;}if(!safe(l,p)){plugin.tell(p,"<red>Destino inseguro, inválido ou bloqueado pelo WorldGuard.");return;}if(!canLeave(p)){plugin.tell(p,"<red>O WorldGuard bloqueia sua saída desta região por teleporte.");return;}p.teleportAsync(l).whenComplete((ok,error)->main(p,()->{if(error!=null||!Boolean.TRUE.equals(ok))plugin.tell(p,"<red>Não foi possível concluir o teleporte.");else plugin.tell(p,message);}));}
    private boolean canLeave(Player p){if(!Bukkit.getPluginManager().isPluginEnabled("WorldGuard"))return true;try{return WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery().queryState(BukkitAdapter.adapt(p.getLocation()),WorldGuardPlugin.inst().wrapPlayer(p),Flags.EXIT_VIA_TELEPORT)!=StateFlag.State.DENY;}catch(Exception ex){plugin.getLogger().warning("WorldGuard recusou validar origem: "+ex.getMessage());return false;}}
    public int homeLimit(Player p){int limit=settings.getInt("teleport.default-home-limit",2);var section=settings.getConfigurationSection("teleport.home-limits");if(section!=null)for(String key:section.getKeys(false))if(p.hasPermission(key))limit=Math.max(limit,settings.getInt("teleport.home-limits."+key,limit));return Math.max(0,Math.min(50,limit));}
    private boolean validName(String s){return s!=null&&s.matches("[A-Za-z0-9_-]{1,16}");}
    private void main(Player p,Runnable task){if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{if(p.isOnline())task.run();});}
    private void failure(Player p,Throwable e){Throwable c=e instanceof CompletionException&&e.getCause()!=null?e.getCause():e;plugin.getLogger().warning("Falha no teleporte persistente: "+c.getMessage());plugin.tell(p,"<red>Não foi possível concluir a solicitação. Tente novamente.");}
    public void close(){cleanup.cancel();store.close();}
    public boolean isInCombat(Player player){return inCombat(player);}
    public void teleportExternal(Player player,Location destination,String message){teleport(player,destination,message);}
    private record Request(UUID requester,UUID receiver,boolean here,long expiresAt,UUID mover){}
}
