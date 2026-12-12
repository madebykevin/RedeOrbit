package net.redeorbit.bridge;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.redeorbit.matchmaking.OrbitMatchmaking;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class OrbitTheBridge extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private final Map<String, Arena> arenas = new LinkedHashMap<>();
    private final Map<String, WaitingTemplate> waitingTemplates = new LinkedHashMap<>();
    private final Map<UUID, QueueEntry> queued = new LinkedHashMap<>();
    private final Map<String, QueueSession> queueSessions = new LinkedHashMap<>();
    private final Map<UUID, Match> matches = new ConcurrentHashMap<>();
    private final Map<UUID, PostMatch> postMatches = new ConcurrentHashMap<>();
    private final Map<UUID, String> returnServers = new ConcurrentHashMap<>();
    private Location waitingSpawn;
    private BridgeStats stats;
    private final Map<UUID, BridgeRanks.Rank> promotions = new ConcurrentHashMap<>();
    private int maxScore;
    private int waitingSpacing;
    private int nextWaitingSlot;
    private int maxWaitingSessions;
    private final Deque<Integer> freeWaitingSlots = new ArrayDeque<>();
    private OrbitMatchmaking matchmaking;

    @Override public void onEnable() {
        saveDefaultConfig();
        maxScore = Math.max(1, getConfig().getInt("max-score", 6));
        waitingSpacing = Math.max(12, getConfig().getInt("waiting.spacing", 16));
        maxWaitingSessions = Math.max(1, getConfig().getInt("waiting.max-sessions", 64));
        loadArenas();
        loadWaitingSpawn();
        loadWaitingTemplates();
        getServer().getPluginManager().registerEvents(this, this);
        matchmaking = (OrbitMatchmaking) getServer().getPluginManager().getPlugin("OrbitMatchmaking");
        if (matchmaking != null) {
            matchmaking.setStateListener(this::sendBridgeState);
            matchmaking.setLeaveHandler(this::leaveUniversal);
            matchmaking.registerQueue("bridge", "1v1", 2, "principal", "default",
                    "<light_purple>THE BRIDGE <gray>| Jogadores: <white>%players%<gray>/<white>%needed%",
                    this::startUniversalMatch);
            matchmaking.registerQueue("bridge", "2v2", 4, "principal", "default",
                    "<light_purple>THE BRIDGE <gray>| Jogadores: <white>%players%<gray>/<white>%needed%",
                    this::startUniversalMatch);
        }
        getDataFolder().mkdirs();
        stats = new BridgeStats(getDataFolder(), getLogger());
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new BridgeExpansion(this).register();
            new BridgeRankExpansion(this).register();
        }

        getServer().getMessenger().registerIncomingPluginChannel(this, "orbit:bridge", this::receiveReturnServer);
        getServer().getMessenger().registerIncomingPluginChannel(this, "orbit:bridge-command", this::receiveBridgeCommand);
        getServer().getMessenger().registerOutgoingPluginChannel(this, "orbit:bridge-state");
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        Objects.requireNonNull(getCommand("bridge")).setExecutor(this);
        Objects.requireNonNull(getCommand("bridge")).setTabCompleter(this);
        getLogger().info("Canal orbit:bridge-command registrado; use /bridgeadmin para configurar diretamente no servidor.");
        getLogger().info("OrbitTheBridge ativo: " + arenas.size() + " arena(s).");
    }

    @Override public void onDisable() {
        for (Match match : new ArrayList<>(new LinkedHashSet<>(matches.values()))) finish(match, "A partida foi encerrada.", false, null);
        for (PostMatch post : new LinkedHashSet<>(postMatches.values())) endPostMatch(post);
        for (QueueSession session : new ArrayList<>(queueSessions.values())) destroyWaitingInstance(session);
        queueSessions.clear(); queued.clear();
        getServer().getMessenger().unregisterIncomingPluginChannel(this, "orbit:bridge");
        getServer().getMessenger().unregisterIncomingPluginChannel(this, "orbit:bridge-command");
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, "orbit:bridge-state");
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, "BungeeCord");
    }

    private void loadArenas() {
        arenas.clear();
        var section = getConfig().getConfigurationSection("arenas");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            String path = "arenas." + id;
            String worldName = getConfig().getString(path + ".world", id);
            World world = Bukkit.getWorld(worldName);
            if (world == null) world = Bukkit.createWorld(new WorldCreator(worldName).generator(new VoidGenerator()));
            Arena arena = new Arena(id, world);
            arena.min = readLocation(path + ".min", world);
            arena.max = readLocation(path + ".max", world);
            arena.redSpawn = readLocation(path + ".red.spawn", world);
            arena.blueSpawn = readLocation(path + ".blue.spawn", world);
            arena.redGoal = readLocation(path + ".red.goal", world);
            arena.blueGoal = readLocation(path + ".blue.goal", world);
            configureArenaWorld(world);
            refreshGoals(arena);
            if (arena.ready()) capture(arena);
            arenas.put(id, arena);
        }
    }

    private void loadWaitingSpawn() {
        String worldName = getConfig().getString("waiting.world");
        World world = worldName == null ? null : Bukkit.getWorld(worldName);
        if (world == null && worldName != null) {
            world = Bukkit.createWorld(new WorldCreator(worldName).generator(new VoidGenerator()));
        }
        waitingSpawn = world == null ? null : readLocation("waiting.spawn", world);
    }

    private void loadWaitingTemplates() {
        waitingTemplates.clear();
        var section = getConfig().getConfigurationSection("waiting.templates");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            String path = "waiting.templates." + id;
            String worldName = getConfig().getString(path + ".world");
            World world = worldName == null ? null : Bukkit.getWorld(worldName);
            if (world == null || !getConfig().isConfigurationSection(path + ".min")
                    || !getConfig().isConfigurationSection(path + ".max")
                    || !getConfig().isConfigurationSection(path + ".spawn")) continue;
            Location min = readLocation(path + ".min", world);
            Location max = readLocation(path + ".max", world);
            Location spawn = readLocation(path + ".spawn", world);
            if (min != null && max != null && spawn != null) waitingTemplates.put(id.toLowerCase(Locale.ROOT),
                    new WaitingTemplate(id, world, min, max, spawn));
        }
    }

    private void receiveReturnServer(String channel, Player player, byte[] bytes) {
        if (!channel.equals("orbit:bridge")) return;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            String server = in.readUTF().toLowerCase(Locale.ROOT);
            if (server.matches("[a-z0-9_-]{1,32}")) returnServers.put(player.getUniqueId(), server);
        } catch (IOException ignored) { }
    }

    private void receiveBridgeCommand(String channel, Player player, byte[] bytes) {
        if (!channel.equals("orbit:bridge-command")) return;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            String command = in.readUTF().trim();
            if (command.isBlank() || command.contains("\n") || command.contains("\r")) return;
            getLogger().info("Comando recebido do Velocity de " + player.getName() + ": /" + command);
            Bukkit.getScheduler().runTask(this, () -> Bukkit.dispatchCommand(player, command));
        } catch (IOException ignored) { }
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cComando disponível somente para jogadores."); return true; }
        if (args.length == 0) { openDialog(player); return true; }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (action.equals("fila") || action.equals("queue")) {
            if (args.length != 2 || (!args[1].equalsIgnoreCase("1v1") && !args[1].equalsIgnoreCase("2v2"))) {
                msg(player, "<red>Use: /bridge fila 1v1 ou /bridge fila 2v2"); return true;
            }
            joinQueue(player, args[1].toLowerCase(Locale.ROOT)); return true;
        }
        if (action.equals("sair") || action.equals("leave")) { if (leaveUniversal(player)) return true; if (queued.containsKey(player.getUniqueId())) leaveWaiting(player); else leave(player); return true; }
        if (action.equals("status")) { status(player); return true; }
        if (action.equals("desistir") || action.equals("forfeit")) { Match match = matches.get(player.getUniqueId()); if (match != null) finish(match, "<yellow>Partida abandonada. Isso conta como derrota.", true, opposite(match.teams.get(player.getUniqueId()))); return true; }
        if (!player.hasPermission("orbitbridge.admin")) { msg(player, "<red>Sem permissão."); return true; }
        if (action.equals("espera") || action.equals("waiting")) {
            setWaitingSpawn(player);
            return true;
        }
        return admin(player, args);
    }

    private void openDialog(Player player) {
        if (!Bukkit.getPluginManager().isPluginEnabled("DialogEngine")) {
            msg(player, "<red>O seletor do The Bridge está indisponível no momento."); return;
        }
        // Open the generated Drawn command, not the legacy regular dialog ID.
        Bukkit.getScheduler().runTask(this, () -> Bukkit.dispatchCommand(player, "bridge-drawn"));
    }

    /** bridge_queue_<modo>_player_<n>: nome do n-ésimo jogador na fila (vazio se não houver). */
    private String queuePlayer(String key) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("bridge_queue_(1v1|2v2)_player_([0-9]{1,2})").matcher(key);
        if (!m.matches() || matchmaking == null) return null;
        List<String> names = matchmaking.queuedNames("bridge", m.group(1));
        int index = Integer.parseInt(m.group(2)) - 1;
        return index >= 0 && index < names.size() ? names.get(index) : "";
    }

    private int queueCount(String mode) {
        if (matchmaking == null) {
            return (int) queued.values().stream().filter(entry -> entry.mode.equals(mode)).count();
        }
        try {
            Field queuedField = matchmaking.getClass().getDeclaredField("queued");
            queuedField.setAccessible(true);
            Map<?, ?> entries = (Map<?, ?>) queuedField.get(matchmaking);
            int count = 0;
            for (Object entry : entries.values()) {
                Field sessionField = entry.getClass().getDeclaredField("session");
                sessionField.setAccessible(true);
                Object session = sessionField.get(entry);
                if (session != null && mode.equalsIgnoreCase(String.valueOf(session.getClass().getMethod("mode").invoke(session)))) count++;
            }
            return count;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return 0;
        }
    }

    private void joinQueue(Player player, String mode) {
        player.setInvulnerable(false); player.setNoDamageTicks(0);
        if (queueSessions != null) { joinQueueInWaitingSession(player, mode); return; }
        if (matches.containsKey(player.getUniqueId())) { msg(player, "<yellow>Você já está em uma partida."); return; }
        if (queued.containsKey(player.getUniqueId())) { msg(player, "<yellow>Você já está na fila."); return; }
        queued.put(player.getUniqueId(), new QueueEntry(player.getUniqueId(), mode));
        if (waitingSpawn != null) teleport(player, waitingSpawn);
        else msg(player, "<yellow>Área de espera ainda não foi configurada.");
        msg(player, "<yellow>Você entrou na fila do The Bridge " + mode + ". Aguarde jogadores.");
        updateQueueStatus(mode);
        tryStart(mode);
    }

    /** Entrada de grupo vinda do Orbit Party. Usa a mesma fila do matchmaking; sem fila paralela. */
    public boolean joinGroupQueue(java.util.List<Player> group, String mode) {
        if (matchmaking == null || group == null || group.isEmpty()) return false;
        for (Player p : group) { if (matches.containsKey(p.getUniqueId())) { msg(p, "<yellow>Você já está em uma partida."); return false; } p.setInvulnerable(false); p.setNoDamageTicks(0); }
        return matchmaking.joinGroup(group, "bridge", mode);
    }

    private void joinQueueInWaitingSession(Player player, String mode) {
        if (matchmaking != null) { matchmaking.join(player, "bridge", mode); return; }
        UUID id = player.getUniqueId();
        if (matches.containsKey(id)) { msg(player, "<yellow>Você já está em uma partida."); return; }
        if (queued.containsKey(id)) { msg(player, "<yellow>Você já está na fila."); return; }
        WaitingTemplate selectedTemplate = waitingTemplates.getOrDefault("default", waitingTemplates.values().stream().findFirst().orElse(null));
        if (selectedTemplate == null) { msg(player, "<yellow>Jaula-modelo ainda não foi configurada."); return; }
        if (queueSessions.size() >= maxWaitingSessions) {
            msg(player, "<yellow>O matchmaking está cheio no momento. Tente novamente em alguns segundos.");
            return;
        }
        int needed = mode.equals("2v2") ? 4 : 2;
        QueueSession session = queueSessions.values().stream().filter(s -> s.mode.equals(mode) && !s.countdownStarted && s.players.size() < s.needed).findFirst().orElseGet(() -> createQueueSession(mode, needed));
        session.players.add(id);
        QueueEntry entry = new QueueEntry(id, mode, session.id, player);
        queued.put(id, entry);
        teleportWaiting(player, session, session.players.size() - 1);
        giveLeaveItem(player);
        msg(player, "<yellow>Você entrou na sala de espera " + session.id + ". Aguarde jogadores.");
        updateWaitingStatus(session);
        if (session.players.size() >= session.needed) startWaitingCountdown(session);
    }

    private QueueSession createQueueSession(String mode, int needed) {
        String id = mode + "-" + UUID.randomUUID().toString().substring(0, 6);
        WaitingTemplate template = waitingTemplates.getOrDefault("default", waitingTemplates.values().stream().findFirst().orElse(null));
        String worldName = "bridge_session_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        World world = Bukkit.createWorld(new WorldCreator(worldName).generator(new VoidGenerator()));
        if (world == null) throw new IllegalStateException("Não foi possível criar mundo da sessão " + worldName);
        Location center = new Location(world, 0.5, 100, 0.5);
        QueueSession session = new QueueSession(id, mode, needed, center, -1, template, worldName);
        buildWaitingCage(session);
        queueSessions.put(id, session);
        return session;
    }

    private void updateWaitingStatus(QueueSession session) {
        var component = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<yellow>Sala " + session.id + ": " + session.players.size() + "/" + session.needed + " jogadores");
        for (UUID id : session.players) { Player player = Bukkit.getPlayer(id); if (player != null) player.sendActionBar(component); }
    }

    private void startWaitingCountdown(QueueSession session) {
        if (session.countdownStarted) return;
        session.countdownStarted = true; session.countdown = 10;
        session.task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (session.players.stream().anyMatch(id -> Bukkit.getPlayer(id) == null)) { removeWaitingSession(session); return; }
            if (session.countdown <= 0) { session.task.cancel(); startWaitingMatch(session); return; }
            for (UUID id : session.players) { Player player = Bukkit.getPlayer(id); if (player != null) player.sendActionBar(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<yellow>Partida iniciando em <bold>" + session.countdown + "</bold> segundos")); }
            session.countdown--;
        }, 0L, 20L);
    }

    private void startWaitingMatch(QueueSession session) {
        Arena arena = arenas.values().stream().filter(a -> a.ready() && !a.busy).findFirst().orElse(null);
        if (arena == null) { session.countdownStarted = false; msgWaiting(session, "<yellow>Não há arena livre. Vocês continuam nesta sala."); updateWaitingStatus(session); return; }
        List<UUID> players = List.copyOf(session.players);
        for (UUID id : players) queued.remove(id);
        queueSessions.remove(session.id);
        Match match = new Match(arena, session.mode, players); arena.busy = true;
        for (int i = 0; i < players.size(); i++) { UUID id = players.get(i); match.teams.put(id, i < session.needed / 2 ? Team.RED : Team.BLUE); matches.put(id, match); }
        match.bossBar = Bukkit.createBossBar("", BarColor.PURPLE, BarStyle.SOLID);
        for (UUID id : players) { Player p = Bukkit.getPlayer(id); if (p != null) startMatchPlayer(p, match); }
        destroyWaitingInstance(session);
        updateScore(match); msgAll(match, "<green>Partida iniciada! Primeiro time a chegar a " + maxScore + " pontos vence.");
    }

    private void startUniversalMatch(OrbitMatchmaking.Session session) {
        Arena arena = arenas.get(session.arenaId());
        if (arena == null || !arena.ready() || arena.busy) {
            session.cancelCountdown();
            session.message("<yellow>Nenhuma arena livre para esta fila. Vocês continuam aguardando.");
            return;
        }
        List<UUID> players = session.players();
        Match match = new Match(arena, session.queue(), players);
        match.casual = session.casual();
        arena.busy = true;
        for (int i = 0; i < players.size(); i++) {
            UUID id = players.get(i);
            match.teams.put(id, i < session.needed() / 2 ? Team.RED : Team.BLUE);
            matches.put(id, match);
        }
        match.bossBar = Bukkit.createBossBar("", BarColor.PURPLE, BarStyle.SOLID);
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                sendBridgeState(player, "MATCH");
                startMatchPlayer(player, match);
            }
        }
        session.complete();
        session.destroyWorld();
        updateScore(match);
        msgAll(match, "<green>Partida iniciada! Primeiro time a chegar a " + maxScore + " pontos vence.");
    }

    private void msgWaiting(QueueSession session, String text) { for (UUID id : session.players) { Player player = Bukkit.getPlayer(id); if (player != null) msg(player, text); } }
    private void teleportWaiting(Player player, QueueSession session, int index) { teleport(player, session.center.clone().add(index < session.needed / 2 ? -2 : 2, 1, index % 2 == 0 ? -1 : 1)); }

    private void buildWaitingCage(QueueSession session) {
        if (session.template != null) {
            copyWaitingTemplate(session);
            return;
        }
        World world = session.center.getWorld(); int cx = session.center.getBlockX(), cy = session.center.getBlockY(), cz = session.center.getBlockZ();
        for (int x = -4; x <= 4; x++) for (int y = 0; y <= 4; y++) for (int z = -3; z <= 3; z++) { Block block = world.getBlockAt(cx + x, cy + y, cz + z); session.snapshot.put(key(block), block.getBlockData().getAsString()); boolean shell = y == 0 || y == 4 || Math.abs(x) == 4 || Math.abs(z) == 3; block.setType(shell ? (y == 0 ? Material.SMOOTH_STONE : Material.GLASS) : Material.AIR, false); }
    }

    private void copyWaitingTemplate(QueueSession session) {
        WaitingTemplate template = session.template;
        int anchorX = template.spawn.getBlockX(), anchorY = template.spawn.getBlockY(), anchorZ = template.spawn.getBlockZ();
        int targetX = session.center.getBlockX(), targetY = session.center.getBlockY(), targetZ = session.center.getBlockZ();
        int minX = Math.min(template.min.getBlockX(), template.max.getBlockX());
        int maxX = Math.max(template.min.getBlockX(), template.max.getBlockX());
        int minY = Math.min(template.min.getBlockY(), template.max.getBlockY());
        int maxY = Math.max(template.min.getBlockY(), template.max.getBlockY());
        int minZ = Math.min(template.min.getBlockZ(), template.max.getBlockZ());
        int maxZ = Math.max(template.min.getBlockZ(), template.max.getBlockZ());
        for (int x = minX; x <= maxX; x++) for (int y = minY; y <= maxY; y++) for (int z = minZ; z <= maxZ; z++) {
            Block source = template.world.getBlockAt(x, y, z);
            Block target = session.center.getWorld().getBlockAt(targetX + x - anchorX, targetY + y - anchorY, targetZ + z - anchorZ);
            session.snapshot.put(key(target), target.getBlockData().getAsString());
            target.setBlockData(source.getBlockData(), false);
        }
    }

    private void removeWaitingCage(QueueSession session) { for (Map.Entry<String,String> entry : session.snapshot.entrySet()) { String[] p = entry.getKey().split(":"); session.center.getWorld().getBlockAt(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])).setBlockData(Bukkit.createBlockData(entry.getValue()), false); } }
    private void releaseWaitingSlot(QueueSession session) { if (session.slot >= 0) freeWaitingSlots.addLast(session.slot); }
    private void removeWaitingSession(QueueSession session) { if (session.task != null) session.task.cancel(); for (UUID id : new ArrayList<>(session.players)) queued.remove(id); queueSessions.remove(session.id); destroyWaitingInstance(session); releaseWaitingSlot(session); }

    private void destroyWaitingInstance(QueueSession session) {
        World world = session.instanceWorld;
        if (world == null) return;
        if (!world.getPlayers().isEmpty()) return;
        Bukkit.unloadWorld(world, false);
        try {
            Path folder = world.getWorldFolder().toPath();
            if (Files.exists(folder)) Files.walk(folder).sorted(Comparator.reverseOrder()).forEach(path -> {
                try { Files.deleteIfExists(path); } catch (IOException ignored) { }
            });
        } catch (IOException ignored) { }
    }

    private void updateQueueStatus(String mode) {
        int needed = mode.equals("2v2") ? 4 : 2;
        long count = queued.values().stream().filter(entry -> entry.mode.equals(mode)).count();
        var component = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                .deserialize("<yellow>Fila " + mode + ": " + count + "/" + needed + " jogadores");
        for (QueueEntry entry : queued.values()) {
            if (entry.mode.equals(mode)) {
                Player player = Bukkit.getPlayer(entry.id);
                if (player != null) player.sendActionBar(component);
            }
        }
    }

    private void tryStart(String mode) {
        int needed = mode.equals("2v2") ? 4 : 2;
        List<UUID> players = queued.values().stream().filter(entry -> entry.mode.equals(mode)).map(entry -> entry.id).limit(needed).toList();
        if (players.size() < needed) return;
        Arena arena = arenas.values().stream().filter(a -> a.ready() && !a.busy).findFirst().orElse(null);
        if (arena == null) { for (UUID id : players) if (Bukkit.getPlayer(id) != null) msg(Bukkit.getPlayer(id), "<yellow>Não há arena livre agora. Você continua na fila."); return; }
        for (UUID id : players) queued.remove(id);
        Match match = new Match(arena, mode, players);
        arena.busy = true;
        for (int i = 0; i < players.size(); i++) { UUID id = players.get(i); match.teams.put(id, i < needed / 2 ? Team.RED : Team.BLUE); matches.put(id, match); }
        match.bossBar = Bukkit.createBossBar("", BarColor.PURPLE, BarStyle.SOLID);
        for (UUID id : players) { Player p = Bukkit.getPlayer(id); if (p != null) startMatchPlayer(p, match); }
        updateScore(match);
        msgAll(match, "<green>Partida iniciada! Primeiro time a chegar a " + maxScore + " pontos vence.");
    }

    private void preparePlayer(Player player, Team team) {
        player.closeInventory(); player.setInvulnerable(false); player.setNoDamageTicks(0); player.setAllowFlight(false); player.setFlying(false); player.setGliding(false); player.setGameMode(GameMode.SURVIVAL); player.setFallDistance(0); player.setFireTicks(0);
        player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
        PlayerInventory inventory = player.getInventory(); inventory.clear(); inventory.setArmorContents(null); inventory.setItemInOffHand(null);
        inventory.setHelmet(leather(Material.LEATHER_HELMET, team)); inventory.setChestplate(leather(Material.LEATHER_CHESTPLATE, team));
        inventory.setLeggings(leather(Material.LEATHER_LEGGINGS, team)); inventory.setBoots(leather(Material.LEATHER_BOOTS, team));
        inventory.setItem(0, new ItemStack(Material.IRON_SWORD));
        inventory.setItem(1, new ItemStack(team == Team.RED ? Material.RED_CONCRETE : Material.BLUE_CONCRETE, 32));
        inventory.setItem(2, new ItemStack(Material.IRON_PICKAXE));
        player.setHealth(player.getMaxHealth()); player.setFoodLevel(20); player.setSaturation(20); player.updateInventory();
    }

    private void startMatchPlayer(Player player, Match match) {
        UUID id = player.getUniqueId();
        Team team = match.teams.get(id);
        match.bossBar.addPlayer(player);
        preparePlayer(player, team);
        teleport(player, spawn(match.arena, team));
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline() && matches.get(id) == match) {
                preparePlayer(player, team);
                teleport(player, spawn(match.arena, team));
            }
        });
    }

    private ItemStack leather(Material material, Team team) {
        ItemStack item = new ItemStack(material); LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        meta.setColor(team == Team.RED ? org.bukkit.Color.RED : org.bukkit.Color.BLUE); item.setItemMeta(meta); return item;
    }

    private void configureArenaWorld(World world) {
        if (world == null) return;
        world.setGameRule(org.bukkit.GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(org.bukkit.GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(org.bukkit.GameRule.DO_INSOMNIA, false);
        world.setGameRule(org.bukkit.GameRule.DO_WEATHER_CYCLE, false);
        world.setTime(1000L); world.setStorm(false); world.setThundering(false);
    }

    private void refreshGoals(Arena arena) {
        arena.redGoals.clear(); arena.blueGoals.clear();
        collectGoal(arena, arena.redGoal, arena.redGoals); collectGoal(arena, arena.blueGoal, arena.blueGoals);
    }

    private void collectGoal(Arena arena, Location seed, Set<String> goals) {
        if (seed == null || !inside(seed, arena) || seed.getBlock().getType() != Material.END_PORTAL) return;
        Deque<Block> open=new ArrayDeque<>(); Set<String> seen=new HashSet<>(); open.add(seed.getBlock());
        while(!open.isEmpty()) { Block block=open.removeFirst(); String id=key(block); if(!seen.add(id)||block.getType()!=Material.END_PORTAL||!inside(block.getLocation(),arena))continue; goals.add(id); for(int[] d:new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}})open.add(block.getRelative(d[0],d[1],d[2])); }
    }

    private void score(Match match, Team scorer) {
        if (match.finished || match.scoring) return;
        match.scoring = true; match.score.put(scorer, match.score.get(scorer) + 1); updateScore(match);
        msgAll(match, (scorer == Team.RED ? "<red>Vermelho" : "<blue>Azul") + " marcou um ponto!");
        String title = scorer == Team.RED ? "§cVERMELHO MARCOU!" : "§9AZUL MARCOU!";
        for (UUID id : match.players) { Player p=Bukkit.getPlayer(id); if(p!=null){p.playSound(p.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.25f);p.sendTitle(title,"§fPonto "+match.score.get(scorer)+"/"+maxScore,0,20,5);} }
        if (match.score.get(scorer) >= maxScore) { Bukkit.getScheduler().runTaskLater(this, () -> finish(match, (scorer == Team.RED ? "<red>Time vermelho venceu!" : "<blue>Time azul venceu!"), true, scorer), 10L); return; }
        Bukkit.getScheduler().runTask(this, () -> { resetArena(match.arena); for (UUID id : match.players) { Player p = Bukkit.getPlayer(id); if (p != null) { preparePlayer(p, match.teams.get(id)); teleport(p, spawn(match.arena, match.teams.get(id))); } } match.scoring = false; });
    }

    private void finish(Match match, String message, boolean returnPlayers) { finish(match, message, returnPlayers, null); }

    private void finish(Match match, String message, boolean returnPlayers, Team winner) {
        if (match.finished) return; match.finished = true; msgAll(match, message);
        if (match.board != null) { BridgeBoard.close(match.board); match.board = null; }
        if (match.bossBar != null) match.bossBar.removeAll();
        match.arena.busy = false; resetArena(match.arena);
        Map<UUID,String> origins = new HashMap<>();
        for (UUID id : match.players) {
            matches.remove(id); origins.put(id, returnServers.getOrDefault(id, getConfig().getString("default-return-server", "lobby")));
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            p.getInventory().clear(); p.getInventory().setArmorContents(null); p.getInventory().setItemInOffHand(null);
            if (returnPlayers) { sendBridgeState(p, "CLEAR"); }
        }
        if (!returnPlayers) { for (UUID id : match.players) { Player p=Bukkit.getPlayer(id); if (p!=null) connect(p, origins.get(id)); } return; }
        Map<UUID,Long> earned = rewardWinner(match, winner);
        recordStats(match, winner, earned);
        PostMatch post = new PostMatch(match.mode, origins, winner, match.teams);
        post.ethers.putAll(earned); post.red = match.score.get(Team.RED); post.blue = match.score.get(Team.BLUE);
        for (UUID id : match.players) { Player p=Bukkit.getPlayer(id); if (p != null) { post.players.add(id); postMatches.put(id, post); showPostMatch(p, post); } }
        post.task = Bukkit.getScheduler().runTaskLater(this, () -> endPostMatch(post), 200L);
    }

    private void showPostMatch(Player player, PostMatch post) {
        // Minecraft esconde hotbar no SPECTATOR. Adventure + voo simula espectador
        // e mantém os dois botões visíveis.
        player.setGameMode(GameMode.ADVENTURE); player.setAllowFlight(true); player.setFlying(true); player.setInvulnerable(true);
        boolean won = post.winner != null && post.winner == postTeam(player, post);
        announceResult(player, post, won);
        player.getInventory().setItem(0, menuItem(Material.NETHER_STAR, "§aJogar novamente"));
        player.getInventory().setItem(8, menuItem(Material.BARRIER, "§cSair"));
    }

    private Team postTeam(Player player, PostMatch post) {
        return post.playerTeams.get(player.getUniqueId());
    }

    private ItemStack menuItem(Material material, String name) { ItemStack item=new ItemStack(material); ItemMeta meta=item.getItemMeta(); meta.setDisplayName(name); item.setItemMeta(meta); return item; }

    private void resetAfterFall(Match match, Player p) {
        if (match.finished) return;
        if (p != null) { Team team=match.teams.get(p.getUniqueId()); preparePlayer(p,team); teleport(p,spawn(match.arena,team)); }
    }

    private void endPostMatch(PostMatch post) {
        if (post.task != null) post.task.cancel();
        for (UUID id : new ArrayList<>(post.players)) {
            postMatches.remove(id); Player p=Bukkit.getPlayer(id); if (p != null) { p.getInventory().clear(); p.setGameMode(GameMode.SURVIVAL); connect(p, post.origins.getOrDefault(id, "lobby")); }
        }
        post.players.clear();
    }

    private boolean leaveUniversal(Player player) {
        if (matchmaking == null || !matchmaking.isQueued(player.getUniqueId())) return false;
        String target=returnServers.getOrDefault(player.getUniqueId(), getConfig().getString("default-return-server", "lobby"));
        matchmaking.leave(player); connect(player, target); return true;
    }

    /** Sorteia o prêmio de Éter dos vencedores e devolve quanto cada um recebeu (vazio se ninguém ganhou). */
    private Map<UUID,Long> rewardWinner(Match match, Team winner) {
        Map<UUID,Long> earned = new HashMap<>();
        if (match.casual || winner == null || Math.random() > getConfig().getDouble("rewards.ether-chance", 0.01)) return earned;
        long amount=Math.max(1, getConfig().getLong("rewards.ether-amount", 1));
        try {
            Class<?> type=Class.forName("net.redeorbit.admin.EthersService");
            Object service=Bukkit.getServicesManager().load(type);
            if (service == null) return earned;
            java.lang.reflect.Method deposit=type.getMethod("deposit", UUID.class, long.class);
            for (UUID id : match.players) if (match.teams.get(id)==winner && Boolean.TRUE.equals(deposit.invoke(service,id,amount))) earned.put(id, amount);
        } catch (ReflectiveOperationException ignored) { getLogger().warning("Não foi possível carregar o serviço de Éteres."); }
        return earned;
    }

    /** Soma a partida nas estatísticas. Sem vencedor (partida encerrada) ninguém ganha vitória nem derrota. */
    private void recordStats(Match match, Team winner, Map<UUID,Long> earned) {
        long seconds = Math.max(0, (System.currentTimeMillis() - match.startedAt) / 1000);
        for (UUID id : match.players) {
            Player p = Bukkit.getPlayer(id);
            String name = p != null ? p.getName() : Bukkit.getOfflinePlayer(id).getName();
            if (name == null) name = id.toString().substring(0, 8);
            boolean win = winner != null && match.teams.get(id) == winner;
            BridgeRanks.Rank before = BridgeRanks.of(stats.of(id).wins());
            BridgeStats.Totals now = stats.record(id, name, win, winner != null && !match.casual, earned.getOrDefault(id, 0L), seconds);
            BridgeRanks.Rank after = BridgeRanks.of(now.wins());
            if (after.wins() > before.wins()) promotions.put(id, after);
            if (winner != null && !match.casual) recordGlobalResult(id, name, win);
        }
    }

    /** Soma a vitória ou a derrota nas estatísticas globais da rede (OrbitStats, MariaDB). Sem o plugin, não faz nada. */
    private void recordGlobalResult(UUID id, String name, boolean win) {
        var plugin = Bukkit.getPluginManager().getPlugin("OrbitStats");
        if (plugin == null || !plugin.isEnabled()) return;
        String method = win ? "recordMinigameWin" : "recordMinigameLoss";
        try { plugin.getClass().getMethod(method, UUID.class, String.class).invoke(plugin, id, name); }
        catch (ReflectiveOperationException e) { getLogger().warning("Não consegui registrar o resultado no OrbitStats: " + e.getMessage()); }
    }

    /** Título, som e resumo no chat do fim da partida. Mostra os Éteres quando o jogador ganhou. */
    private void announceResult(Player player, PostMatch post, boolean won) {
        var mini = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage();
        long ether = post.ethers.getOrDefault(player.getUniqueId(), 0L);
        Team mine = post.playerTeams.get(player.getUniqueId());
        int mineScore = mine == Team.BLUE ? post.blue : post.red, theirs = mine == Team.BLUE ? post.red : post.blue;
        String score = "<gray>Placar <white>" + mineScore + " <gray>x <white>" + theirs;
        String sub = won && ether > 0 ? score + "  <light_purple>✦ +" + ether + (ether == 1 ? " Éter" : " Éteres") : score;
        String title = won ? "<gradient:#FFD700:#FFA500><bold>✦ VITÓRIA ✦</bold></gradient>" : "<red><bold>DERROTA</bold>";
        player.showTitle(net.kyori.adventure.title.Title.title(mini.deserialize(title), mini.deserialize(sub),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(250), java.time.Duration.ofSeconds(4), java.time.Duration.ofMillis(750))));
        if (won) {
            player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            Bukkit.getScheduler().runTaskLater(this, () -> { if (player.isOnline()) player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f); }, 12L);
        } else {
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_WITHER_HURT, 0.6f, 0.7f);
            Bukkit.getScheduler().runTaskLater(this, () -> { if (player.isOnline()) player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_ANVIL_LAND, 0.6f, 0.6f); }, 10L);
        }
        BridgeStats.Totals t = stats.of(player.getUniqueId());
        BridgeRanks.Rank promoted = promotions.remove(player.getUniqueId());
        msg(player, "<dark_gray>▪ " + (won ? "<gold><bold>VITÓRIA" : "<red><bold>DERROTA") + " <dark_gray>• <gray>Placar <white>" + mineScore + " x " + theirs);
        if (won && ether > 0) msg(player, "<dark_gray>▪ <light_purple>Você recebeu <white>" + ether + (ether == 1 ? " Éter" : " Éteres") + " <light_purple>por vencer!");
        if (promoted != null) {
            msg(player, "<dark_gray>▪ <gold><bold>RANK NOVO! <gray>Você agora é " + promoted.mini() + "<gray>.");
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1f);
        }
        msg(player, "<dark_gray>▪ <gray>Vitórias: <green>" + t.wins() + " <dark_gray>• <gray>Derrotas: <red>" + t.losses() + " <dark_gray>• <gray>Tempo: <white>" + BridgeStats.duration(t.playSeconds()));
    }

    /** %orbitbridge_rank% (prefixo colorido), _rank_name, _wins, _losses, _wins_to_next */
    private static final class BridgeRankExpansion extends PlaceholderExpansion {
        private final OrbitTheBridge plugin;
        BridgeRankExpansion(OrbitTheBridge plugin) { this.plugin = plugin; }
        @Override public String getIdentifier() { return "orbitbridge"; }
        @Override public String getAuthor() { return "RedeOrbit"; }
        @Override public String getVersion() { return plugin.getDescription().getVersion(); }
        @Override public boolean persist() { return true; }
        @Override public String onPlaceholderRequest(Player player, String params) {
            if (player == null) return "";
            BridgeStats.Totals t = plugin.stats.of(player.getUniqueId());
            return switch (params.toLowerCase(Locale.ROOT)) {
                case "rank" -> BridgeRanks.of(t.wins()).tag();
                case "rank_name" -> BridgeRanks.of(t.wins()).name();
                case "rank_mini" -> "<" + BridgeRanks.of(t.wins()).color() + ">[" + BridgeRanks.of(t.wins()).name() + "]</" + BridgeRanks.of(t.wins()).color() + "> ";
                case "wins" -> String.valueOf(t.wins());
                case "losses" -> String.valueOf(t.losses());
                case "wins_to_next" -> { BridgeRanks.Rank n = BridgeRanks.next(t.wins()); yield n == null ? "0" : String.valueOf(n.wins() - t.wins()); }
                default -> null;
            };
        }
    }

    private void connect(Player player, String server) {
        try { ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes); out.writeUTF("Connect"); out.writeUTF(server); player.sendPluginMessage(this, "BungeeCord", bytes.toByteArray()); } catch (IOException ex) { msg(player, "<red>Não foi possível retornar ao servidor anterior."); }
    }

    private void sendBridgeState(Player player, String state) {
        try { ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes); out.writeUTF(state); player.sendPluginMessage(this, "orbit:bridge-state", bytes.toByteArray()); } catch (IOException ignored) { }
    }

    private void updateScore(Match match) {
        if (match.bossBar == null) return;
        int red = match.score.get(Team.RED), blue = match.score.get(Team.BLUE);
        if (BridgeBoard.available()) {
            List<Player> viewers = new ArrayList<>(), reds = new ArrayList<>(), blues = new ArrayList<>();
            for (UUID id : match.players) { Player p = Bukkit.getPlayer(id); if (p == null) continue; viewers.add(p); (match.teams.get(id) == Team.RED ? reds : blues).add(p); }
            match.board = BridgeBoard.update(match.board, viewers, reds, blues, red, blue, Math.min(1.0, (red + blue) / (double) (maxScore * 2)));
            match.bossBar.removeAll();
            return;
        }
        match.bossBar.setTitle(ChatColor.RED + "VERMELHO " + red + "     " + ChatColor.DARK_GRAY + "|     " + ChatColor.BLUE + "AZUL " + blue);
        match.bossBar.setProgress(Math.min(1.0, Math.max(0.05, (red + blue) / (double) (maxScore * 2))));
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { }
    @EventHandler public void onInteract(PlayerInteractEvent event) {
        Player player=event.getPlayer(); UUID id=player.getUniqueId(); ItemStack item=event.getItem();
        if (postMatches.containsKey(id) && (event.getAction()==Action.RIGHT_CLICK_AIR || event.getAction()==Action.RIGHT_CLICK_BLOCK || event.getAction()==Action.LEFT_CLICK_AIR || event.getAction()==Action.LEFT_CLICK_BLOCK)) {
            event.setCancelled(true);
            if (item == null || (item.getType() != Material.NETHER_STAR && item.getType() != Material.BARRIER)) return;
            PostMatch post=postMatches.remove(id); if(post!=null){post.players.remove(id); player.getInventory().clear(); player.setGameMode(GameMode.SURVIVAL); if(item.getType()==Material.NETHER_STAR){ matchmaking.join(player,"bridge",post.mode); } else connect(player,post.origins.getOrDefault(id,"lobby")); } return;
        }
        if (matchmaking != null && matchmaking.isQueued(id)) {
            if (event.getAction()!=Action.RIGHT_CLICK_AIR && event.getAction()!=Action.RIGHT_CLICK_BLOCK && event.getAction()!=Action.LEFT_CLICK_AIR && event.getAction()!=Action.LEFT_CLICK_BLOCK) return;
            if (item != null && item.getType()==Material.OAK_DOOR) { event.setCancelled(true); leaveUniversal(player); } return;
        }
        if (!queued.containsKey(id)) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK
                && event.getAction() != Action.LEFT_CLICK_AIR && event.getAction() != Action.LEFT_CLICK_BLOCK) return;
        if (item == null || item.getType() != Material.OAK_DOOR || !isLeaveItem(item)) return;
        event.setCancelled(true);
        leaveWaiting(event.getPlayer());
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { UUID id=event.getPlayer().getUniqueId(); PostMatch post=postMatches.remove(id); if(post!=null){post.players.remove(id);return;} if (matchmaking != null && matchmaking.isQueued(id)) { matchmaking.leave(event.getPlayer()); return; } if (queued.containsKey(id)) leaveWaiting(event.getPlayer()); else leave(event.getPlayer()); }
    @EventHandler public void onDeath(PlayerDeathEvent event) { Match match=matches.get(event.getEntity().getUniqueId()); if(match!=null){event.setKeepInventory(false);event.getDrops().clear();Bukkit.getScheduler().runTask(this,()->{if(event.getEntity().isOnline()&&matches.get(event.getEntity().getUniqueId())==match)event.getEntity().spigot().respawn();});} }
    @EventHandler public void onRespawn(PlayerRespawnEvent event) { Match match = matches.get(event.getPlayer().getUniqueId()); if (match != null) { Team team = match.teams.get(event.getPlayer().getUniqueId()); event.setRespawnLocation(spawn(match.arena, team)); Bukkit.getScheduler().runTask(this, () -> { if (matches.get(event.getPlayer().getUniqueId()) == match) { preparePlayer(event.getPlayer(), team); teleport(event.getPlayer(), spawn(match.arena, team)); } }); } }
    @EventHandler public void onMove(PlayerMoveEvent event) {
        QueueEntry entry = queued.get(event.getPlayer().getUniqueId());
        if (entry != null) { QueueSession session = queueSessions.get(entry.sessionId); if (session != null && !insideWaiting(event.getTo(), session)) teleportWaiting(event.getPlayer(), session, session.players.indexOf(event.getPlayer().getUniqueId())); return; }
        Match match = matches.get(event.getPlayer().getUniqueId()); if (match == null || match.finished || match.scoring) return;
        Player p = event.getPlayer(); Arena a = match.arena; Location to = event.getTo();
        if (to.getY() < a.min.getY() - 3) { resetAfterFall(match,p); return; }
        if (isGoal(to, a.redGoals)) score(match, Team.BLUE); else if (isGoal(to, a.blueGoals)) score(match, Team.RED);
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=false) public void onBreak(BlockBreakEvent event) { Match match=matches.get(event.getPlayer().getUniqueId()); if(match==null)return; String id=key(event.getBlock()); event.setCancelled(!inside(event.getBlock().getLocation(),match.arena)||!match.placedBlocks.remove(id)); }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=false) public void onPlace(BlockPlaceEvent event) { Match match=matches.get(event.getPlayer().getUniqueId()); if(match==null)return; boolean allowed=inside(event.getBlock().getLocation(),match.arena)&&!nearGoal(event.getBlock().getLocation(),match.arena); event.setCancelled(!allowed); if(allowed)match.placedBlocks.add(key(event.getBlock())); }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=false) public void onWaitingDamage(EntityDamageEvent event) { if (event.getEntity() instanceof Player p && (queued.containsKey(p.getUniqueId()) || (matchmaking != null && matchmaking.isQueued(p.getUniqueId())))) event.setCancelled(true); }
    @EventHandler public void onSpectatorDamage(EntityDamageEvent event) { if(event.getEntity() instanceof Player p && postMatches.containsKey(p.getUniqueId())) event.setCancelled(true); }

    private boolean isGoal(Location location, Set<String> goals) { return location != null && goals.contains(key(location.getBlock())); }
    private boolean nearGoal(Location location, Arena arena) {
        double radius=Math.max(0, getConfig().getDouble("goal-build-protection-radius",4.0)), squared=radius*radius;
        return nearGoal(location,arena.redGoals,squared)||nearGoal(location,arena.blueGoals,squared);
    }
    private boolean nearGoal(Location location, Set<String> goals, double squared) {
        for(String value:goals){String[] p=value.split(":");if(p.length!=3)continue;try{double dx=location.getX()-(Integer.parseInt(p[0])+0.5),dy=location.getY()-(Integer.parseInt(p[1])+0.5),dz=location.getZ()-(Integer.parseInt(p[2])+0.5);if(dx*dx+dy*dy+dz*dz<=squared)return true;}catch(NumberFormatException ignored){}}
        return false;
    }
    private boolean insideWaiting(Location location, QueueSession session) {
        if (location == null || !location.getWorld().equals(session.center.getWorld())) return false;
        if (session.template == null) {
            return Math.abs(location.getBlockX() - session.center.getBlockX()) <= 4
                    && Math.abs(location.getBlockY() - session.center.getBlockY()) <= 4
                    && Math.abs(location.getBlockZ() - session.center.getBlockZ()) <= 3;
        }
        int anchorX = session.template.spawn.getBlockX();
        int anchorY = session.template.spawn.getBlockY();
        int anchorZ = session.template.spawn.getBlockZ();
        int dx = location.getBlockX() - session.center.getBlockX() + anchorX;
        int dy = location.getBlockY() - session.center.getBlockY() + anchorY;
        int dz = location.getBlockZ() - session.center.getBlockZ() + anchorZ;
        return dx >= Math.min(session.template.min.getBlockX(), session.template.max.getBlockX())
                && dx <= Math.max(session.template.min.getBlockX(), session.template.max.getBlockX())
                && dy >= Math.min(session.template.min.getBlockY(), session.template.max.getBlockY())
                && dy <= Math.max(session.template.min.getBlockY(), session.template.max.getBlockY())
                && dz >= Math.min(session.template.min.getBlockZ(), session.template.max.getBlockZ())
                && dz <= Math.max(session.template.min.getBlockZ(), session.template.max.getBlockZ());
    }
    private Team opposite(Team team) { return team == Team.RED ? Team.BLUE : Team.RED; }
    private Location spawn(Arena arena, Team team) { return team == Team.RED ? arena.redSpawn : arena.blueSpawn; }
    private boolean inside(Location location, Arena arena) { return arena.min != null && arena.max != null && location.getWorld().equals(arena.world) && location.getBlockX() >= Math.min(arena.min.getBlockX(), arena.max.getBlockX()) && location.getBlockX() <= Math.max(arena.min.getBlockX(), arena.max.getBlockX()) && location.getBlockY() >= Math.min(arena.min.getBlockY(), arena.max.getBlockY()) && location.getBlockY() <= Math.max(arena.min.getBlockY(), arena.max.getBlockY()) && location.getBlockZ() >= Math.min(arena.min.getBlockZ(), arena.max.getBlockZ()) && location.getBlockZ() <= Math.max(arena.min.getBlockZ(), arena.max.getBlockZ()); }
    private void teleport(Player player, Location location) { if (location != null) player.teleport(location.clone().add(0.5, 0, 0.5)); }
    private void msg(Player player, String text) { player.sendMessage(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(text)); }
    private void msgAll(Match match, String text) { for (UUID id : match.players) { Player p = Bukkit.getPlayer(id); if (p != null) msg(p, text); } }

    private void capture(Arena arena) { if (arena.min == null || arena.max == null || !arena.baseline.isEmpty()) return; forEachBlock(arena, block -> arena.baseline.put(key(block), block.getBlockData().getAsString())); }
    private void resetArena(Arena arena) { if (arena.baseline.isEmpty()) capture(arena); for (Map.Entry<String,String> entry : arena.baseline.entrySet()) { String[] parts = entry.getKey().split(":"); Block block = arena.world.getBlockAt(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])); block.setBlockData(Bukkit.createBlockData(entry.getValue()), false); } for (Entity entity : arena.world.getEntities()) if (!(entity instanceof Player)) entity.remove(); }
    private void forEachBlock(Arena arena, java.util.function.Consumer<Block> consumer) { int minX=Math.min(arena.min.getBlockX(),arena.max.getBlockX()), maxX=Math.max(arena.min.getBlockX(),arena.max.getBlockX()), minY=Math.min(arena.min.getBlockY(),arena.max.getBlockY()), maxY=Math.max(arena.min.getBlockY(),arena.max.getBlockY()), minZ=Math.min(arena.min.getBlockZ(),arena.max.getBlockZ()), maxZ=Math.max(arena.min.getBlockZ(),arena.max.getBlockZ()); for(int x=minX;x<=maxX;x++)for(int y=minY;y<=maxY;y++)for(int z=minZ;z<=maxZ;z++)consumer.accept(arena.world.getBlockAt(x,y,z)); }
    private String key(Block block) { return block.getX()+":"+block.getY()+":"+block.getZ(); }

    private boolean admin(Player p, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("jaula")) return waitingTemplateCommand(p, args);
        if (args.length == 2 && args[0].equalsIgnoreCase("arena") && args[1].equalsIgnoreCase("espera")) {
            setWaitingSpawn(p);
            return true;
        }

    /* private boolean waitingTemplateCommand(Player player, String[] args) {
        if (args.length < 3) {
            msg(player, "<yellow>Use: /bridgeadmin jaula <pos1|pos2|spawn|info> <id>");
            return true;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        String id = args[2].toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_-]{1,32}")) {
            msg(player, "<red>ID inválido. Use letras minúsculas, números, _ ou -.");
            return true;
        }
        if (action.equals("info")) {
            WaitingTemplate template = waitingTemplates.get(id);
            msg(player, template == null
                    ? "<yellow>Jaula não encontrada: " + id
                    : "<aqua>Jaula " + id + " | mundo: " + template.world.getName() + " | tamanho: " + template.width() + "x" + template.height() + "x" + template.depth());
            return true;
        }
        if (!Set.of("pos1", "pos2", "spawn").contains(action)) {
            msg(player, "<yellow>Use pos1, pos2, spawn ou info.");
            return true;
        }
        String path = "waiting.templates." + id;
        getConfig().set(path + ".world", player.getWorld().getName());
        getConfig().set(path + "." + action, vector(player.getLocation()));
        saveConfig();
        loadWaitingTemplates();
        msg(player, "<green>Jaula " + id + " atualizada: " + action + ".");
        if (action.equals("spawn")) msg(player, "<gray>Esse ponto será usado como âncora da cópia da jaula.");
        return true;
    } */
        if (args.length < 3 || !args[0].equalsIgnoreCase("arena")) { msg(p, "<yellow>/bridge espera ou /bridge arena create|pos1|pos2|spawn|goal|snapshot|info"); return true; }
        String op=args[1].toLowerCase(Locale.ROOT), id=args[2]; Arena a=arenas.get(id);
        if (op.equals("create")) { String worldName=args.length>3?args[3]:"bridge_arena_"+id; World world=Bukkit.getWorld(worldName); if(world==null)world=Bukkit.createWorld(new WorldCreator(worldName).generator(new VoidGenerator())); a=new Arena(id,world); arenas.put(id,a); getConfig().set("arenas."+id+".world",worldName); saveConfig(); msg(p,"<green>Arena criada: "+id); return true; }
        if(a==null){msg(p,"<red>Arena não encontrada.");return true;}
        switch(op){case "pos1"->a.min=p.getLocation().getBlock().getLocation();case "pos2"->a.max=p.getLocation().getBlock().getLocation();case "spawn"->{if(args.length<4){msg(p,"<red>Use red ou blue.");return true;}setLocation("arenas."+id+"."+args[3].toLowerCase(Locale.ROOT)+".spawn",p.getLocation());if(args[3].equalsIgnoreCase("red"))a.redSpawn=p.getLocation();else a.blueSpawn=p.getLocation();}case "goal"->{if(args.length<4){msg(p,"<red>Use red ou blue.");return true;}Block target=p.getTargetBlockExact(8);if(target==null){msg(p,"<red>Mire para um bloco de portal do End.");return true;}setLocation("arenas."+id+"."+args[3].toLowerCase(Locale.ROOT)+".goal",target.getLocation());if(args[3].equalsIgnoreCase("red"))a.redGoal=target.getLocation();else a.blueGoal=target.getLocation();if(target.getType()!=Material.END_PORTAL)msg(p,"<yellow>Atenção: bloco marcado não é END_PORTAL.");}case "snapshot"->a.baseline.clear();case "info"->{msg(p,"<aqua>Arena "+id+" | mundo: "+a.world.getName()+" | pronta: "+a.ready());return true;}default->{msg(p,"<yellow>Use pos1, pos2, spawn, goal ou snapshot.");return true;}}
        refreshGoals(a); getConfig().set("arenas."+id+".min", vector(a.min));getConfig().set("arenas."+id+".max",vector(a.max));saveConfig();if(op.equals("snapshot"))capture(a);msg(p,"<green>Arena atualizada.");return true;
    }
    private boolean waitingTemplateCommand(Player player, String[] args) {
        if (args.length < 3) {
            msg(player, "<yellow>Use: /bridgeadmin jaula <pos1|pos2|spawn|info> <id>");
            return true;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        String id = args[2].toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_-]{1,32}")) {
            msg(player, "<red>ID inválido. Use letras minúsculas, números, _ ou -.");
            return true;
        }
        if (action.equals("info")) {
            WaitingTemplate template = waitingTemplates.get(id);
            msg(player, template == null
                    ? "<yellow>Jaula não encontrada: " + id
                    : "<aqua>Jaula " + id + " | mundo: " + template.world.getName() + " | tamanho: " + template.width() + "x" + template.height() + "x" + template.depth());
            return true;
        }
        if (!Set.of("pos1", "pos2", "spawn").contains(action)) {
            msg(player, "<yellow>Use pos1, pos2, spawn ou info.");
            return true;
        }
        String path = "waiting.templates." + id;
        getConfig().set(path + ".world", player.getWorld().getName());
        getConfig().set(path + "." + action, vector(player.getLocation()));
        saveConfig();
        loadWaitingTemplates();
        msg(player, "<green>Jaula " + id + " atualizada: " + action + ".");
        if (action.equals("spawn")) msg(player, "<gray>Esse ponto será usado como âncora da cópia da jaula.");
        return true;
    }

    private Map<String,Object> vector(Location l){if(l==null)return Map.of();return Map.of("world",l.getWorld().getName(),"x",l.getBlockX(),"y",l.getBlockY(),"z",l.getBlockZ());}
    private void setLocation(String path,Location l){getConfig().set(path,vector(l));saveConfig();}
    private void setWaitingSpawn(Player player){msg(player,"<yellow>Comando legado: sessões agora usam mundos temporários. Configure a jaula com /bridgeadmin jaula pos1|pos2|spawn default.");}
    private Location readLocation(String path,World fallback){if(!getConfig().isConfigurationSection(path))return null;String worldName=getConfig().getString(path+".world",fallback.getName());World world=Bukkit.getWorld(worldName);if(world==null)world=fallback;return new Location(world,getConfig().getInt(path+".x"),getConfig().getInt(path+".y"),getConfig().getInt(path+".z"));}
    private void status(Player p){msg(p,"<light_purple>The Bridge <gray>| <white>Fila 1v1: "+queued.values().stream().filter(q->q.mode.equals("1v1")).count()+" <gray>| <white>Fila 2v2: "+queued.values().stream().filter(q->q.mode.equals("2v2")).count());}
    private void leave(Player p){UUID id=p.getUniqueId();PostMatch post=postMatches.remove(id);if(post!=null){post.players.remove(id);p.getInventory().clear();p.setGameMode(GameMode.SURVIVAL);connect(p,post.origins.getOrDefault(id,"lobby"));return;}if(queued.remove(id)!=null){msg(p,"<gray>Você saiu da fila.");return;}Match m=matches.get(id);if(m!=null)finish(m,"<yellow>Partida encerrada: jogador saiu.",true);}
    private void saveArena(Arena a){getConfig().set("arenas."+a.id+".min",vector(a.min));getConfig().set("arenas."+a.id+".max",vector(a.max));saveConfig();}

    private static final class BridgeExpansion extends PlaceholderExpansion {
        private final OrbitTheBridge plugin;
        /** A expansão "orbit" é do OrbitAdmin (ícone de voz, modo, kills...); registrar outra com o mesmo nome a substituía. As demais chaves vão para ela. */
        private final PlaceholderExpansion delegate;
        BridgeExpansion(OrbitTheBridge plugin) {
            this.plugin = plugin;
            PlaceholderExpansion existing = null;
            try { existing = me.clip.placeholderapi.PlaceholderAPIPlugin.getInstance().getLocalExpansionManager().getExpansion("orbit"); } catch (Throwable ignored) { }
            this.delegate = existing;
        }
        @Override public String getIdentifier() { return "orbit"; }
        @Override public boolean persist() { return true; }
        @Override public String getAuthor() { return "RedeOrbit"; }
        @Override public String getVersion() { return plugin.getDescription().getVersion(); }
        @Override public String onPlaceholderRequest(Player player, String params) {
            String key = params.toLowerCase(Locale.ROOT);
            if (key.equals("bridge_queue_1v1")) return String.valueOf(plugin.queueCount("1v1"));
            if (key.equals("bridge_queue_2v2")) return String.valueOf(plugin.queueCount("2v2"));
            String queued = plugin.queuePlayer(key);
            if (queued != null) return queued;
            return delegate == null ? null : delegate.onRequest(player, params);
        }
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args){if(args.length==1)return List.of("fila","sair","status","espera","arena","jaula");if(args.length==2&&args[0].equalsIgnoreCase("fila"))return List.of("1v1","2v2");if(args.length==2&&args[0].equalsIgnoreCase("arena"))return List.of("espera","create","pos1","pos2","spawn","goal","snapshot","info");if(args.length==2&&args[0].equalsIgnoreCase("jaula"))return List.of("pos1","pos2","spawn","info");if(args.length==3&&args[0].equalsIgnoreCase("arena"))return new ArrayList<>(arenas.keySet());if(args.length==3&&args[0].equalsIgnoreCase("jaula"))return new ArrayList<>(waitingTemplates.keySet());if(args.length==4&&Set.of("spawn","goal").contains(args[1].toLowerCase(Locale.ROOT)))return List.of("red","blue");return List.of();}

    private static final class Arena { final String id; final World world; Location min,max,redSpawn,blueSpawn,redGoal,blueGoal; boolean busy; final Set<String> redGoals=new HashSet<>(),blueGoals=new HashSet<>(); final Map<String,String> baseline=new HashMap<>(); Arena(String id,World world){this.id=id;this.world=world;} boolean ready(){return world!=null&&min!=null&&max!=null&&redSpawn!=null&&blueSpawn!=null&&redGoal!=null&&blueGoal!=null;} }
    private void leaveWaiting(Player p) { UUID id = p.getUniqueId(); QueueEntry entry = queued.remove(id); if (entry == null || entry.sessionId == null) return; QueueSession session = queueSessions.get(entry.sessionId); if (session != null) { session.players.remove(id); if (session.players.isEmpty()) removeWaitingSession(session); else { session.countdownStarted = false; if (session.task != null) session.task.cancel(); updateWaitingStatus(session); } } restoreQueueInventory(p, entry); msg(p, "<gray>Você saiu da fila."); }
    private void giveLeaveItem(Player player) { ItemStack item = new ItemStack(Material.OAK_DOOR); ItemMeta meta = item.getItemMeta(); meta.setDisplayName("§cSair da fila"); item.setItemMeta(meta); player.getInventory().setItem(8, item); }
    private boolean isLeaveItem(ItemStack item) { ItemMeta meta = item.getItemMeta(); return meta != null && "§cSair da fila".equals(meta.getDisplayName()); }
    private void restoreQueueInventory(Player player, QueueEntry entry) { player.getInventory().setContents(cloneItems(entry.contents)); player.getInventory().setArmorContents(cloneItems(entry.armor)); player.getInventory().setItemInOffHand(entry.offhand == null ? null : entry.offhand.clone()); player.getInventory().setHeldItemSlot(entry.heldSlot); }
    private static ItemStack[] cloneItems(ItemStack[] items) { if (items == null) return new ItemStack[0]; ItemStack[] copy = new ItemStack[items.length]; for (int i = 0; i < items.length; i++) copy[i] = items[i] == null ? null : items[i].clone(); return copy; }
    private static final class QueueEntry { final UUID id; final String mode; final String sessionId; final ItemStack[] contents,armor; final ItemStack offhand; final int heldSlot; QueueEntry(UUID id,String mode){this(id,mode,null,null);} QueueEntry(UUID id,String mode,String sessionId){this(id,mode,sessionId,null);} QueueEntry(UUID id,String mode,String sessionId,Player player){this.id=id;this.mode=mode;this.sessionId=sessionId;this.contents=player==null?new ItemStack[0]:cloneItems(player.getInventory().getContents());this.armor=player==null?new ItemStack[0]:cloneItems(player.getInventory().getArmorContents());this.offhand=player==null?null:player.getInventory().getItemInOffHand().clone();this.heldSlot=player==null?0:player.getInventory().getHeldItemSlot();} }
    private static final class WaitingTemplate { final String id; final World world; final Location min,max,spawn; WaitingTemplate(String id,World world,Location min,Location max,Location spawn){this.id=id;this.world=world;this.min=min;this.max=max;this.spawn=spawn;} int width(){return Math.abs(max.getBlockX()-min.getBlockX())+1;} int height(){return Math.abs(max.getBlockY()-min.getBlockY())+1;} int depth(){return Math.abs(max.getBlockZ()-min.getBlockZ())+1;} }
    private static final class QueueSession { final String id,mode; final int needed,slot; final Location center; final WaitingTemplate template; final World instanceWorld; final String instanceWorldName; final List<UUID> players=new ArrayList<>(); final Map<String,String> snapshot=new HashMap<>(); BukkitTask task; int countdown; boolean countdownStarted; QueueSession(String id,String mode,int needed,Location center,int slot,WaitingTemplate template,String instanceWorldName){this.id=id;this.mode=mode;this.needed=needed;this.center=center;this.slot=slot;this.template=template;this.instanceWorld=center.getWorld();this.instanceWorldName=instanceWorldName;} }
    private enum Team { RED, BLUE }
    private static final class Match { final Arena arena; final String mode; final List<UUID> players; final Map<UUID,Team> teams=new HashMap<>(); final Set<String> placedBlocks=new HashSet<>(); final EnumMap<Team,Integer> score=new EnumMap<>(Team.class); BossBar bossBar; Object board; final long startedAt=System.currentTimeMillis(); boolean casual; boolean scoring,finished; Match(Arena arena,String mode,List<UUID> players){this.arena=arena;this.mode=mode;this.players=new ArrayList<>(players);score.put(Team.RED,0);score.put(Team.BLUE,0);} }
    private static final class PostMatch { final String mode; final Map<UUID,String> origins; final Team winner; final Map<UUID,Team> playerTeams; final Set<UUID> players=new LinkedHashSet<>(); final Map<UUID,Long> ethers=new HashMap<>(); int red,blue; BukkitTask task; PostMatch(String mode,Map<UUID,String> origins,Team winner,Map<UUID,Team> playerTeams){this.mode=mode;this.origins=origins;this.winner=winner;this.playerTeams=new HashMap<>(playerTeams);} }
    private static final class VoidGenerator extends org.bukkit.generator.ChunkGenerator { @Override public void generateNoise(org.bukkit.generator.WorldInfo worldInfo, Random random, int chunkX, int chunkZ, org.bukkit.generator.ChunkGenerator.ChunkData data) { } }
}
