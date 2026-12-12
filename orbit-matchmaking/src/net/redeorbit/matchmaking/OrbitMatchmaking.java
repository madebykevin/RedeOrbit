package net.redeorbit.matchmaking;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.generator.WorldInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class OrbitMatchmaking extends JavaPlugin implements Listener {
    private final Map<String, Definition> definitions = new LinkedHashMap<>();
    private final Map<String, Session> sessions = new LinkedHashMap<>();
    private final Map<UUID, Entry> queued = new HashMap<>();
    private final Map<String, Template> templates = new LinkedHashMap<>();
    private int maxSessions;
    private StateListener stateListener;
    /** Quem sai da fila por porta ou /matchmaking sair: o modo decide para onde o jogador vai (o Bridge volta ao servidor de origem). */
    private java.util.function.Consumer<Player> leaveHandler;

    @Override public void onEnable() {
        saveDefaultConfig();
        maxSessions = Math.max(1, getConfig().getInt("max-sessions", 64));
        loadTemplates();
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("matchmaking")).setExecutor((sender, command, label, args) -> execute(sender, args));
        // A mensagem de espera é uma action bar e some em poucos segundos; reenviada enquanto a sala não está em contagem.
        Bukkit.getScheduler().runTaskTimer(this, () -> { for (Session session : new ArrayList<>(sessions.values())) if (!session.countdownStarted && !session.players.isEmpty()) update(session); }, 20L, 30L);
        getLogger().info("OrbitMatchmaking ativo: " + templates.size() + " jaula(s)-modelo.");
    }

    @Override public void onDisable() {
        for (Session session : new ArrayList<>(sessions.values())) session.destroyWorld();
        sessions.clear(); queued.clear();
    }

    public void registerQueue(String mode, String queue, int needed, String arenaId, String templateId,
                              String waitingMessage, MatchReadyHandler handler) {
        String key = key(mode, queue);
        definitions.put(key, new Definition(mode, queue, Math.max(2, needed), arenaId,
                templateId.toLowerCase(Locale.ROOT), waitingMessage, handler));
        getLogger().info("Fila registrada: " + key + " arena=" + arenaId + " jaula=" + templateId);
    }

    public void setStateListener(StateListener listener) { this.stateListener = listener; }
    public void setLeaveHandler(java.util.function.Consumer<Player> handler) { this.leaveHandler = handler; }
    private boolean leaveRequested(Player player) { if (leaveHandler == null) return leave(player); if (!queued.containsKey(player.getUniqueId())) return false; leaveHandler.accept(player); return true; }

    public boolean join(Player player, String mode, String queue) {
        Definition definition = definitions.get(key(mode, queue));
        if (definition == null) { tell(player, "<red>Fila não encontrada: " + mode + " " + queue); return false; }
        UUID id = player.getUniqueId();
        if (queued.containsKey(id)) { tell(player, "<yellow>Você já está em uma fila."); return false; }
        if (sessions.size() >= maxSessions) { tell(player, "<yellow>O matchmaking está cheio. Tente novamente."); return false; }
        Template template = templates.get(definition.templateId);
        if (template == null) { tell(player, "<red>Jaula-modelo não configurada: " + definition.templateId); return false; }
        Session session = sessions.values().stream().filter(s -> s.definition == definition && !s.countdownStarted && !s.casual
                && s.players.size() < definition.needed).findFirst().orElseGet(() -> createSession(definition, template));
        if (session == null) return false;
        admit(player, session, session.freeHalf(1));
        finishAdmission(session);
        return true;
    }

    /**
     * Entrada de grupo (Party). Grupo de até metade da partida entra inteiro no mesmo time; grupo que
     * preenche a partida inteira cria uma sala privada e casual (sem recompensas). Outros tamanhos são recusados.
     * Retorna falso, sem alterar nada, quando o grupo não pode entrar.
     */
    public boolean joinGroup(List<Player> group, String mode, String queue) {
        Definition definition = definitions.get(key(mode, queue));
        if (definition == null || group == null || group.isEmpty()) return false;
        int size = group.size();
        boolean casual = size == definition.needed;
        if (!casual && size > definition.needed / 2) { for (Player p : group) tell(p, "<red>Esse grupo não cabe nessa fila."); return false; }
        for (Player p : group) if (queued.containsKey(p.getUniqueId())) { for (Player o : group) tell(o, "<yellow>Alguém do grupo já está em uma fila."); return false; }
        if (sessions.size() >= maxSessions && group.size() > 0) {
            boolean reusable = !casual && sessions.values().stream().anyMatch(s -> s.definition == definition && !s.countdownStarted && !s.casual && s.freeHalf(size) >= 0);
            if (!reusable) { for (Player p : group) tell(p, "<yellow>O matchmaking está cheio. Tente novamente."); return false; }
        }
        Template template = templates.get(definition.templateId);
        if (template == null) { for (Player p : group) tell(p, "<red>Jaula-modelo não configurada: " + definition.templateId); return false; }
        Session session = casual ? null : sessions.values().stream().filter(s -> s.definition == definition && !s.countdownStarted && !s.casual
                && s.freeHalf(size) >= 0).findFirst().orElse(null);
        if (session == null) session = createSession(definition, template);
        if (session == null) return false;
        session.casual = casual;
        int half = casual ? 0 : session.freeHalf(size);
        for (Player p : group) {
            int target = casual ? (session.halfCount(0) < definition.needed / 2 ? 0 : 1) : half;
            admit(p, session, target);
        }
        if (casual) for (Player p : group) tell(p, "<light_purple>Partida privada da Party: sem recompensas e sem ranking.");
        finishAdmission(session);
        return true;
    }

    private void admit(Player player, Session session, int half) {
        UUID id = player.getUniqueId();
        Entry entry = new Entry(id, player, session);
        session.players.add(id); session.half.put(id, half < 0 ? 0 : half); queued.put(id, entry);
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.getInventory().setItemInOffHand(null);
        int side = session.definition.needed / 2;
        int slot = session.halfCount(session.half.get(id)) - 1;
        teleportWaiting(player, session, (session.half.get(id) == 0 ? 0 : side) + slot);
        giveLeaveItem(player);
        state(player, "QUEUE");
    }

    private void finishAdmission(Session session) {
        update(session);
        if (session.players.size() >= session.definition.needed) startCountdown(session);
    }

    public boolean leave(Player player) {
        Entry entry = queued.remove(player.getUniqueId());
        if (entry == null) return false;
        Session session = entry.session;
        session.players.remove(player.getUniqueId()); session.half.remove(player.getUniqueId());
        restore(player, entry);
        state(player, "CLEAR");
        // Queue world is temporary. Move player out before unloading it; the owning
        // mode decides where to connect next (Bridge uses the recorded origin server).
        if (entry.session.template.spawn != null && player.isOnline()) player.teleport(entry.session.template.spawn);
        if (session.players.isEmpty()) removeSession(session);
        else { session.cancelCountdown(); update(session); }
        tell(player, "<gray>Você saiu da fila.");
        return true;
    }

    public boolean isQueued(UUID id) { return queued.containsKey(id); }

    /** Nomes dos jogadores aguardando em salas ainda abertas de uma fila (para menus e placeholders). */
    public List<String> queuedNames(String mode, String queue) {
        List<String> names = new ArrayList<>();
        Definition definition = definitions.get(key(mode, queue));
        if (definition == null) return names;
        for (Session session : sessions.values()) {
            if (session.definition != definition) continue;
            for (UUID id : session.players) { Player p = Bukkit.getPlayer(id); if (p != null) names.add(p.getName()); }
        }
        return names;
    }

    private Session createSession(Definition definition, Template template) {
        String worldName = "orbit_queue_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        World world = Bukkit.createWorld(new WorldCreator(worldName).generator(new VoidGenerator()));
        if (world == null) return null;
        Session session = new Session(definition, template, worldName, new Location(world, 0.5, 100, 0.5));
        copyTemplate(session);
        sessions.put(session.id, session);
        return session;
    }

    private void startCountdown(Session session) {
        if (session.countdownStarted) return;
        session.countdownStarted = true; session.countdown = 10;
        for (UUID id : session.players) { Player player = Bukkit.getPlayer(id); if (player != null) state(player, "LOCKED"); }
        session.task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (session.players.stream().anyMatch(id -> Bukkit.getPlayer(id) == null)) { removeSession(session); return; }
            if (session.countdown <= 0) { session.task.cancel(); session.definition.handler.onReady(session); return; }
            for (UUID id : session.players) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) tellActionBar(player, "<yellow>" + session.definition.mode.toUpperCase(Locale.ROOT)
                        + " <gray>| iniciando em <bold>" + session.countdown + "</bold> segundos");
            }
            session.countdown--;
        }, 0L, 20L);
    }

    private void update(Session session) {
        String message = session.definition.waitingMessage.replace("%players%", String.valueOf(session.players.size()))
                .replace("%needed%", String.valueOf(session.definition.needed))
                .replace("%mode%", session.definition.mode).replace("%queue%", session.definition.queue);
        for (UUID id : session.players) { Player p = Bukkit.getPlayer(id); if (p != null) tellActionBar(p, message); }
    }

    private void copyTemplate(Session session) {
        Template template = session.template;
        int ax = template.spawn.getBlockX(), ay = template.spawn.getBlockY(), az = template.spawn.getBlockZ();
        int minX = Math.min(template.min.getBlockX(), template.max.getBlockX()), maxX = Math.max(template.min.getBlockX(), template.max.getBlockX());
        int minY = Math.min(template.min.getBlockY(), template.max.getBlockY()), maxY = Math.max(template.min.getBlockY(), template.max.getBlockY());
        int minZ = Math.min(template.min.getBlockZ(), template.max.getBlockZ()), maxZ = Math.max(template.min.getBlockZ(), template.max.getBlockZ());
        for (int x = minX; x <= maxX; x++) for (int y = minY; y <= maxY; y++) for (int z = minZ; z <= maxZ; z++) {
            Block source = template.world.getBlockAt(x, y, z);
            Block target = session.world.getBlockAt(x - ax, y - ay + 100, z - az);
            target.setBlockData(source.getBlockData(), false);
        }
    }

    private void teleportWaiting(Player player, Session session, int index) {
        int side = session.definition.needed / 2;
        player.teleport(session.center.clone().add(index < side ? -2 : 2, 1, index % 2 == 0 ? -1 : 1));
    }

    private void removeSession(Session session) { if (session.task != null) session.task.cancel(); for (UUID id : new ArrayList<>(session.players)) { Player player = Bukkit.getPlayer(id); if (player != null) state(player, "CLEAR"); queued.remove(id); } sessions.remove(session.id); session.destroyWorld(); }

    private void loadTemplates() {
        templates.clear(); var section = getConfig().getConfigurationSection("templates"); if (section == null) return;
        for (String id : section.getKeys(false)) { String path = "templates." + id; String worldName = getConfig().getString(path + ".world"); World world = worldName == null ? null : Bukkit.getWorld(worldName); if (world == null) continue; Location min = readFirst(path + ".min", path + ".pos1", world), max = readFirst(path + ".max", path + ".pos2", world), spawn = read(path + ".spawn", world); if (min != null && max != null && spawn != null) templates.put(id.toLowerCase(Locale.ROOT), new Template(id, world, min, max, spawn)); }
    }

    private boolean execute(org.bukkit.command.CommandSender sender, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("sair") && sender instanceof Player p) return leaveRequested(p);
        if (args.length == 1 && args[0].equalsIgnoreCase("status") && sender instanceof Player p) { tell(p, "<aqua>Sessões ativas: " + sessions.size() + "/" + maxSessions); return true; }
        if (!(sender instanceof Player player) || !player.hasPermission("orbitmatchmaking.admin")) { if (sender != null) sender.sendMessage("Comando disponível somente para administradores."); return true; }
        if (args.length < 3 || !args[0].equalsIgnoreCase("jaula")) { player.sendMessage("Use /matchmaking jaula <pos1|pos2|spawn|info> <id>"); return true; }
        String action = args[1].toLowerCase(Locale.ROOT), id = args[2].toLowerCase(Locale.ROOT); if (!Set.of("pos1", "pos2", "spawn", "info").contains(action)) return true;
        if (action.equals("info")) { Template t = templates.get(id); tell(player, t == null ? "<yellow>Jaula não encontrada." : "<aqua>Jaula " + id + " configurada em " + t.world.getName()); return true; }
        String path = "templates." + id; getConfig().set(path + ".world", player.getWorld().getName()); getConfig().set(path + "." + action, vector(player.getLocation())); saveConfig(); loadTemplates(); tell(player, "<green>Jaula " + id + " atualizada: " + action + "."); return true;
    }

    private Location read(String path, World fallback) { if (!getConfig().isConfigurationSection(path)) return null; World world = Bukkit.getWorld(getConfig().getString(path + ".world", fallback.getName())); return new Location(world == null ? fallback : world, getConfig().getInt(path + ".x"), getConfig().getInt(path + ".y"), getConfig().getInt(path + ".z")); }
    private Location readFirst(String primary, String fallbackPath, World fallback) { Location value = read(primary, fallback); return value != null ? value : read(fallbackPath, fallback); }
    private Map<String,Object> vector(Location l) { return Map.of("world", l.getWorld().getName(), "x", l.getBlockX(), "y", l.getBlockY(), "z", l.getBlockZ()); }
    private void giveLeaveItem(Player p) { ItemStack item = new ItemStack(Material.OAK_DOOR); ItemMeta meta = item.getItemMeta(); meta.setDisplayName("§cSair da fila"); item.setItemMeta(meta); p.getInventory().setItem(8, item); }
    private boolean isLeaveItem(ItemStack item) { return item != null && item.getType() == Material.OAK_DOOR && item.hasItemMeta() && "§cSair da fila".equals(item.getItemMeta().getDisplayName()); }
    private void restore(Player p, Entry e) { p.getInventory().setContents(clone(e.contents)); p.getInventory().setArmorContents(clone(e.armor)); p.getInventory().setItemInOffHand(e.offhand.clone()); p.getInventory().setHeldItemSlot(e.heldSlot); }
    private static ItemStack[] clone(ItemStack[] source) { ItemStack[] result = new ItemStack[source.length]; for (int i = 0; i < source.length; i++) result[i] = source[i] == null ? null : source[i].clone(); return result; }
    private void tell(Player p, String text) { p.sendMessage(MiniMessage.miniMessage().deserialize(text)); }
    private void tellActionBar(Player p, String text) { p.sendActionBar(MiniMessage.miniMessage().deserialize(text)); }
    private void state(Player player, String value) { if (stateListener != null) stateListener.onState(player, value); }

    @EventHandler public void onInteract(PlayerInteractEvent event) { if (!isLeaveItem(event.getItem())) return; if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) { event.setCancelled(true); leaveRequested(event.getPlayer()); } }
    /** Mundo temporário de sala de espera (jaula): ninguém constrói nem quebra nada ali. */
    private boolean isQueueWorld(World world) {
        if (world == null) return false;
        if (world.getName().startsWith("orbit_queue_")) return true;
        for (Session session : sessions.values()) if (session.world == world) return true;
        return false;
    }
    private void denyQueueEdit(org.bukkit.event.Cancellable event, Player player) {
        event.setCancelled(true);
        if (player != null) player.sendActionBar(MiniMessage.miniMessage().deserialize("<red>Você não pode construir nem quebrar blocos na sala de espera."));
    }
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST) public void onQueueBreak(org.bukkit.event.block.BlockBreakEvent event) { if (isQueueWorld(event.getBlock().getWorld())) denyQueueEdit(event, event.getPlayer()); }
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST) public void onQueuePlace(org.bukkit.event.block.BlockPlaceEvent event) { if (isQueueWorld(event.getBlock().getWorld())) denyQueueEdit(event, event.getPlayer()); }
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST) public void onQueueBucketEmpty(org.bukkit.event.player.PlayerBucketEmptyEvent event) { if (isQueueWorld(event.getBlock().getWorld())) denyQueueEdit(event, event.getPlayer()); }
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST) public void onQueueBucketFill(org.bukkit.event.player.PlayerBucketFillEvent event) { if (isQueueWorld(event.getBlock().getWorld())) denyQueueEdit(event, event.getPlayer()); }
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST) public void onQueueExplode(org.bukkit.event.entity.EntityExplodeEvent event) { if (isQueueWorld(event.getLocation().getWorld())) event.blockList().clear(); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { if (queued.containsKey(event.getPlayer().getUniqueId())) leave(event.getPlayer()); }

    public interface MatchReadyHandler { void onReady(Session session); }
    public interface StateListener { void onState(Player player, String state); }
    public final class Session {
        private final String id = UUID.randomUUID().toString().substring(0, 8); private final Definition definition; private final Template template; private final String worldName; private final World world; private final Location center; private final List<UUID> players = new ArrayList<>(); private final Map<UUID, Integer> half = new HashMap<>(); private boolean casual; private BukkitTask task; private boolean countdownStarted; private int countdown;
        private Session(Definition definition, Template template, String worldName, Location center) { this.definition = definition; this.template = template; this.worldName = worldName; this.world = center.getWorld(); this.center = center; }
        private int halfCount(int h) { int c = 0; for (UUID u : players) if (half.getOrDefault(u, 0) == h) c++; return c; }
        private int freeHalf(int n) { int a = definition.needed / 2, b = definition.needed - a; int roomA = a - halfCount(0), roomB = b - halfCount(1); boolean okA = roomA >= n, okB = roomB >= n; if (okA && okB) return roomB < roomA ? 1 : 0; return okA ? 0 : okB ? 1 : -1; }
        public String id() { return id; } public String mode() { return definition.mode; } public String queue() { return definition.queue; } public String arenaId() { return definition.arenaId; } public int needed() { return definition.needed; } public List<UUID> players() { List<UUID> ordered = new ArrayList<>(); for (int h = 0; h < 2; h++) for (UUID u : players) if (half.getOrDefault(u, 0) == h) ordered.add(u); return List.copyOf(ordered); } public boolean casual() { return casual; } public World world() { return world; }
        public void message(String text) { for (UUID id : players) { Player p = Bukkit.getPlayer(id); if (p != null) tell(p, text); } }
        public void cancelCountdown() { countdownStarted = false; if (task != null) task.cancel(); }
        public void complete() { sessions.remove(id); for (UUID player : players) queued.remove(player); }
        public void destroyWorld() { if (world == null || !world.getPlayers().isEmpty()) return; Bukkit.unloadWorld(world, false); try { Path folder = world.getWorldFolder().toPath(); if (Files.exists(folder)) Files.walk(folder).sorted(Comparator.reverseOrder()).forEach(path -> { try { Files.deleteIfExists(path); } catch (IOException ignored) {} }); } catch (IOException ignored) {} }
    }
    private record Definition(String mode, String queue, int needed, String arenaId, String templateId, String waitingMessage, MatchReadyHandler handler) { }
    private static final class Template { final String id; final World world; final Location min,max,spawn; Template(String id,World world,Location min,Location max,Location spawn){this.id=id;this.world=world;this.min=min;this.max=max;this.spawn=spawn;} }
    private static final class Entry { final UUID id; final Session session; final Location returnLocation; final ItemStack[] contents,armor; final ItemStack offhand; final int heldSlot; Entry(UUID id,Player p,Session session){this.id=id;this.session=session;this.returnLocation=p.getLocation().clone();this.contents=OrbitMatchmaking.clone(p.getInventory().getContents());this.armor=OrbitMatchmaking.clone(p.getInventory().getArmorContents());this.offhand=p.getInventory().getItemInOffHand().clone();this.heldSlot=p.getInventory().getHeldItemSlot();} }
    private static String key(String mode,String queue){return mode.toLowerCase(Locale.ROOT)+":"+queue.toLowerCase(Locale.ROOT);}
    private static final class VoidGenerator extends org.bukkit.generator.ChunkGenerator { @Override public void generateNoise(WorldInfo info,Random random,int chunkX,int chunkZ,ChunkData data){} }
}
