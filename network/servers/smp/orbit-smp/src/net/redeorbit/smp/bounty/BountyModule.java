package net.redeorbit.smp.bounty;

// Bounty Hunt announcement and admin reporting extensions.

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.flags.StateFlag;
import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** Orbit SMP bounty escrow, combat validation, coarse sightings and CustomMenus. */
public final class BountyModule implements Listener,CommandExecutor,TabCompleter {
    private record Hit(UUID attacker,String name,String world,long at){}
    private record VillageScan(Location location,long checkedAt){}
    private static final class Notice { final UUID targetId; final String targetName,firstSponsor; long added,total; int count; boolean created; Notice(UUID id,String target,String sponsor,long amount,long total,boolean created){targetId=id;targetName=target;firstSponsor=sponsor;added=amount;this.total=total;count=1;this.created=created;} synchronized void add(long amount,long newTotal,boolean first){added=Math.addExact(added,amount);total=newTotal;count++;created|=first;} }
    private final OrbitSMP plugin; private final EconomyService store; private final Map<UUID,Hit> hits=new ConcurrentHashMap<>(); private final java.util.concurrent.atomic.AtomicLong lastSightingAnnouncement=new java.util.concurrent.atomic.AtomicLong();
    private final Map<UUID,List<EconomyService.Bounty>> current=new ConcurrentHashMap<>(); private final Map<UUID,String> prompt=new ConcurrentHashMap<>(); private final Map<UUID,String> sortMode=new ConcurrentHashMap<>();
    private final Map<UUID,Notice> notices=new ConcurrentHashMap<>();
    private final Set<UUID> wantedTargets=ConcurrentHashMap.newKeySet();
    private final Map<UUID,Long> wantedTotals=new ConcurrentHashMap<>();
    private final Map<UUID,Long> nextSightingAt=new ConcurrentHashMap<>();
    private final Set<UUID> sightingPending=ConcurrentHashMap.newKeySet();
    private final Set<UUID> cooldownLoading=ConcurrentHashMap.newKeySet();
    private final Set<UUID> suspendedSightings=ConcurrentHashMap.newKeySet();
    private final java.util.concurrent.ConcurrentLinkedDeque<Long> sightingAnnouncements=new java.util.concurrent.ConcurrentLinkedDeque<>();
    private final Map<String,VillageScan> villageCache=new ConcurrentHashMap<>();
    private final File dir; private org.bukkit.configuration.file.YamlConfiguration cfg;
    private volatile List<WantedLevels.Level> wantedLevels=List.of();
    public BountyModule(OrbitSMP plugin,EconomyService store)throws Exception{this.plugin=plugin;this.store=store;dir=new File(plugin.getDataFolder(),"bounty");if(!dir.exists()&&!dir.mkdirs())throw new IllegalStateException("Não foi possível criar a pasta bounty");File f=new File(dir,"config.yml");if(!f.exists())plugin.saveResource("bounty/config.yml",false);loadBountyConfig(f);Bukkit.getPluginManager().registerEvents(this,plugin);PluginCommand c=plugin.getCommand("bounty");if(c==null)throw new IllegalStateException("Comando bounty ausente no plugin.yml");c.setExecutor(this);c.setTabCompleter(this);setupMenus();refreshWantedTargets();Bukkit.getScheduler().runTaskTimer(plugin,this::refreshWantedTargets,1200,1200);long period=Math.max(60,cfg.getLong("sightings.scan-period-seconds",180));Bukkit.getScheduler().runTaskTimer(plugin,this::sightingTick,period*20,period*20);}
    public void close(){hits.clear();current.clear();prompt.clear();drafts.clear();sortMode.clear();notices.clear();wantedTargets.clear();wantedTotals.clear();nextSightingAt.clear();sightingPending.clear();cooldownLoading.clear();suspendedSightings.clear();sightingAnnouncements.clear();}
    private void loadBountyConfig(File file)throws java.io.IOException{
        cfg=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        try(var stream=plugin.getResource("bounty/config.yml")){
            if(stream!=null){var defaults=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8));
                for(String path:defaults.getKeys(true))if(!defaults.isConfigurationSection(path)&&cfg.get(path)==null)cfg.set(path,defaults.get(path));
            }
        }
        wantedLevels=WantedLevels.load(cfg);
        suspendedSightings.clear();
        for(String value:cfg.getStringList("sightings.suspended-targets"))try{suspendedSightings.add(UUID.fromString(value));}catch(IllegalArgumentException ignored){}
        sightingAnnouncements.clear();long cutoff=System.currentTimeMillis()-Math.max(1,cfg.getLong("sightings.public-announcement-period-minutes",60))*60000L;for(Long timestamp:cfg.getLongList("sightings.public-announcement-times"))if(timestamp!=null&&timestamp>=cutoff)sightingAnnouncements.addLast(timestamp);
        cfg.save(file);
    }
    private void saveBountyConfig(){try{cfg.save(new File(dir,"config.yml"));wantedLevels=WantedLevels.load(cfg);plugin.getLogger().info("Configuração do Bounty Hunt atualizada.");}catch(Exception error){plugin.getLogger().severe("Falha ao salvar configuração do Bounty Hunt: "+error.getMessage());}}
    private boolean active(Player p){return p!=null&&p.isOnline()&&plugin.isSmpWorld(p.getWorld().getName())&&p.getGameMode()==GameMode.SURVIVAL&&!plugin.isAdminModeActive(p)&&!p.isInvisible()&&!p.hasMetadata("vanished")&&!p.hasMetadata("vanish")&&plugin.accountId(p)!=null;}
    private WantedLevels.Level level(long totalCents){return WantedLevels.classify(wantedLevels,totalCents);}
    private String coloredLevel(WantedLevels.Level level){return level==null?"<gray>Sem classificação":"<color:"+level.color()+">"+level.name()+"</color>";}
    private String renderLevelMessage(String template,WantedLevels.Level level,String target,String hunter,long total){return template.replace("{target}",target).replace("{hunter}",hunter).replace("{total}",plugin.formatMoney(total)).replace("{level}",level==null?"":level.name()).replace("{color}",level==null?"#FFFFFF":level.color());}
    private long intervalMillis(WantedLevels.Level level){if(level==null)return Math.max(1,cfg.getLong("sightings.default-min-interval-minutes",18))*60000L;int minutes=ThreadLocalRandom.current().nextInt(level.minIntervalMinutes(),level.maxIntervalMinutes()+1);return minutes*60000L;}
    private void updateWantedTarget(UUID id,long total){if(total<=0){wantedTargets.remove(id);wantedTotals.remove(id);nextSightingAt.remove(id);sightingPending.remove(id);return;}wantedTargets.add(id);wantedTotals.put(id,total);nextSightingAt.putIfAbsent(id,System.currentTimeMillis()+intervalMillis(level(total)));}
    private long cents(String raw){return new java.math.BigDecimal(raw.replace(',','.')).setScale(2,java.math.RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){if(args.length==0||Set.of("menu","help","ajuda").contains(args[0].toLowerCase(Locale.ROOT))){if(sender instanceof Player p){if(!active(p)){say(p,"<red>Use a Caçada em um mundo SMP autenticado.");return true;}if(args.length==0||!args[0].equalsIgnoreCase("help"))openHome(p);else help(p);}else help(sender);return true;}
        String sub=args[0].toLowerCase(Locale.ROOT);if(sub.equals("admin"))return adminExtended(sender,args);
        if(!(sender instanceof Player p)||!active(p)){say(sender,"<red>Este comando exige jogador autenticado em mundo SMP.");return true;}UUID actor=plugin.accountId(p);
        if(Set.of("colocar","adicionar","add","create").contains(sub)){createBounty(p,actor,args);return true;}
        if(Set.of("info","perfil").contains(sub)){if(args.length<2){say(p,"<yellow>Uso: /bounty info <jogador>");return true;}showInfo(p,args[1]);return true;}
        switch(sub){case "colocar","add","create"->{if(args.length!=3){say(p,"<yellow>Uso: /bounty colocar <jogador> <Lumens>");return true;}Player target=Bukkit.getPlayerExact(args[1]);if(!active(target)){say(p,"<red>Alvo precisa estar online e jogando normalmente no SMP.");return true;}UUID targetId=plugin.accountId(target);long amount;try{amount=cents(args[2]);}catch(Exception ex){say(p,"<red>Valor inválido. Exemplo: 2500 ou 2500,50.");return true;}UUID op=UUID.randomUUID();store.contributeBounty(op,actor,p.getName(),targetId,target.getName(),amount,cfg.getLong("limits.minimum-cents",10000),cfg.getLong("limits.max-contribution-cents",100000000),cfg.getLong("limits.sponsor-target-cap-cents",1000000000),cfg.getLong("limits.target-total-cap-cents",5000000000L),cfg.getInt("limits.max-contributions-per-window",8),cfg.getLong("limits.contribution-interval-seconds",10)*1000).whenComplete((r,e)->main(p,()->{if(e!=null){say(p,"<red>Não foi possível reservar Lumens.");return;}if(!r.status().equals("CREATED")&&!r.status().equals("INCREASED")){say(p,switch(r.status()){case "FUNDS"->"<red>Saldo insuficiente.";case "COOLDOWN","RATE_LIMIT"->"<red>Aguarde antes de contribuir novamente.";case "SPONSOR_CAP"->"<red>Você atingiu seu limite de contribuição para esse alvo.";case "TARGET_CAP"->"<red>Essa recompensa atingiu o limite total configurado.";default->"<red>Essa recompensa não está disponível.";});return;}updateWantedTarget(targetId,r.totalCents());String state=r.status().equals("CREATED")?"<gold>CAÇADA INICIADA!":"<light_purple>RECOMPENSA AUMENTOU!";broadcastSmp(plugin.mm(state+" <white>"+p.getName()+" colocou <light_purple>"+plugin.formatMoney(amount)+"<white> pela cabeça de <red>"+target.getName()+"<white>. Total: <light_purple>"+plugin.formatMoney(r.totalCents())));say(target,"<red><bold>VOCÊ ESTÁ SENDO PROCURADO! <gray>Recompensa atual: <light_purple>"+plugin.formatMoney(r.totalCents()));}));return true;}
            case "listar","procurados","list","top","ranking"->openList(p,pageArg(args));case "info","perfil"->{if(args.length<2){say(p,"<yellow>Uso: /bounty info <jogador>");return true;}Player target=Bukkit.getPlayerExact(args[1]);UUID id=target==null?null:plugin.accountId(target);if(id==null){say(p,"<red>Jogador não encontrado online no SMP.");return true;}openProfile(p,id,target.getName());}
            case "minha","me"->store.bounty(actor).whenComplete((b,e)->main(p,()->{if(b==null||b.totalCents()==0)say(p,"<gray>Não há recompensa ativa pela sua cabeça.");else say(p,"<red>Sua recompensa: <light_purple>"+plugin.formatMoney(b.totalCents())+" <gray>com "+b.contributors()+" apoiadores.");}));
            case "avistamentos","sightings"->store.recentBountySightings(10).whenComplete((rows,e)->main(p,()->{if(e!=null||rows.isEmpty()){say(p,"<gray>Nenhum avistamento recente.");return;}for(var s:rows)say(p,"<gold>Avistamento de <red>"+s.targetName()+"<gold>: <white>"+dimension(s.dimension())+" — região "+s.x()+", "+s.z()+" <dark_gray>(aproximado)");}));
            case "historico","history"->store.bountyClaims(actor,10,0).whenComplete((rows,e)->main(p,()->{say(p,"<light_purple>Histórico de caçadas:");if(rows==null||rows.isEmpty())say(p,"<gray>Nenhuma caçada registrada.");else rows.forEach(r->say(p,"<gray>"+r.targetName()+" — "+plugin.formatMoney(r.amountCents())+" — "+(r.status()==1?"<green>paga":"<yellow>em análise")));}));
            default->{say(p,"<yellow>Uso: /bounty <menu|colocar|listar|info|minha|avistamentos|historico|ajuda>");} }return true;}
    private void showInfo(Player viewer,String name){Player online=Bukkit.getPlayerExact(name);if(online!=null){if(!active(online)){say(viewer,"<red>O jogador precisa estar no SMP para consultar agora.");return;}openProfile(viewer,plugin.accountId(online),online.getName());return;}store.findAccountByName(name).whenComplete((account,error)->main(viewer,()->{if(error!=null||account==null){say(viewer,"<red>Conta não encontrada no SMP.");return;}openProfile(viewer,account.id(),account.name());}));}
    private record ContributionDraft(UUID targetId,String targetName,long amount,long currentTotal){}
    private final Map<UUID,ContributionDraft> drafts=new ConcurrentHashMap<>();
    private void prepareContribution(Player p,String raw){
        String data=prompt.remove(p.getUniqueId());if(data==null)return;
        String[] parts=data.split("\\|",2);if(parts.length!=2){say(p,"<red>Alvo invalido.");return;}
        UUID targetId;long amount;try{targetId=UUID.fromString(parts[0]);amount=cents(raw);}catch(Exception ex){say(p,"<red>Valor ou alvo invalido.");return;}
        if(amount<cfg.getLong("limits.minimum-cents",10000)||amount>cfg.getLong("limits.max-contribution-cents",100000000)){say(p,"<red>Valor fora dos limites configurados.");return;}
        Player target=Bukkit.getPlayer(targetId);if(target!=null&&!active(target)){say(p,"<red>O alvo online precisa estar jogando normalmente no SMP.");return;}
        store.bounty(targetId).whenComplete((b,e)->main(p,()->{if(e!=null){say(p,"<red>Nao foi possivel consultar a recompensa.");return;}long total=b==null?0:b.totalCents();ContributionDraft d=new ContributionDraft(targetId,parts[1],amount,total);drafts.put(p.getUniqueId(),d);openContributionConfirm(p,d);}));
    }
    private void openContributionConfirm(Player p,ContributionDraft d){
        var m=plugin.customMenus();if(m==null||!m.available()){say(p,"<yellow>Confirme pelo comando /bounty colocar "+d.targetName()+" "+plugin.formatMoney(d.amount()));return;}
        long next=d.currentTotal()+d.amount();
        m.setStack("smp_orbit_bounty_confirm",11,playerHead(d.targetId(),d.targetName(),List.of("<gray>Alvo da caçada")),"<red>"+d.targetName(),List.of("<gray>Alvo da caçada"),false);
        m.set("smp_orbit_bounty_confirm",13,"GOLD_INGOT",1,"<gold>Contribuicao",List.of("<gray>Debito: <white>"+plugin.formatMoney(d.amount()),"<gray>Recompensa atual: <white>"+plugin.formatMoney(d.currentTotal()),"<gray>Novo total: <light_purple>"+plugin.formatMoney(next)));
        m.set("smp_orbit_bounty_confirm",15,"EMERALD",1,"<green>Total debitado",List.of("<white>"+plugin.formatMoney(d.amount()),"<dark_gray>O valor so sera reservado apos confirmar."));
        m.set("smp_orbit_bounty_confirm",20,"REDSTONE",1,"<red>Cancelar",List.of("<gray>Voltar sem debitar"));
        m.set("smp_orbit_bounty_confirm",24,"LIME_CONCRETE",1,"<green><bold>Confirmar",List.of("<gray>Revalidar saldo, limites e recompensa"));
        m.action("smp_orbit_bounty_confirm",20,"left","CUSTOM","orbit.bounty.cancel|");
        m.action("smp_orbit_bounty_confirm",24,"left","CUSTOM","orbit.bounty.confirm|");
        plugin.openSmpMenu(p,"smp_orbit_bounty_confirm");
    }
    private void confirmContribution(Player p){
        ContributionDraft d=drafts.get(p.getUniqueId());if(d==null){say(p,"<red>Essa confirmacao expirou.");return;}
        if(!active(p)){drafts.remove(p.getUniqueId());say(p,"<red>Confirme em um mundo SMP autenticado.");return;}
        Player target=Bukkit.getPlayer(d.targetId());if(target!=null&&!active(target)){drafts.remove(p.getUniqueId());say(p,"<red>O alvo saiu das condicoes de caçada.");return;}
        store.bounty(d.targetId()).whenComplete((latest,error)->main(p,()->{
            if(error!=null){say(p,"<red>Nao foi possivel revalidar a recompensa.");return;}
            long currentTotal=latest==null?0:latest.totalCents();
            if(currentTotal!=d.currentTotal()){ContributionDraft updated=new ContributionDraft(d.targetId(),d.targetName(),d.amount(),currentTotal);drafts.put(p.getUniqueId(),updated);say(p,"<yellow>A recompensa mudou. Confira o novo total antes de confirmar.");openContributionConfirm(p,updated);return;}
            drafts.remove(p.getUniqueId());contribute(p,plugin.accountId(p),d.targetId(),d.targetName(),target,d.amount());
        }));
    }    private void createBounty(Player sponsor,UUID sponsorId,String[] args){if(args.length!=3){say(sponsor,"<yellow>Uso: /bounty colocar <jogador> <Lumens>");return;}long amount;try{amount=cents(args[2]);}catch(Exception ex){say(sponsor,"<red>Valor inválido. Exemplo: 2500 ou 2500,50.");return;}Player online=Bukkit.getPlayerExact(args[1]);if(online!=null&&!active(online)){say(sponsor,"<red>O alvo online precisa estar jogando normalmente no SMP.");return;}if(online!=null){contribute(sponsor,sponsorId,plugin.accountId(online),online.getName(),online,amount);return;}store.findAccountByName(args[1]).whenComplete((account,error)->main(sponsor,()->{if(error!=null||account==null){say(sponsor,"<red>Conta não encontrada. O jogador precisa ter entrado no SMP ao menos uma vez.");return;}contribute(sponsor,sponsorId,account.id(),account.name(),null,amount);}));}
    private void contribute(Player sponsor,UUID sponsorId,UUID targetId,String targetName,Player target,long value){store.contributeBounty(UUID.randomUUID(),sponsorId,sponsor.getName(),targetId,targetName,value,cfg.getLong("limits.minimum-cents",10000),cfg.getLong("limits.max-contribution-cents",100000000),cfg.getLong("limits.sponsor-target-cap-cents",1000000000),cfg.getLong("limits.target-total-cap-cents",5000000000L),cfg.getInt("limits.max-contributions-per-window",8),cfg.getLong("limits.contribution-interval-seconds",10)*1000).whenComplete((r,e)->Bukkit.getScheduler().runTask(plugin,()->{if(e!=null){if(sponsor.isOnline())say(sponsor,"<red>Não foi possível reservar Lumens.");return;}if(!r.status().equals("CREATED")&&!r.status().equals("INCREASED")){if(sponsor.isOnline())say(sponsor,switch(r.status()){case "FUNDS"->"<red>Saldo insuficiente.";case "COOLDOWN","RATE_LIMIT"->"<red>Aguarde antes de contribuir novamente.";case "SPONSOR_CAP"->"<red>Você atingiu seu limite de contribuição para esse alvo.";case "TARGET_CAP"->"<red>Essa recompensa atingiu o limite total configurado.";default->"<red>Essa recompensa não está disponível.";});return;}updateWantedTarget(targetId,r.totalCents());if(sponsor.isOnline())say(sponsor,"<green>Contribuição reservada. Total da caçada: <light_purple>"+plugin.formatMoney(r.totalCents()));if(target!=null&&target.isOnline())say(target,"<red><bold>VOCÊ ESTÁ SENDO PROCURADO! <gray>Recompensa atual: <light_purple>"+plugin.formatMoney(r.totalCents()));queueAnnouncement(targetId,targetName,sponsor.getName(),value,r.totalCents(),r.status().equals("CREATED"));}));}
    private void queueAnnouncement(UUID targetId,String targetName,String sponsor,long amount,long total,boolean created){
        Notice notice=notices.compute(targetId,(id,current)->{if(current==null)return new Notice(id,targetName,sponsor,amount,total,created);current.add(amount,total,created);return current;});
        if(notice.count!=1)return;
        long delay=Math.max(1,cfg.getLong("announcements.rate-limit-seconds",2))*20L;
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(!notices.remove(targetId,notice)||!cfg.getBoolean("announcements.enabled",true))return;
            long previous=Math.max(0,notice.total-notice.added);
            WantedLevels.Level oldLevel=level(previous),newLevel=level(notice.total);
            boolean promoted=newLevel!=null&&(oldLevel==null||!newLevel.id().equals(oldLevel.id()));
            String totalText=plugin.formatMoney(notice.total);
            String message;
            if(promoted){
                String template=cfg.getString("wanted-levels.levels."+newLevel.id()+".level-up-message", "<gold>NOVA CLASSIFICAÇÃO! <white>{target} alcançou {level}: {total}.");
                message=renderLevelMessage(template,newLevel,notice.targetName,"",notice.total).replace("{level}",coloredLevel(newLevel));
            }else{
                String who=notice.count==1?notice.firstSponsor:notice.count+" jogadores";
                String headline=notice.created?"<gold>CAÇADA INICIADA!":"<light_purple>RECOMPENSA AUMENTOU!";
                String detail="<white>"+who+" adicionaram <light_purple>"+plugin.formatMoney(notice.added)+"<white> pela cabeça de <red>"+notice.targetName+"<white>. Total: <light_purple>"+totalText;
                message=headline+" "+detail;
            }
            if(cfg.getBoolean("announcements.chat",true))broadcastSmp(plugin.mm(message));
            for(Player online:Bukkit.getOnlinePlayers()){
                if(!plugin.isSmpWorld(online.getWorld().getName()))continue;
                if(cfg.getBoolean("announcements.actionbar",false))online.sendActionBar(plugin.mm("<white>"+notice.targetName+" <gray>· <light_purple>"+totalText));
                if(cfg.getBoolean("announcements.title",false))online.showTitle(net.kyori.adventure.title.Title.title(plugin.mm(promoted?"<gold>NOVA CLASSIFICAÇÃO!":"<gold>CAÇADA ATUALIZADA!"),plugin.mm("<white>"+notice.targetName+" <gray>· "+(newLevel==null?"":coloredLevel(newLevel))+" <light_purple>"+totalText)));
            }
            announceMilestones(notice);
            playAnnouncementSound(promoted?"announcements.milestone-sound":notice.created?"announcements.new-sound":"announcements.increase-sound");
        },delay);
    }    private void announceMilestones(Notice notice){var section=cfg.getConfigurationSection("announcements.milestones-cents");if(section==null)return;long previous=Math.max(0,notice.total-notice.added);List<Long> thresholds=new ArrayList<>();for(String key:section.getKeys(false))try{thresholds.add(Long.parseLong(key));}catch(NumberFormatException ignored){}thresholds.sort(Long::compareTo);for(long threshold:thresholds){if(previous>=threshold||notice.total<threshold)continue;String template=cfg.getString("announcements.milestones-cents."+threshold,"<gold>RECOMPENSA DESTAQUE! <red>{target}<white> agora vale <light_purple>{total}");String message=template.replace("{target}",notice.targetName).replace("{total}",plugin.formatMoney(notice.total)).replace("{milestone}",plugin.formatMoney(threshold));if(cfg.getBoolean("announcements.chat",true))broadcastSmp(plugin.mm(message));for(Player online:Bukkit.getOnlinePlayers()){if(!plugin.isSmpWorld(online.getWorld().getName()))continue;if(cfg.getBoolean("announcements.title",false))online.showTitle(net.kyori.adventure.title.Title.title(plugin.mm("<gold>RECOMPENSA DESTAQUE!"),plugin.mm("<white>"+notice.targetName+" <gray>· <light_purple>"+plugin.formatMoney(notice.total))));}playAnnouncementSound("announcements.milestone-sound");}}
    private void playAnnouncementSound(String path){String value=cfg.getString(path,"").trim();if(value.isEmpty())return;try{Sound sound=Registry.SOUNDS.get(NamespacedKey.minecraft(value.toLowerCase(Locale.ROOT)));if(sound==null)throw new IllegalArgumentException("invalid sound key");for(Player online:Bukkit.getOnlinePlayers())if(plugin.isSmpWorld(online.getWorld().getName()))online.playSound(online.getLocation(),sound,0.7f,1.05f);}catch(IllegalArgumentException ignored){plugin.getLogger().warning("Som de anuncio Bounty invalido em "+path+": "+value);}}
    private void adminCancel(CommandSender sender,String name){store.findAccountByName(name).whenComplete((account,error)->main(sender,()->{if(error!=null||account==null){say(sender,"<red>Conta do alvo não encontrada no histórico do SMP.");return;}store.cancelBounty(account.id(),adminId(sender),sender.getName()).whenComplete((result,failure)->main(sender,()->say(sender,failure==null?"<green>Resultado: "+result.status()+".":"<red>Falha ao cancelar recompensa.")));}));}
    private boolean adminExtended(CommandSender s,String[] a){
        if(!s.hasPermission("orbitsmp.admin.bounty")){say(s,"<red>Sem permissão para administrar recompensas.");return true;}
        if(a.length<2||Set.of("help","ajuda").contains(a[1].toLowerCase(Locale.ROOT))){say(s,"<light_purple><bold>Administração Bounty");say(s,"<gray>/bounty admin niveis <dark_gray>ver categorias e intervalos");say(s,"<gray>/bounty admin nivel <id> <limite|nome|cor|intervalo> ...");say(s,"<gray>/bounty admin avistamentos <jogador> <dark_gray>ver pistas salvas");say(s,"<gray>/bounty admin diagnostico [jogador] <dark_gray>ver estado e cooldown");say(s,"<gray>/bounty admin suspender <jogador> <on|off>");say(s,"<gray>/bounty admin avistamentos-on|avistamentos-off|recarregar");say(s,"<gray>Comandos existentes: pendentes, liberar, cancelar, historico.");return true;}
        String action=a[1].toLowerCase(Locale.ROOT);
        if(Set.of("cancelar","cancel").contains(action)&&a.length==3){adminCancelAndRefresh(s,a[2]);return true;}
        if(Set.of("liberar","release","cancelar-revisao","review-cancel").contains(action)&&a.length==3){adminResolveClaim(s,a[2],Set.of("liberar","release").contains(action));return true;}
        if(Set.of("niveis","níveis","levels").contains(action)){showWantedLevels(s);return true;}
        if(Set.of("nivel","nível","level").contains(action))return editWantedLevel(s,a);
        if(Set.of("avistamentos","sightings").contains(action)&&a.length>=3){adminSightings(s,a[2]);return true;}
        if(Set.of("suspender","suspend").contains(action)&&a.length==4){suspendSightings(s,a[2],a[3]);return true;}
        if(Set.of("diagnostico","diagnóstico","diagnostic","diag").contains(action)){diagnoseSightings(s,a.length>=3?a[2]:null);return true;}
        if(Set.of("avistamentos-on","sightings-on").contains(action)){setSightingsEnabled(s,true);return true;}
        if(Set.of("avistamentos-off","sightings-off").contains(action)){setSightingsEnabled(s,false);return true;}
        if(Set.of("recarregar","reload").contains(action)){try{loadBountyConfig(new File(dir,"config.yml"));refreshWantedTargets();say(s,"<green>Configuração do Bounty Hunt recarregada.");}catch(Exception error){say(s,"<red>Falha ao recarregar: "+error.getMessage());}return true;}
        return admin(s,a);
    }
    private void showWantedLevels(CommandSender s){
        if(wantedLevels.isEmpty()){say(s,"<yellow>Níveis de procurado desativados.");return;}
        say(s,"<light_purple><bold>Níveis de procurado");
        for(WantedLevels.Level level:wantedLevels){String max=level.maxCents()==Long.MAX_VALUE?"sem limite":plugin.formatMoney(level.maxCents()+1);say(s,"<color:"+level.color()+">"+level.name()+" <gray>— a partir de <white>"+plugin.formatMoney(level.minCents())+" <gray>| avistamentos: <white>"+level.minIntervalMinutes()+"–"+level.maxIntervalMinutes()+" min <gray>| máximo seguinte: <white>"+max);}
    }
    private boolean editWantedLevel(CommandSender s,String[] a){
        if(a.length<5){say(s,"<yellow>Uso: /bounty admin nivel <id> <limite|nome|cor|intervalo> <valor>");return true;}
        String id=a[2].toLowerCase(Locale.ROOT),field=a[3].toLowerCase(Locale.ROOT);if(!WantedLevels.ORDER.contains(id)){say(s,"<red>Nível inválido. IDs: wanted, hunted, priority, public-enemy.");return true;}
        String base="wanted-levels.levels."+id+".";String first=a[4];
        try{
            switch(field){
                case "limite","limit"->{long value=Long.parseLong(first);if(value<1)throw new IllegalArgumentException("O limite precisa ser positivo.");setWantedValue(s,base+"min-lumens",value);}
                case "nome","name"->{String value=String.join(" ",Arrays.copyOfRange(a,4,a.length));setWantedValue(s,base+"display-name",value);}
                case "cor","color"->setWantedValue(s,base+"color",first);
                case "intervalo","interval"->{if(a.length!=6)throw new IllegalArgumentException("Use /bounty admin nivel <id> intervalo <mínimo> <máximo>.");int min=Integer.parseInt(a[4]),max=Integer.parseInt(a[5]);setWantedInterval(s,base,min,max);}
                default->throw new IllegalArgumentException("Campo inválido. Use limite, nome, cor ou intervalo.");
            }
        }catch(Exception error){say(s,"<red>Alteração recusada: "+error.getMessage());}
        return true;
    }
    private void setWantedValue(CommandSender s,String path,Object value){
        Object previous=cfg.get(path);cfg.set(path,value);
        try{List<WantedLevels.Level> validated=WantedLevels.load(cfg);cfg.save(new File(dir,"config.yml"));wantedLevels=validated;plugin.getLogger().info("Bounty Hunt: "+s.getName()+" alterou "+path+" para "+value);say(s,"<green>Configuração atualizada: <white>"+path+" = "+value);}
        catch(Exception error){cfg.set(path,previous);throw new IllegalArgumentException(error.getMessage(),error);}
    }
    private void setWantedInterval(CommandSender s,String base,int min,int max){
        Object oldMin=cfg.get(base+"sightings.min-interval-minutes"),oldMax=cfg.get(base+"sightings.max-interval-minutes");cfg.set(base+"sightings.min-interval-minutes",min);cfg.set(base+"sightings.max-interval-minutes",max);
        try{List<WantedLevels.Level> validated=WantedLevels.load(cfg);cfg.save(new File(dir,"config.yml"));wantedLevels=validated;plugin.getLogger().info("Bounty Hunt: "+s.getName()+" alterou "+base+"sightings interval para "+min+"-"+max);say(s,"<green>Intervalo atualizado: <white>"+min+"–"+max+" minutos.");}
        catch(Exception error){cfg.set(base+"sightings.min-interval-minutes",oldMin);cfg.set(base+"sightings.max-interval-minutes",oldMax);throw new IllegalArgumentException(error.getMessage(),error);}
    }
    private void setSightingsEnabled(CommandSender s,boolean enabled){cfg.set("sightings.enabled",enabled);saveBountyConfig();say(s,enabled?"<green>Avistamentos ativados.":"<yellow>Avistamentos desativados.");}
    private void suspendSightings(CommandSender s,String name,String state){
        if(!state.equalsIgnoreCase("on")&&!state.equalsIgnoreCase("off")){say(s,"<yellow>Use /bounty admin suspender <jogador> <on|off>.");return;}
        store.findAccountByName(name).whenComplete((account,error)->main(s,()->{if(error!=null||account==null){say(s,"<red>Conta não encontrada.");return;}boolean suspend=state.equalsIgnoreCase("on");if(suspend){suspendedSightings.add(account.id());sightingPending.remove(account.id());}else suspendedSightings.remove(account.id());cfg.set("sightings.suspended-targets",suspendedSightings.stream().map(UUID::toString).sorted().toList());saveBountyConfig();plugin.getLogger().info("Bounty Hunt: "+s.getName()+" "+(suspend?"suspendeu":"reativou")+" avistamentos para "+account.name());say(s,"<green>Avistamentos para <white>"+account.name()+"<green>: "+(suspend?"<yellow>suspensos":"<green>ativos"));}));
    }
    private void adminSightings(CommandSender s,String name){
        store.findAccountByName(name).whenComplete((account,error)->main(s,()->{if(error!=null||account==null){say(s,"<red>Conta não encontrada.");return;}store.bountySightings(account.id(),10).whenComplete((rows,failure)->main(s,()->{if(failure!=null){say(s,"<red>Falha ao consultar avistamentos.");return;}say(s,"<light_purple>Últimas pistas de <white>"+account.name());if(rows.isEmpty()){say(s,"<gray>Nenhum avistamento registrado.");return;}for(var sight:rows)say(s,"<gray>"+java.time.Instant.ofEpochMilli(sight.publishedAt())+" <gold>"+dimension(sight.dimension())+" <white>X "+sight.x()+", Z "+sight.z());}));}));
    }
    private void diagnoseSightings(CommandSender s,String name){
        if(name==null){say(s,"<light_purple>Diagnóstico Bounty <gray>| níveis="+wantedLevels.size()+" | alvos="+wantedTargets.size()+" | pistas pendentes="+sightingPending.size()+" | suspensos="+suspendedSightings.size()+" | avistamentos="+cfg.getBoolean("sightings.enabled",true)+" | atraso="+cfg.getLong("sightings.delay-seconds",60)+"s | modo="+cfg.getString("sightings.coordinate-mode","APPROXIMATE"));return;}
        store.findAccountByName(name).whenComplete((account,error)->main(s,()->{if(error!=null||account==null){say(s,"<red>Conta não encontrada.");return;}store.bounty(account.id()).whenComplete((b,failure)->main(s,()->{if(failure!=null){say(s,"<red>Falha ao consultar alvo.");return;}long total=b==null?0:b.totalCents();WantedLevels.Level tier=level(total);long next=nextSightingAt.getOrDefault(account.id(),0L);say(s,"<light_purple>Diagnóstico <white>"+account.name()+" <gray>| recompensa="+plugin.formatMoney(total)+" | nível="+(tier==null?"nenhum":tier.name())+" | cooldown="+(next<=0?"não iniciado":Math.max(0,(next-System.currentTimeMillis())/60000)+" min")+" | pendente="+sightingPending.contains(account.id())+" | suspenso="+suspendedSightings.contains(account.id()));}));}));
    }
    private void adminCancelAndRefresh(CommandSender sender,String name){store.findAccountByName(name).whenComplete((account,error)->main(sender,()->{if(error!=null||account==null){say(sender,"<red>Conta do alvo não encontrada.");return;}store.cancelBounty(account.id(),adminId(sender),sender.getName()).whenComplete((result,failure)->{if(failure==null)store.bounty(account.id()).whenComplete((updated,lookupError)->main(sender,()->{if(lookupError==null)updateWantedTarget(account.id(),updated==null?0:updated.totalCents());say(sender,"<green>Resultado: "+result.status()+".");}));else main(sender,()->say(sender,"<red>Falha ao cancelar recompensa."));});}));}
    private void adminResolveClaim(CommandSender sender,String rawId,boolean release){UUID id;try{id=UUID.fromString(rawId);}catch(IllegalArgumentException error){say(sender,"<red>ID de caçada inválido.");return;}store.pendingBountyClaims(1000,0).whenComplete((rows,error)->main(sender,()->{if(error!=null||rows==null){say(sender,"<red>Falha ao consultar caçadas pendentes.");return;}var claim=rows.stream().filter(row->row.id().equals(id)).findFirst().orElse(null);if(claim==null){say(sender,"<red>Caçada pendente não encontrada.");return;}store.resolveBountyClaim(id,adminId(sender),sender.getName(),release).whenComplete((result,failure)->main(sender,()->{if(failure!=null){say(sender,"<red>Falha ao resolver revisão.");return;}say(sender,"<green>Revisão concluída: "+result.status()+".");if(release&&"PAID".equals(result.status())){updateWantedTarget(claim.targetId(),0);announceReleasedCompletion(claim);}}));}));}
    private void announceReleasedCompletion(EconomyService.BountyClaim claim){WantedLevels.Level completed=level(claim.amountCents());String template=completed==null?"<gold>CAÇADA CONCLUÍDA!</gold> <white>{hunter} derrotou <red>{target}<white> e recebeu <light_purple>{total}.":completed.completionMessage();String message=renderLevelMessage(template,completed,claim.targetName(),claim.hunterName(),claim.amountCents());if(cfg.getBoolean("announcements.chat",true))broadcastSmp(plugin.mm(message));playAnnouncementSound("announcements.milestone-sound");}
    private boolean adminHistory(CommandSender s,String[] a){
        long duration=86_400_000L;String actor="",target="";
        for(int i=2;i<a.length;i++){String token=a[i];if(token.matches("(?i)[0-9]+[hd]")){try{long n=Long.parseLong(token.substring(0,token.length()-1));duration=Math.multiplyExact(n,token.toLowerCase(Locale.ROOT).endsWith("d")?86_400_000L:3_600_000L);}catch(Exception ex){say(s,"<red>Periodo invalido; use 24h, 7d ou 30d.");return true;}}else if(token.toLowerCase(Locale.ROOT).startsWith("patrocinador=")||token.toLowerCase(Locale.ROOT).startsWith("sponsor="))actor=token.substring(token.indexOf('=')+1);else if(token.toLowerCase(Locale.ROOT).startsWith("alvo=")||token.toLowerCase(Locale.ROOT).startsWith("target="))target=token.substring(token.indexOf('=')+1);else{say(s,"<yellow>Filtro invalido. Use patrocinador=Nick e/ou alvo=Nick.");return true;}}
        final long from=System.currentTimeMillis()-duration;final String sponsorFilter=actor,targetFilter=target;final long hours=duration/3_600_000L;
        store.bountyAdminHistory(from,sponsorFilter,targetFilter,25,0).whenComplete((rows,error)->main(s,()->{if(error!=null){say(s,"<red>Falha ao consultar auditoria.");return;}say(s,"<light_purple>Auditoria Bounty — ultimas "+hours+"h <gray>patrocinador="+(sponsorFilter.isBlank()?"qualquer":sponsorFilter)+", alvo="+(targetFilter.isBlank()?"qualquer":targetFilter));if(rows.isEmpty())say(s,"<gray>Nenhum registro para esses filtros.");for(var r:rows){String value=r.amountCents()>0?" — "+plugin.formatMoney(r.amountCents()):"";String status=r.status()==0?" <yellow>(reservado/em analise)":r.status()==1?" <green>(concluido)":r.status()==2?" <gray>(encerrado)":"";say(s,"<dark_gray>"+java.time.Instant.ofEpochMilli(r.createdAt()).toString()+" <light_purple>"+r.action()+" <white>"+r.actorName()+" -> "+r.targetName()+value+status+(r.detail()==null||r.detail().isBlank()?"":" <dark_gray>"+r.detail()));}}));return true;
    }    private boolean admin(CommandSender s,String[] a){if(!s.hasPermission("orbitsmp.admin.bounty")){say(s,"<red>Sem permissão para administrar recompensas.");return true;}if(Set.of("historico","history","auditoria","audit").contains(a.length>1?a[1].toLowerCase(Locale.ROOT):""))return adminHistory(s,a);if(a.length<2){say(s,"<yellow>/bounty admin <pendentes|liberar|cancelar|status>");return true;}if(a.length==3&&Set.of("cancelar","cancel").contains(a[1].toLowerCase(Locale.ROOT))){adminCancel(s,a[2]);return true;}switch(a[1].toLowerCase(Locale.ROOT)){case "pendentes","pending"->store.pendingBountyClaims(25,0).whenComplete((rows,e)->main(s,()->{if(rows==null||rows.isEmpty()){say(s,"<gray>Nenhuma recompensa em análise.");return;}for(var r:rows)say(s,"<yellow>"+r.id()+" <white>Caçador "+r.hunterName()+" — "+r.targetName()+" — "+plugin.formatMoney(r.amountCents())+" — "+r.reason());}));case "liberar","release","cancelar-revisao","review-cancel"->{if(a.length!=3){say(s,"<yellow>Use /bounty admin liberar|cancelar-revisao <id>");return true;}UUID id;try{id=UUID.fromString(a[2]);}catch(Exception ex){say(s,"<red>ID inválido.");return true;}store.resolveBountyClaim(id,adminId(s),s.getName(),a[1].equalsIgnoreCase("liberar")||a[1].equalsIgnoreCase("release")).whenComplete((r,e)->main(s,()->say(s,e==null?"<green>Revisão concluída: "+r.status()+".":"<red>Falha ao resolver revisão.")));}case "cancelar","cancel"->{say(s,"<yellow>Use /bounty admin cancelar <jogador>.");}case "status"->say(s,"<green>Orbit Bounty Hunt ativo.");default->say(s,"<yellow>Subcomando administrativo desconhecido.");}return true;}
    private UUID adminId(CommandSender s){return s instanceof Player p&&plugin.accountId(p)!=null?plugin.accountId(p):UUID.nameUUIDFromBytes(("console:"+s.getName()).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    private void help(CommandSender sender) {
        List<String> lines = List.of(
            "<light_purple><bold>Orbit Bounty Hunt",
            "<gray>/bounty menu <dark_gray>abrir caçadas",
            "<gray>/bounty colocar <jogador> <Lumens> <dark_gray>criar ou aumentar recompensa",
            "<gray>/bounty listar <dark_gray>ver procurados",
            "<gray>/bounty info <jogador> <dark_gray>ver perfil e pistas",
            "<gray>/bounty minha <dark_gray>ver recompensa sobre você",
            "<gray>/bounty avistamentos <dark_gray>ver pistas recentes",
            "<gray>/bounty historico <dark_gray>ver histórico",
            "<gray>Comandos em inglês:",
            "<gray>/bounty add <jogador> <Lumens>",
            "<gray>/bounty list",
            "<gray>/bounty info <jogador>",
            "<gray>/bounty me",
            "<gray>/bounty sightings",
            "<gray>/bounty history"
        );
        lines.forEach(line -> say(sender, line));
    }
    private void setupMenus(){var m=plugin.customMenus();if(m==null||!m.available())return;m.registerAction("orbit.bounty.home",(p,v)->{openHome(p);return true;});m.registerAction("orbit.bounty.list",(p,v)->{openList(p);return true;});m.registerAction("orbit.bounty.page",(p,v)->{try{openList(p,Integer.parseInt(v));}catch(Exception ignored){}return true;});m.registerAction("orbit.bounty.sort",(p,v)->{String old=sortMode.getOrDefault(p.getUniqueId(),"value");sortMode.put(p.getUniqueId(),old.equals("value")?"recent":old.equals("recent")?"oldest":"value");openList(p,0);return true;});m.registerAction("orbit.bounty.rules",(p,v)->{plugin.openSmpMenu(p,"smp_orbit_bounty_rules");return true;});m.registerAction("orbit.bounty.profile",(p,v)->{String[]x=v.split("\\|",2);try{openProfile(p,UUID.fromString(x[0]),x[1]);}catch(Exception ignored){}return true;});m.registerAction("orbit.bounty.contribute",(p,v)->{prompt.put(p.getUniqueId(),v);m.prompt(p,"Digite o valor em Lumens para oferecer pela recompensa:","orbit.bounty.input");return true;});m.registerAction("orbit.bounty.input",(p,v)->{prepareContribution(p,v);return true;});m.registerAction("orbit.bounty.confirm",(p,v)->{confirmContribution(p);return true;});m.registerAction("orbit.bounty.cancel",(p,v)->{drafts.remove(p.getUniqueId());openHome(p);return true;});m.registerAction("orbit.bounty.search",(p,v)->{m.prompt(p,"Digite o nick do procurado:","orbit.bounty.search.input");return true;});m.registerAction("orbit.bounty.search.input",(p,v)->{showInfo(p,v);return true;});m.registerAction("orbit.bounty.contributions",(p,v)->{showContributions(p);return true;});m.registerAction("orbit.bounty.history",(p,v)->{showHistory(p);return true;});m.registerItemRenderer("orbit.bounty.entry",(p,v)->renderBounty(p,v));create("smp_orbit_bounty_main","<gradient:#9b4dff:#e8c4ff><bold>Caçadas Orbit</bold></gradient>",3);button("smp_orbit_bounty_main",11,"CROSSBOW","<red>Procurados","<gray>Veja recompensas ativas","","orbit.bounty.list");button("smp_orbit_bounty_main",15,"GOLD_INGOT","<gold>Minha recompensa","<gray>Conferir valor pela sua cabeça","","orbit.bounty.my");m.registerAction("orbit.bounty.my",(p,v)->{UUID id=plugin.accountId(p);if(id!=null)openProfile(p,id,p.getName());return true;});button("smp_orbit_bounty_main",12,"GOLD_INGOT","<gold>Ranking","<gray>Maiores recompensas ativas","","orbit.bounty.list");button("smp_orbit_bounty_main",16,"PAPER","<light_purple>Minhas contribuições","<gray>Veja seus Lumens reservados","","orbit.bounty.contributions");button("smp_orbit_bounty_main",22,"BOOK","<yellow>Histórico","<gray>Caçadas recebidas","","orbit.bounty.history");button("smp_orbit_bounty_main",14,"BOOK","<yellow>Como funciona","<gray>Regras e proteções da caçada","","orbit.bounty.rules");create("smp_orbit_bounty_rules","<dark_purple>Regras da caçada",3);m.set("smp_orbit_bounty_rules",10,"GOLD_INGOT",1,"<gold>Recompensas em custódia",List.of("<gray>O valor é debitado ao contribuir.","<gray>Cancelamentos devolvem aos apoiadores."));m.set("smp_orbit_bounty_rules",12,"CROSSBOW",1,"<red>Abates válidos",List.of("<gray>Somente PvP válido no SMP.","<gray>Spawn e regiões protegidas não valem."));m.set("smp_orbit_bounty_rules",14,"ENDER_EYE",1,"<light_purple>Caçada justa",List.of("<gray>Recompensa paga uma vez.","<gray>Abuso pode ir para análise."));button("smp_orbit_bounty_rules",22,"ARROW","<gray>Voltar","<yellow>Menu de caçadas","","orbit.bounty.home");create("smp_orbit_bounty_list","<dark_purple>Procurados",5);for(int i=0;i<28;i++){m.set("smp_orbit_bounty_list",i+10,"PAPER",1,"",List.of());m.action("smp_orbit_bounty_list",i+10,"left","CUSTOM","orbit.bounty.entry|"+i);}button("smp_orbit_bounty_list",40,"ARROW","<gray>Voltar","<yellow>Menu principal","","orbit.bounty.home");button("smp_orbit_bounty_list",44,"NAME_TAG","<yellow>Buscar procurado","<gray>Digite o nome do jogador","","orbit.bounty.search");create("smp_orbit_bounty_confirm","<dark_purple>Confirmar recompensa",3);create("smp_orbit_bounty_profile","<dark_purple>Perfil de caçada",3);m.set("smp_orbit_bounty_profile",13,"PAPER",1,"",List.of());m.action("smp_orbit_bounty_profile",13,"left","CUSTOM","orbit.bounty.entry|profile");button("smp_orbit_bounty_profile",22,"GOLD_INGOT","<gold>Contribuir","<gray>Adicionar Lumens à recompensa","","orbit.bounty.contribute");button("smp_orbit_bounty_profile",18,"ARROW","<gray>Voltar","<yellow>Lista de procurados","","orbit.bounty.list");create("smp_orbit_bounty_contributions","<dark_purple>Minhas contribuições",4);button("smp_orbit_bounty_contributions",31,"ARROW","<gray>Voltar","<yellow>Menu de caçadas","","orbit.bounty.home");create("smp_orbit_bounty_history","<dark_purple>Minhas caçadas",4);button("smp_orbit_bounty_history",31,"ARROW","<gray>Voltar","<yellow>Menu de caçadas","","orbit.bounty.home");}
    private void create(String id,String title,int rows){var m=plugin.customMenus();if(!m.has(id))m.create(id,title,rows);}
    private void button(String menu,int slot,String material,String title,String lore,String value,String action){var m=plugin.customMenus();m.set(menu,slot,material,1,title,List.of(lore,"<yellow>Clique para abrir"));m.action(menu,slot,"left","CUSTOM",action+"|"+value);}
    private void openHome(Player p){if(!active(p)){say(p,"<red>Caçadas só funcionam no SMP autenticado.");return;}if(!plugin.openSmpMenu(p,"smp_orbit_bounty_main"))help(p);}
    private int pageArg(String[] args){try{return args.length>1?Math.max(0,Integer.parseInt(args[1])-1):0;}catch(Exception ignored){return 0;}}
    private void openList(Player p){openList(p,0);}
    private void openList(Player p,int page){int safePage=Math.max(0,Math.min(10000,page)),offset=safePage*28;String order=sortMode.getOrDefault(p.getUniqueId(),"value");store.bounties(28,offset,order).whenComplete((rows,e)->main(p,()->{if(e!=null){say(p,"<red>Não foi possível carregar procurados.");return;}current.put(p.getUniqueId(),rows);if(plugin.customMenus()==null||!plugin.customMenus().available()){say(p,"<light_purple>Procurados - página "+(safePage+1)+":");if(rows.isEmpty())say(p,"<gray>Nenhuma recompensa ativa nesta página.");for(int i=0;i<rows.size();i++){var b=rows.get(i);say(p,"<gold>"+(offset+i+1)+". <red>"+b.targetName()+" <gray>— <light_purple>"+plugin.formatMoney(b.totalCents()));}return;}var menus=plugin.customMenus();for(int i=0;i<28;i++){int slot=10+i;if(i>=rows.size()){menus.remove("smp_orbit_bounty_list",slot);continue;}var b=rows.get(i);String val=b.targetId()+"|"+b.targetName();menus.action("smp_orbit_bounty_list",slot,"left","CUSTOM","orbit.bounty.profile|"+val);menus.action("smp_orbit_bounty_list",slot,"right","CUSTOM","orbit.bounty.profile|"+val);menus.set("smp_orbit_bounty_list",slot,"PAPER",1,"",List.of());}button("smp_orbit_bounty_list",4,"HOPPER","<light_purple>Ordenar: "+(order.equals("value")?"maior recompensa":order.equals("recent")?"mais recentes":"mais antigas"),"<gray>Clique para alternar","","orbit.bounty.sort");if(safePage>0)button("smp_orbit_bounty_list",38,"ARROW","<yellow>Página anterior","<gray>Voltar uma página",Integer.toString(safePage-1),"orbit.bounty.page");else menus.remove("smp_orbit_bounty_list",38);if(rows.size()==28)button("smp_orbit_bounty_list",42,"ARROW","<yellow>Próxima página","<gray>Avançar uma página",Integer.toString(safePage+1),"orbit.bounty.page");else menus.remove("smp_orbit_bounty_list",42);plugin.openSmpMenu(p,"smp_orbit_bounty_list");}));}
    private void openProfile(Player p,UUID id,String name){
        store.bounty(id).whenComplete((b,e)->{
            if(e!=null){main(p,()->say(p,"<red>Nao foi possivel carregar esse perfil."));return;}
            if(b==null||b.totalCents()<=0){main(p,()->renderProfile(p,id,name,null,List.of()));return;}
            store.bountySightings(id,5).whenComplete((sightings,se)->main(p,()->renderProfile(p,id,name,b,sightings==null?List.of():sightings)));
        });
    }
    private void renderProfile(Player p,UUID id,String name,EconomyService.Bounty b,List<EconomyService.BountySighting> sightings){
        var m=plugin.customMenus();
        long total=b==null?0:b.totalCents();
        int contributors=b==null?0:b.contributors();
        WantedLevels.Level wantedLevel=level(total);
        String state=b==null?"<gray>Sem recompensa ativa":Bukkit.getOfflinePlayer(id).isOnline()?"<green>Online":"<gray>Offline";
        List<String> lore=new ArrayList<>(List.of("<gray>Classificação: "+coloredLevel(wantedLevel),"<gray>Recompensa: <light_purple>"+plugin.formatMoney(total),"<gray>Apoiadores: <white>"+contributors,"<gray>Estado: "+state));
        if(b!=null){long minutes=Math.max(0,(System.currentTimeMillis()-b.createdAt())/60000L);lore.add("<gray>Ativa ha: <white>"+(minutes/1440)+"d "+((minutes%1440)/60)+"h");}
        if(!sightings.isEmpty()){var sight=sightings.get(0);long minutes=Math.max(0,(System.currentTimeMillis()-sight.seenAt())/60000L);lore.add("<yellow>Última pista: <white>"+dimension(sight.dimension()));lore.add("<gray>Região X "+sight.x()+", Z "+sight.z()+" · há "+minutes+" min");for(int i=1;i<Math.min(3,sightings.size());i++){var old=sightings.get(i);lore.add("<dark_gray>Anterior: "+dimension(old.dimension())+" X "+old.x()+", Z "+old.z());}}
        else lore.add("<dark_gray>Nenhuma pista recente.");
        if(m==null||!m.available()){say(p,"<red>Caçada de "+name+": <light_purple>"+plugin.formatMoney(total)+" <gray>· apoiadores: "+contributors);if(b==null)say(p,"<yellow>Para iniciar: /bounty colocar "+name+" <Lumens>");return;}
        current.put(p.getUniqueId(),b==null?List.of():List.of(b));
        m.setStack("smp_orbit_bounty_profile",13,playerHead(id,name,lore),coloredLevel(wantedLevel)+" <white>"+name,lore,false);
        m.action("smp_orbit_bounty_profile",22,"left","CUSTOM","orbit.bounty.contribute|"+id+"|"+name);
        plugin.openSmpMenu(p,"smp_orbit_bounty_profile");
    }    private void showContributions(Player p){UUID id=plugin.accountId(p);if(id==null)return;store.bountyContributions(id,27,0).whenComplete((rows,error)->main(p,()->{if(error!=null){say(p,"<red>Não foi possível carregar suas contribuições.");return;}var m=plugin.customMenus();if(m==null||!m.available()){say(p,"<light_purple>Suas contribuições:");if(rows.isEmpty())say(p,"<gray>Você ainda não financiou caçadas.");for(var row:rows)say(p,"<gray>"+row.targetName()+" <dark_gray>— <light_purple>"+plugin.formatMoney(row.amountCents()));return;}for(int i=0;i<27;i++){if(i>=rows.size()){m.remove("smp_orbit_bounty_contributions",i);continue;}var row=rows.get(i);String status=row.status()==0?"<yellow>Reservado":row.status()==1?"<green>Pago":"<gray>Reembolsado";m.set("smp_orbit_bounty_contributions",i,"PAPER",1,"<light_purple>"+row.targetName(),List.of("<gray>Valor: <white>"+plugin.formatMoney(row.amountCents()),"<gray>Estado: "+status));}plugin.openSmpMenu(p,"smp_orbit_bounty_contributions");}));}
    private void showHistory(Player p){UUID id=plugin.accountId(p);if(id==null)return;store.bountyClaims(id,27,0).whenComplete((rows,error)->main(p,()->{if(error!=null){say(p,"<red>Não foi possível carregar seu histórico.");return;}var m=plugin.customMenus();if(m==null||!m.available()){say(p,"<light_purple>Histórico de caçadas:");if(rows.isEmpty())say(p,"<gray>Nenhuma caçada registrada.");for(var row:rows)say(p,"<gray>"+row.targetName()+" <dark_gray>— <light_purple>"+plugin.formatMoney(row.amountCents()));return;}for(int i=0;i<27;i++){if(i>=rows.size()){m.remove("smp_orbit_bounty_history",i);continue;}var row=rows.get(i);String state=row.status()==1?"<green>Pago":"<yellow>Em análise";m.set("smp_orbit_bounty_history",i,"GOLD_INGOT",1,"<gold>"+row.targetName(),List.of("<gray>Valor: <white>"+plugin.formatMoney(row.amountCents()),"<gray>Situação: "+state));}plugin.openSmpMenu(p,"smp_orbit_bounty_history");}));}
    private ItemStack renderBounty(Player p,String v){if(v.equals("profile")){return icon(current.getOrDefault(p.getUniqueId(),List.of()).stream().findFirst().orElse(null));}try{return icon(current.getOrDefault(p.getUniqueId(),List.of()).get(Integer.parseInt(v)));}catch(Exception ex){return new ItemStack(Material.PAPER);}}
    private ItemStack playerHead(UUID id,String name,List<String> lore){ItemStack item=new ItemStack(Material.PLAYER_HEAD);SkullMeta meta=(SkullMeta)item.getItemMeta();meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));meta.displayName(plugin.mm("<red>"+name));meta.lore(lore.stream().map(plugin::mm).toList());item.setItemMeta(meta);return item;}
    private ItemStack icon(EconomyService.Bounty b){if(b==null)return new ItemStack(Material.PAPER);WantedLevels.Level wantedLevel=level(b.totalCents());ItemStack item=new ItemStack(Material.PLAYER_HEAD);SkullMeta meta=(SkullMeta)item.getItemMeta();meta.setOwningPlayer(Bukkit.getOfflinePlayer(b.targetId()));meta.displayName(plugin.mm(coloredLevel(wantedLevel)+" <white>"+b.targetName()));meta.lore(List.of(plugin.mm("<gray>Classificação: "+coloredLevel(wantedLevel)),plugin.mm("<gray>Recompensa: <light_purple>"+plugin.formatMoney(b.totalCents())),plugin.mm("<gray>Apoiadores: "+b.contributors()),plugin.mm("<gray>Estado: "+(Bukkit.getOfflinePlayer(b.targetId()).isOnline()?"<green>Online":"<gray>Offline")),plugin.mm("<yellow>Clique para ver o perfil")));item.setItemMeta(meta);return item;}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void damage(EntityDamageByEntityEvent e){if(!(e.getEntity() instanceof Player victim)||e.getFinalDamage()<=0)return;Player attacker=e.getDamager() instanceof Player p?p:e.getDamager() instanceof Projectile pr&&pr.getShooter() instanceof Player p?p:null;if(attacker==null||!active(attacker)||!active(victim)||attacker.getWorld()!=victim.getWorld()||!pvpAllowed(victim.getLocation(),victim))return;hits.put(victim.getUniqueId(),new Hit(plugin.accountId(attacker),attacker.getName(),attacker.getWorld().getName(),System.currentTimeMillis()));}
    @EventHandler(priority=EventPriority.MONITOR)
    public void death(PlayerDeathEvent e){
        Player target=e.getEntity();
        EntityDamageEvent last=target.getLastDamageCause();
        if(last!=null&&(last.getCause()==EntityDamageEvent.DamageCause.CUSTOM||last.getCause()==EntityDamageEvent.DamageCause.SUICIDE)){hits.remove(target.getUniqueId());return;}
        UUID targetId=plugin.accountId(target);
        Hit hit=hits.remove(target.getUniqueId());
        if(targetId==null||hit==null||!active(target)||!hit.world().equals(target.getWorld().getName())||System.currentTimeMillis()-hit.at()>cfg.getLong("combat.tag-seconds",90)*1000L)return;
        Player hunter=Bukkit.getPlayer(hit.attacker());
        if(!active(hunter)||hunter==target||hunter.getWorld()!=target.getWorld()||!pvpAllowed(target.getLocation(),target))return;
        java.util.concurrent.CompletableFuture<String> risk=java.util.concurrent.CompletableFuture.completedFuture("");
        if(cfg.getBoolean("anti-abuse.review-clan-kills",false)){
            risk=store.clanOf(hit.attacker()).thenCombine(store.clanOf(targetId),(clanA,clanB)->clanA!=null&&clanB!=null&&clanA.clanId().equals(clanB.clanId())?"Ca\u00e7ador e alvo pertencem ao mesmo cl\u00e3.":"");
        }
        risk.thenCompose(reason->store.settleBounty(UUID.randomUUID(),targetId,target.getName(),hit.attacker(),hit.name(),reason,cfg.getLong("anti-abuse.pair-cooldown-hours",24)*3600000L)).whenComplete((r,err)->{
            if(err!=null||r==null)return;
            main(hunter,()->{
                if(r.status().equals("PAID")){
                    updateWantedTarget(targetId,0);
                    say(hunter,"<green>Ca\u00e7ada conclu\u00edda! Voc\u00ea recebeu <light_purple>"+plugin.formatMoney(r.amountCents())+"<green>.");
                    announceCompletion(hunter,target.getName(),r.amountCents());
                }else if(r.status().equals("REVIEW"))say(hunter,"<yellow>Pagamento da ca\u00e7ada enviado para an\u00e1lise administrativa.");
            });
        });
    }    @EventHandler public void join(PlayerJoinEvent event){
        Player player=event.getPlayer();if(!active(player))return;UUID id=plugin.accountId(player);
        store.bounty(id).whenComplete((b,error)->main(player,()->{
            if(error!=null)return;
            if(b==null||b.totalCents()<=0){updateWantedTarget(id,0);return;}
            seedWantedTarget(id,b.totalCents());
            if(cfg.getBoolean("sightings.notify-target",true))say(player,"<red>Você continua procurado: <light_purple>"+plugin.formatMoney(b.totalCents())+"<red>. Classificação: "+coloredLevel(level(b.totalCents())));
        }));
    }
    @EventHandler public void quit(PlayerQuitEvent event){Player player=event.getPlayer();hits.remove(player.getUniqueId());prompt.remove(player.getUniqueId());drafts.remove(player.getUniqueId());UUID id=plugin.accountId(player);if(id!=null){wantedTargets.remove(id);wantedTotals.remove(id);}}
    private void refreshWantedTargets(){
        if(!cfg.getBoolean("sightings.enabled",true))return;
        for(Player player:Bukkit.getOnlinePlayers())if(active(player)){UUID id=plugin.accountId(player);store.bounty(id).whenComplete((b,error)->{if(error==null){if(b!=null&&b.totalCents()>0)seedWantedTarget(id,b.totalCents());else updateWantedTarget(id,0);}});}
    }
    private void seedWantedTarget(UUID id,long total){
        if(total<=0){updateWantedTarget(id,0);return;}
        wantedTargets.add(id);wantedTotals.put(id,total);
        if(nextSightingAt.containsKey(id)||!cooldownLoading.add(id))return;
        store.bountySightings(id,1).whenComplete((rows,error)->{
            long now=System.currentTimeMillis();long interval=intervalMillis(level(total));
            long next=error==null&&rows!=null&&!rows.isEmpty()?rows.get(0).publishedAt()+interval:now+interval;
            nextSightingAt.putIfAbsent(id,next);cooldownLoading.remove(id);
        });
    }
    private void announceCompletion(Player hunter,String target,long amount){
        if(!cfg.getBoolean("announcements.enabled",true))return;
        WantedLevels.Level completed=level(amount);
        String template=completed==null?"<gold>CAÇADA CONCLUÍDA!</gold> <white>{hunter} derrotou <red>{target}<white> e recebeu <light_purple>{total}.":completed.completionMessage();
        String message=renderLevelMessage(template,completed,target,hunter.getName(),amount);
        if(cfg.getBoolean("announcements.chat",true))broadcastSmp(plugin.mm(message));
        for(Player online:Bukkit.getOnlinePlayers())if(plugin.isSmpWorld(online.getWorld().getName())&&cfg.getBoolean("announcements.title",false))online.showTitle(net.kyori.adventure.title.Title.title(plugin.mm(completed==null?"<gold>CAÇADA CONCLUÍDA!":"<gold>CAÇADA CONCLUÍDA!"),plugin.mm("<white>"+hunter.getName()+" derrotou <red>"+target+" <gray>· <light_purple>"+plugin.formatMoney(amount))));
        playAnnouncementSound("announcements.milestone-sound");
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void witnessMove(PlayerMoveEvent event){
        if(!cfg.getBoolean("sightings.enabled",true)||!cfg.getBoolean("sightings.player-sightings",true))return;
        Location from=event.getFrom(),to=event.getTo();if(to==null||from.getBlockX()==to.getBlockX()&&from.getBlockY()==to.getBlockY()&&from.getBlockZ()==to.getBlockZ())return;
        Player target=event.getPlayer();UUID targetId=plugin.accountId(target);if(targetId==null||!wantedTargets.contains(targetId)||suspendedSightings.contains(targetId)||!active(target)||target.isInsideVehicle()||!sightingWorldEnabled(target.getWorld().getEnvironment())||!pvpAllowed(to,target))return;
        Long eligibleAt=nextSightingAt.get(targetId);if(eligibleAt==null){seedWantedTarget(targetId,wantedTotals.getOrDefault(targetId,0L));return;}if(System.currentTimeMillis()<eligibleAt)return;
        int radius=Math.max(8,cfg.getInt("sightings.witness-radius-blocks",48));double radiusSquared=(double)radius*radius;
        for(Player witness:target.getWorld().getPlayers()){
            if(witness==target||!active(witness)||!pvpAllowed(witness.getLocation(),witness)||witness.getLocation().distanceSquared(to)>radiusSquared)continue;
            if(cfg.getBoolean("sightings.require-line-of-sight",true)&&!witness.hasLineOfSight(target))continue;
            if(ThreadLocalRandom.current().nextDouble()>cfg.getDouble("sightings.player-chance",0.2))return;
            recordSighting(target,to.clone());return;
        }
    }
    private void recordSighting(Player target,Location location){recordSighting(target,location,false);}
    private void recordSighting(Player target,Location location,boolean village){
        UUID id=plugin.accountId(target);if(id==null||location.getWorld()==null||suspendedSightings.contains(id)||!wantedTargets.contains(id))return;
        long total=wantedTotals.getOrDefault(id,0L);if(total<=0)return;
        Long eligibleAt=nextSightingAt.get(id);if(eligibleAt==null){seedWantedTarget(id,total);return;}
        if(System.currentTimeMillis()<eligibleAt||!sightingPending.add(id))return;
        if(!active(target)||target.isInsideVehicle()||!sightingWorldEnabled(location.getWorld().getEnvironment())||!pvpAllowed(location,target)){sightingPending.remove(id);return;}
        String configuredMode=cfg.getString("sightings.coordinate-mode","APPROXIMATE").toUpperCase(Locale.ROOT);
        final String mode=Set.of("EXACT","APPROXIMATE","REGIONAL").contains(configuredMode)?configuredMode:"APPROXIMATE";
        int x=location.getBlockX(),z=location.getBlockZ();
        if(mode.equals("APPROXIMATE")){int rounding=Math.max(1,cfg.getInt("sightings.rounding-blocks",100));x=Math.floorDiv(x,rounding)*rounding;z=Math.floorDiv(z,rounding)*rounding;}
        String targetName=target.getName(),world=location.getWorld().getName(),dim=dimension(location.getWorld().getEnvironment().name());
        long seen=System.currentTimeMillis(),delay=cfg.getLong("sightings.delay-seconds",60)*1000L;
        long expires=seen+delay+cfg.getLong("sightings.expiry-minutes",30)*60000L;
        EconomyService.BountySighting sight=new EconomyService.BountySighting(UUID.randomUUID(),id,targetName,world,dim,x,z,seen,seen+delay,expires);
        Location recorded=location.clone();
        store.bounty(id).whenComplete((b,error)->{
            if(error!=null||b==null||b.totalCents()<=0||b.status()!=0){sightingPending.remove(id);return;}
            Bukkit.getScheduler().runTaskLater(plugin,()->{
                if(!target.isOnline()||!active(target)||suspendedSightings.contains(id)||!sightingWorldEnabled(recorded.getWorld().getEnvironment())||!pvpAllowed(recorded,target)||!pvpAllowed(target.getLocation(),target)){sightingPending.remove(id);return;}
                long publishNow=System.currentTimeMillis();if(!reserveSightingAnnouncement(publishNow)){sightingPending.remove(id);nextSightingAt.put(id,publishNow+intervalMillis(level(wantedTotals.getOrDefault(id,total))));return;}
                store.saveBountySighting(sight,cfg.getInt("sightings.retention-per-target",20)).whenComplete((saved,saveError)->{
                    if(saveError!=null){sightingPending.remove(id);return;}
                    Bukkit.getScheduler().runTask(plugin,()->{
                        String hint=sightingHint(sight,mode);
                        if(target.isOnline()&&cfg.getBoolean("sightings.notify-target",true))say(target,"<red>Você pode ter sido avistado. Rumores sobre sua posição foram divulgados.");
                        String title=village?"<gold>RUMORES DE UMA VILA! ":"<gold>AVISTAMENTO! ";
                        String body=village?"<white>Um aldeão relatou que "+sight.targetName()+" esteve "+hint+".":"<white>Rumores indicam que "+sight.targetName()+" esteve "+hint+".";
                        broadcastSmp(plugin.mm(title+body+" <gray>Localização anterior, divulgada com atraso."));
                        nextSightingAt.put(id,System.currentTimeMillis()+intervalMillis(level(wantedTotals.getOrDefault(id,total))));sightingPending.remove(id);
                    });
                });
            },Math.max(1,delay/50));
        });
    }
    private synchronized boolean reserveSightingAnnouncement(long now){
        long period=Math.max(1,cfg.getLong("sightings.public-announcement-period-minutes",60))*60000L;
        long cooldown=Math.max(0,cfg.getLong("sightings.global-announcement-cooldown-seconds",120))*1000L;
        long cutoff=now-period;while(!sightingAnnouncements.isEmpty()&&sightingAnnouncements.peekFirst()<cutoff)sightingAnnouncements.pollFirst();
        int maximum=Math.max(1,cfg.getInt("sightings.max-public-announcements-per-period",10));
        if(sightingAnnouncements.size()>=maximum)return false;
        Long previous=sightingAnnouncements.peekLast();if(previous!=null&&now-previous<cooldown)return false;
        sightingAnnouncements.addLast(now);cfg.set("sightings.public-announcement-times",new ArrayList<>(sightingAnnouncements));try{cfg.save(new File(dir,"config.yml"));}catch(java.io.IOException error){plugin.getLogger().warning("Não foi possível persistir o limite de avistamentos: "+error.getMessage());}return true;
    }
    private String sightingHint(EconomyService.BountySighting sight,String mode){
        if(mode.equals("REGIONAL"))return "na região "+compassRegion(sight.x(),sight.z())+" do "+sight.dimension();
        if(mode.equals("EXACT"))return "nas coordenadas X "+sight.x()+", Z "+sight.z()+" no "+sight.dimension();
        return "nas proximidades de X "+sight.x()+", Z "+sight.z()+" no "+sight.dimension();
    }
    private String compassRegion(int x,int z){if(x==0&&z==0)return "central";String eastWest=x<0?"oeste":"leste",northSouth=z<0?"norte":"sul";if(x==0)return northSouth;if(z==0)return eastWest;return northSouth+eastWest;}
    private void sightingTick(){
        if(!cfg.getBoolean("sightings.enabled",true))return;
        for(Player target:Bukkit.getOnlinePlayers()){
            if(!active(target))continue;UUID id=plugin.accountId(target);if(id==null||!wantedTargets.contains(id)||suspendedSightings.contains(id))continue;
            Long eligibleAt=nextSightingAt.get(id);if(eligibleAt==null){seedWantedTarget(id,wantedTotals.getOrDefault(id,0L));continue;}
            if(System.currentTimeMillis()<eligibleAt||!sightingWorldEnabled(target.getWorld().getEnvironment()))continue;
            double chance=sightingChance(wantedTotals.getOrDefault(id,0L));if(ThreadLocalRandom.current().nextDouble()>chance)continue;
            Location location=target.getLocation().clone();if(!pvpAllowed(location,target)||target.isInsideVehicle()||target.isInvisible())continue;
            recordSighting(target,location,nearVillage(location));
        }
    }    private boolean nearVillage(Location location){if(!cfg.getBoolean("sightings.village-sightings",true)||location.getWorld().getEnvironment()!=World.Environment.NORMAL)return false;int villageRadius=Math.max(16,cfg.getInt("sightings.village-radius-blocks",128));int searchChunks=Math.max(1,cfg.getInt("sightings.village-search-radius-chunks",16));long now=System.currentTimeMillis(),cacheMillis=Math.max(1,cfg.getLong("sightings.village-cache-minutes",15))*60000L;String key=location.getWorld().getName()+":"+Math.floorDiv(location.getBlockX(),16)+":"+Math.floorDiv(location.getBlockZ(),16);VillageScan scan=villageCache.get(key);if(scan==null||now-scan.checkedAt()>cacheMillis){try{Location village=location.getWorld().locateNearestStructure(location,org.bukkit.StructureType.VILLAGE,searchChunks,false);scan=new VillageScan(village==null?null:village.clone(),now);villageCache.put(key,scan);if(villageCache.size()>512)villageCache.entrySet().removeIf(e->now-e.getValue().checkedAt()>cacheMillis*2);}catch(RuntimeException ignored){return false;}}if(scan.location()==null||scan.location().getWorld()!=location.getWorld())return false;double dx=scan.location().getX()-location.getX(),dz=scan.location().getZ()-location.getZ();return dx*dx+dz*dz<=(double)villageRadius*villageRadius;}
    private boolean sightingWorldEnabled(World.Environment environment){return switch(environment){case NORMAL->cfg.getBoolean("sightings.worlds.overworld",true);case NETHER->cfg.getBoolean("sightings.worlds.nether",true);case THE_END->cfg.getBoolean("sightings.worlds.end",true);default->cfg.getBoolean("sightings.worlds.other",false);};}
    private boolean pvpAllowed(Location location,Player player){
        if(location==null||location.getWorld()==null||player==null||!plugin.isSmpWorld(location.getWorld().getName()))return false;
        if(!plugin.getConfig().getBoolean("world-rules."+location.getWorld().getName().toLowerCase(Locale.ROOT)+".pvp",true))return false;
        if(cfg.getBoolean("protection.ignore-spawn",true)&&location.getWorld().getEnvironment()==World.Environment.NORMAL){double radius=Math.max(0,cfg.getDouble("protection.spawn-radius",150));if(location.distanceSquared(location.getWorld().getSpawnLocation())<radius*radius)return false;}
        List<String> safe=cfg.getStringList("protection.safe-regions."+location.getWorld().getName());
        if(!Bukkit.getPluginManager().isPluginEnabled("WorldGuard"))return cfg.getBoolean("protection.allow-without-worldguard",false)&&safe.isEmpty();
        try{ApplicableRegionSet regions=WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery().getApplicableRegions(BukkitAdapter.adapt(location));for(ProtectedRegion region:regions)if(safe.stream().anyMatch(id->id.equalsIgnoreCase(region.getId())))return false;return regions.testState(WorldGuardPlugin.inst().wrapPlayer(player),Flags.PVP);}catch(RuntimeException error){return false;}
    }
    private double sightingChance(long totalCents){double chance=cfg.getDouble("sightings.chance-per-scan",0.15);long best=0;var tiers=cfg.getConfigurationSection("sightings.value-chance-tiers-cents");if(tiers!=null)for(String key:tiers.getKeys(false)){try{long threshold=Long.parseLong(key);if(threshold>=best&&threshold<=totalCents){best=threshold;chance=tiers.getDouble(key,chance);}}catch(NumberFormatException ignored){}}return Math.max(0,Math.min(1,chance));}
    private String dimension(String s){return switch(s){case "NORMAL"->"Overworld";case "NETHER"->"Nether";case "THE_END"->"End";default->s;};}
    private void broadcastSmp(net.kyori.adventure.text.Component message){plugin.announceSmp(message);}
    private void say(CommandSender s,String msg){plugin.tell(s,BountyText.sanitizeMiniMessage(msg));}
    private void main(CommandSender s,Runnable r){Bukkit.getScheduler().runTask(plugin,()->{if(!(s instanceof Player p)||p.isOnline())r.run();});}
    @Override public List<String> onTabComplete(CommandSender s,Command c,String a,String[] args){
        List<String> values;
        if(args.length==1)values=s.hasPermission("orbitsmp.admin.bounty")?List.of("menu","colocar","adicionar","listar","procurados","ranking","info","minha","avistamentos","historico","admin","help"):List.of("menu","colocar","adicionar","listar","procurados","ranking","info","minha","avistamentos","historico","help");
        else if(args.length==2&&args[0].equalsIgnoreCase("colocar"))values=Bukkit.getOnlinePlayers().stream().filter(this::active).map(Player::getName).toList();
        else if(args.length==2&&args[0].equalsIgnoreCase("admin")&&s.hasPermission("orbitsmp.admin.bounty"))values=List.of("pendentes","liberar","cancelar-revisao","cancelar","historico","status","niveis","nivel","avistamentos","suspender","diagnostico","avistamentos-on","avistamentos-off","recarregar");
        else if(args.length==3&&args[0].equalsIgnoreCase("admin")&&args[1].equalsIgnoreCase("nivel"))values=WantedLevels.ORDER;
        else if(args.length==4&&args[0].equalsIgnoreCase("admin")&&args[1].equalsIgnoreCase("nivel"))values=List.of("limite","nome","cor","intervalo");
        else if(args.length==3&&args[0].equalsIgnoreCase("admin")&&Set.of("suspender","suspend").contains(args[1].toLowerCase(Locale.ROOT)))values=Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        else if(args.length==4&&args[0].equalsIgnoreCase("admin")&&Set.of("suspender","suspend").contains(args[1].toLowerCase(Locale.ROOT)))values=List.of("on","off");
        else values=List.of();
        String prefix=args[args.length-1].toLowerCase(Locale.ROOT);return values.stream().filter(x->x.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}

