package net.redeorbit.smp.events;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.Ageable;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** SMP-only event calendar and bounded boost engine. */
public final class OrbitBoosts implements Listener, CommandExecutor, TabCompleter, AutoCloseable {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final List<EventDef> EVENTS = List.of(
            new EventDef("convergencia_astral", "Convergência Astral", "XP", 20, 90, "Experiência vanilla elegível recebe +20%."),
            new EventDef("tempestade_lumens", "Tempestade de Lumens", "LUMENS", 10, 90, "Bônus reservado a recompensas Lumens aprovadas."),
            new EventDef("fortuna_nebular", "Fortuna Nebular", "ORE_DROPS", 8, 90, "Minérios elegíveis têm chance de drop adicional."),
            new EventDef("florescer_cosmico", "Florescer Cósmico", "CROPS", 12, 90, "Colheitas maduras elegíveis têm chance de drop adicional."),
            new EventDef("mare_estelar", "Maré Estelar", "FISHING", 10, 90, "Pesca tem chance de item extra."),
            new EventDef("forja_celestial", "Forja Celestial", "FURNACE_XP", 30, 90, "XP legítima de fornalhas recebe +30%."),
            new EventDef("pulso_mercantil", "Pulso Mercantil", "MARKET_FEE", 25, 90, "Reduz taxa configurada do mercado, se houver."),
            new EventDef("eco_jornada", "Eco da Jornada", "QUEST_LUMENS", 10, 90, "Bônus só em recompensa Lumens elegível de missão."),
            new EventDef("cacada_estelar", "Caçada Estelar", "MOB_XP", 25, 90, "XP vanilla de criaturas recebe +25%."),
            new EventDef("horizontes_infinitos", "Horizontes Infinitos", "EXPLORATION", 0, 90, "Objetivo comunitário de exploração; sem bônus financeiro automático."),
            new EventDef("chamado_estrelas", "O Chamado das Estrelas", "COMMUNITY_MOBS", 0, 120, "Meta coletiva de criaturas derrotadas."),
            new EventDef("colheita_constelacoes", "Colheita das Constelações", "COMMUNITY_CROPS", 0, 120, "Meta coletiva de colheitas."),
            new EventDef("riquezas_cosmos", "Riquezas do Cosmos", "COMMUNITY_ORES", 0, 120, "Meta coletiva de minérios minerados."),
            new EventDef("mares_galaxia", "Marés da Galáxia", "COMMUNITY_FISH", 0, 120, "Meta coletiva de pescas."),
            new EventDef("jornada_estelar", "Jornada Estelar", "COMMUNITY_EXPLORE", 0, 120, "Meta coletiva de exploração.")
    );
    private final OrbitSMP plugin;
    private final Connection db;
    private final BukkitTask ticker;
    private final ZoneId zone;
    private final Set<UUID> onlineEligible = new HashSet<>();
    private final Set<UUID> eligibleAccounts = ConcurrentHashMap.newKeySet();
    private final Map<UUID,UUID> playerClan = new ConcurrentHashMap<>();
    private long nextClanRefresh;
    private final Map<UUID,org.bukkit.Location> explorationCheckpoints = new HashMap<>();
    private final Set<String> rewardDeliveriesInFlight = ConcurrentHashMap.newKeySet();
    private final Set<UUID> tokenActivationPending = ConcurrentHashMap.newKeySet();
    private final Map<UUID,String> pendingEventStarts = new ConcurrentHashMap<>();
    private long lastSampleBucket = -1;
    private Object menuApi;
    private Class<?> menuApiClass;
    private NamespacedKey boostTokenKey;
    private NamespacedKey boostScopeKey;
    private NamespacedKey boostEffectKey;
    private NamespacedKey boostPercentKey;
    private NamespacedKey boostMinutesKey;

