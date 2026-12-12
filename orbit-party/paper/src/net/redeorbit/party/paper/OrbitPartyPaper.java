package net.redeorbit.party.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.redeorbit.party.common.Protocol;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Módulo Paper do Orbit Party. Não guarda Parties: o Velocity é a fonte da verdade.
 * Aqui ficam só as ações locais: encaminhar comandos, abrir diálogos, teleportar com validação e entrar na fila.
 */
public final class OrbitPartyPaper extends JavaPlugin implements Listener, PluginMessageListener, TabExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final List<String> SUBCOMMANDS = List.of("criar", "convidar", "aceitar", "recusar", "sair", "expulsar", "lider", "membros",
            "tp", "seguir", "reunir", "fila", "chat", "dissolver", "hud", "ajuda", "admin");
    private static final Set<String> NEEDS_PLAYER = Set.of("convidar", "invite", "aceitar", "accept", "recusar", "decline", "expulsar", "kick",
            "lider", "leader", "tp", "seguir", "follow");

    final Map<UUID, Protocol.Snapshot> cache = new ConcurrentHashMap<>();
    static final int PAGE_SIZE = 6;
    final Map<UUID, Integer> pages = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCombat = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastTeleport = new ConcurrentHashMap<>();
    private final Set<UUID> vanishSent = ConcurrentHashMap.newKeySet();
    private PartyDialogs dialogs;
    private TeleportGate gate;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getMessenger().registerOutgoingPluginChannel(this, Protocol.CHANNEL);
        getServer().getMessenger().registerIncomingPluginChannel(this, Protocol.CHANNEL, this);
        getServer().getPluginManager().registerEvents(this, this);
        gate = new TeleportGate(this);
        for (String name : List.of("party", "pc")) {
            var command = getCommand(name);
            if (command != null) { command.setExecutor(this); command.setTabCompleter(this); }
        }
        if (getServer().getPluginManager().isPluginEnabled("DialogEngine")) {
            try { dialogs = new PartyDialogs(this); }
            catch (Throwable error) { getLogger().warning("DialogEngine encontrado, mas a integração falhou: " + error); dialogs = null; }
        } else {
            getLogger().info("DialogEngine ausente: o painel usa o texto do Velocity.");
        }
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try { new PartyExpansion(this).register(); } catch (Throwable error) { getLogger().warning("PlaceholderAPI: " + error); }
        }
        long interval = Math.max(10L, getConfig().getLong("state.poll-ticks", 40L));
        Bukkit.getScheduler().runTaskTimer(this, this::pollVanish, interval, interval);
        getLogger().info("OrbitParty (Paper) ativo. Canal: " + Protocol.CHANNEL);
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterIncomingPluginChannel(this, Protocol.CHANNEL, this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, Protocol.CHANNEL);
        if (dialogs != null) dialogs.shutdown();
        cache.clear();
    }

    // ---------- mensagens ----------
    void tell(Player player, String miniMessage) { player.sendMessage(MM.deserialize("<dark_purple>✦ <light_purple>Party <dark_gray>» " + miniMessage)); }

    boolean send(Player player, byte[] payload) {
        if (!player.isOnline()) return false;
        player.sendPluginMessage(this, Protocol.CHANNEL, payload);
        return true;
    }

    // ---------- comandos ----------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Este comando é apenas para jogadores."); return true; }
        if (!player.hasPermission("orbitparty.use")) { tell(player, "<red>Você não tem permissão para usar a Party."); return true; }
        if (command.getName().equals("party") && args.length >= 1 && handleLocal(player, args)) return true;
        String text;
        if (command.getName().equals("pc")) {
            if (args.length == 0) { tell(player, "<gray>Use <white>/" + label + " <mensagem></white>."); return true; }
            if (muted(player)) { tell(player, "<red>Você está silenciado e não pode usar o chat da Party."); return true; }
            text = "chat " + String.join(" ", args);
        } else {
            if (args.length > 0 && (args[0].equalsIgnoreCase("chat") || args[0].equalsIgnoreCase("c")) && muted(player)) {
                tell(player, "<red>Você está silenciado e não pode usar o chat da Party."); return true;
            }
            text = String.join(" ", args);
        }
        try { send(player, Protocol.encodeCommand(text)); }
        catch (IOException error) { tell(player, "<red>Não foi possível falar com o proxy agora."); }
        return true;
    }


    // ---------- ações locais do painel desenhado (slots e paginação) ----------
    List<Protocol.OnlineInfo> visibleOnline(UUID id) {
        Protocol.Snapshot s = cache.get(id);
        List<Protocol.OnlineInfo> out = new ArrayList<>();
        if (s != null) for (Protocol.OnlineInfo o : s.online()) if (!o.inParty()) out.add(o);
        return out;
    }

    int pageCount(UUID id) { return Math.max(1, (visibleOnline(id).size() + PAGE_SIZE - 1) / PAGE_SIZE); }

    int currentPage(UUID id) { return Math.max(0, Math.min(pages.getOrDefault(id, 0), pageCount(id) - 1)); }

    /** Comandos internos do painel: /party pagina <prox|ant>, /party slot <convidar|membro> <n>. Retorna verdadeiro se tratou. */
    private boolean handleLocal(Player player, String[] args) {
        String sub = args[0].toLowerCase(Locale.ROOT);
        UUID id = player.getUniqueId();
        if (sub.equals("pagina") && args.length >= 2) {
            int page = currentPage(id) + (args[1].equalsIgnoreCase("ant") ? -1 : 1);
            pages.put(id, Math.max(0, Math.min(page, pageCount(id) - 1)));
            if (dialogs != null) dialogs.reopen(player);
            return true;
        }
        if (sub.equals("slot") && args.length >= 3) {
            int n;
            try { n = Integer.parseInt(args[2]) - 1; } catch (NumberFormatException e) { return true; }
            Protocol.Snapshot s = cache.get(id);
            if (args[1].equalsIgnoreCase("convidar")) {
                List<Protocol.OnlineInfo> list = visibleOnline(id);
                int index = currentPage(id) * PAGE_SIZE + n;
                if (n < 0 || n >= PAGE_SIZE || index >= list.size()) return true;
                try { send(player, Protocol.encodeCommand("convidar " + list.get(index).name())); } catch (IOException ignored) { }
                if (dialogs != null) Bukkit.getScheduler().runTaskLater(this, () -> dialogs.reopen(player), 10L);
            } else if (args[1].equalsIgnoreCase("membro") && s != null && s.hasParty() && dialogs != null) {
                List<Protocol.MemberInfo> all = s.members();
                if (n >= 0 && n < all.size() && !all.get(n).uuid().equals(id)) dialogs.openMember(player, all.get(n).name());
            }
            return true;
        }
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || command.getName().equals("pc")) return List.of();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBCOMMANDS) if (s.startsWith(prefix) && (!s.equals("admin") || player.hasPermission("orbitparty.admin"))) out.add(s);
        } else if (args.length == 2 && NEEDS_PLAYER.contains(args[0].toLowerCase(Locale.ROOT))) {
            Protocol.Snapshot snap = cache.get(player.getUniqueId());
            if (snap != null) {
                for (Protocol.OnlineInfo o : snap.online()) if (o.name().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(o.name());
                for (Protocol.MemberInfo m : snap.members()) if (m.name().toLowerCase(Locale.ROOT).startsWith(prefix) && !out.contains(m.name())) out.add(m.name());
            }
        } else if (args.length >= 2 && args[0].equalsIgnoreCase("hud")) {
            for (String s : List.of("on", "off", "compacto")) if (s.startsWith(prefix)) out.add(s);
        } else if (args.length >= 2 && args[0].equalsIgnoreCase("fila")) {
            for (String s : getConfig().getStringList("queue.suggestions")) if (s.startsWith(prefix)) out.add(s);
        }
        return out.size() > 50 ? out.subList(0, 50) : out;
    }

    // ---------- mensagens do Velocity ----------
    @Override
    public void onPluginMessageReceived(String channel, Player carrier, byte[] message) {
        if (!Protocol.CHANNEL.equals(channel)) return;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            byte type = in.readByte();
            switch (type) {
                case Protocol.S_SNAPSHOT -> {
                    Protocol.Snapshot snap = Protocol.readSnapshotBody(in);
                    // snapshots sem lista online (atualizações de Party) preservam a última lista conhecida
                    Protocol.Snapshot old = cache.get(carrier.getUniqueId());
                    if (snap.online().isEmpty() && old != null && !old.online().isEmpty())
                        snap = new Protocol.Snapshot(snap.partyId(), snap.leader(), snap.members(), snap.capacity(), old.online(), snap.hud());
                    cache.put(carrier.getUniqueId(), snap);
                    if (dialogs != null) dialogs.onSnapshot(carrier);
                }
                case Protocol.S_OPEN_UI -> {
                    String id = in.readUTF();
                    cache.put(carrier.getUniqueId(), Protocol.readSnapshotBody(in));
                    if (dialogs != null && id.startsWith("orbitparty:")) dialogs.open(carrier, id);
                    else send(carrier, Protocol.encodeCommand("membros"));
                }
                case Protocol.S_TELEPORT -> teleport(in.readUTF(), in.readUTF());
                case Protocol.S_QUEUE_JOIN -> {
                    String mode = in.readUTF(), queue = in.readUTF();
                    int n = in.readInt();
                    if (n < 1 || n > Protocol.MAX_MEMBERS_HARD_LIMIT) return;
                    List<Player> players = new ArrayList<>();
                    for (int i = 0; i < n; i++) { Player p = Bukkit.getPlayer(UUID.fromString(in.readUTF())); if (p != null) players.add(p); }
                    joinQueue(mode, queue, players);
                }
                default -> { }
            }
        } catch (IOException | IllegalArgumentException error) {
            getLogger().warning("Mensagem inválida do Velocity: " + error.getMessage());
        }
    }

    private void teleport(String requesterId, String targetId) {
        Player requester = Bukkit.getPlayer(UUID.fromString(requesterId));
        Player target = Bukkit.getPlayer(UUID.fromString(targetId));
        if (requester == null || target == null) return;
        String problem = gate.check(requester, target);
        if (problem != null) {
            tell(requester, "<red>" + problem);
            if (!requester.equals(target)) tell(target, "<yellow>O teleporte de " + requester.getName() + " foi cancelado: " + problem);
            return;
        }
        Location destination = target.getLocation().clone();
        requester.teleportAsync(destination).thenAccept(ok -> {
            if (ok) { lastTeleport.put(requester.getUniqueId(), System.currentTimeMillis()); tell(requester, "<green>Você foi até <white>" + target.getName() + "<green>."); }
            else tell(requester, "<red>O teleporte não pôde ser concluído.");
        });
    }

    private void joinQueue(String mode, String queue, List<Player> players) {
        if (players.isEmpty()) return;
        String pluginName = getConfig().getString("queue.handlers." + mode.toLowerCase(Locale.ROOT));
        Plugin handler = pluginName == null ? null : Bukkit.getPluginManager().getPlugin(pluginName);
        if (handler == null || !handler.isEnabled()) { for (Player p : players) tell(p, "<red>Esta modalidade não está disponível neste servidor."); return; }
        try {
            Object result = handler.getClass().getMethod("joinGroupQueue", List.class, String.class).invoke(handler, players, queue);
            if (!Boolean.TRUE.equals(result)) getLogger().info("Fila " + mode + ":" + queue + " recusou o grupo de " + players.size() + ".");
        } catch (ReflectiveOperationException error) {
            getLogger().warning("O plugin " + pluginName + " não aceita filas em grupo: " + error);
            for (Player p : players) tell(p, "<red>Não foi possível entrar na fila em grupo agora.");
        }
    }

    // ---------- eventos locais ----------
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try { send(player, new byte[] { Protocol.C_HELLO }); } catch (RuntimeException ignored) { }
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        cache.remove(id); lastCombat.remove(id); pages.remove(id); vanishSent.remove(id);
        if (dialogs != null) dialogs.forget(id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        long now = System.currentTimeMillis();
        if (event.getEntity() instanceof Player victim) lastCombat.put(victim.getUniqueId(), now);
        Object damager = event.getDamager();
        if (damager instanceof org.bukkit.entity.Projectile projectile && projectile.getShooter() instanceof Player shooter) damager = shooter;
        if (damager instanceof Player attacker && event.getEntity() instanceof Player) lastCombat.put(attacker.getUniqueId(), now);
    }

    boolean inCombat(UUID id) {
        Long last = lastCombat.get(id);
        return last != null && System.currentTimeMillis() - last < getConfig().getLong("teleport.combat-seconds", 15L) * 1000L;
    }

    long teleportCooldownLeftMs(UUID id) {
        Long last = lastTeleport.get(id);
        if (last == null) return 0;
        return Math.max(0, getConfig().getLong("teleport.cooldown-seconds", 10L) * 1000L - (System.currentTimeMillis() - last));
    }

    // ---------- moderação e invisibilidade (OrbitAdmin, por reflexão: se falhar, não bloqueia) ----------
    private Plugin admin() { return Bukkit.getPluginManager().getPlugin("OrbitAdmin"); }

    boolean muted(Player player) {
        Plugin admin = admin();
        if (admin == null) return false;
        try {
            var field = admin.getClass().getDeclaredField("moderationService");
            field.setAccessible(true);
            Object service = field.get(admin);
            if (service == null) return false;
            var method = service.getClass().getDeclaredMethod("isMuted", UUID.class);
            method.setAccessible(true);
            return Boolean.TRUE.equals(method.invoke(service, player.getUniqueId()));
        } catch (ReflectiveOperationException | RuntimeException ignored) { return false; }
    }

    private boolean vanished(Plugin admin, Player player) {
        try {
            var method = admin.getClass().getDeclaredMethod("isVanished", UUID.class);
            method.setAccessible(true);
            return Boolean.TRUE.equals(method.invoke(admin, player.getUniqueId()));
        } catch (ReflectiveOperationException | RuntimeException ignored) { return false; }
    }

    private void pollVanish() {
        Plugin admin = admin();
        if (admin == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean now = vanished(admin, p);
            boolean before = vanishSent.contains(p.getUniqueId());
            if (now == before) continue;
            try {
                send(p, Protocol.encodeState(now ? "VANISH" : "UNVANISH"));
                if (now) vanishSent.add(p.getUniqueId()); else vanishSent.remove(p.getUniqueId());
            } catch (IOException ignored) { }
        }
    }
}
