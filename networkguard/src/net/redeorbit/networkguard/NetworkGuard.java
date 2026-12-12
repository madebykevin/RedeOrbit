package net.redeorbit.networkguard;

import org.bukkit.Bukkit;
import org.bukkit.BanList;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class NetworkGuard extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    record FlagPolicy(String world, PolicyStore.Rule rule) {}
    private PolicyStore policies;
    private ViolationStore violations;
    private final Map<UUID, FlagPolicy> cachedPolicies = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> alerts = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> mining = new HashMap<>();
    private final Map<UUID, PendingAlert> pendingAlerts = new HashMap<>();
    private final Map<UUID, String> jailed = new HashMap<>();
    private File miningFile;
    private File jailFile;
    private YamlConfiguration jailData;
    private Location jailLocation;
    private boolean grimAvailable;

    private static final class PendingAlert {
        private final String player;
        private final String world;
        private final Map<String, Integer> counts = new HashMap<>();
        private final Map<String, Integer> levels = new HashMap<>();
        private int total;
        private int ping;

        private PendingAlert(String player, String world) { this.player = player; this.world = world; }
        private void add(String check, int level, int latency) {
            total++;
            counts.merge(check, 1, Integer::sum);
            levels.merge(check, level, Math::max);
            ping = Math.max(ping, latency);
        }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        saveResource("worlds.yml", false);
        policies = new PolicyStore(new File(getDataFolder(), "worlds.yml"));
        policies.reload();
        violations = new ViolationStore(new File(getDataFolder(), "violations.yml"), getConfig().getInt("violations.history-limit",200),
            getConfig().getInt("violations.max-check-vl",1000), getConfig().getInt("violations.decay.after-seconds",30),
            getConfig().getInt("violations.decay.interval-seconds",5), getConfig().getInt("violations.decay.points-per-interval",1),
            getConfig().getInt("violations.history-retention-days",30));
        miningFile = new File(getDataFolder(), "mining.yml");
        loadMining();
        jailFile = new File(getDataFolder(), "jail.yml");
        loadJail();
        Bukkit.getPluginManager().registerEvents(this, this);
        PluginCommand command = Objects.requireNonNull(getCommand("networkguard"));
        command.setExecutor(this); command.setTabCompleter(this);
        for (World world : Bukkit.getWorlds()) policies.ensureWorld(world.getName());
        for (Player player : Bukkit.getOnlinePlayers()) cache(player);
        if (Bukkit.getPluginManager().isPluginEnabled("GrimAC")) {
            try {
                Class<?> bridge = Class.forName("net.redeorbit.networkguard.GrimBridge", true, getClassLoader());
                bridge.getMethod("register", NetworkGuard.class).invoke(null, this);
                grimAvailable = true;
                getLogger().info("Integração de eventos GrimAC ativa.");
            } catch (ReflectiveOperationException | LinkageError ex) {
                getLogger().warning("GrimAC presente, mas a API opcional não carregou: " + ex.getClass().getSimpleName());
            }
        } else getLogger().warning("GrimAC não instalado: NetworkGuard inicia em modo de gestão/monitoramento.");
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::saveQuietly, 1200L, 1200L);
        long stackTicks = Math.max(1L, getConfig().getLong("alerts.stack-interval-seconds", 10L)) * 20L;
        Bukkit.getScheduler().runTaskTimer(this, this::flushAlerts, stackTicks, stackTicks);
        getLogger().info("NetworkGuard carregado; punições automáticas e proteções ESP permanecem desativadas.");
    }

    @Override public void onDisable() { saveQuietly(); }
    @EventHandler public void onJoin(PlayerJoinEvent e) {
        Player player=e.getPlayer(); cache(player);
        if(jailed.containsKey(player.getUniqueId())&&jailLocation!=null)
            Bukkit.getScheduler().runTask(this,()->player.teleport(jailLocation));
    }
    @EventHandler public void onWorldChange(PlayerChangedWorldEvent e) { cache(e.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent e) { cachedPolicies.remove(e.getPlayer().getUniqueId()); }
    @EventHandler(ignoreCancelled=true) public void onJailedMove(PlayerMoveEvent e) {
        if(!jailed.containsKey(e.getPlayer().getUniqueId())||e.getTo()==null)return;
        Location from=e.getFrom(),to=e.getTo();
        if(from.getWorld()!=to.getWorld()||from.distanceSquared(to)>0.0001) {
            Location held=from.clone(); held.setYaw(to.getYaw()); held.setPitch(to.getPitch()); e.setTo(held);
        }
    }
    @EventHandler(ignoreCancelled=true) public void onJailedTeleport(PlayerTeleportEvent e) {
        if(!jailed.containsKey(e.getPlayer().getUniqueId())||jailLocation==null)return;
        if(!sameBlock(e.getTo(),jailLocation))e.setTo(jailLocation.clone());
    }
    @EventHandler public void onJailedRespawn(PlayerRespawnEvent e) {
        if(jailed.containsKey(e.getPlayer().getUniqueId())&&jailLocation!=null)e.setRespawnLocation(jailLocation.clone());
    }
    @EventHandler(ignoreCancelled=true) public void onJailedBreak(BlockBreakEvent e) {
        if(jailed.containsKey(e.getPlayer().getUniqueId()))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void onJailedPlace(BlockPlaceEvent e) {
        if(jailed.containsKey(e.getPlayer().getUniqueId()))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void onJailedInteract(PlayerInteractEvent e) {
        if(jailed.containsKey(e.getPlayer().getUniqueId()))e.setCancelled(true);
    }
    private static boolean sameBlock(Location left,Location right) {
        return left!=null&&right!=null&&left.getWorld()==right.getWorld()&&left.getBlockX()==right.getBlockX()&&left.getBlockY()==right.getBlockY()&&left.getBlockZ()==right.getBlockZ();
    }
    private void cache(Player p) { String world=p.getWorld().getName(); policies.ensureWorld(world); cachedPolicies.put(p.getUniqueId(),new FlagPolicy(world,policies.rule(world,"combat"))); }
    void refreshPolicyCache() { for(Player p:Bukkit.getOnlinePlayers()) cache(p); }
    FlagPolicy policyFor(UUID id) { return cachedPolicies.get(id); }
    boolean isGuardEnabled() { return getConfig().getBoolean("enabled",false); }
    boolean shouldCancelGrim(UUID id, String checkName) {
        if(!isGuardEnabled())return true;
        FlagPolicy p=cachedPolicies.get(id); if(p==null)return false;
        PolicyStore.Rule rule=policies.rule(p.world(),category(checkName));
        return rule==PolicyStore.Rule.ALLOW || rule==PolicyStore.Rule.MONITOR;
    }
    void grimFlag(UUID id,String name,String check,String verbose,int ping) {
        if(!isGuardEnabled())return;
        FlagPolicy p=cachedPolicies.get(id); if(p==null)return;
        String category=category(check); PolicyStore.Rule rule=policies.rule(p.world(),category);
        if(rule==PolicyStore.Rule.ALLOW)return;
        String detail=verbose==null?"":verbose.replaceAll("[\\r\\n\\t]"," "); if(detail.length()>180)detail=detail.substring(0,180);
        String evidence=check+(detail.isBlank()?"":" | "+detail);
        Bukkit.getScheduler().runTask(this,()->{
            ViolationStore.Entry entry=violations.record(id,name,p.world(),check,evidence,System.currentTimeMillis());
            if(rule==PolicyStore.Rule.BLOCK || rule==PolicyStore.Rule.MONITOR) queueAlert(id,name,p.world(),check,entry,ping);
        });
    }
    private static String category(String check) {
        String c=check.toLowerCase(Locale.ROOT);
        if(c.contains("reach"))return "reach";
        if(c.contains("fly"))return "fly";
        if(c.contains("speed"))return "speed";
        if(c.contains("aura")||c.contains("aim")||c.contains("hit"))return "combat";
        if(c.contains("velocity")||c.contains("nofall")||c.contains("move"))return "movement";
        if(c.contains("packet")||c.contains("transaction")||c.contains("invalid"))return "invalid-packets";
        return "combat";
    }
    private void queueAlert(UUID id,String player,String world,String check,ViolationStore.Entry entry,int ping) {
        PendingAlert pending=pendingAlerts.computeIfAbsent(id,ignored->new PendingAlert(player,world));
        pending.add(check,(int)Math.ceil(entry.after()),ping);
    }

    private void flushAlerts() {
        if(pendingAlerts.isEmpty())return;
        int actionThreshold=Math.max(1,getConfig().getInt("alerts.action-threshold",10));
        long intervalSeconds=Math.max(1L,getConfig().getLong("alerts.stack-interval-seconds",10L));
        for(var item:new HashMap<>(pendingAlerts).entrySet()) {
            UUID id=item.getKey(); PendingAlert pending=item.getValue();
            Component summary=Component.text("[NG] ",NamedTextColor.DARK_PURPLE)
                .append(Component.text(pending.player,NamedTextColor.WHITE))
                .append(Component.text(" | "+pending.total+" violações/"+intervalSeconds+"s | "+pending.world+" | ",NamedTextColor.GRAY));
            List<String> checks=pending.counts.keySet().stream().sorted(Comparator.comparingInt((String c)->pending.counts.get(c)).reversed()).toList();
            int shown=0;
            for(String check:checks) {
                if(shown++>=4)break;
                if(shown>1)summary=summary.append(Component.text(", ",NamedTextColor.DARK_GRAY));
                summary=summary.append(Component.text(check+" x"+pending.counts.get(check)+" (VL "+pending.levels.get(check)+")",NamedTextColor.LIGHT_PURPLE));
            }
            if(checks.size()>4)summary=summary.append(Component.text(" +"+(checks.size()-4),NamedTextColor.GRAY));
            summary=summary.append(Component.text(" | Ping "+pending.ping+"ms",NamedTextColor.GRAY));
            if(pending.total>=actionThreshold)flagSuspect(id,pending.player,checks.stream().limit(4).map(c->c+" x"+pending.counts.get(c)).collect(java.util.stream.Collectors.joining(", ")));
            for(Player staff:Bukkit.getOnlinePlayers()) {
                if(!staff.hasPermission("networkguard.alerts")||!alerts.getOrDefault(staff.getUniqueId(),getConfig().getBoolean("alerts.enabled-by-default",true)))continue;
                staff.sendMessage(summary);
                if(pending.total>=actionThreshold&&staff.hasPermission("networkguard.admin")) {
                    Component buttons=actionButton("[KICK]",NamedTextColor.RED,"kick",id)
                        .append(Component.space()).append(actionButton("[BAN]",NamedTextColor.DARK_RED,"ban",id))
                        .append(Component.space()).append(actionButton("[TP]",NamedTextColor.AQUA,"tp",id))
                        .append(Component.space()).append(jailLocation==null?Component.text("[PRISÃO: /ng jail set]",NamedTextColor.GRAY):actionButton("[PRISÃO]",NamedTextColor.GOLD,"jail",id));
                    staff.sendMessage(buttons);
                }
            }
        }
        pendingAlerts.clear();
    }

    /** Manda o jogador para a lista de suspeitos do /admin (OrbitAdmin), sem depender dele em tempo de compilação. */
    private void flagSuspect(UUID id,String player,String reason) {
        try {
            for(Class<?> type:Bukkit.getServicesManager().getKnownServices()) {
                if(!type.getName().equals("net.redeorbit.admin.SuspectsService"))continue;
                Object service=Bukkit.getServicesManager().load(type);
                if(service!=null)type.getMethod("flagAutomatic",UUID.class,String.class,String.class).invoke(service,id,player,reason);
                return;
            }
        } catch(ReflectiveOperationException|RuntimeException error) {
            getLogger().warning("Não foi possível marcar "+player+" como suspeito: "+error.getMessage());
        }
    }
    private Component actionButton(String label,NamedTextColor color,String action,UUID target) {
        return Component.text(label,color).clickEvent(ClickEvent.runCommand("/ng action "+action+" "+target))
            .hoverEvent(HoverEvent.showText(Component.text("Executar "+label+" no jogador sinalizado",color)));
    }

    @EventHandler(ignoreCancelled=true) public void onMine(BlockBreakEvent e) {
        if(!isGuardEnabled()||!getConfig().getBoolean("mining-monitor.enabled",true))return;
        String m=e.getBlock().getType().name();
        if(!m.endsWith("_ORE") && !m.equals("ANCIENT_DEBRIS"))return;
        UUID id=e.getPlayer().getUniqueId(); String key=e.getPlayer().getWorld().getName()+":"+m;
        synchronized(mining){mining.computeIfAbsent(id,ignored->new TreeMap<>()).merge(key,1,Integer::sum);}
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] a) {
        if(a.length==0||a[0].equalsIgnoreCase("help")){help(sender);return true;}
        String root=a[0].toLowerCase(Locale.ROOT);
        if(root.equals("alerts")) {
            if(!(sender instanceof Player p)){sender.sendMessage("§cUse este comando dentro do jogo.");return true;}
            if(!p.hasPermission("networkguard.alerts")){deny(sender);return true;}
            boolean enabled=!alerts.getOrDefault(p.getUniqueId(),getConfig().getBoolean("alerts.enabled-by-default",true));alerts.put(p.getUniqueId(),enabled);
            msg(sender,"Alertas " +(enabled?"§aativados":"§cdesativados")+".");return true;
        }
        if(root.equals("reload")){if(!admin(sender))return true;reloadConfig();policies.reload();refreshPolicyCache();msg(sender,"Configurações recarregadas. Configuração Paper de X-Ray continua exigindo reinício quando alterada.");return true;}
        if(root.equals("enable")||root.equals("disable")){if(!admin(sender))return true;boolean enabled=root.equals("enable");getConfig().set("enabled",enabled);try{saveConfig();}catch(Exception ex){msg(sender,"§cNão consegui salvar o estado. Confira o console.");return true;}msg(sender,enabled?"Sistema ativado; regras dos mundos continuam em ALLOW. Ative perfil/regra por mundo para iniciar verificações.":"Sistema desativado; flags Grim são suprimidas pelo NetworkGuard.");return true;}
        if(root.equals("status")){sender.sendMessage("§5NetworkGuard §7| Sistema: "+(isGuardEnabled()?"§aativado":"§cdesativado")+" §7| GrimAC: "+(grimAvailable?"§aativo":"§causente")+" §7| Auto-kick/ban: §cdesativados §7| ESP: §cexperimental e desligado");return true;}
        if(root.equals("worlds")){for(String w:policies.worlds())sender.sendMessage("§d"+w+" §7- perfil §f"+policies.profile(w));return true;}
        if(root.equals("integrations")){sender.sendMessage("§5GrimAC: "+(grimAvailable?"§aativo via FlagEvent":"§cnão instalado"));sender.sendMessage("§5RandomKits: §emonitoramento de blocos minados não altera poderes; exceções automatizadas de poderes pendentes");sender.sendMessage("§5Paper Anti-Xray: §asuportado por mundo, alteração exige reinício");sender.sendMessage("§5Player/Chest ESP: §csem integração instalada, sempre desligados");return true;}
        if(root.equals("diagnostics")){sender.sendMessage("§5Mundos configurados: §f"+policies.worlds().size()+" §7| online: §f"+Bukkit.getOnlinePlayers().size()+" §7| evidências em memória: §f"+violations.snapshotHistory().size());return true;}
        if(Set.of("inspect","violations","history","evidence").contains(root)){if(!admin(sender))return true;if(a.length<2){msg(sender,"Uso: /ng "+root+" <jogador>");return true;}inspect(sender,root,a[1]);return true;}
        if(root.equals("performance")){double[] tps=Bukkit.getTPS();msg(sender,"TPS 1m/5m/15m: §f"+String.format(Locale.ROOT,"%.2f / %.2f / %.2f",tps[0],tps[1],tps[2])+" §7| MSPT médio: §f"+String.format(Locale.ROOT,"%.2f",Bukkit.getAverageTickTime())+" §7| jogadores: §f"+Bukkit.getOnlinePlayers().size());return true;}
        if(root.equals("modules")){for(String line:List.of("§5Grim FlagEvent: "+(grimAvailable?"§aativo":"§cindisponível"),"§5VL/histórico: §aativo","§5Políticas por mundo: §aativo","§5Paper Anti-Xray: §aadministração pendente de reinício","§5Mineração: §aobservação sem punição","§5Player/Chest ESP: §cindisponível e desligado","§5Punições automáticas: §cdesligadas"))sender.sendMessage(line);return true;}
        if(root.equals("checks")){sender.sendMessage("§5Checagens reconhecidas: combat, reach, movement, speed, fly, invalid-packets. A lista de flags real depende do GrimAC instalado.");return true;}
        if(root.equals("debug")){sender.sendMessage("§7Use /ng diagnostics, /ng performance e /ng integrations. Não há captura de pacotes brutos.");return true;}
        if(root.equals("action")) {
            if(!admin(sender))return true;
            if(a.length!=3){msg(sender,"Uso: /ng action <kick|ban|tp|jail> <uuid>");return true;}
            UUID target;try{target=UUID.fromString(a[2]);}catch(IllegalArgumentException ex){msg(sender,"UUID de jogador inválido.");return true;}
            executeAction(sender,a[1].toLowerCase(Locale.ROOT),target);return true;
        }
        if(root.equals("jail")) {
            if(!admin(sender))return true;
            if(a.length==2&&a[1].equalsIgnoreCase("set")) {
                if(!(sender instanceof Player p)){msg(sender,"Entre no jogo para marcar a cela.");return true;}
                jailLocation=p.getLocation().clone();
                jailData.set("location.world",jailLocation.getWorld().getName());
                jailData.set("location.x",jailLocation.getX());jailData.set("location.y",jailLocation.getY());jailData.set("location.z",jailLocation.getZ());
                jailData.set("location.yaw",jailLocation.getYaw());jailData.set("location.pitch",jailLocation.getPitch());saveJail();
                msg(sender,"Cela marcada na sua posição. Jogadores presos ficam imóveis e não podem quebrar, colocar ou usar blocos.");return true;
            }
            if(a.length==3&&a[1].equalsIgnoreCase("release")){releaseJail(sender,a[2]);return true;}
            msg(sender,"Uso: /ng jail set | /ng jail release <jogador>");return true;
        }
        if(root.equals("world"))return worldCommand(sender,a);
        msg(sender,"Subcomando desconhecido. Use §f/ng help§d.");return true;
    }

    private void executeAction(CommandSender sender,String action,UUID id) {
        Player target=Bukkit.getPlayer(id);
        if(target==null){msg(sender,"Jogador não está online; ação cancelada.");return;}
        switch(action) {
            case "kick" -> {
                target.kickPlayer("Removido pela equipe após alerta do anticheat.");
                msg(sender,"§e"+target.getName()+" foi expulso.");audit(sender,"kick "+target.getName());
            }
            case "ban" -> {
                String reason="Trapaça — banimento aplicado pela equipe.";
                Bukkit.getBanList(BanList.Type.NAME).addBan(target.getName(),reason,null,sender.getName());
                target.kickPlayer("Você foi banido da Rede Orbit. Motivo: trapaça.");
                msg(sender,"§c"+target.getName()+" foi banido.");audit(sender,"ban "+target.getName());
            }
            case "tp" -> {
                if(!(sender instanceof Player staff)){msg(sender,"Ação de teleporte só pode ser usada dentro do jogo.");return;}
                staff.teleport(target.getLocation());msg(sender,"Teleportado até "+target.getName()+".");audit(sender,"tp "+target.getName());
            }
            case "jail" -> {
                if(jailLocation==null){msg(sender,"Marque cela primeiro com /ng jail set.");return;}
                jailed.put(id,target.getName());saveJail();target.teleport(jailLocation);
                target.sendMessage("§cVocê foi colocado em observação pela equipe.");
                msg(sender,"§e"+target.getName()+" foi preso. Soltar: /ng jail release "+target.getName());audit(sender,"jail "+target.getName());
            }
            default -> msg(sender,"Ação desconhecida. Use kick, ban, tp ou jail.");
        }
    }

    private void releaseJail(CommandSender sender,String name) {
        UUID id=null;
        try{id=UUID.fromString(name);}catch(IllegalArgumentException ignored){
            for(var entry:jailed.entrySet())if(entry.getValue().equalsIgnoreCase(name)){id=entry.getKey();break;}
            if(id==null)id=Bukkit.getOfflinePlayer(name).getUniqueId();
        }
        String released=jailed.remove(id);
        if(released==null){msg(sender,"Jogador não está preso.");return;}
        saveJail();Player online=Bukkit.getPlayer(id);if(online!=null)online.sendMessage("§aVocê foi liberado da cela.");
        msg(sender,"§a"+released+" foi liberado.");audit(sender,"jail release "+released);
    }

    private void loadJail() {
        jailData=YamlConfiguration.loadConfiguration(jailFile);
        String worldName=jailData.getString("location.world");World world=worldName==null?null:Bukkit.getWorld(worldName);
        if(world!=null)jailLocation=new Location(world,jailData.getDouble("location.x"),jailData.getDouble("location.y"),jailData.getDouble("location.z"),(float)jailData.getDouble("location.yaw"),(float)jailData.getDouble("location.pitch"));
        for(String raw:jailData.getStringList("jailed")) {
            String[] parts=raw.split("\\|",2);if(parts.length!=2)continue;
            try{jailed.put(UUID.fromString(parts[0]),parts[1]);}catch(IllegalArgumentException ignored){}
        }
    }

    private void saveJail() {
        List<String> entries=new ArrayList<>();jailed.forEach((id,name)->entries.add(id+"|"+name));
        jailData.set("jailed",entries);
        try{jailData.save(jailFile);}catch(IOException ex){getLogger().warning("Falha salvando presos: "+ex.getMessage());}
    }

    private boolean worldCommand(CommandSender sender,String[] a) {
        if(a.length<3){msg(sender,"Uso: /ng world <mundo> info|checks|profile|rule|esp|xray");return true;}
        String world=a[1]; World loaded=Bukkit.getWorld(world);
        if(loaded==null&&!policies.worlds().contains(world)){msg(sender,"§cMundo desconhecido. Use /ng worlds.");return true;}
        if(!admin(sender))return true;
        String action=a[2].toLowerCase(Locale.ROOT);
        if(action.equals("info")){sender.sendMessage("§d"+world+" §7| perfil §f"+policies.profile(world)+" §7| regras combat="+policies.rule(world,"combat")+", movement="+policies.rule(world,"movement")+", invalid-packets="+policies.rule(world,"invalid-packets"));sender.sendMessage("§7ESP players/chests: §cdesligados §7| X-Ray desejado: §f"+policies.xray(world)+" §7(engine "+policies.xrayEngine(world)+")");return true;}
        if(action.equals("checks")){for(String check:List.of("combat","movement","invalid-packets","reach","speed","fly"))sender.sendMessage("§d"+check+" §7= §f"+policies.rule(world,check));return true;}
        if(action.equals("profile")&&a.length==4){String profile=a[3].toLowerCase(Locale.ROOT);if(!Set.of("lobby","survival","randomkits","pvp-strategic").contains(profile)){msg(sender,"§cPerfil inválido. Use lobby, survival, randomkits ou pvp-strategic.");return true;}applyProfile(world,profile);audit(sender,"profile "+world+" "+profile);savePolicies(sender);return true;}
        if(action.equals("rule")&&a.length==5){String check=a[3].toLowerCase(Locale.ROOT);if(check.equals("player-esp")||check.equals("chest-esp")){msg(sender,"§cEssa proteção experimental ainda não tem integração. Nenhuma regra foi alterada.");return true;}if(!Set.of("combat","movement","invalid-packets","reach","speed","fly").contains(check)){msg(sender,"§cChecagem não reconhecida; não foi alterada.");return true;}try{policies.rule(world,check,PolicyStore.Rule.valueOf(a[4].toUpperCase(Locale.ROOT)));}catch(IllegalArgumentException ex){msg(sender,"§cUse allow, monitor ou block.");return true;}audit(sender,"rule "+world+" "+check+" "+a[4]);savePolicies(sender);refreshPolicyCache();return true;}
        if(action.equals("esp")&&a.length>=4){if(a[3].equalsIgnoreCase("status")){msg(sender,"Proteção de ESP indisponível: integração experimental não instalada; estado permanece desligado.");return true;}if(a.length==5&&(a[3].equalsIgnoreCase("players")||a[3].equalsIgnoreCase("chests"))&&(a[4].equalsIgnoreCase("on")||a[4].equalsIgnoreCase("off"))){msg(sender,"§cSem integração compatível de Anti-ESP. Nada foi alterado.");return true;}}
        if(action.equals("xray")&&a.length>=4)return xray(sender,world,loaded,a);
        msg(sender,"Uso: /ng world <mundo> info|checks|profile <perfil>|rule <checagem> <allow|monitor|block>|esp|xray");return true;
    }
    private void applyProfile(String world,String profile){policies.profile(world,profile);PolicyStore.Rule combat=profile.equals("lobby")?PolicyStore.Rule.ALLOW:PolicyStore.Rule.BLOCK;policies.rule(world,"combat",combat);policies.rule(world,"movement",PolicyStore.Rule.BLOCK);policies.rule(world,"invalid-packets",PolicyStore.Rule.BLOCK);for(String c:List.of("reach","speed","fly"))policies.rule(world,c,profile.equals("lobby")?PolicyStore.Rule.ALLOW:PolicyStore.Rule.BLOCK);policies.esp(world,"players",false);policies.esp(world,"chests",false);}
    private boolean xray(CommandSender sender,String world,World loaded,String[] a){
        if(loaded==null){msg(sender,"§cO mundo precisa estar carregado para consultar/editar o arquivo Paper com segurança.");return true;}
        String op=a[3].toLowerCase(Locale.ROOT);File paper=loaded.getWorldFolder().toPath().resolve("paper-world.yml").toFile();YamlConfiguration cfg=YamlConfiguration.loadConfiguration(paper);
        if(op.equals("status")){boolean applied=cfg.getBoolean("anticheat.anti-xray.enabled",false);int engine=cfg.getInt("anticheat.anti-xray.engine-mode",1);msg(sender,"X-Ray Paper: aplicado="+applied+" (engine "+engine+") | desejado="+policies.xray(world)+" (engine "+policies.xrayEngine(world)+")"+(applied!=policies.xray(world)||engine!=policies.xrayEngine(world)?" §e| pendente reinício":""));return true;}
        boolean enabled=op.equals("on")||op.equals("off")?op.equals("on"):policies.xray(world);
        int engine=policies.xrayEngine(world);
        if(op.equals("engine")){if(a.length<5){msg(sender,"Uso: /ng world <mundo> xray engine <1|2|3>");return true;}try{engine=Integer.parseInt(a[4]);}catch(NumberFormatException ex){msg(sender,"§cEngine deve ser 1, 2 ou 3.");return true;}if(engine<1||engine>3){msg(sender,"§cEngine deve ser 1, 2 ou 3.");return true;}}
        else if(!op.equals("on")&&!op.equals("off")){msg(sender,"Uso: /ng world <mundo> xray status|on|off|engine <1|2|3>");return true;}
        try{if(paper.exists()){Path backup=paper.toPath().resolveSibling("paper-world.yml.networkguard.bak");if(!Files.exists(backup))Files.copy(paper.toPath(),backup);}else Files.createDirectories(paper.toPath().getParent());
            cfg.set("anticheat.anti-xray.enabled",enabled);cfg.set("anticheat.anti-xray.engine-mode",engine);
            if(enabled&&loaded.getEnvironment()==World.Environment.NETHER)cfg.set("anticheat.anti-xray.hidden-blocks",List.of("ancient_debris","nether_gold_ore","nether_quartz_ore"));
            else if(enabled&&loaded.getEnvironment()==World.Environment.NORMAL)cfg.set("anticheat.anti-xray.hidden-blocks",List.of("coal_ore","deepslate_coal_ore","copper_ore","deepslate_copper_ore","diamond_ore","deepslate_diamond_ore","emerald_ore","deepslate_emerald_ore","gold_ore","deepslate_gold_ore","iron_ore","deepslate_iron_ore","lapis_ore","deepslate_lapis_ore","redstone_ore","deepslate_redstone_ore"));
            Path temp=paper.toPath().resolveSibling("paper-world.yml.networkguard.tmp");cfg.save(temp.toFile());try{Files.move(temp,paper.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException ex){Files.move(temp,paper.toPath(),StandardCopyOption.REPLACE_EXISTING);}policies.xray(world,enabled,engine);policies.save();audit(sender,"xray "+world+" "+enabled+" engine="+engine);
            msg(sender,"Configuração desejada e arquivo Paper atualizados. §ePendente de reinício do servidor para aplicar.");
        }catch(IOException ex){getLogger().warning("Falha gravando configuração X-Ray: "+ex.getMessage());msg(sender,"§cFalha ao gravar. Verifique o console; estado efetivo não foi confirmado.");}return true;
    }
    private void inspect(CommandSender sender,String command,String target){Player online=Bukkit.getPlayerExact(target);UUID id=online==null?Bukkit.getOfflinePlayer(target).getUniqueId():online.getUniqueId();Map<String,Double> levels=violations.levels(id,System.currentTimeMillis());if(command.equals("inspect")||command.equals("violations")){msg(sender,"§d"+target+" §7| VL por checagem: §f"+(levels.isEmpty()?"nenhum registro":levels));if(command.equals("inspect")){Map<String,Integer> stats=mining.getOrDefault(id,Map.of());sender.sendMessage("§7Minérios observados (mundo:minério): §f"+(stats.isEmpty()?"nenhum":stats));}return;}List<ViolationStore.Entry> entries=violations.history(id,10);if(command.equals("history")||command.equals("evidence")){msg(sender,"§7Últimos registros: "+(entries.isEmpty()?"nenhum":entries.size()));for(ViolationStore.Entry e:entries)sender.sendMessage("§8["+ViolationStore.time(e.timestamp())+"] §d"+e.world()+" §7/ §f"+e.check()+" §7VL "+(int)e.after()+" §8"+e.evidence());}}
    private void loadMining(){YamlConfiguration f=YamlConfiguration.loadConfiguration(miningFile);ConfigurationSection s=f.getConfigurationSection("players");if(s!=null)for(String raw:s.getKeys(false))try{UUID id=UUID.fromString(raw);ConfigurationSection p=s.getConfigurationSection(raw);if(p!=null){Map<String,Integer> values=new TreeMap<>();for(String k:p.getKeys(false))values.put(k,p.getInt(k));mining.put(id,values);}}catch(IllegalArgumentException ignored){}}
    private void saveMining() throws IOException {YamlConfiguration f=new YamlConfiguration();synchronized(mining){for(var p:mining.entrySet())for(var v:p.getValue().entrySet())f.set("players."+p.getKey()+"."+v.getKey(),v.getValue());}f.save(miningFile);}
    private synchronized void saveQuietly(){try{policies.save();violations.save();saveMining();}catch(IOException ex){getLogger().warning("Falha ao salvar dados: "+ex.getMessage());}}
    private void savePolicies(CommandSender sender){try{policies.save();msg(sender,"Política salva. Consulte /ng world <mundo> info.");}catch(IOException ex){msg(sender,"§cNão foi possível salvar a política.");}}
    private void audit(CommandSender sender,String action){try{Files.writeString(new File(getDataFolder(),"admin-audit.log").toPath(),Instant.now()+" | "+sender.getName()+" | "+action+System.lineSeparator(),java.nio.charset.StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(IOException ex){getLogger().warning("Falha no log administrativo: "+ex.getMessage());}}
    private boolean admin(CommandSender s){if(s.hasPermission("networkguard.admin"))return true;deny(s);return false;}
    private void deny(CommandSender s){msg(s,"§cVocê não tem permissão.");}
    private void msg(CommandSender s,String text){s.sendMessage("§5NetworkGuard §7» §f"+text);}
    private void help(CommandSender s){for(String line:List.of("§5Comandos NetworkGuard:","§f/ng status §7- estado geral", "§f/ng enable|disable §7- ativa/desativa a camada (inicia desligada)","§f/ng worlds §7- mundos cadastrados","§f/ng world <mundo> info|checks","§f/ng world <mundo> profile <lobby|survival|randomkits|pvp-strategic>","§f/ng world <mundo> rule <combat|movement|invalid-packets|reach|speed|fly> <allow|monitor|block>","§f/ng world <mundo> esp status|players on|off|chests on|off §8(somente status; integração indisponível)","§f/ng world <mundo> xray status|on|off|engine <1|2|3> §8(reinício)","§f/ng alerts §7- alterna alertas", "§f/ng inspect|violations|history|evidence <jogador>","§f/ng action <kick|ban|tp|jail> <uuid> §7- ação na denúncia", "§f/ng jail set|release <jogador> §7- configura cela e libera preso", "§f/ng integrations §7- integrações e limitações", "§f/ng reload §7- recarrega políticas"))s.sendMessage(line);}

    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] a){
        if(a.length==0)return List.of();
        if(a.length>=1&&!sender.hasPermission("networkguard.admin")){if(a.length!=1)return List.of();List<String> visible=new ArrayList<>(List.of("help"));if(sender.hasPermission("networkguard.alerts"))visible.add("alerts");return match(a[0],visible);}
        if(a.length==1)return match(a[0],List.of("help","status","worlds","world","profile","rule","alerts","inspect","violations","history","evidence","reload","enable","disable","integrations","diagnostics","performance","modules","checks","debug","action","jail"));
        if(a[0].equalsIgnoreCase("action")&&a.length==2)return match(a[1],List.of("kick","ban","tp","jail"));
        if(a[0].equalsIgnoreCase("action")&&a.length==3)return match(a[2],Bukkit.getOnlinePlayers().stream().map(p->p.getUniqueId().toString()).toList());
        if(a[0].equalsIgnoreCase("jail")&&a.length==2)return match(a[1],List.of("set","release"));
        if(a[0].equalsIgnoreCase("jail")&&a.length==3&&a[1].equalsIgnoreCase("release")){List<String> n=new ArrayList<>(jailed.values());return match(a[2],n);}
        if(a[0].equalsIgnoreCase("world")){if(a.length==2)return match(a[1],new ArrayList<>(policies.worlds()));if(a.length==3)return match(a[2],List.of("info","checks","profile","rule","esp","xray"));if(a.length==4&&a[2].equalsIgnoreCase("profile"))return match(a[3],List.of("lobby","survival","randomkits","pvp-strategic"));if(a.length==4&&a[2].equalsIgnoreCase("rule"))return match(a[3],List.of("combat","movement","invalid-packets","reach","speed","fly"));if(a.length==4&&a[2].equalsIgnoreCase("xray"))return match(a[3],List.of("status","on","off","engine"));if(a.length==5&&a[2].equalsIgnoreCase("rule"))return match(a[4],List.of("allow","monitor","block"));if(a.length==5&&a[2].equalsIgnoreCase("xray")&&a[3].equalsIgnoreCase("engine"))return match(a[4],List.of("1","2","3"));if(a.length==4&&a[2].equalsIgnoreCase("esp"))return match(a[3],List.of("status","players","chests"));if(a.length==5&&a[2].equalsIgnoreCase("esp"))return match(a[4],List.of("on","off"));}
        if(Set.of("inspect","violations","history","evidence").contains(a[0].toLowerCase(Locale.ROOT))&&a.length==2){List<String> n=new ArrayList<>();for(Player p:Bukkit.getOnlinePlayers())n.add(p.getName());return match(a[1],n);}return List.of();
    }
    private static List<String> match(String prefix,List<String> values){return values.stream().filter(v->v.regionMatches(true,0,prefix,0,prefix.length())).toList();}
}