    public OrbitBoosts(OrbitSMP plugin) throws SQLException {
        this.plugin = plugin;
        ZoneId configuredZone;
        try { configuredZone = ZoneId.of(plugin.getConfig().getString("orbit-events.timezone", "America/Sao_Paulo")); }
        catch (DateTimeException ex) { configuredZone = ZoneId.of("America/Sao_Paulo"); plugin.getLogger().warning("Fuso inválido em orbit-events.timezone; usando America/Sao_Paulo."); }
        this.zone = configuredZone;
        boostTokenKey=new NamespacedKey(plugin,"boost_token");boostScopeKey=new NamespacedKey(plugin,"boost_scope");boostEffectKey=new NamespacedKey(plugin,"boost_effect");boostPercentKey=new NamespacedKey(plugin,"boost_percent");boostMinutesKey=new NamespacedKey(plugin,"boost_minutes");
        File file = new File(plugin.getDataFolder(), "events.db");
        file.getParentFile().mkdirs();
        db = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement s = db.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("CREATE TABLE IF NOT EXISTS event_agenda(day TEXT NOT NULL,slot TEXT NOT NULL,event_id TEXT NOT NULL,start_at INTEGER NOT NULL,end_at INTEGER NOT NULL,source TEXT NOT NULL,PRIMARY KEY(day,slot))");
            s.execute("CREATE TABLE IF NOT EXISTS event_history(id INTEGER PRIMARY KEY AUTOINCREMENT,event_id TEXT NOT NULL,start_at INTEGER NOT NULL,end_at INTEGER NOT NULL,source TEXT NOT NULL,status TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS peak_samples(sample_at INTEGER PRIMARY KEY,weekday INTEGER NOT NULL,minute INTEGER NOT NULL,online INTEGER NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS community_progress(day TEXT NOT NULL,event_id TEXT NOT NULL,progress INTEGER NOT NULL DEFAULT 0,claimed INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(day,event_id))");
            s.execute("CREATE TABLE IF NOT EXISTS community_participants(day TEXT NOT NULL,event_id TEXT NOT NULL,account_id TEXT NOT NULL,name TEXT NOT NULL,progress INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(day,event_id,account_id))");
            s.execute("CREATE TABLE IF NOT EXISTS boosts(id TEXT PRIMARY KEY,scope TEXT NOT NULL,owner_id TEXT NOT NULL,effect TEXT NOT NULL,pct INTEGER NOT NULL,remaining_ms INTEGER NOT NULL,updated_at INTEGER NOT NULL,active INTEGER NOT NULL DEFAULT 1)");
            s.execute("CREATE TABLE IF NOT EXISTS event_notices(notice_key TEXT PRIMARY KEY,event_id TEXT NOT NULL,notice_at INTEGER NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS community_reward_queue(claim_id TEXT PRIMARY KEY,day TEXT NOT NULL,event_id TEXT NOT NULL,account_id TEXT NOT NULL,name TEXT NOT NULL,cents INTEGER NOT NULL,status TEXT NOT NULL DEFAULT 'PENDING',created_at INTEGER NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS admin_audit(id INTEGER PRIMARY KEY AUTOINCREMENT,actor TEXT NOT NULL,action TEXT NOT NULL,target TEXT NOT NULL,created_at INTEGER NOT NULL)");
        }
        boolean hasPaused=false;
        try (Statement s=db.createStatement();ResultSet r=s.executeQuery("PRAGMA table_info(event_history)")) { while(r.next())if(r.getString("name").equalsIgnoreCase("paused_remaining"))hasPaused=true; }
        if(!hasPaused)try(Statement s=db.createStatement()){s.execute("ALTER TABLE event_history ADD COLUMN paused_remaining INTEGER NOT NULL DEFAULT 0");}
        recoverBoostTimers(System.currentTimeMillis());
        createAgenda(LocalDate.now(zone));
        createAgenda(LocalDate.now(zone).plusDays(1));
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        if (plugin.getCommand("eventos") != null) { plugin.getCommand("eventos").setExecutor(this); plugin.getCommand("eventos").setTabCompleter(this); }
        if (plugin.getCommand("boosts") != null) { plugin.getCommand("boosts").setExecutor(this); plugin.getCommand("boosts").setTabCompleter(this); }
        setupMenus();
    }

    private boolean eligible(Player p) { return p != null && p.isOnline() && plugin.isSmpWorld(p.getWorld().getName()); }
    private EventDef definition(String id) { return EVENTS.stream().filter(e -> e.id.equalsIgnoreCase(id)).findFirst().orElse(null); }
    private boolean enabled() { return plugin.getConfig().getBoolean("orbit-events.enabled", true); }
    private boolean adminAllowed(CommandSender sender,String permission){
        if(!sender.hasPermission(permission)&&!sender.hasPermission("orbitsmp.admin"))return false;
        return !(sender instanceof Player p)||(plugin.isSmpWorld(p.getWorld().getName())&&(!plugin.getConfig().getBoolean("orbit-events.admin-requires-admin-mode",true)||plugin.isAdminModeActive(p)));
    }
    private boolean hostAllowed(CommandSender sender){
        if(sender instanceof Player p&&!plugin.isSmpWorld(p.getWorld().getName()))return false;
        if(sender.hasPermission("orbitsmp.events.admin")||sender.hasPermission("orbitsmp.admin"))return adminAllowed(sender,"orbitsmp.events.admin");
        return sender.hasPermission("orbitsmp.events.host");
    }
    static int clampPercent(int value) { return Math.max(0, Math.min(100, value)); }
    static int clampDuration(int minutes) { return Math.max(15, Math.min(240, minutes)); }
    static long subtractElapsed(long remaining, long elapsed) { return Math.max(0L, remaining - Math.max(0L, elapsed)); }
    private int eventPercent(EventDef event) { return clampPercent(plugin.getConfig().getInt("orbit-events.events."+event.id+".percent",event.percent)); }
    private int eventDuration(EventDef event,int fallback) { return clampDuration(plugin.getConfig().getInt("orbit-events.events."+event.id+".duration-minutes",fallback)); }

    private void setupMenus(){
        Plugin menus=Bukkit.getPluginManager().getPlugin("CustomMenus");if(menus==null||!menus.isEnabled())return;
        try{
            menuApiClass=Class.forName("net.redeorbit.custommenus.api.CustomMenusAPI",true,menus.getClass().getClassLoader());menuApi=Bukkit.getServicesManager().load(menuApiClass);if(menuApi==null)return;
            menuCall("registerAction","orbit.events.show",(java.util.function.BiFunction<Player,String,Boolean>)(p,v)->{showEvents(p,new String[]{v});return true;});
            menuCall("registerAction","orbit.events.start",(java.util.function.BiFunction<Player,String,Boolean>)(p,v)->{if(!hostAllowed(p)){plugin.tell(p,"<red>Sem permissão para organizar eventos neste mundo.");return true;}EventDef d=definition(v);if(d==null){plugin.tell(p,"<red>Evento desconhecido.");return true;}pendingEventStarts.put(p.getUniqueId(),d.id);openMenu(p,"smp_orbit_events_confirm");return true;});
            createMenu("smp_orbit_events_public","<gradient:#8b35ff:#cf79ff><bold>Eventos do SMP</bold></gradient>",3);
            createMenu("smp_orbit_events_admin","<gradient:#8b35ff:#cf79ff><bold>Administração de eventos</bold></gradient>",4);
            createMenu("smp_orbit_events_confirm","<gradient:#8b35ff:#cf79ff><bold>Confirmar evento</bold></gradient>",3);
            createMenu("smp_orbit_boosts_public","<gradient:#8b35ff:#cf79ff><bold>Boosts do SMP</bold></gradient>",3);
            setMenuItem("smp_orbit_events_public",11,"CLOCK","<light_purple>Evento atual",List.of("<gray>Veja o evento ativo agora."),"current");
            setMenuItem("smp_orbit_events_public",13,"CALENDAR","<light_purple>Agenda",List.of("<gray>Confira os próximos eventos."),"agenda");
            setMenuItem("smp_orbit_events_public",15,"BOOK","<light_purple>Histórico",List.of("<gray>Veja eventos encerrados."),"history");
            setMenuItem("smp_orbit_boosts_public",11,"NETHER_STAR","<light_purple>Boosts ativos",List.of("<gray>Eventos e bônus elegíveis."),"active");
            setMenuItem("smp_orbit_boosts_public",13,"PLAYER_HEAD","<light_purple>Meus boosts",List.of("<gray>Seus bônus individuais."),"mine");
            setMenuItem("smp_orbit_boosts_public",15,"BOOK","<light_purple>Boosts do clã",List.of("<gray>Bônus do seu clã."),"clan");
            menuCall("registerAction","orbit.boosts.show",(java.util.function.BiFunction<Player,String,Boolean>)(p,v)->{showBoosts(p,v);return true;});
            setMenuItem("smp_orbit_events_confirm",11,"LIME_CONCRETE","<green>Confirmar início",List.of("<gray>O evento começará agora."),"confirm");
            setMenuItem("smp_orbit_events_confirm",15,"RED_CONCRETE","<red>Cancelar",List.of(),"cancel");
            menuCall("registerAction","orbit.events.confirm",(java.util.function.BiFunction<Player,String,Boolean>)(p,v)->{String id=pendingEventStarts.remove(p.getUniqueId());if(id==null){plugin.tell(p,"<yellow>Essa confirmação expirou.");return true;}if(!hostAllowed(p)){plugin.tell(p,"<red>Sem permissão para organizar eventos neste mundo.");return true;}EventDef d=definition(id);if(d==null)return true;try{addManual(id,eventDuration(d,d.duration),"MANUAL");audit(p.getName(),"EVENT_START",id);plugin.tell(p,"<green>Evento iniciado: <white>"+d.name);}catch(Exception ex){plugin.tell(p,"<red>Não foi possível iniciar: "+ex.getMessage());}return true;});
            menuCall("registerAction","orbit.events.cancel",(java.util.function.BiFunction<Player,String,Boolean>)(p,v)->{pendingEventStarts.remove(p.getUniqueId());plugin.tell(p,"<gray>Início cancelado.");return true;});
            for(int i=0;i<EVENTS.size();i++){EventDef d=EVENTS.get(i);int slot=10+i;setMenuItem("smp_orbit_events_admin",slot,"NETHER_STAR","<light_purple>"+d.name,List.of("<gray>"+d.description,"<yellow>Clique para iniciar por "+d.duration+" min."),d.id);}
        }catch(Exception ex){plugin.getLogger().warning("CustomMenus de eventos indisponível: "+ex.getMessage());menuApi=null;}
    }
    private boolean menuCall(String method,Object...args)throws ReflectiveOperationException{for(Method m:menuApiClass.getMethods())if(m.getName().equals(method)&&m.getParameterCount()==args.length)return Boolean.TRUE.equals(m.invoke(menuApi,args));throw new NoSuchMethodException(method);}
    private void createMenu(String id,String title,int rows)throws ReflectiveOperationException{boolean exists=Boolean.TRUE.equals(menuApiClass.getMethod("hasMenu",String.class).invoke(menuApi,id));if(!exists)menuCall("createMenu",id,title,rows);}
    private void setMenuItem(String id,int slot,String material,String name,List<String> lore,String value)throws ReflectiveOperationException{menuCall("setItem",id,slot,material,1,name,lore);String action=id.equals("smp_orbit_events_admin")?"orbit.events.start|":id.equals("smp_orbit_events_confirm")?(value.equals("confirm")?"orbit.events.confirm|":"orbit.events.cancel|"):id.equals("smp_orbit_boosts_public")?"orbit.boosts.show|":"orbit.events.show|";menuCall("addItemAction",id,slot,"left","CUSTOM",action+value);}
    private boolean openMenu(Player p,String id){if(menuApi==null)return false;try{return Boolean.TRUE.equals(menuApiClass.getMethod("openMenu",Player.class,String.class).invoke(menuApi,p,id));}catch(Exception e){return false;}}

    private void tick() {
        if (!enabled()) return;
        long now = System.currentTimeMillis();
        try {
            samplePopulation(now);
            createAgenda(LocalDate.now(zone));
            createAgenda(LocalDate.now(zone).plusDays(1));
            if(now>=nextClanRefresh){refreshClanCache();nextClanRefresh=now+30_000;}
            updateTimedBoosts(now);
            deliverCommunityRewards();
            notifyUpcoming(now);
            try (PreparedStatement q = db.prepareStatement("SELECT event_id,start_at,end_at FROM event_agenda WHERE start_at<=? AND end_at>? ORDER BY start_at")) {
                q.setLong(1, now); q.setLong(2, now);
                try (ResultSet r = q.executeQuery()) { if (r.next()) startIfNeeded(r.getString(1), r.getLong(2), r.getLong(3), "AUTO"); }
            }
            announceEndingEvents(now);
            try (PreparedStatement q = db.prepareStatement("SELECT event_id FROM event_history WHERE status='ATIVO' AND end_at<=?")) {
                q.setLong(1, now);
                try (ResultSet r=q.executeQuery()) { while(r.next()) { EventDef d=definition(r.getString(1)); if(d!=null) plugin.announce(plugin.mm("<dark_purple><bold>✦ "+d.name.toUpperCase(Locale.ROOT)+" ENCERRADO ✦</bold></dark_purple>"),plugin.mm("<gray>Obrigado por participar!")); } }
            }
            try (PreparedStatement q = db.prepareStatement("UPDATE event_history SET status='ENCERRADO' WHERE status='ATIVO' AND end_at<=?")) { q.setLong(1, now); q.executeUpdate(); }
        } catch (SQLException e) { plugin.getLogger().warning("Falha no ciclo de eventos: " + e.getMessage()); }
    }

    private void samplePopulation(long now) throws SQLException {
        long bucket = now / 300_000L;
        if (bucket == lastSampleBucket) return;
        lastSampleBucket = bucket;
        long sampleAt = bucket * 300_000L;
        ZonedDateTime local = Instant.ofEpochMilli(sampleAt).atZone(zone);
        int count = (int) Bukkit.getOnlinePlayers().stream().filter(this::eligible).count();
        try (PreparedStatement p = db.prepareStatement("INSERT OR REPLACE INTO peak_samples(sample_at,weekday,minute,online) VALUES(?,?,?,?)")) {
            p.setLong(1, sampleAt); p.setInt(2, local.getDayOfWeek().getValue()); p.setInt(3, local.getHour()*60+local.getMinute()); p.setInt(4, count); p.executeUpdate();
        }
        try (PreparedStatement p = db.prepareStatement("DELETE FROM peak_samples WHERE sample_at<?")) { p.setLong(1, now-35L*86400_000L); p.executeUpdate(); }
    }

    private void notifyUpcoming(long now) throws SQLException {
        if (!plugin.getConfig().getBoolean("orbit-events.notifications.enabled", true)) return;
        try (PreparedStatement q=db.prepareStatement("SELECT day,slot,event_id,start_at FROM event_agenda WHERE start_at>? AND start_at<=? ORDER BY start_at")) {
            q.setLong(1,now); q.setLong(2,now+15*60_000L);
            try(ResultSet r=q.executeQuery()) { while(r.next()) {
                long start=r.getLong(4), mins=(start-now+59_999)/60_000;
                int mark=mins<=5?5:15;
                if(mins>mark)continue;
                String key="agenda:"+r.getString(1)+":"+r.getString(2)+":"+mark;
                if(markNotice(key,r.getString(3),now)) {
                    EventDef d=definition(r.getString(3)); if(d==null)continue;
                    plugin.announce(plugin.mm("<gradient:#8b35ff:#cf79ff><bold>✦ UM EVENTO CÓSMICO SE APROXIMA! ✦</bold></gradient>"),plugin.mm("<light_purple>"+d.name+" começa em "+mark+" minutos."));
                }
            } }
        }
    }

    private void announceEndingEvents(long now) throws SQLException {
        if (!plugin.getConfig().getBoolean("orbit-events.notifications.enabled", true)) return;
        try(PreparedStatement q=db.prepareStatement("SELECT rowid,event_id,end_at FROM event_history WHERE status='ATIVO' AND end_at>? AND end_at<=?")) {
            q.setLong(1,now); q.setLong(2,now+10*60_000L);
            try(ResultSet r=q.executeQuery()) { while(r.next()) {
                long minutes=(r.getLong(3)-now+59_999)/60_000;
                if(minutes>10)continue;
                EventDef d=definition(r.getString(2)); if(d==null)continue;
                if(markNotice("history:"+r.getLong(1)+":ending10",d.id,now)) plugin.announce(plugin.mm("<light_purple><bold>ÚLTIMO AVISO</bold></light_purple>"),plugin.mm(d.name+" termina em até 10 minutos."));
            } }
        }
    }

    private boolean markNotice(String key,String eventId,long now) throws SQLException {
        try(PreparedStatement p=db.prepareStatement("INSERT OR IGNORE INTO event_notices(notice_key,event_id,notice_at) VALUES(?,?,?)")) {
            p.setString(1,key);p.setString(2,eventId);p.setLong(3,now);return p.executeUpdate()==1;
        }
    }

    private void createAgenda(LocalDate day) throws SQLException {
        if (!plugin.getConfig().getBoolean("orbit-events.automatic.enabled", true)) return;
        String mode = plugin.getConfig().getString("orbit-events.automatic.scheduling-mode", "SMART").toUpperCase(Locale.ROOT);
        if(mode.equals("MANUAL"))return;
        for (String slot : List.of("afternoon", "evening")) {
            try (PreparedStatement check = db.prepareStatement("SELECT 1 FROM event_agenda WHERE day=? AND slot=?")) {
                check.setString(1, day.toString()); check.setString(2, slot);
                try (ResultSet rs = check.executeQuery()) { if (rs.next()) continue; }
            }
            String fallback = plugin.getConfig().getString("orbit-events.automatic.fallback."+slot, slot.equals("afternoon")?"16:00":"20:30");
            LocalTime time = LocalTime.parse(fallback, TIME);
            String source = "FALLBACK";
            if (mode.equals("FIXED")) source = "FIXED";
            else if (mode.equals("SMART")) {
                LocalTime smart = peakFor(day.getDayOfWeek().getValue(), slot);
                if (smart != null) { time = smart; source = "SMART"; }
            } else if (!mode.equals("MANUAL")) plugin.getLogger().warning("Modo de agenda inválido: " + mode + "; usando fallback.");
            LocalDateTime start = LocalDateTime.of(day, time);
            LocalTime windowStart = LocalTime.parse(plugin.getConfig().getString("orbit-events.automatic.windows."+slot+".start", slot.equals("afternoon")?"14:00":"19:00"));
            LocalTime windowEnd = LocalTime.parse(plugin.getConfig().getString("orbit-events.automatic.windows."+slot+".end", slot.equals("afternoon")?"18:30":"23:00"));
            if (time.isBefore(windowStart) || !time.isBefore(windowEnd)) start=LocalDateTime.of(day,LocalTime.parse(fallback,TIME));
            EventDef event = chooseEvent(day, slot);
            int duration = eventDuration(event,plugin.getConfig().getInt("orbit-events.automatic.windows."+slot+".duration-minutes",slot.equals("afternoon")?90:120));
            long startAt = start.atZone(zone).toInstant().toEpochMilli();
            try (PreparedStatement ins = db.prepareStatement("INSERT OR IGNORE INTO event_agenda(day,slot,event_id,start_at,end_at,source) VALUES(?,?,?,?,?,?)")) {
                ins.setString(1, day.toString()); ins.setString(2, slot); ins.setString(3, event.id); ins.setLong(4,startAt); ins.setLong(5,startAt+duration*60_000L); ins.setString(6,source); ins.executeUpdate();
            }
        }
    }

    private LocalTime peakFor(int weekday, String slot) throws SQLException {
        int min = slot.equals("afternoon")?14*60:19*60, max=slot.equals("afternoon")?18*60+30:23*60;
        long since=System.currentTimeMillis()-Math.max(1,Math.min(90,plugin.getConfig().getInt("orbit-events.automatic.peak-analysis.history-days",28)))*86400_000L;
        try (PreparedStatement p=db.prepareStatement("SELECT COUNT(DISTINCT date(sample_at/1000,'unixepoch')) FROM peak_samples WHERE weekday=? AND minute BETWEEN ? AND ? AND sample_at>?")) {
            p.setInt(1,weekday);p.setInt(2,min);p.setInt(3,max);p.setLong(4,since);
            try(ResultSet r=p.executeQuery()){if(!r.next()||r.getInt(1)<plugin.getConfig().getInt("orbit-events.automatic.peak-analysis.minimum-history-days",14))return null;}
        }
        try(PreparedStatement p=db.prepareStatement("SELECT minute,AVG(online) n FROM peak_samples WHERE weekday=? AND minute BETWEEN ? AND ? AND sample_at>? GROUP BY minute ORDER BY n DESC,minute ASC LIMIT 1")){
            p.setInt(1,weekday);p.setInt(2,min);p.setInt(3,max);p.setLong(4,since);
            try(ResultSet r=p.executeQuery()){if(r.next())return LocalTime.of(r.getInt(1)/60,r.getInt(1)%60);}
        }return null;
    }

    private EventDef chooseEvent(LocalDate day,String slot) throws SQLException {
        List<EventDef> candidates=new ArrayList<>(EVENTS);
        if(plugin.getConfig().getBoolean("orbit-events.automatic.avoid-recent-repetitions",true)){
            Set<String> recent=new HashSet<>();
            try(PreparedStatement p=db.prepareStatement("SELECT event_id FROM event_history WHERE start_at>? ORDER BY start_at DESC LIMIT 4")){
                p.setLong(1,day.minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli());try(ResultSet r=p.executeQuery()){while(r.next())recent.add(r.getString(1));}
            }
            candidates.removeIf(e->recent.contains(e.id));
        }
        if(candidates.isEmpty())candidates.addAll(EVENTS);
        candidates.removeIf(e->!plugin.getConfig().getBoolean("orbit-events.events."+e.id+".enabled",true));
        if(candidates.isEmpty())candidates.addAll(EVENTS);
        long seed=day.toEpochDay()*31L+(slot.equals("afternoon")?13:29);
        Random random=new Random(seed);
        int total=candidates.stream().mapToInt(e->Math.max(1,Math.min(100,plugin.getConfig().getInt("orbit-events.rotation.weights."+e.id,1)))).sum();
        int pick=random.nextInt(total);
        for(EventDef event:candidates){pick-=Math.max(1,Math.min(100,plugin.getConfig().getInt("orbit-events.rotation.weights."+event.id,1)));if(pick<0)return event;}
        return candidates.get(candidates.size()-1);
    }

    private void startIfNeeded(String id,long start,long end,String source) throws SQLException {
        EventDef event=definition(id);if(event==null)return;
        try(PreparedStatement p=db.prepareStatement("SELECT 1 FROM event_history WHERE event_id=? AND start_at=?")){p.setString(1,id);p.setLong(2,start);try(ResultSet r=p.executeQuery()){if(r.next())return;}}
        try(PreparedStatement p=db.prepareStatement("SELECT event_id FROM event_history WHERE status='ATIVO' AND end_at>? LIMIT 1")){p.setLong(1,System.currentTimeMillis());try(ResultSet r=p.executeQuery()){if(r.next()){try(PreparedStatement failed=db.prepareStatement("INSERT OR IGNORE INTO event_history(event_id,start_at,end_at,source,status) VALUES(?,?,?,?,'CONFLITO')")){failed.setString(1,id);failed.setLong(2,start);failed.setLong(3,end);failed.setString(4,source);failed.executeUpdate();}plugin.getLogger().warning("Evento "+id+" não iniciado: já existe evento ativo "+r.getString(1)+" (conflito de agenda).");return;}}}
        try(PreparedStatement p=db.prepareStatement("INSERT INTO event_history(event_id,start_at,end_at,source,status) VALUES(?,?,?,?,'ATIVO')")){p.setString(1,id);p.setLong(2,start);p.setLong(3,end);p.setString(4,source);p.executeUpdate();}
        plugin.announce(plugin.mm("<gradient:#8b35ff:#cf79ff><bold>✦ " + event.name.toUpperCase(Locale.ROOT) + " ✦</bold></gradient>"),plugin.mm("<gray>"+event.description+" <dark_gray>("+Math.max(1,(int)((end-System.currentTimeMillis())/60_000L))+" min)"));
    }

    private List<ActiveEffect> activeEffects(String effect,Player player) throws SQLException {
        List<ActiveEffect> out=new ArrayList<>(); long now=System.currentTimeMillis();
        try(PreparedStatement p=db.prepareStatement("SELECT event_id,end_at FROM event_history WHERE status='ATIVO' AND start_at<=? AND end_at>?")){p.setLong(1,now);p.setLong(2,now);try(ResultSet r=p.executeQuery()){while(r.next()){EventDef d=definition(r.getString(1));if(d!=null&&d.effect.equals(effect))out.add(new ActiveEffect(eventPercent(d),r.getLong(2),d.id));}}}
        UUID account=plugin.accountId(player),clan=account==null?null:playerClan.get(account);
        try(PreparedStatement p=db.prepareStatement("SELECT scope,owner_id,pct,remaining_ms FROM boosts WHERE active=1 AND effect=?")){p.setString(1,effect);try(ResultSet r=p.executeQuery()){while(r.next()){String scope=r.getString(1),owner=r.getString(2);boolean applies=switch(scope){case "GLOBAL"->true;case "PLAYER"->account!=null&&owner.equals(account.toString());case "CLAN"->clan!=null&&owner.equals(clan.toString());default->false;};if(applies)out.add(new ActiveEffect(r.getInt(3),now+r.getLong(4),"boost"));}}}
        return out;
    }
    private void refreshClanCache(){
        eligibleAccounts.clear();playerClan.clear();for(Player p:Bukkit.getOnlinePlayers())cachePlayer(p);
    }
    private void cachePlayer(Player p){UUID account=plugin.accountId(p);if(account==null)return;if(!eligible(p)){eligibleAccounts.remove(account);playerClan.remove(account);return;}eligibleAccounts.add(account);plugin.economyService().clanOf(account).thenAccept(clan->{if(clan==null)playerClan.remove(account);else playerClan.put(account,clan.clanId());});}
    @EventHandler public void onJoin(PlayerJoinEvent e){cachePlayer(e.getPlayer());}
    @EventHandler public void onWorldChange(PlayerChangedWorldEvent e){cachePlayer(e.getPlayer());}
    @EventHandler public void onQuit(PlayerQuitEvent e){UUID account=plugin.accountId(e.getPlayer());tokenActivationPending.remove(e.getPlayer().getUniqueId());if(account!=null){eligibleAccounts.remove(account);playerClan.remove(account);}}
    public long questLumensReward(UUID playerId,long baseCents){
        if(baseCents<=0)return baseCents;Player p=Bukkit.getPlayer(playerId);if(!eligible(p))return baseCents;
        try{int percent=0;for(String effect:List.of("LUMENS","QUEST_LUMENS"))percent=Math.max(percent,activeEffects(effect,p).stream().mapToInt(a->a.percent).max().orElse(0));if(percent<=0)return baseCents;return Math.addExact(baseCents,Math.max(1,Math.round(baseCents*percent/100.0)));}
        catch(Exception ex){plugin.getLogger().warning("Falha no bônus aprovado de Lumens: "+ex.getMessage());return baseCents;}
    }

    public int marketTaxBasisPoints(Player player,int baseBasisPoints){
        int base=Math.max(0,Math.min(10_000,baseBasisPoints));if(!eligible(player)||base==0)return base;
        try{int discount=activeEffects("MARKET_FEE",player).stream().mapToInt(a->a.percent).max().orElse(0);return Math.max(0,base-(int)Math.floor(base*discount/100.0));}
        catch(SQLException ex){plugin.getLogger().warning("Falha ao aplicar desconto de taxa do mercado: "+ex.getMessage());return base;}
    }

    @EventHandler public void onXp(PlayerExpChangeEvent e){if(!eligible(e.getPlayer())||e.getAmount()<=0)return;try{int percent=0;for(String key:List.of("XP","MOB_XP","FURNACE_XP"))percent=Math.max(percent,activeEffects(key,e.getPlayer()).stream().mapToInt(a->a.percent).max().orElse(0));if(percent>0)e.setAmount(e.getAmount()+Math.max(1,(int)Math.floor(e.getAmount()*percent/100.0)));}catch(SQLException ex){plugin.getLogger().warning("Falha ao aplicar bônus de XP: "+ex.getMessage());}}
    @EventHandler public void onDeath(EntityDeathEvent e){Player p=e.getEntity().getKiller();if(p!=null&&eligible(p))progress(p,"mobs",1);}
    @EventHandler public void onFish(PlayerFishEvent e){if(e.getState()!=PlayerFishEvent.State.CAUGHT_FISH||!eligible(e.getPlayer())||!(e.getCaught() instanceof org.bukkit.entity.Item caught))return;Material type=caught.getItemStack().getType();if(!Set.of(Material.COD,Material.SALMON,Material.TROPICAL_FISH,Material.PUFFERFISH).contains(type))return;progress(e.getPlayer(),"fish",1);try{int pct=activeEffects("FISHING",e.getPlayer()).stream().mapToInt(a->a.percent).max().orElse(0);if(pct>0&&Math.random()*100<pct)Bukkit.getScheduler().runTask(plugin,()->{if(caught.isValid())caught.getWorld().dropItemNaturally(caught.getLocation(),caught.getItemStack().clone());});}catch(SQLException ex){plugin.getLogger().warning("Falha no bônus de pesca: "+ex.getMessage());}}
    @EventHandler(priority=org.bukkit.event.EventPriority.MONITOR,ignoreCancelled=true) public void onBreak(BlockBreakEvent e){Player p=e.getPlayer();if(!eligible(p))return;Block block=e.getBlock();Material m=block.getType();boolean crop=isCrop(m);if(crop&&!cropMature(block))return;if(crop)progress(p,"crops",1);if(m.name().endsWith("ORE")||m==Material.ANCIENT_DEBRIS)progress(p,"ores",1);if(plugin.getConfig().getBoolean("orbit-events.bonus-drops.enabled",true)){try{String effect=crop?"CROPS":"ORE_DROPS";int pct=activeEffects(effect,p).stream().mapToInt(a->a.percent).max().orElse(0);if(pct>0&&Math.random()*100<pct){org.bukkit.inventory.ItemStack drop=block.getDrops(p.getInventory().getItemInMainHand()).stream().findFirst().orElse(null);if(drop!=null&&drop.getType()!=Material.AIR)block.getWorld().dropItemNaturally(block.getLocation().add(.5,.5,.5),drop.clone());}}catch(SQLException ex){plugin.getLogger().warning("Falha no bônus de drops: "+ex.getMessage());}}}
    @EventHandler public void onExplore(PlayerMoveEvent e){Player p=e.getPlayer();if(e instanceof PlayerTeleportEvent||!eligible(p)||e.getTo()==null||e.getFrom().getWorld()!=e.getTo().getWorld())return;org.bukkit.Location prior=explorationCheckpoints.get(p.getUniqueId());if(prior==null||prior.getWorld()!=e.getTo().getWorld()){explorationCheckpoints.put(p.getUniqueId(),e.getTo().clone());return;}if(prior.distanceSquared(e.getTo())>=10000){explorationCheckpoints.put(p.getUniqueId(),e.getTo().clone());progress(p,"explore",1);}}
    private boolean cropMature(Block block){if(block.getBlockData() instanceof Ageable a)return a.getAge()>=a.getMaximumAge();return true;}
    private boolean isCrop(Material m){return Set.of(Material.WHEAT,Material.CARROTS,Material.POTATOES,Material.BEETROOTS,Material.NETHER_WART,Material.COCOA,Material.SWEET_BERRY_BUSH,Material.MELON,Material.PUMPKIN).contains(m);}
    private void progress(Player player,String category,int amount){if(!plugin.getConfig().getBoolean("orbit-events.community.enabled",true))return;LocalDate today=LocalDate.now(zone);String id=switch(category){case "mobs"->"chamado_estrelas";case "crops"->"colheita_constelacoes";case "ores"->"riquezas_cosmos";case "fish"->"mares_galaxia";case "explore"->"jornada_estelar";default->null;};if(id==null)return;UUID account=plugin.accountId(player);if(account==null)return;try{long now=System.currentTimeMillis();try(PreparedStatement q=db.prepareStatement("SELECT 1 FROM event_history WHERE event_id=? AND status='ATIVO' AND start_at<=? AND end_at>?")){q.setString(1,id);q.setLong(2,now);q.setLong(3,now);try(ResultSet r=q.executeQuery()){if(!r.next())return;}}
        try(PreparedStatement p=db.prepareStatement("INSERT INTO community_progress(day,event_id,progress) VALUES(?,?,?) ON CONFLICT(day,event_id) DO UPDATE SET progress=progress+excluded.progress")){p.setString(1,today.toString());p.setString(2,id);p.setInt(3,amount);p.executeUpdate();}
        try(PreparedStatement p=db.prepareStatement("INSERT INTO community_participants(day,event_id,account_id,name,progress) VALUES(?,?,?,?,?) ON CONFLICT(day,event_id,account_id) DO UPDATE SET name=excluded.name,progress=progress+excluded.progress")){p.setString(1,today.toString());p.setString(2,id);p.setString(3,account.toString());p.setString(4,player.getName());p.setInt(5,amount);p.executeUpdate();}
        completeCommunityGoal(today,id);
    }catch(SQLException ex){plugin.getLogger().warning("Falha no progresso comunitário: "+ex.getMessage());}}
    private void completeCommunityGoal(LocalDate day,String id)throws SQLException{
        long target=plugin.getConfig().getLong("orbit-events.community.goals."+id+".target",defaultGoal(id));
        long reward=Math.max(0,Math.min(1000,plugin.getConfig().getLong("orbit-events.community.goals."+id+".reward-lumens-cents",100)));
        boolean oldAuto=db.getAutoCommit();db.setAutoCommit(false);
        try{
            try(PreparedStatement p=db.prepareStatement("SELECT progress,claimed FROM community_progress WHERE day=? AND event_id=?")){p.setString(1,day.toString());p.setString(2,id);try(ResultSet r=p.executeQuery()){if(!r.next()||r.getLong(1)<target||r.getInt(2)!=0){db.rollback();return;}}}
            try(PreparedStatement p=db.prepareStatement("UPDATE community_progress SET claimed=1 WHERE day=? AND event_id=? AND claimed=0")){p.setString(1,day.toString());p.setString(2,id);if(p.executeUpdate()==0){db.rollback();return;}}
            if(reward>0)try(PreparedStatement p=db.prepareStatement("INSERT OR IGNORE INTO community_reward_queue(claim_id,day,event_id,account_id,name,cents,status,created_at) SELECT 'event:community:'||day||':'||event_id||':'||account_id,day,event_id,account_id,name,?,'PENDING',? FROM community_participants WHERE day=? AND event_id=? AND progress>=?")){p.setLong(1,reward);p.setLong(2,System.currentTimeMillis());p.setString(3,day.toString());p.setString(4,id);p.setLong(5,plugin.getConfig().getLong("orbit-events.community.minimum-participation",5));p.executeUpdate();}
            db.commit();
        }catch(SQLException ex){db.rollback();throw ex;}finally{db.setAutoCommit(oldAuto);}
        EventDef def=definition(id);plugin.announce(plugin.mm("<gradient:#8b35ff:#cf79ff><bold>META COMUNITÁRIA CONCLUÍDA</bold></gradient>"),plugin.mm("<white>"+def.name+"!"));
    }

    private void deliverCommunityRewards(){
        try(PreparedStatement q=db.prepareStatement("SELECT claim_id,account_id,name,cents FROM community_reward_queue WHERE status='PENDING' ORDER BY created_at LIMIT 20");ResultSet r=q.executeQuery()){
            while(r.next()){
                String claim=r.getString(1);if(!rewardDeliveriesInFlight.add(claim))continue;
                UUID account=UUID.fromString(r.getString(2));String name=r.getString(3);long cents=r.getLong(4);
                plugin.economyService().grantQuestRewardOnce(account,name,claim,cents).whenComplete((result,error)->Bukkit.getScheduler().runTask(plugin,()->{
                    rewardDeliveriesInFlight.remove(claim);
                    if(error!=null){plugin.getLogger().warning("Recompensa comunitária pendente "+claim+": "+error.getMessage());return;}
                    try(PreparedStatement done=db.prepareStatement("UPDATE community_reward_queue SET status='ENTREGUE' WHERE claim_id=? AND status='PENDING'")){done.setString(1,claim);done.executeUpdate();}
                    catch(SQLException ex){plugin.getLogger().warning("Não foi possível confirmar recompensa "+claim+": "+ex.getMessage());}
                }));
            }
        }catch(SQLException ex){plugin.getLogger().warning("Falha ao carregar recompensas comunitárias: "+ex.getMessage());}
    }
    private long defaultGoal(String id){return switch(id){case "chamado_estrelas"->1000;case "colheita_constelacoes"->500;case "riquezas_cosmos"->250;case "mares_galaxia"->100;default->25;};}

    private void updateTimedBoosts(long now)throws SQLException{
        try(PreparedStatement p=db.prepareStatement("UPDATE boosts SET remaining_ms=MAX(0,remaining_ms-MAX(0,?-updated_at)),updated_at=? WHERE active=1 AND scope IN ('GLOBAL','CLAN')")){p.setLong(1,now);p.setLong(2,now);p.executeUpdate();}
        try(PreparedStatement p=db.prepareStatement("UPDATE boosts SET remaining_ms=MAX(0,remaining_ms-MAX(0,?-updated_at)),updated_at=? WHERE active=1 AND scope='PLAYER' AND owner_id=?")){
            for(UUID account:eligibleAccounts){p.setLong(1,now);p.setLong(2,now);p.setString(3,account.toString());p.addBatch();}p.executeBatch();
        }
        try(PreparedStatement p=db.prepareStatement("UPDATE boosts SET active=0,remaining_ms=0 WHERE active=1 AND remaining_ms<=0")){p.executeUpdate();}
    }

    private void recoverBoostTimers(long now)throws SQLException{
        try(PreparedStatement p=db.prepareStatement("UPDATE boosts SET remaining_ms=MAX(0,remaining_ms-MAX(0,?-updated_at)),updated_at=?,active=CASE WHEN remaining_ms-MAX(0,?-updated_at)<=0 THEN 0 ELSE active END WHERE active=1 AND scope IN ('GLOBAL','CLAN')")){
            p.setLong(1,now);p.setLong(2,now);p.setLong(3,now);p.executeUpdate();
        }
        try(PreparedStatement p=db.prepareStatement("UPDATE boosts SET updated_at=? WHERE active=1 AND scope='PLAYER'")){p.setLong(1,now);p.executeUpdate();}
    }

    private void addManual(String id,int minutes,String source)throws SQLException{if(!plugin.getConfig().getBoolean("orbit-events.manual-events.allow-immediate-start",true))throw new IllegalStateException("Início manual está desativado.");EventDef d=definition(id);if(d==null)throw new IllegalArgumentException("Evento desconhecido.");minutes=clampDuration(minutes);long now=System.currentTimeMillis();try(PreparedStatement p=db.prepareStatement("SELECT 1 FROM event_history WHERE status='ATIVO' AND end_at>?")){p.setLong(1,now);try(ResultSet r=p.executeQuery()){if(r.next())throw new IllegalStateException("Já existe evento ativo.");}}startIfNeeded(id,now,now+minutes*60_000L,source);}
    private void showEvents(Player p,String[] args){String sub=args.length==0?"":args[0].toLowerCase(Locale.ROOT);if(Set.of("admin","iniciar","start","encerrar","stop","agendar","schedule","pausar","pause","retomar","resume","listar","list","picos","peaks","configuracoes","settings","automatico","automatic").contains(sub)){String[] adminArgs=sub.equals("admin")?Arrays.copyOfRange(args,1,args.length):args;admin(p,adminArgs);return;}try{if(sub.equals("historico")||sub.equals("history")){try(PreparedStatement q=db.prepareStatement("SELECT event_id,start_at,end_at,status FROM event_history ORDER BY start_at DESC LIMIT 8");ResultSet r=q.executeQuery()){plugin.tell(p,"<light_purple><bold>Histórico recente");while(r.next()){EventDef d=definition(r.getString(1));plugin.tell(p,"<gray>• <white>"+(d==null?r.getString(1):d.name)+" <dark_gray>— <gray>"+Instant.ofEpochMilli(r.getLong(2)).atZone(zone).format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))+" <dark_gray>("+r.getString(4)+")");}}return;}if(Set.of("atual","current","info").contains(sub)){try(PreparedStatement q=db.prepareStatement("SELECT event_id,end_at FROM event_history WHERE status='ATIVO' AND end_at>? ORDER BY start_at DESC LIMIT 1")){q.setLong(1,System.currentTimeMillis());try(ResultSet r=q.executeQuery()){if(r.next()){EventDef d=definition(r.getString(1));plugin.tell(p,"<light_purple><bold>Evento atual: "+(d==null?r.getString(1):d.name));plugin.tell(p,"<gray>Tempo restante: <white>"+Math.max(0,(r.getLong(2)-System.currentTimeMillis())/60_000)+" min");}else plugin.tell(p,"<gray>Nenhum evento ativo neste momento.");}}return;}try(PreparedStatement q=db.prepareStatement("SELECT day,slot,event_id,start_at,end_at,source FROM event_agenda WHERE start_at>? ORDER BY start_at LIMIT 6")){q.setLong(1,System.currentTimeMillis()-120_000);try(ResultSet r=q.executeQuery()){plugin.tell(p,"<light_purple><bold>Agenda Orbit SMP");boolean any=false;while(r.next()){any=true;EventDef d=definition(r.getString(3));plugin.tell(p,"<gray>"+r.getString(1)+" <dark_gray>• <white>"+r.getString(2)+" <dark_gray>— <light_purple>"+(d==null?r.getString(3):d.name)+" <gray>às "+Instant.ofEpochMilli(r.getLong(4)).atZone(zone).format(TIME)+" <dark_gray>["+r.getString(6)+"]");}if(!any)plugin.tell(p,"<gray>Sem eventos agendados.");}}}catch(SQLException ex){plugin.tell(p,"<red>Agenda indisponível no momento.");}}
    private void showBoosts(Player p){showBoosts(p,"active");}
    private void showBoosts(Player p,String view){
        UUID account=plugin.accountId(p),clan=account==null?null:playerClan.get(account);long now=System.currentTimeMillis();boolean any=false;
        plugin.tell(p,"<light_purple><bold>Boosts do SMP");
        try{
            if(view.equals("active")||view.equals("current")){
                try(PreparedStatement q=db.prepareStatement("SELECT event_id,end_at FROM event_history WHERE status='ATIVO' AND end_at>? ORDER BY start_at")){q.setLong(1,now);try(ResultSet r=q.executeQuery()){while(r.next()){EventDef d=definition(r.getString(1));if(d!=null){any=true;plugin.tell(p,"<gray>Evento: <white>"+d.name+" <dark_gray>• <gray>restam "+Math.max(0,(r.getLong(2)-now)/60_000)+" min");}}}}
                try(PreparedStatement q=db.prepareStatement("SELECT id,scope,effect,pct,remaining_ms FROM boosts WHERE active=1 AND remaining_ms>0 AND (scope='GLOBAL' OR (scope='PLAYER' AND owner_id=?) OR (scope='CLAN' AND owner_id=?)) ORDER BY scope,effect")){q.setString(1,account==null?"":account.toString());q.setString(2,clan==null?"":clan.toString());try(ResultSet r=q.executeQuery()){while(r.next()){any=true;plugin.tell(p,"<gray>"+boostScopeLabel(r.getString(2))+" <white>"+r.getString(3)+" <green>+"+r.getInt(4)+"% <dark_gray>• <gray>"+Math.max(0,r.getLong(5)/60_000)+" min");}}}
            } else {
                String scope=view.equals("mine")?"PLAYER":"CLAN",owner=view.equals("mine")?(account==null?null:account.toString()):(clan==null?null:clan.toString());
                if(owner!=null)try(PreparedStatement q=db.prepareStatement("SELECT id,effect,pct,remaining_ms FROM boosts WHERE active=1 AND remaining_ms>0 AND scope=? AND owner_id=? ORDER BY effect")){q.setString(1,scope);q.setString(2,owner);try(ResultSet r=q.executeQuery()){while(r.next()){any=true;plugin.tell(p,"<white>"+r.getString(2)+" <green>+"+r.getInt(3)+"% <dark_gray>• <gray>"+Math.max(0,r.getLong(4)/60_000)+" min");}}}
            }
            if(!any)plugin.tell(p,view.equals("mine")?"<gray>Você não tem boosts individuais ativos.":view.equals("clan")?(clan==null?"<gray>Você não está em um clã.":"<gray>Seu clã não tem boosts ativos."):"<gray>Nenhum boost ativo para você.");
        }catch(SQLException ex){plugin.tell(p,"<red>Não foi possível consultar boosts.");}
    }
    private String boostScopeLabel(String scope){return switch(scope){case "GLOBAL"->"Global";case "CLAN"->"Clã";default->"Individual";};}
    private void listBoosts(CommandSender s)throws SQLException{long now=System.currentTimeMillis();try(PreparedStatement q=db.prepareStatement("SELECT id,scope,owner_id,effect,pct,remaining_ms FROM boosts WHERE active=1 ORDER BY updated_at DESC")){try(ResultSet r=q.executeQuery()){boolean any=false;while(r.next()){any=true;plugin.tell(s,"<gray>"+r.getString(1)+" <dark_gray>• <white>"+r.getString(2)+" "+r.getString(4)+" +"+r.getInt(5)+"% <gray>"+Math.max(0,r.getLong(6)/60_000)+" min <dark_gray>("+r.getString(3)+")");}if(!any)plugin.tell(s,"<gray>Nenhum boost individual, de clã ou global ativo.");}}}
    private void manageBoosts(CommandSender s,String[] a){if(!adminAllowed(s,"orbitsmp.boosts.admin")){plugin.tell(s,"<red>Sem permissão ou ative o Admin Mode antes.");return;}if(a.length==0){plugin.tell(s,"<yellow>/boosts admin ativar <global|individual|cla> <global|jogador-online> <efeito> <percentual> <minutos> | item <jogador> <individual|cla> <efeito> <percentual> <minutos> | listar | parar <id> confirmar");return;}String op=a[0].toLowerCase(Locale.ROOT);try{switch(op){case "listar","list"->listBoosts(s);case "parar","stop"->{if(a.length<3||!a[2].equalsIgnoreCase("confirmar"))throw new IllegalArgumentException("Confirme com /boosts admin parar <id> confirmar.");try(PreparedStatement q=db.prepareStatement("UPDATE boosts SET active=0,remaining_ms=0 WHERE id=? AND active=1")){q.setString(1,a[1]);if(q.executeUpdate()==0)plugin.tell(s,"<yellow>Boost ativo não encontrado.");else{audit(s.getName(),"BOOST_STOP",a[1]);plugin.tell(s,"<green>Boost encerrado.");}}}case "ativar","start","criar"->createBoost(s,a);case "item","token"->createBoostToken(s,a);default->throw new IllegalArgumentException("Use ativar, item, listar ou parar.");}}catch(Exception ex){plugin.tell(s,"<red>Não foi possível executar: "+ex.getMessage());}}
    private void createBoost(CommandSender sender,String[] a)throws Exception{if(a.length<6)throw new IllegalArgumentException("Uso: /boosts admin ativar <global|individual|cla> <global|jogador-online> <efeito> <percentual> <minutos>");String raw=a[1].toLowerCase(Locale.ROOT),effect=normalizeEffect(a[3]);String scope=switch(raw){case "individual","pessoal","player"->"PLAYER";case "cla","clã","clan"->"CLAN";case "global"->"GLOBAL";default->throw new IllegalArgumentException("Escopo inválido.");};int pct=Integer.parseInt(a[4]),minutes=Integer.parseInt(a[5]),maxPct=Math.max(1,Math.min(100,plugin.getConfig().getInt("orbit-events.effects.max-percent",50)));if(pct<1||pct>maxPct)throw new IllegalArgumentException("Percentual deve ficar entre 1 e "+maxPct+".");if(minutes<1||minutes>240)throw new IllegalArgumentException("Duração deve ficar entre 1 e 240 minutos.");String owner="global";if(!scope.equals("GLOBAL")){Player target=Bukkit.getPlayerExact(a[2]);if(target==null||!eligible(target))throw new IllegalArgumentException("Informe jogador online em um mundo SMP.");UUID account=plugin.accountId(target);if(account==null)throw new IllegalArgumentException("Não foi possível validar a conta do jogador.");if(scope.equals("PLAYER"))owner=account.toString();else{UUID clan=playerClan.get(account);if(clan==null)throw new IllegalArgumentException("O jogador precisa estar em clã; tente novamente após atualizar o cache.");owner=clan.toString();}}
        try(PreparedStatement q=db.prepareStatement("SELECT 1 FROM boosts WHERE active=1 AND scope=? AND owner_id=? AND effect=?")){q.setString(1,scope);q.setString(2,owner);q.setString(3,effect);try(ResultSet r=q.executeQuery()){if(r.next())throw new IllegalStateException("Já há boost desse efeito nesse escopo.");}}
        String id=UUID.randomUUID().toString().substring(0,8);long remaining=minutes*60_000L,now=System.currentTimeMillis();try(PreparedStatement q=db.prepareStatement("INSERT INTO boosts(id,scope,owner_id,effect,pct,remaining_ms,updated_at,active) VALUES(?,?,?,?,?,?,?,1)")){q.setString(1,id);q.setString(2,scope);q.setString(3,owner);q.setString(4,effect);q.setInt(5,pct);q.setLong(6,remaining);q.setLong(7,now);q.executeUpdate();}
        audit(sender.getName(),"BOOST_CREATE",scope+":"+owner+":"+effect+":"+pct+":"+minutes);
        plugin.tell(sender,"<green>Boost criado: <white>"+id+" <gray>"+scope+" "+effect+" +"+pct+"% por "+minutes+" min.");if(scope.equals("GLOBAL"))plugin.announce(plugin.mm("<gradient:#8b35ff:#cf79ff><bold>BOOST GLOBAL ATIVADO</bold></gradient>"),plugin.mm("<white>"+effect+" +"+pct+"% <gray>por "+minutes+" min."));
    }
    private void createBoostToken(CommandSender sender,String[] a)throws Exception{
        if(a.length<6)throw new IllegalArgumentException("Uso: /boosts admin item <jogador> <individual|cla> <efeito> <percentual> <minutos>");
        Player target=Bukkit.getPlayerExact(a[1]);if(target==null||!eligible(target))throw new IllegalArgumentException("Jogador precisa estar online em um mundo SMP.");
        String scope=switch(a[2].toLowerCase(Locale.ROOT)){case "individual","player","pessoal"->"PLAYER";case "cla","clã","clan"->"CLAN";default->throw new IllegalArgumentException("Token deve ser individual ou de clã.");};
        String effect=normalizeEffect(a[3]);int pct=Integer.parseInt(a[4]),minutes=Integer.parseInt(a[5]);int maxPct=Math.max(1,Math.min(100,plugin.getConfig().getInt("orbit-events.effects.max-percent",50)));
        if(pct<1||pct>maxPct||minutes<1||minutes>240)throw new IllegalArgumentException("Percentual/duração fora dos limites configurados.");
        ItemStack item=new ItemStack(Material.NETHER_STAR);ItemMeta meta=item.getItemMeta();meta.displayName(plugin.mm("<light_purple><bold>Essência de Boost</bold></light_purple>"));meta.lore(List.of(plugin.mm("<gray>Escopo: <white>"+boostScopeLabel(scope)),plugin.mm("<gray>Efeito: <white>"+effect+" +"+pct+"%"),plugin.mm("<gray>Duração: <white>"+minutes+" minutos"),plugin.mm("<yellow>Clique com o botão direito no SMP para ativar.")));
        meta.getPersistentDataContainer().set(boostTokenKey,PersistentDataType.BYTE,(byte)1);meta.getPersistentDataContainer().set(boostScopeKey,PersistentDataType.STRING,scope);meta.getPersistentDataContainer().set(boostEffectKey,PersistentDataType.STRING,effect);meta.getPersistentDataContainer().set(boostPercentKey,PersistentDataType.INTEGER,pct);meta.getPersistentDataContainer().set(boostMinutesKey,PersistentDataType.INTEGER,minutes);item.setItemMeta(meta);
        Map<Integer,ItemStack> overflow=target.getInventory().addItem(item);if(!overflow.isEmpty()){plugin.tell(sender,"<red>Inventário de "+target.getName()+" está cheio; token não foi entregue.");return;}plugin.tell(sender,"<green>Token entregue a <white>"+target.getName()+"<green>.");plugin.tell(target,"<light_purple>Você recebeu uma Essência de Boost. Clique com botão direito no SMP para ativar.");audit(sender.getName(),"BOOST_TOKEN",target.getName()+":"+scope+":"+effect+":"+pct+":"+minutes);
    }

    @EventHandler(ignoreCancelled=true)
    public void onBoostTokenUse(PlayerInteractEvent event){
        if(event.getHand()!=EquipmentSlot.HAND||!(event.getAction()==Action.RIGHT_CLICK_AIR||event.getAction()==Action.RIGHT_CLICK_BLOCK))return;
        Player player=event.getPlayer();ItemStack token=event.getItem();if(token==null||!token.hasItemMeta())return;var data=token.getItemMeta().getPersistentDataContainer();if(!data.has(boostTokenKey,PersistentDataType.BYTE))return;
        event.setCancelled(true);if(!eligible(player)){plugin.tell(player,"<red>Ative essa essência em um mundo do SMP.");return;}if(!tokenActivationPending.add(player.getUniqueId()))return;UUID pendingId=player.getUniqueId();Bukkit.getScheduler().runTaskLater(plugin,()->tokenActivationPending.remove(pendingId),200L);
        String scope=data.get(boostScopeKey,PersistentDataType.STRING),effect=data.get(boostEffectKey,PersistentDataType.STRING);Integer pct=data.get(boostPercentKey,PersistentDataType.INTEGER),minutes=data.get(boostMinutesKey,PersistentDataType.INTEGER);
        if((!scope.equals("PLAYER")&&!scope.equals("CLAN"))||effect==null||pct==null||minutes==null||pct<1||pct>100||minutes<1||minutes>240){tokenActivationPending.remove(player.getUniqueId());plugin.tell(player,"<red>Essência inválida.");return;}
        UUID account=plugin.accountId(player);if(account==null){tokenActivationPending.remove(player.getUniqueId());plugin.tell(player,"<red>Não foi possível validar sua conta.");return;}
        if(scope.equals("PLAYER")){try{activateBoost(player,scope,account.toString(),effect,pct,minutes,token);}catch(Exception ex){plugin.tell(player,"<red>Não foi possível ativar: "+ex.getMessage());}finally{tokenActivationPending.remove(player.getUniqueId());}}
        else plugin.economyService().clanOf(account).whenComplete((clan,error)->Bukkit.getScheduler().runTask(plugin,()->{
            try{if(!player.isOnline())return;if(!eligible(player)){plugin.tell(player,"<red>Ative essa essência em um mundo do SMP.");return;}if(!isSameToken(player,token)){plugin.tell(player,"<yellow>Mantenha a essência na mão até validar o clã.");return;}if(error!=null||clan==null){plugin.tell(player,"<red>Você precisa estar em um clã para ativar essa essência.");return;}
            if(!Set.of("LEADER","COLEADER").contains(clan.role().toUpperCase(Locale.ROOT))){plugin.tell(player,"<red>Somente líder ou vice-líder pode ativar boost de clã.");return;}
            activateBoost(player,scope,clan.clanId().toString(),effect,pct,minutes,token);}catch(Exception ex){plugin.tell(player,"<red>Não foi possível ativar: "+ex.getMessage());}finally{tokenActivationPending.remove(player.getUniqueId());}
        }));
    }
    private boolean isSameToken(Player player,ItemStack expected){ItemStack held=player.getInventory().getItemInMainHand();if(held==null||held.getType()!=Material.NETHER_STAR||!held.hasItemMeta()||expected==null||!expected.hasItemMeta())return false;var heldData=held.getItemMeta().getPersistentDataContainer();var expectedData=expected.getItemMeta().getPersistentDataContainer();return heldData.has(boostTokenKey,PersistentDataType.BYTE)&&Objects.equals(heldData.get(boostScopeKey,PersistentDataType.STRING),expectedData.get(boostScopeKey,PersistentDataType.STRING))&&Objects.equals(heldData.get(boostEffectKey,PersistentDataType.STRING),expectedData.get(boostEffectKey,PersistentDataType.STRING))&&Objects.equals(heldData.get(boostPercentKey,PersistentDataType.INTEGER),expectedData.get(boostPercentKey,PersistentDataType.INTEGER))&&Objects.equals(heldData.get(boostMinutesKey,PersistentDataType.INTEGER),expectedData.get(boostMinutesKey,PersistentDataType.INTEGER));}
    @EventHandler(ignoreCancelled=true) public void lockPendingTokenClick(InventoryClickEvent event){if(event.getWhoClicked() instanceof Player p&&tokenActivationPending.contains(p.getUniqueId()))event.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void lockPendingTokenDrag(InventoryDragEvent event){if(event.getWhoClicked() instanceof Player p&&tokenActivationPending.contains(p.getUniqueId()))event.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void lockPendingTokenDrop(PlayerDropItemEvent event){if(tokenActivationPending.contains(event.getPlayer().getUniqueId()))event.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void lockPendingTokenSwap(PlayerSwapHandItemsEvent event){if(tokenActivationPending.contains(event.getPlayer().getUniqueId()))event.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void lockPendingTokenSlot(PlayerItemHeldEvent event){if(tokenActivationPending.contains(event.getPlayer().getUniqueId()))event.setCancelled(true);}
    private void activateBoost(Player player,String scope,String owner,String effect,int pct,int minutes,ItemStack token)throws SQLException{
        try(PreparedStatement q=db.prepareStatement("SELECT 1 FROM boosts WHERE active=1 AND scope=? AND owner_id=? AND effect=?")){q.setString(1,scope);q.setString(2,owner);q.setString(3,effect);try(ResultSet r=q.executeQuery()){if(r.next())throw new IllegalStateException("Já existe boost ativo desse efeito para esse escopo.");}}
        long now=System.currentTimeMillis();try(PreparedStatement q=db.prepareStatement("INSERT INTO boosts(id,scope,owner_id,effect,pct,remaining_ms,updated_at,active) VALUES(?,?,?,?,?,?,?,1)")){q.setString(1,UUID.randomUUID().toString().substring(0,8));q.setString(2,scope);q.setString(3,owner);q.setString(4,effect);q.setInt(5,pct);q.setLong(6,minutes*60_000L);q.setLong(7,now);q.executeUpdate();}
        if(token.getAmount()>1)token.setAmount(token.getAmount()-1);else player.getInventory().setItemInMainHand(null);player.updateInventory();audit(player.getName(),"BOOST_ACTIVATE",scope+":"+effect);plugin.tell(player,"<green>Boost ativado: <white>"+effect+" +"+pct+"% <gray>por "+minutes+" min.");if(scope.equals("GLOBAL"))plugin.announce(plugin.mm("<gradient:#8b35ff:#cf79ff><bold>BOOST GLOBAL ATIVADO</bold></gradient>"),plugin.mm("<white>"+effect+" +"+pct+"% <gray>por "+minutes+" min."));
    }
    private String normalizeEffect(String raw){return switch(raw.toLowerCase(Locale.ROOT)){case "xp","experiencia","experiência"->"XP";case "lumens","lumen","economia"->"LUMENS";case "minerios","minérios","ore"->"ORE_DROPS";case "plantas","colheitas","crops"->"CROPS";case "pesca","fishing"->"FISHING";case "missao","missão","missoes","missões"->"QUEST_LUMENS";case "mob","criaturas"->"MOB_XP";case "fornalha","furnace"->"FURNACE_XP";case "taxa","mercado","market_fee"->"MARKET_FEE";default->throw new IllegalArgumentException("Efeito inválido. Use xp, lumens, minerios, colheitas, pesca, missao, mob, fornalha ou taxa.");};}
    private void admin(CommandSender s,String[] a){if(!adminAllowed(s,"orbitsmp.events.admin")){plugin.tell(s,"<red>Sem permissão ou ative o Admin Mode antes.");return;}if(a.length==0){plugin.tell(s,"<yellow>/eventos iniciar <id> [minutos] confirmar | agendar <id> <dd/MM/yyyy> <HH:mm> | encerrar <id> confirmar | pausar <id> | retomar <id> | listar | picos | configuracoes | automatico <smart|fixed|manual>");return;}String op=a[0].toLowerCase(Locale.ROOT);try{switch(op){case "listar","list"->{for(EventDef d:EVENTS)plugin.tell(s,"<light_purple>"+d.id+" <gray>— "+d.name+" <dark_gray>("+d.effect+")");}case "iniciar","start"->{if(a.length<3||!a[a.length-1].equalsIgnoreCase("confirmar"))throw new IllegalArgumentException("Confirme com /eventos admin iniciar <id> [minutos] confirmar.");EventDef d=definition(a[1]);if(d==null)throw new IllegalArgumentException("ID de evento desconhecido.");int min=a.length>3?Integer.parseInt(a[2]):eventDuration(d,d.duration);addManual(a[1],min,"MANUAL");audit(s.getName(),"EVENT_START",d.id);plugin.tell(s,"<green>Evento iniciado.");}case "encerrar","stop"->{if(a.length<3||!a[2].equalsIgnoreCase("confirmar"))throw new IllegalArgumentException("Confirme com /eventos admin encerrar <id> confirmar.");try(PreparedStatement p=db.prepareStatement("UPDATE event_history SET status='ENCERRADO',end_at=? WHERE status='ATIVO' AND event_id=?")){p.setLong(1,System.currentTimeMillis());p.setString(2,a[1]);if(p.executeUpdate()==0)plugin.tell(s,"<yellow>Nenhum evento ativo com esse ID.");else{audit(s.getName(),"EVENT_STOP",a[1]);plugin.tell(s,"<green>Evento encerrado.");}}}case "automatico","automatic"->{if(a.length<2||!Set.of("smart","fixed","manual").contains(a[1].toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Use smart, fixed ou manual.");plugin.getConfig().set("orbit-events.automatic.scheduling-mode",a[1].toUpperCase(Locale.ROOT));plugin.saveConfig();audit(s.getName(),"SCHEDULE_MODE",a[1].toUpperCase(Locale.ROOT));plugin.tell(s,"<green>Modo atualizado para novas agendas. Datas já criadas permanecem salvas.");}case "picos","peaks"->showPeaks(s);case "configuracoes","settings"->plugin.tell(s,"<light_purple>Agenda: <white>"+plugin.getConfig().getString("orbit-events.automatic.scheduling-mode","SMART")+" <gray>| tarde "+plugin.getConfig().getString("orbit-events.automatic.fallback.afternoon","16:00")+" | noite "+plugin.getConfig().getString("orbit-events.automatic.fallback.evening","20:30"));case "agendar","schedule"->schedule(s,a);case "pausar","pause","retomar","resume"->{if(a.length<2)throw new IllegalArgumentException("Informe o ID do evento.");pauseOrResume(s,op,a[1]);audit(s.getName(),op.toUpperCase(Locale.ROOT),a[1]);}default->plugin.tell(s,"<yellow>Subcomando inválido. Use /eventos admin.");}}catch(Exception ex){plugin.tell(s,"<red>Não foi possível executar: "+ex.getMessage());}}
    private void showPeaks(CommandSender s)throws SQLException{try(PreparedStatement p=db.prepareStatement("SELECT weekday,minute,AVG(online) n,COUNT(*) samples FROM peak_samples WHERE sample_at>? GROUP BY weekday,minute ORDER BY n DESC LIMIT 8")){p.setLong(1,System.currentTimeMillis()-28L*86400_000L);try(ResultSet r=p.executeQuery()){plugin.tell(s,"<light_purple><bold>Picos observados (amostras reais)");while(r.next())plugin.tell(s,"<gray>Dia "+r.getInt(1)+" às "+LocalTime.of(r.getInt(2)/60,r.getInt(2)%60).format(TIME)+" <dark_gray>— média "+String.format(Locale.ROOT,"%.1f",r.getDouble(3))+" jogadores, "+r.getInt(4)+" amostras");}}}
    private void pauseOrResume(CommandSender s,String action,String eventId)throws SQLException{long now=System.currentTimeMillis();if(action.equals("pausar")||action.equals("pause")){try(PreparedStatement q=db.prepareStatement("UPDATE event_history SET status='PAUSADO',paused_remaining=MAX(0,end_at-?) WHERE status='ATIVO' AND event_id=?")){q.setLong(1,now);q.setString(2,eventId);if(q.executeUpdate()==0)plugin.tell(s,"<yellow>Evento ativo não encontrado.");else plugin.tell(s,"<green>Evento pausado; tempo restante preservado.");}}else{try(PreparedStatement q=db.prepareStatement("UPDATE event_history SET status='ATIVO',start_at=?,end_at=?+paused_remaining,paused_remaining=0 WHERE status='PAUSADO' AND event_id=?")){q.setLong(1,now);q.setLong(2,now);q.setString(3,eventId);if(q.executeUpdate()==0)plugin.tell(s,"<yellow>Evento pausado não encontrado.");else plugin.tell(s,"<green>Evento retomado.");}}}
    private void audit(String actor,String action,String target){try(PreparedStatement p=db.prepareStatement("INSERT INTO admin_audit(actor,action,target,created_at) VALUES(?,?,?,?)")){p.setString(1,actor);p.setString(2,action);p.setString(3,target);p.setLong(4,System.currentTimeMillis());p.executeUpdate();}catch(SQLException ex){plugin.getLogger().warning("Falha ao registrar ação administrativa: "+ex.getMessage());}}
    private void schedule(CommandSender s,String[] a)throws Exception{if(!hostAllowed(s))throw new IllegalStateException("Sem permissão para organizar eventos neste mundo.");if(!plugin.getConfig().getBoolean("orbit-events.manual-events.allow-scheduling",true))throw new IllegalStateException("Agendamento manual está desativado.");boolean confirm=plugin.getConfig().getBoolean("orbit-events.manual-events.require-confirmation",true);if(a.length<4||(confirm&&(a.length<5||!a[4].equalsIgnoreCase("confirmar"))))throw new IllegalArgumentException("Uso: /eventos agendar <id> <dd/MM/yyyy> <HH:mm> confirmar");EventDef d=definition(a[1]);if(d==null)throw new IllegalArgumentException("ID de evento desconhecido.");LocalDate date=LocalDate.parse(a[2],DateTimeFormatter.ofPattern("dd/MM/uuuu"));LocalTime time=LocalTime.parse(a[3],TIME);long begin=LocalDateTime.of(date,time).atZone(zone).toInstant().toEpochMilli(),now=System.currentTimeMillis();int duration=eventDuration(d,d.duration);long end=begin+duration*60_000L;if(begin<=now||begin>now+90L*86400_000L)throw new IllegalArgumentException("A data precisa estar entre agora e os próximos 90 dias.");try(PreparedStatement q=db.prepareStatement("SELECT 1 FROM event_agenda WHERE start_at<? AND end_at>? LIMIT 1")){q.setLong(1,end);q.setLong(2,begin);try(ResultSet r=q.executeQuery()){if(r.next())throw new IllegalStateException("Esse horário conflita com outro evento agendado.");}}try(PreparedStatement q=db.prepareStatement("SELECT 1 FROM event_history WHERE status IN ('ATIVO','PAUSADO') AND start_at<? AND end_at>? LIMIT 1")){q.setLong(1,end);q.setLong(2,begin);try(ResultSet r=q.executeQuery()){if(r.next())throw new IllegalStateException("Esse horário conflita com um evento em andamento.");}}try(PreparedStatement p=db.prepareStatement("INSERT INTO event_agenda(day,slot,event_id,start_at,end_at,source) VALUES(?,?,?,?,?,'MANUAL')")){p.setString(1,date.toString());p.setString(2,"manual-"+UUID.randomUUID());p.setString(3,d.id);p.setLong(4,begin);p.setLong(5,end);p.executeUpdate();}audit(s.getName(),"EVENT_SCHEDULE",d.id+"@"+date+"T"+time);plugin.tell(s,"<green>Evento agendado para "+date+" às "+time+".");}
    private void hostEvent(CommandSender s,String[] a){if(!hostAllowed(s)){plugin.tell(s,"<red>Sem permissão para organizar eventos neste mundo.");return;}if(a.length<2){plugin.tell(s,"<yellow>Use /eventos iniciar <id> [minutos] confirmar ou /eventos agendar <id> <dd/MM/aaaa> <HH:mm> confirmar.");return;}String op=a[0].toLowerCase(Locale.ROOT);try{switch(op){case "iniciar","start"->{if(a.length<3||!a[a.length-1].equalsIgnoreCase("confirmar"))throw new IllegalArgumentException("Confirme com /eventos iniciar <id> [minutos] confirmar.");EventDef d=definition(a[1]);if(d==null)throw new IllegalArgumentException("ID de evento desconhecido.");int minutes=a.length>3?Integer.parseInt(a[2]):eventDuration(d,d.duration);addManual(d.id,minutes,"MANUAL");audit(s.getName(),"EVENT_START",d.id);plugin.tell(s,"<green>Evento iniciado: <white>"+d.name);}case "agendar","schedule"->schedule(s,a);default->plugin.tell(s,"<yellow>Use iniciar ou agendar.");}}catch(Exception ex){plugin.tell(s,"<red>Não foi possível executar: "+ex.getMessage());}}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){boolean eventsAdmin=command.getName().equalsIgnoreCase("eventos")&&args.length>0&&Set.of("admin","iniciar","start","encerrar","stop","agendar","schedule","pausar","pause","retomar","resume","listar","list","picos","peaks","configuracoes","settings","automatico","automatic").contains(args[0].toLowerCase(Locale.ROOT));boolean boostsAdmin=command.getName().equalsIgnoreCase("boosts")&&args.length>0&&args[0].equalsIgnoreCase("admin");if(sender instanceof Player p&&!eligible(p)&&!eventsAdmin&&!boostsAdmin){plugin.tell(p,"<red>Esse recurso só funciona nos mundos do SMP.");return true;}if(command.getName().equalsIgnoreCase("eventos")){if(args.length>0&&Set.of("iniciar","start","agendar","schedule").contains(args[0].toLowerCase(Locale.ROOT))){hostEvent(sender,args);return true;}if(sender instanceof Player p){if(args.length==0&&openMenu(p,"smp_orbit_events_public"))return true;if(args.length>0&&args[0].equalsIgnoreCase("admin")){if(!adminAllowed(p,"orbitsmp.events.admin")){plugin.tell(p,"<red>Sem permissão ou ative o Admin Mode no SMP antes.");return true;}if(openMenu(p,"smp_orbit_events_admin"))return true;}showEvents(p,args);}else admin(sender,args);return true;}if(boostsAdmin){manageBoosts(sender,Arrays.copyOfRange(args,1,args.length));return true;}if(sender instanceof Player p){String view=args.length==0?"active":args[0].toLowerCase(Locale.ROOT);if(args.length==0&&openMenu(p,"smp_orbit_boosts_public"))return true;if(Set.of("ativos","active").contains(view))showBoosts(p,"active");else if(Set.of("meus","mine").contains(view))showBoosts(p,"mine");else if(Set.of("cla","clan").contains(view))showBoosts(p,"clan");else plugin.tell(p,"<yellow>Use /boosts <ativos|meus|cla> ou /boosts admin.");}else sender.sendMessage("Comando disponível para jogadores do SMP.");return true;}
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){if(command.getName().equalsIgnoreCase("boosts")){if(args.length==1)return prefix(args[0],List.of("ativos","active","meus","mine","cla","clan","admin"));if(args.length==2&&args[0].equalsIgnoreCase("admin"))return prefix(args[1],List.of("ativar","criar","item","token","listar","parar"));if(args.length==3&&args[0].equalsIgnoreCase("admin")&&Set.of("item","token").contains(args[1].toLowerCase(Locale.ROOT)))return prefix(args[2],Bukkit.getOnlinePlayers().stream().filter(this::eligible).map(Player::getName).toList());if(args.length==3&&args[0].equalsIgnoreCase("admin"))return prefix(args[2],List.of("global","individual","cla"));if(args.length==4&&args[0].equalsIgnoreCase("admin"))return Set.of("item","token").contains(args[1].toLowerCase(Locale.ROOT))?prefix(args[3],List.of("individual","cla")):args[2].equalsIgnoreCase("global")?prefix(args[3],List.of("global")):prefix(args[3],Bukkit.getOnlinePlayers().stream().filter(this::eligible).map(Player::getName).toList());if(args.length==5&&args[0].equalsIgnoreCase("admin"))return prefix(args[4],List.of("xp","lumens","minerios","colheitas","pesca","missao","mob","fornalha","taxa"));if(args.length==6&&args[0].equalsIgnoreCase("admin"))return prefix(args[5],List.of("10","20","25","30","50"));if(args.length==7&&args[0].equalsIgnoreCase("admin"))return prefix(args[6],List.of("15","30","45","60","90","120"));return List.of();}if(args.length==1)return prefix(args[0],List.of("atual","current","proximos","upcoming","agenda","schedule","historico","history","info","admin","iniciar","start","encerrar","stop","agendar","listar","list","picos","peaks","automatico"));if(args.length==2&&Set.of("iniciar","start","agendar","schedule","encerrar","stop").contains(args[0].toLowerCase(Locale.ROOT)))return prefix(args[1],EVENTS.stream().map(EventDef::id).toList());return List.of();}
    private List<String> prefix(String value,List<String> values){return values.stream().filter(v->v.toLowerCase(Locale.ROOT).startsWith(value.toLowerCase(Locale.ROOT))).toList();}
    @Override public void close(){ticker.cancel();explorationCheckpoints.clear();tokenActivationPending.clear();pendingEventStarts.clear();try{db.close();}catch(SQLException ignored){}}
    private record EventDef(String id,String name,String effect,int percent,int duration,String description){}
    private record ActiveEffect(int percent,long endAt,String id){}
}

