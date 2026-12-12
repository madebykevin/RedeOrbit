package net.redeorbit.party.velocity;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.redeorbit.party.common.Protocol;
import net.redeorbit.party.velocity.PartyService.Code;
import net.redeorbit.party.velocity.PartyService.PartyEvent;
import net.redeorbit.party.velocity.PartyService.PartyView;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Núcleo global da Orbit Party no Velocity. */
public final class OrbitPartyVelocity {
    static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.create("orbit", "party");
    private static final MinecraftChannelIdentifier BRIDGE_STATE = MinecraftChannelIdentifier.create("orbit", "bridge-state");
    private static final MinecraftChannelIdentifier BRIDGE_ORIGIN = MinecraftChannelIdentifier.create("orbit", "bridge");
    private static final Gson GSON = new Gson();

    final ProxyServer proxy;
    final Logger logger;
    private final Path dataDirectory;
    PartyConfig config = PartyConfig.defaults();
    PartyService service;
    private PartyStore store;
    private PartyCommands commands;

    final Map<UUID, String> activity = new ConcurrentHashMap<>();
    final Set<UUID> vanished = ConcurrentHashMap.newKeySet();
    final Map<UUID, String> names = new ConcurrentHashMap<>();
    final Map<UUID, String> hudPrefs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> chatLast = new ConcurrentHashMap<>();

    @Inject
    public OrbitPartyVelocity(ProxyServer proxy, Logger logger, @DataDirectory Path dataDirectory) {
        this.proxy = proxy;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent event) {
        reload();
        proxy.getChannelRegistrar().register(CHANNEL);
        proxy.getChannelRegistrar().register(BRIDGE_STATE);
        commands = new PartyCommands(this);
        proxy.getCommandManager().register(proxy.getCommandManager().metaBuilder("partyadmin").plugin(this).build(), new AdminConsoleCommand());
        proxy.getScheduler().buildTask(this, this::tickSecond).repeat(1, TimeUnit.SECONDS).schedule();
        proxy.getScheduler().buildTask(this, this::pushAllSnapshots).delay(30, TimeUnit.SECONDS).repeat(30, TimeUnit.SECONDS).schedule();
        logger.info("Orbit Party ativo: {} Party(s) restaurada(s).", service.allParties().size());
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent event) { saveNow(); }

    void reload() {
        try { config = PartyConfig.load(dataDirectory.resolve("config.properties")); }
        catch (IOException e) { logger.error("Não consegui ler config.properties; usando os padrões.", e); config = PartyConfig.defaults(); }
        if (service == null) {
            service = new PartyService(config.serviceSettings(), System::currentTimeMillis);
            store = new PartyStore(dataDirectory.resolve("parties.json"));
            service.setPersister(parties -> { try { store.save(parties); } catch (IOException e) { logger.error("Falha ao salvar Parties.", e); } });
            try { service.restore(store.load()); } catch (IOException e) { logger.error("Falha ao carregar Parties.", e); }
            loadMap("names.json", names);
            loadMap("hud.json", hudPrefs);
            service.setListener(this::render);
        } else {
            service.setSettings(config.serviceSettings());
        }
    }

    private void loadMap(String file, Map<UUID, String> target) {
        try {
            Path path = dataDirectory.resolve(file);
            if (!Files.exists(path)) return;
            Map<String, String> raw = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), new TypeToken<Map<String, String>>() { }.getType());
            if (raw != null) raw.forEach((k, v) -> { try { target.put(UUID.fromString(k), v); } catch (IllegalArgumentException ignored) { } });
        } catch (IOException | RuntimeException e) { logger.warn("Não consegui ler {}: {}", file, e.getMessage()); }
    }

    private void saveMap(String file, Map<UUID, String> source) {
        try {
            Files.createDirectories(dataDirectory);
            Map<String, String> raw = new java.util.HashMap<>();
            source.forEach((k, v) -> raw.put(k.toString(), v));
            Path tmp = dataDirectory.resolve(file + ".tmp");
            Files.writeString(tmp, GSON.toJson(raw), StandardCharsets.UTF_8);
            Files.move(tmp, dataDirectory.resolve(file), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { logger.warn("Não consegui salvar {}: {}", file, e.getMessage()); }
    }

    void saveHudPrefs() { saveMap("hud.json", hudPrefs); }

    private void saveNow() {
        try { store.save(service.allParties()); } catch (IOException e) { logger.error("Falha ao salvar Parties.", e); }
        saveMap("names.json", names);
    }

    // ---------- eventos do proxy ----------
    @Subscribe
    public void onLogin(PostLoginEvent event) {
        Player p = event.getPlayer();
        if (!p.getUsername().equals(names.put(p.getUniqueId(), p.getUsername()))) saveMap("names.json", names);
        service.markOnline(p.getUniqueId());
    }

    /** /bridge fila|queue 1v1|2v2 (e solo|duo): com Party, leva o pessoal junto. Sem Party, o comando segue normal. */
    @Subscribe
    public void onCommand(com.velocitypowered.api.event.command.CommandExecuteEvent event) {
        if (!(event.getCommandSource() instanceof Player p) || !event.getResult().isAllowed() || commands == null) return;
        String[] t = event.getCommand().trim().toLowerCase(Locale.ROOT).split("\\s+");
        if (t.length == 0 || !t[0].equals("bridge")) return;
        String queue = null;
        if (t.length == 2) queue = t[1].equals("solo") ? "1v1" : t[1].equals("duo") ? "2v2" : t[1];
        else if (t.length == 3 && (t[1].equals("fila") || t[1].equals("queue"))) queue = t[2].equals("solo") ? "1v1" : t[2].equals("duo") ? "2v2" : t[2];
        if (queue == null || !(queue.equals("1v1") || queue.equals("2v2"))) return;
        if (commands.groupQueue(p, "bridge", queue)) event.setResult(com.velocitypowered.api.event.command.CommandExecuteEvent.CommandResult.denied());
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        Player p = event.getPlayer();
        activity.remove(p.getUniqueId());
        vanished.remove(p.getUniqueId());
        chatLast.remove(p.getUniqueId());
        commands.onDisconnect(p);
        if (event.getLoginStatus() == DisconnectEvent.LoginStatus.CANCELLED_BY_USER_BEFORE_COMPLETE) return;
        service.markOffline(p.getUniqueId());
    }

    @Subscribe
    public void onServerPostConnect(ServerPostConnectEvent event) {
        Player p = event.getPlayer();
        activity.remove(p.getUniqueId());
        String server = p.getCurrentServer().map(c -> c.getServerInfo().getName()).orElse("");
        if (service.partyOf(p.getUniqueId()) != null) {
            PartyView v = service.partyOf(p.getUniqueId());
            for (UUID m : v.members()) proxy.getPlayer(m).ifPresent(o -> pushSnapshot(o, false));
        }
        pushSnapshot(p, true);
        commands.onArrival(p, server);
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        boolean party = CHANNEL.equals(event.getIdentifier());
        boolean bridgeState = BRIDGE_STATE.equals(event.getIdentifier());
        if (!party && !bridgeState) return;
        if (party) event.setResult(PluginMessageEvent.ForwardResult.handled()); // clientes nunca falam neste canal
        if (!(event.getSource() instanceof ServerConnection connection)) return;
        Player player = connection.getPlayer();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(event.getData()))) {
            if (bridgeState) { applyState(player, in.readUTF()); return; }
            byte type = in.readByte();
            switch (type) {
                case Protocol.C_COMMAND -> commands.execute(player, Msg.clean(in.readUTF(), 300));
                case Protocol.C_STATE -> applyState(player, in.readUTF());
                case Protocol.C_HELLO -> pushSnapshot(player, true);
                default -> logger.debug("Tipo de mensagem desconhecido de {}: {}", player.getUsername(), type);
            }
        } catch (IOException e) {
            logger.warn("Mensagem inválida de {} no canal da Party.", player.getUsername());
        }
    }

    private void applyState(Player player, String state) {
        String mapped = switch (state) {
            case "QUEUE", "LOCKED", "IN_QUEUE" -> "IN_QUEUE";
            case "MATCH", "IN_MATCH" -> "IN_MATCH";
            case "VANISH" -> { vanished.add(player.getUniqueId()); yield null; }
            case "UNVANISH" -> { vanished.remove(player.getUniqueId()); yield null; }
            default -> "";
        };
        if (mapped == null) return;
        String before = activity.get(player.getUniqueId());
        if (mapped.isEmpty()) activity.remove(player.getUniqueId()); else activity.put(player.getUniqueId(), mapped);
        if (!mapped.equals(before == null ? "" : before)) {
            PartyView v = service.partyOf(player.getUniqueId());
            if (v != null) for (UUID m : v.members()) proxy.getPlayer(m).ifPresent(o -> pushSnapshot(o, false));
        }
    }

    // ---------- estado exibido ----------
    String serverOf(UUID id) {
        return proxy.getPlayer(id).flatMap(Player::getCurrentServer).map(c -> c.getServerInfo().getName()).orElse("");
    }

    String stateOf(UUID id) {
        Player p = proxy.getPlayer(id).orElse(null);
        if (p == null || service.isOffline(id)) return "OFFLINE";
        String a = activity.get(id);
        if (a != null) return a;
        return p.getCurrentServer().isPresent() ? "ONLINE" : "TRANSFERRING";
    }

    String nameOf(UUID id) {
        return proxy.getPlayer(id).map(Player::getUsername).orElse(names.getOrDefault(id, id.toString().substring(0, 8)));
    }

    boolean allowed(Player p, String node) { return p.getPermissionValue(node) != com.velocitypowered.api.permission.Tristate.FALSE; }

    boolean isAdmin(CommandSource source) { return source.hasPermission("orbitparty.admin"); }

    Protocol.Snapshot snapshotFor(Player viewer, boolean withOnline) {
        PartyView v = service.partyOf(viewer.getUniqueId());
        List<Protocol.MemberInfo> members = new ArrayList<>();
        if (v != null) for (UUID m : v.members()) members.add(new Protocol.MemberInfo(m, nameOf(m), serverOf(m), stateOf(m), m.equals(v.leader())));
        List<Protocol.OnlineInfo> online = new ArrayList<>();
        if (withOnline) {
            boolean staff = viewer.hasPermission("orbitparty.admin");
            for (Player o : proxy.getAllPlayers()) {
                if (o.getUniqueId().equals(viewer.getUniqueId())) continue;
                if (vanished.contains(o.getUniqueId()) && !staff) continue;
                online.add(new Protocol.OnlineInfo(o.getUsername(), o.getCurrentServer().map(c -> c.getServerInfo().getName()).orElse(""),
                        v != null && v.isMember(o.getUniqueId())));
            }
            online.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        }
        return new Protocol.Snapshot(v == null ? null : v.id(), v == null ? null : v.leader(), members, config.maxMembers(), online,
                hudPrefs.getOrDefault(viewer.getUniqueId(), config.hudDefault()));
    }

    boolean pushSnapshot(Player p, boolean withOnline) {
        try {
            byte[] data = Protocol.encodeSnapshot(snapshotFor(p, withOnline));
            return p.getCurrentServer().map(c -> c.sendPluginMessage(CHANNEL, data)).orElse(false);
        } catch (IOException e) { return false; }
    }

    boolean openUi(Player p, String dialogId) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(Protocol.S_OPEN_UI);
            out.writeUTF(dialogId);
            Protocol.writeSnapshotBody(out, snapshotFor(p, true));
            return p.getCurrentServer().map(c -> c.sendPluginMessage(CHANNEL, bytes.toByteArray())).orElse(false);
        } catch (IOException e) { return false; }
    }

    boolean supportsNativeDialogs(Player p) { return p.getProtocolVersion().getProtocol() >= ProtocolVersion.MINECRAFT_1_21_6.getProtocol(); }

    private void pushAllSnapshots() { for (Player p : proxy.getAllPlayers()) pushSnapshot(p, true); }

    boolean sendToServerOf(Player carrier, byte[] data) {
        return carrier.getCurrentServer().map(c -> c.sendPluginMessage(CHANNEL, data)).orElse(false);
    }

    boolean chatAllowedNow(UUID id) {
        long now = System.currentTimeMillis();
        Long last = chatLast.get(id);
        if (last != null && now - last < config.chatRateLimitMs()) return false;
        chatLast.put(id, now);
        return true;
    }

    void connectTo(Player player, String serverName, java.util.function.Consumer<Boolean> done) {
        RegisteredServer server = proxy.getServer(serverName).orElse(null);
        if (server == null) { player.sendMessage(Msg.err("O servidor " + Msg.serverLabel(serverName) + " não está configurado no proxy.")); done.accept(false); return; }
        String origin = serverOf(player.getUniqueId());
        player.createConnectionRequest(server).connect().thenAccept(result -> {
            if (!result.isSuccessful()) { player.sendMessage(Msg.err("Não foi possível conectar ao " + Msg.serverLabel(serverName) + ". Você continua na Party.")); done.accept(false); return; }
            if (serverName.equalsIgnoreCase("bridge") && !origin.isEmpty()) {
                proxy.getScheduler().buildTask(this, () -> player.getCurrentServer().ifPresent(c -> {
                    try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
                        out.writeUTF(origin);
                        c.sendPluginMessage(BRIDGE_ORIGIN, bytes.toByteArray());
                    } catch (IOException ignored) { }
                })).delay(300, TimeUnit.MILLISECONDS).schedule();
            }
            done.accept(true);
        });
    }

    private void tickSecond() {
        try { service.tick(); commands.tick(); }
        catch (RuntimeException e) { logger.error("Erro no ciclo da Party", e); }
    }

    // ---------- mensagens de eventos ----------
    private void render(PartyEvent e) {
        UUID subject = e.subject();
        String who = nameOf(subject);
        String actor = nameOf(e.actor());
        PartyView now = service.party(e.partyId());
        String count = now == null ? "" : " (" + now.members().size() + "/" + config.maxMembers() + ")";
        switch (e.type()) {
            case CREATED -> tell(subject, Msg.ok("Party criada. Convide amigos com /party convidar <jogador> ou abra o painel com /party."));
            case MEMBER_JOINED -> tellAll(e, Msg.ok(who + " entrou na Party" + count + "."));
            case MEMBER_LEFT -> { tell(subject, Msg.info("Você saiu da Party.")); tellOthers(e, Msg.info(who + " saiu da Party" + count + ".")); }
            case MEMBER_KICKED -> { tell(subject, Msg.warn("Você foi removido da Party por " + actor + ".")); tellOthers(e, Msg.info(who + " foi removido da Party" + count + ".")); }
            case LEADER_CHANGED -> tellAll(e, Msg.line(Component.text(who, NamedTextColor.WHITE).append(Component.text(" agora é o líder da Party.", NamedTextColor.YELLOW))));
            case DISBANDED -> tellAll(e, Msg.warn("A Party foi dissolvida."));
            case MEMBER_OFFLINE -> tellOthers(e, Msg.info(who + " desconectou. Ele continua na Party por " + (config.serviceSettings().offlineGraceMs() / 60000) + " min."));
            case MEMBER_ONLINE -> tellOthers(e, Msg.info(who + " voltou."));
            case INVITE_ACCEPTED -> tell(e.actor(), Msg.ok(who + " aceitou seu convite."));
            case INVITE_DECLINED -> tell(e.actor(), Msg.info(who + " recusou seu convite."));
            case INVITE_EXPIRED -> { tell(e.actor(), Msg.info("O convite para " + who + " expirou.")); tell(subject, Msg.info("O convite de " + actor + " expirou.")); }
            default -> { }
        }
        Set<UUID> refresh = new LinkedHashSet<>(e.audience());
        refresh.add(subject);
        PartyView after = service.party(e.partyId());
        if (after != null) refresh.addAll(after.members());
        for (UUID id : refresh) proxy.getPlayer(id).ifPresent(p -> pushSnapshot(p, false));
    }

    private void tell(UUID id, Component c) { proxy.getPlayer(id).ifPresent(p -> p.sendMessage(c)); }
    private void tellAll(PartyEvent e, Component c) { for (UUID id : e.audience()) tell(id, c); }
    private void tellOthers(PartyEvent e, Component c) { for (UUID id : e.audience()) if (!id.equals(e.subject())) tell(id, c); }

    final class AdminConsoleCommand implements SimpleCommand {
        @Override public void execute(Invocation invocation) { commands.admin(invocation.source(), invocation.arguments()); }
        @Override public boolean hasPermission(Invocation invocation) { return invocation.source() instanceof Player p ? p.hasPermission("orbitparty.admin") : true; }
    }
}
