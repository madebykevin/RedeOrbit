package net.redeorbit.party.velocity;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.redeorbit.party.common.Protocol;
import net.redeorbit.party.velocity.PartyService.Code;
import net.redeorbit.party.velocity.PartyService.PartyView;
import net.redeorbit.party.velocity.PartyService.Result;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Interpreta os comandos da Party (em português e inglês) e coordena teleporte, reunião e filas. */
final class PartyCommands {
    private record TpRequest(UUID requester, UUID target, long expires) { }
    private record Arrival(UUID target, String server, long expires) { }

    private static final class Gather {
        final String id; final UUID from; final String server; final long expires;
        final Set<UUID> pending = new LinkedHashSet<>();
        Gather(String id, UUID from, String server, long expires) { this.id = id; this.from = from; this.server = server; this.expires = expires; }
    }

    private static final class QueueRequest {
        final String id; final UUID requester; final PartyConfig.Mode mode; final long expires;
        final Set<UUID> pending = ConcurrentHashMap.newKeySet();
        final Set<UUID> accepted = ConcurrentHashMap.newKeySet();
        QueueRequest(String id, UUID requester, PartyConfig.Mode mode, long expires) { this.id = id; this.requester = requester; this.mode = mode; this.expires = expires; }
    }

    private static final class QueueRun {
        final PartyConfig.Mode mode; final List<UUID> participants; final long deadline;
        QueueRun(PartyConfig.Mode mode, List<UUID> participants, long deadline) { this.mode = mode; this.participants = participants; this.deadline = deadline; }
    }

    private final OrbitPartyVelocity plugin;
    private final Map<String, TpRequest> tpRequests = new ConcurrentHashMap<>();
    private final Map<UUID, Arrival> arrivals = new ConcurrentHashMap<>();
    private final Map<String, Gather> gathers = new ConcurrentHashMap<>();
    private final Map<String, QueueRequest> queueRequests = new ConcurrentHashMap<>();
    private final Map<String, QueueRun> queueRuns = new ConcurrentHashMap<>();
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    PartyCommands(OrbitPartyVelocity plugin) { this.plugin = plugin; }

    private PartyService svc() { return plugin.service; }
    private PartyConfig cfg() { return plugin.config; }

    // ---------- entrada ----------
    void execute(Player p, String line) {
        if (!cfg().enabled()) { p.sendMessage(Msg.err("O sistema de Party está desativado no momento.")); return; }
        if (!plugin.allowed(p, "orbitparty.use")) { p.sendMessage(Msg.err("Você não tem permissão para usar a Party.")); return; }
        // trava anti-duplo-clique: um comando por jogador por vez
        if (!busy.add(p.getUniqueId())) return;
        try { dispatch(p, line.trim()); }
        finally { busy.remove(p.getUniqueId()); }
    }

    private void dispatch(Player p, String line) {
        String[] t = line.isEmpty() ? new String[0] : line.split("\\s+");
        String sub = t.length == 0 ? "" : t[0].toLowerCase(Locale.ROOT);
        String[] a = t.length <= 1 ? new String[0] : Arrays.copyOfRange(t, 1, t.length);
        switch (sub) {
            case "", "painel", "menu", "gui", "panel", "open" -> openPanel(p);
            case "criar", "create", "new" -> create(p);
            case "convidar", "invite", "add" -> invite(p, a);
            case "aceitar", "accept" -> accept(p, a);
            case "recusar", "decline", "deny", "negar" -> decline(p, a);
            case "sair", "leave", "quit" -> leave(p);
            case "expulsar", "kick", "remover" -> kick(p, a);
            case "lider", "líder", "leader", "promover", "promote" -> leader(p, a);
            case "membros", "members", "list", "lista" -> membersPanel(p);
            case "tp", "teleport", "teleportar" -> tp(p, a);
            case "tpaceitar", "tpaccept" -> tpAnswer(p, a, true);
            case "tprecusar", "tpdeny" -> tpAnswer(p, a, false);
            case "seguir", "follow" -> follow(p, a);
            case "reunir", "gather" -> gather(p, a);
            case "reuniraceitar", "gatheraccept" -> gatherAnswer(p, a, true);
            case "reunirrecusar", "gatherdeny" -> gatherAnswer(p, a, false);
            case "fila", "queue" -> queue(p, a);
            case "filaaceitar", "queueaccept" -> queueAnswer(p, a, true);
            case "filarecusar", "queuedeny" -> queueAnswer(p, a, false);
            case "chat", "c", "msg" -> chat(p, String.join(" ", a));
            case "dissolver", "disband", "desfazer" -> disband(p);
            case "hud" -> hud(p, a);
            case "admin" -> admin(p, a);
            default -> help(p);
        }
    }

    // ---------- painel ----------
    private void openPanel(Player p) {
        if (plugin.supportsNativeDialogs(p) && plugin.openUi(p, "orbitparty:party")) return;
        membersPanel(p);
    }

    private void help(Player p) {
        p.sendMessage(Msg.line(Component.text("Comandos da Party", NamedTextColor.LIGHT_PURPLE)));
        String[][] rows = {
                {"/party", "abre o painel"}, {"/party convidar <jogador>", "invite"}, {"/party aceitar|recusar <jogador>", "accept | decline"},
                {"/party sair", "leave"}, {"/party expulsar <jogador>", "kick (líder)"}, {"/party lider <jogador>", "leader"},
                {"/party membros", "members"}, {"/party tp <jogador>", "pede teleporte"}, {"/party seguir <jogador>", "vai ao servidor dele"},
                {"/party reunir <modo>", "gather"}, {"/party fila <modo> <fila>", "queue"}, {"/pc <mensagem>", "chat da Party"},
                {"/party hud on|off|compacto", "HUD"}, {"/party dissolver", "disband (líder)"}};
        for (String[] r : rows) p.sendMessage(Component.text("  " + r[0], NamedTextColor.WHITE).append(Component.text(" — " + r[1], NamedTextColor.GRAY)));
    }

    void membersPanel(Player p) {
        PartyView v = svc().partyOf(p.getUniqueId());
        if (v == null) {
            p.sendMessage(Msg.line(Component.text("Você não está em uma Party. ", NamedTextColor.GRAY)
                    .append(Msg.button("CRIAR GRUPO", "/party criar", "Cria uma Party", Msg.PURPLE))));
            return;
        }
        p.sendMessage(Msg.line(Component.text("SUA PARTY — " + v.members().size() + "/" + cfg().maxMembers(), Msg.PURPLE)));
        boolean iAmLeader = v.leader().equals(p.getUniqueId());
        for (UUID m : v.members()) {
            String state = plugin.stateOf(m);
            String server = plugin.serverOf(m);
            Component row = Component.text((m.equals(v.leader()) ? "★ " : "● "), m.equals(v.leader()) ? NamedTextColor.GOLD : NamedTextColor.GREEN)
                    .append(Component.text(plugin.nameOf(m), NamedTextColor.WHITE))
                    .append(Component.text(" — " + (state.equals("OFFLINE") ? "offline" : Msg.serverLabel(server)) + (state.equals("ONLINE") ? "" : " (" + Msg.stateLabel(state) + ")"), NamedTextColor.GRAY));
            if (!m.equals(p.getUniqueId()) && !state.equals("OFFLINE")) {
                row = row.append(Msg.space()).append(Msg.button("TP", "/party tp " + plugin.nameOf(m), "Pedir teleporte", NamedTextColor.AQUA))
                        .append(Msg.space()).append(Msg.button("IR", "/party seguir " + plugin.nameOf(m), "Ir para o servidor dele", NamedTextColor.GREEN));
            }
            if (iAmLeader && !m.equals(p.getUniqueId())) {
                row = row.append(Msg.space()).append(Msg.button("LÍDER", "/party lider " + plugin.nameOf(m), "Passar a liderança", NamedTextColor.GOLD))
                        .append(Msg.space()).append(Msg.button("EXPULSAR", "/party expulsar " + plugin.nameOf(m), "Remover da Party", NamedTextColor.RED));
            }
            p.sendMessage(row);
        }
        p.sendMessage(Msg.line(Msg.suggest("CONVIDAR", "/party convidar ", "Digite o nome do jogador", NamedTextColor.GREEN)
                .append(Msg.space()).append(Msg.button("SAIR", "/party sair", "Sair da Party", NamedTextColor.RED))
                .append(iAmLeader ? Msg.space().append(Msg.button("DISSOLVER", "/party dissolver", "Dissolver a Party", NamedTextColor.DARK_RED)) : Component.empty())));
    }

    // ---------- Party ----------
    private void create(Player p) {
        Result r = svc().create(p.getUniqueId());
        if (r.code() == Code.ALREADY_IN_PARTY) p.sendMessage(Msg.warn("Você já está em uma Party. Use /party sair para sair dela."));
        else openPanel(p);
    }

    private Optional<Player> target(Player from, String[] a, int index) {
        if (a.length <= index) { from.sendMessage(Msg.err("Informe o nome do jogador.")); return Optional.empty(); }
        String name = Msg.clean(a[index], 16);
        Optional<Player> found = plugin.proxy.getPlayer(name);
        boolean hidden = found.isPresent() && plugin.vanished.contains(found.get().getUniqueId()) && !from.hasPermission("orbitparty.admin");
        if (found.isEmpty() || hidden) { from.sendMessage(Msg.err("Jogador \"" + name + "\" não está online na rede.")); return Optional.empty(); }
        return found;
    }

    private void invite(Player p, String[] a) {
        Optional<Player> t = target(p, a, 0);
        if (t.isEmpty()) return;
        Player to = t.get();
        Result r = svc().invite(p.getUniqueId(), to.getUniqueId());
        switch (r.code()) {
            case OK -> {
                p.sendMessage(Msg.ok("Convite enviado para " + to.getUsername() + ". Ele expira em " + (svc().settings().inviteExpirationMs() / 1000) + "s."));
                to.sendMessage(Component.empty());
                to.sendMessage(Msg.line(Component.text("✦ ORBIT PARTY ✦", Msg.PURPLE)));
                to.sendMessage(Component.text(p.getUsername(), NamedTextColor.WHITE).append(Component.text(" convidou você para participar de uma Party!", NamedTextColor.GRAY)));
                to.sendMessage(Msg.button("ACEITAR", "/party aceitar " + p.getUsername(), "Entrar na Party", NamedTextColor.GREEN)
                        .append(Msg.space()).append(Msg.button("RECUSAR", "/party recusar " + p.getUsername(), "Recusar o convite", NamedTextColor.RED)));
                to.sendMessage(Component.empty());
            }
            case SELF -> p.sendMessage(Msg.err("Você não pode convidar a si mesmo."));
            case COOLDOWN -> p.sendMessage(Msg.warn("Aguarde alguns segundos antes de enviar outro convite."));
            case PARTY_FULL -> p.sendMessage(Msg.err("A Party está cheia (" + cfg().maxMembers() + "/" + cfg().maxMembers() + ")."));
            case TARGET_ALREADY_MEMBER -> p.sendMessage(Msg.warn(to.getUsername() + " já está na sua Party."));
            case INVITE_EXISTS -> p.sendMessage(Msg.warn("Já existe um convite pendente para " + to.getUsername() + "."));
            case INVITES_DISABLED -> p.sendMessage(Msg.err("Somente o líder pode convidar."));
            default -> p.sendMessage(Msg.err("Não foi possível convidar."));
        }
    }

    private UUID inviterId(Player p, String[] a) {
        if (a.length == 0) return null;
        for (var i : svc().invitesFor(p.getUniqueId())) if (plugin.nameOf(i.from()).equalsIgnoreCase(a[0])) return i.from();
        return plugin.proxy.getPlayer(Msg.clean(a[0], 16)).map(Player::getUniqueId).orElse(null);
    }

    private void accept(Player p, String[] a) {
        UUID from = inviterId(p, a);
        if (a.length > 0 && from == null) { p.sendMessage(Msg.err("Nenhum convite de \"" + Msg.clean(a[0], 16) + "\".")); return; }
        boolean confirm = a.length > 1 && (a[1].equalsIgnoreCase("confirmar") || a[1].equalsIgnoreCase("confirm"));
        Result r = svc().accept(p.getUniqueId(), from, confirm);
        switch (r.code()) {
            case OK -> p.sendMessage(Msg.ok("Você entrou na Party. Continue onde está; use /party seguir para encontrar seus amigos."));
            case ALREADY_IN_PARTY -> {
                if (r.invite() == null) { p.sendMessage(Msg.warn("Você já está nessa Party.")); return; }
                String inviter = plugin.nameOf(r.invite().from());
                p.sendMessage(Msg.warn("Você já está em outra Party. Para aceitar o convite de " + inviter + ", saia da atual."));
                p.sendMessage(Msg.button("SAIR E ACEITAR", "/party aceitar " + inviter + " confirmar", "Sai da Party atual e entra na nova", NamedTextColor.GOLD));
            }
            case PARTY_FULL -> p.sendMessage(Msg.err("Essa Party já está cheia."));
            case INVITE_EXPIRED -> p.sendMessage(Msg.warn("Esse convite expirou."));
            default -> p.sendMessage(Msg.err("Você não tem convites pendentes."));
        }
    }

    private void decline(Player p, String[] a) {
        UUID from = inviterId(p, a);
        Result r = svc().decline(p.getUniqueId(), from);
        p.sendMessage(r.ok() ? Msg.info("Convite recusado.") : Msg.err("Você não tem convites pendentes."));
    }

    private void leave(Player p) {
        if (!svc().leave(p.getUniqueId()).ok()) p.sendMessage(Msg.err("Você não está em uma Party."));
    }

    private void kick(Player p, String[] a) {
        UUID id = memberByName(p, a);
        if (id == null) return;
        Result r = svc().kick(p.getUniqueId(), id);
        switch (r.code()) {
            case OK -> { }
            case NOT_LEADER -> p.sendMessage(Msg.err("Somente o líder pode expulsar integrantes."));
            case LEADER_PROTECTED -> p.sendMessage(Msg.err("O líder não pode ser expulso."));
            default -> p.sendMessage(Msg.err("Esse jogador não está na sua Party."));
        }
    }

    private void leader(Player p, String[] a) {
        UUID id = memberByName(p, a);
        if (id == null) return;
        Result r = svc().transferLeader(p.getUniqueId(), id);
        switch (r.code()) {
            case OK -> { }
            case NOT_LEADER -> p.sendMessage(Msg.err("Somente o líder pode passar a liderança."));
            case SELF -> p.sendMessage(Msg.warn("Você já é o líder."));
            default -> p.sendMessage(Msg.err("Esse jogador não está na sua Party."));
        }
    }

    private void disband(Player p) {
        Result r = svc().disband(p.getUniqueId());
        if (r.code() == Code.NOT_LEADER) p.sendMessage(Msg.err("Somente o líder pode dissolver a Party."));
        else if (r.code() == Code.NOT_IN_PARTY) p.sendMessage(Msg.err("Você não está em uma Party."));
    }

    private UUID memberByName(Player p, String[] a) {
        PartyView v = svc().partyOf(p.getUniqueId());
        if (v == null) { p.sendMessage(Msg.err("Você não está em uma Party.")); return null; }
        if (a.length == 0) { p.sendMessage(Msg.err("Informe o nome do jogador.")); return null; }
        for (UUID m : v.members()) if (plugin.nameOf(m).equalsIgnoreCase(a[0])) return m;
        p.sendMessage(Msg.err("\"" + Msg.clean(a[0], 16) + "\" não está na sua Party."));
        return null;
    }

    // ---------- chat ----------
    private void chat(Player p, String raw) {
        PartyView v = svc().partyOf(p.getUniqueId());
        if (v == null) { p.sendMessage(Msg.err("Você não está em uma Party.")); return; }
        String text = Msg.clean(raw, cfg().chatMaxLength());
        if (text.isEmpty()) { p.sendMessage(Msg.info("Use /pc <mensagem>.")); return; }
        if (cfg().chatBlockInMatch() && "IN_MATCH".equals(plugin.activity.get(p.getUniqueId()))) {
            p.sendMessage(Msg.warn("O chat da Party está desativado durante partidas.")); return;
        }
        if (!plugin.chatAllowedNow(p.getUniqueId())) { p.sendMessage(Msg.warn("Calma! Aguarde um instante para enviar outra mensagem.")); return; }
        Component line = Component.text("✦ PARTY » ", Msg.PURPLE).append(Component.text(p.getUsername() + ": ", NamedTextColor.WHITE)).append(Component.text(text, NamedTextColor.GRAY));
        for (UUID m : v.members()) {
            if (!cfg().chatDeliverInMatch() && "IN_MATCH".equals(plugin.activity.get(m)) && !m.equals(p.getUniqueId())) continue;
            plugin.proxy.getPlayer(m).ifPresent(o -> o.sendMessage(line));
        }
    }

    private void hud(Player p, String[] a) {
        String mode = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        String chosen = switch (mode) {
            case "on", "ligar", "mostrar" -> "ON";
            case "off", "desligar", "ocultar" -> "OFF";
            case "compacto", "compact" -> "COMPACT";
            default -> "";
        };
        if (chosen.isEmpty()) {
            String current = plugin.hudPrefs.getOrDefault(p.getUniqueId(), cfg().hudDefault());
            chosen = current.equals("OFF") ? "ON" : "OFF";
        }
        plugin.hudPrefs.put(p.getUniqueId(), chosen);
        plugin.saveHudPrefs();
        plugin.pushSnapshot(p, false);
        String label = switch (chosen) { case "OFF" -> "oculto"; case "COMPACT" -> "compacto"; default -> "visível"; };
        p.sendMessage(Msg.ok("HUD da Party: " + label + "."));
    }

    // ---------- teleporte, seguir ----------
    private boolean inMatchOrQueue(UUID id) { String s = plugin.activity.get(id); return "IN_MATCH".equals(s) || "IN_QUEUE".equals(s); }

    /** Valida requisitos comuns de encontro. Retorna o alvo ou nulo (já avisando o jogador). */
    private Player meetingTarget(Player p, String[] a) {
        PartyView v = svc().partyOf(p.getUniqueId());
        if (v == null) { p.sendMessage(Msg.err("Você não está em uma Party.")); return null; }
        UUID id = memberByName(p, a);
        if (id == null) return null;
        if (id.equals(p.getUniqueId())) { p.sendMessage(Msg.warn("Você já está com você mesmo.")); return null; }
        Player t = plugin.proxy.getPlayer(id).orElse(null);
        if (t == null || plugin.stateOf(id).equals("OFFLINE")) { p.sendMessage(Msg.err(plugin.nameOf(id) + " está offline.")); return null; }
        if (inMatchOrQueue(p.getUniqueId())) { p.sendMessage(Msg.err("Você está em fila ou partida. Saia dela antes de se encontrar com a Party.")); return null; }
        if (inMatchOrQueue(id)) { p.sendMessage(Msg.err(t.getUsername() + " está em fila ou partida agora.")); return null; }
        return t;
    }

    private boolean serverBlocked(Player p, String server) {
        if (cfg().list("follow.blocked-servers").contains(server.toLowerCase(Locale.ROOT))) {
            p.sendMessage(Msg.err("O servidor " + Msg.serverLabel(server) + " não aceita entradas por Party no momento.")); return true;
        }
        if (cfg().list("follow.match-servers").contains(server.toLowerCase(Locale.ROOT))) {
            p.sendMessage(Msg.err("Esse servidor é de partidas. Use /party fila para entrar em uma partida com a Party.")); return true;
        }
        return false;
    }

    private void follow(Player p, String[] a) {
        Player t = meetingTarget(p, a);
        if (t == null) return;
        String server = plugin.serverOf(t.getUniqueId());
        if (server.equalsIgnoreCase(plugin.serverOf(p.getUniqueId()))) { p.sendMessage(Msg.info("Você já está no mesmo servidor que " + t.getUsername() + ". Use /party tp " + t.getUsername() + ".")); return; }
        if (serverBlocked(p, server)) return;
        p.sendMessage(Msg.info("Indo para o " + Msg.serverLabel(server) + "..."));
        plugin.connectTo(p, server, ok -> { });
    }

    private void tp(Player p, String[] a) {
        if (!cfg().teleportEnabled()) { p.sendMessage(Msg.err("Teleporte entre integrantes está desativado.")); return; }
        Player t = meetingTarget(p, a);
        if (t == null) return;
        String key = t.getUniqueId() + ":" + p.getUniqueId();
        tpRequests.put(key, new TpRequest(p.getUniqueId(), t.getUniqueId(), System.currentTimeMillis() + cfg().teleportExpirationMs()));
        p.sendMessage(Msg.ok("Pedido de teleporte enviado para " + t.getUsername() + "."));
        t.sendMessage(Msg.line(Component.text(p.getUsername(), NamedTextColor.WHITE).append(Component.text(" deseja se teleportar até você.", NamedTextColor.YELLOW))));
        t.sendMessage(Msg.button("ACEITAR", "/party tpaceitar " + p.getUsername(), "Aceitar", NamedTextColor.GREEN)
                .append(Msg.space()).append(Msg.button("RECUSAR", "/party tprecusar " + p.getUsername(), "Recusar", NamedTextColor.RED)));
    }

    private void tpAnswer(Player target, String[] a, boolean accept) {
        if (a.length == 0) { target.sendMessage(Msg.err("Informe o nome do jogador.")); return; }
        Player requester = plugin.proxy.getPlayer(Msg.clean(a[0], 16)).orElse(null);
        TpRequest req = requester == null ? null : tpRequests.remove(target.getUniqueId() + ":" + requester.getUniqueId());
        if (req == null || req.expires() < System.currentTimeMillis()) { target.sendMessage(Msg.warn("Esse pedido de teleporte não existe mais.")); return; }
        PartyView v = svc().partyOf(target.getUniqueId());
        if (v == null || !v.isMember(requester.getUniqueId())) { target.sendMessage(Msg.warn("Esse jogador não está mais na sua Party.")); return; }
        if (!accept) { requester.sendMessage(Msg.info(target.getUsername() + " recusou o teleporte.")); target.sendMessage(Msg.info("Pedido recusado.")); return; }
        if (inMatchOrQueue(target.getUniqueId()) || inMatchOrQueue(requester.getUniqueId())) { target.sendMessage(Msg.err("Não é possível teleportar durante fila ou partida.")); requester.sendMessage(Msg.err("Teleporte cancelado: fila ou partida em andamento.")); return; }
        String targetServer = plugin.serverOf(target.getUniqueId());
        String requesterServer = plugin.serverOf(requester.getUniqueId());
        if (targetServer.equalsIgnoreCase(requesterServer)) { sendTeleport(target, requester.getUniqueId(), target.getUniqueId()); return; }
        if (!cfg().allowCrossServerMeeting()) { requester.sendMessage(Msg.err("Encontros entre servidores estão desativados.")); return; }
        if (serverBlocked(requester, targetServer)) return;
        requester.sendMessage(Msg.info("Pedido aceito! Indo para o " + Msg.serverLabel(targetServer) + "..."));
        arrivals.put(requester.getUniqueId(), new Arrival(target.getUniqueId(), targetServer, System.currentTimeMillis() + 30_000));
        plugin.connectTo(requester, targetServer, ok -> { if (!ok) arrivals.remove(requester.getUniqueId()); });
    }

    private void sendTeleport(Player carrier, UUID requester, UUID target) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(Protocol.S_TELEPORT);
            out.writeUTF(requester.toString());
            out.writeUTF(target.toString());
            if (!plugin.sendToServerOf(carrier, bytes.toByteArray())) carrier.sendMessage(Msg.err("O servidor não respondeu ao pedido de teleporte."));
        } catch (IOException ignored) { }
    }

    void onArrival(Player p, String server) {
        Arrival arrival = arrivals.remove(p.getUniqueId());
        if (arrival == null || arrival.expires() < System.currentTimeMillis() || !arrival.server().equalsIgnoreCase(server)) return;
        plugin.proxy.getScheduler().buildTask(plugin, () -> {
            PartyView v = svc().partyOf(p.getUniqueId());
            if (v == null || !v.isMember(arrival.target()) || inMatchOrQueue(arrival.target())) { p.sendMessage(Msg.warn("O teleporte foi cancelado: a situação mudou.")); return; }
            sendTeleport(p, p.getUniqueId(), arrival.target());
        }).delay(700, TimeUnit.MILLISECONDS).schedule();
    }

    void onDisconnect(Player p) {
        arrivals.remove(p.getUniqueId());
        String id = p.getUniqueId().toString();
        tpRequests.keySet().removeIf(k -> k.contains(id));
        for (QueueRequest q : queueRequests.values()) q.pending.remove(p.getUniqueId());
    }

    // ---------- reunir grupo ----------
    private void gather(Player p, String[] a) {
        PartyView v = svc().partyOf(p.getUniqueId());
        if (v == null) { p.sendMessage(Msg.err("Você não está em uma Party.")); return; }
        String serverArg = a.length == 0 ? plugin.serverOf(p.getUniqueId()) : a[0].toLowerCase(Locale.ROOT);
        if (plugin.proxy.getServer(serverArg).isEmpty()) { p.sendMessage(Msg.err("Servidor desconhecido: " + Msg.clean(serverArg, 20) + ".")); return; }
        if (serverBlocked(p, serverArg)) return;
        Gather g = new Gather(UUID.randomUUID().toString().substring(0, 6), p.getUniqueId(), serverArg, System.currentTimeMillis() + cfg().gatherExpirationMs());
        for (UUID m : v.members()) {
            if (m.equals(p.getUniqueId()) || plugin.stateOf(m).equals("OFFLINE") || inMatchOrQueue(m) || plugin.serverOf(m).equalsIgnoreCase(serverArg)) continue;
            g.pending.add(m);
            plugin.proxy.getPlayer(m).ifPresent(o -> {
                o.sendMessage(Msg.line(Component.text(p.getUsername(), NamedTextColor.WHITE).append(Component.text(" quer reunir a Party no " + Msg.serverLabel(serverArg) + "!", NamedTextColor.YELLOW))));
                o.sendMessage(Msg.button("ACEITAR", "/party reuniraceitar " + g.id, "Ir para o " + Msg.serverLabel(serverArg), NamedTextColor.GREEN)
                        .append(Msg.space()).append(Msg.button("RECUSAR", "/party reunirrecusar " + g.id, "Continuar onde está", NamedTextColor.RED)));
            });
        }
        if (g.pending.isEmpty()) { p.sendMessage(Msg.info("Ninguém precisa ser reunido agora.")); return; }
        gathers.put(g.id, g);
        p.sendMessage(Msg.ok("Pedido de reunião enviado a " + g.pending.size() + " integrante(s)."));
    }

    private void gatherAnswer(Player p, String[] a, boolean accept) {
        Gather g = a.length == 0 ? null : gathers.get(a[0]);
        if (g == null || g.expires < System.currentTimeMillis() || !g.pending.remove(p.getUniqueId())) { p.sendMessage(Msg.warn("Esse pedido de reunião não existe mais.")); return; }
        Player from = plugin.proxy.getPlayer(g.from).orElse(null);
        PartyView v = svc().partyOf(p.getUniqueId());
        if (v == null || !v.isMember(g.from)) { p.sendMessage(Msg.warn("Você não está mais na mesma Party.")); return; }
        if (!accept) { p.sendMessage(Msg.info("Você continua onde está. A Party não foi dividida.")); if (from != null) from.sendMessage(Msg.info(p.getUsername() + " recusou a reunião.")); return; }
        if (inMatchOrQueue(p.getUniqueId())) { p.sendMessage(Msg.err("Você está em fila ou partida. Saia dela antes de ir.")); return; }
        if (serverBlocked(p, g.server)) return;
        p.sendMessage(Msg.info("Indo para o " + Msg.serverLabel(g.server) + "..."));
        plugin.connectTo(p, g.server, ok -> { if (ok && from != null) from.sendMessage(Msg.ok(p.getUsername() + " chegou.")); });
    }

    // ---------- filas ----------
    private PartyConfig.Mode findMode(String mode, String queue) {
        for (PartyConfig.Mode m : cfg().modes()) if (m.mode().equals(mode) && m.queue().equals(queue)) return m;
        return null;
    }

    private void queue(Player p, String[] a) {
        PartyView v = svc().partyOf(p.getUniqueId());
        if (v == null) { p.sendMessage(Msg.err("Crie uma Party para jogar em grupo: /party criar")); return; }
        if (!cfg().membersCanStartQueues() && !v.leader().equals(p.getUniqueId())) { p.sendMessage(Msg.err("Somente o líder pode iniciar filas.")); return; }
        if (a.length < 2) {
            p.sendMessage(Msg.line(Component.text("Escolha a modalidade:", NamedTextColor.GRAY)));
            for (PartyConfig.Mode m : cfg().modes())
                p.sendMessage(Msg.button(m.label().toUpperCase(Locale.ROOT), "/party fila " + m.mode() + " " + m.queue(), "Jogar com a Party", NamedTextColor.AQUA));
            return;
        }
        PartyConfig.Mode mode = findMode(a[0].toLowerCase(Locale.ROOT), a[1].toLowerCase(Locale.ROOT));
        if (mode == null) { p.sendMessage(Msg.err("Modalidade desconhecida.")); return; }
        if (inMatchOrQueue(p.getUniqueId())) { p.sendMessage(Msg.err("Você já está em fila ou partida.")); return; }
        QueueRequest req = new QueueRequest(UUID.randomUUID().toString().substring(0, 6), p.getUniqueId(), mode, System.currentTimeMillis() + cfg().queueConfirmMs());
        req.accepted.add(p.getUniqueId());
        for (UUID m : v.members()) {
            if (m.equals(p.getUniqueId()) || plugin.stateOf(m).equals("OFFLINE") || inMatchOrQueue(m)) continue;
            req.pending.add(m);
            plugin.proxy.getPlayer(m).ifPresent(o -> {
                o.sendMessage(Msg.line(Component.text(p.getUsername(), NamedTextColor.WHITE).append(Component.text(" quer jogar " + mode.label().toUpperCase(Locale.ROOT) + " com a Party. Você participa?", NamedTextColor.YELLOW))));
                o.sendMessage(Msg.button("PARTICIPAR", "/party filaaceitar " + req.id, "Entrar nessa partida", NamedTextColor.GREEN)
                        .append(Msg.space()).append(Msg.button("FICAR", "/party filarecusar " + req.id, "Continuar onde está", NamedTextColor.RED)));
            });
        }
        queueRequests.put(req.id, req);
        p.sendMessage(Msg.ok(req.pending.isEmpty() ? "Procurando partida..." : "Aguardando " + req.pending.size() + " integrante(s) confirmarem (" + (cfg().queueConfirmMs() / 1000) + "s)..."));
    }

    private void queueAnswer(Player p, String[] a, boolean accept) {
        QueueRequest req = a.length == 0 ? null : queueRequests.get(a[0]);
        if (req == null || req.expires < System.currentTimeMillis() || !req.pending.remove(p.getUniqueId())) { p.sendMessage(Msg.warn("Esse convite de fila não existe mais.")); return; }
        if (!accept) { p.sendMessage(Msg.info("Você continua onde está. A Party não foi dividida.")); return; }
        if (inMatchOrQueue(p.getUniqueId())) { p.sendMessage(Msg.err("Você já está em fila ou partida.")); return; }
        req.accepted.add(p.getUniqueId());
        p.sendMessage(Msg.ok("Você vai participar de " + req.mode.label().toUpperCase(Locale.ROOT) + "."));
    }

    /**
     * Pedido de fila vindo do modo (ex.: /bridge fila 1v1): leva a Party junto, sem confirmações. Se a modalidade não comporta todos,
     * sorteia integrantes (o solicitante sempre vai). Sozinho, entra normalmente.
     */
    /** Chamado pelo pedido de fila do modo (ex.: /bridge fila 1v1). Devolve false quando não há Party para levar; aí o comando segue normal. */
    boolean groupQueue(Player p, String modeName, String queueName) {
        PartyConfig.Mode mode = findMode(modeName.toLowerCase(Locale.ROOT), queueName.toLowerCase(Locale.ROOT));
        if (mode == null) return false;
        PartyView v = svc().partyOf(p.getUniqueId());
        if (v == null || inMatchOrQueue(p.getUniqueId())) return false;
        if (!cfg().membersCanStartQueues() && !v.leader().equals(p.getUniqueId())) { p.sendMessage(Msg.err("Somente o líder pode iniciar filas.")); return true; }
        List<UUID> candidates = new ArrayList<>();
        if (v != null) for (UUID m : v.members()) {
            if (m.equals(p.getUniqueId()) || plugin.stateOf(m).equals("OFFLINE") || inMatchOrQueue(m) || plugin.proxy.getPlayer(m).isEmpty()) continue;
            candidates.add(m);
        }
        if (candidates.isEmpty()) return false;
        int needed = mode.needed();
        int size = 1 + candidates.size();
        while (size > 1 && !(size <= needed / 2 || size == needed)) size--;
        java.util.Collections.shuffle(candidates);
        List<UUID> participants = new ArrayList<>();
        participants.add(p.getUniqueId());
        participants.addAll(candidates.subList(0, size - 1));
        String label = mode.label().toUpperCase(Locale.ROOT);
        for (UUID id : participants) {
            if (id.equals(p.getUniqueId())) continue;
            plugin.proxy.getPlayer(id).ifPresent(o -> o.sendMessage(Msg.info(p.getUsername() + " levou você para " + label + " junto com a Party.")));
        }
        if (candidates.size() + 1 > participants.size()) p.sendMessage(Msg.info("Esse modo não comporta toda a Party: integrantes sorteados foram com você."));
        if (size == needed) p.sendMessage(Msg.info("Partida privada da Party: casual, sem recompensas."));
        startRun(mode, participants);
        return true;
    }

    private void startRun(PartyConfig.Mode mode, List<UUID> participants) {
        queueRuns.put(UUID.randomUUID().toString().substring(0, 6), new QueueRun(mode, participants, System.currentTimeMillis() + cfg().arrivalTimeoutMs()));
        for (UUID id : participants) {
            Player o = plugin.proxy.getPlayer(id).orElse(null);
            if (o != null && !plugin.serverOf(id).equalsIgnoreCase(mode.server())) plugin.connectTo(o, mode.server(), ok -> { });
        }
    }

    private void finalizeQueue(QueueRequest req) {
        queueRequests.remove(req.id);
        Player requester = plugin.proxy.getPlayer(req.requester).orElse(null);
        List<UUID> participants = new ArrayList<>();
        PartyView v = svc().partyOf(req.requester);
        for (UUID id : req.accepted) if (v != null && v.isMember(id) && plugin.proxy.getPlayer(id).isPresent() && !inMatchOrQueue(id)) participants.add(id);
        int needed = req.mode.needed();
        int size = participants.size();
        boolean valid = size >= 1 && (size <= needed / 2 || size == needed);
        if (!valid) {
            if (requester != null) requester.sendMessage(Msg.err("Essa modalidade aceita grupos de até " + (needed / 2) + " jogador(es) juntos, ou exatamente " + needed + " para uma partida só da Party. Participantes: " + size + "."));
            return;
        }
        for (UUID id : participants) plugin.proxy.getPlayer(id).ifPresent(o -> o.sendMessage(Msg.info("Preparando " + req.mode.label().toUpperCase(Locale.ROOT) + " com " + size + " jogador(es)...")));
        queueRuns.put(req.id, new QueueRun(req.mode, participants, System.currentTimeMillis() + cfg().arrivalTimeoutMs()));
        for (UUID id : participants) {
            Player o = plugin.proxy.getPlayer(id).orElse(null);
            if (o != null && !plugin.serverOf(id).equalsIgnoreCase(req.mode.server())) plugin.connectTo(o, req.mode.server(), ok -> { });
        }
    }

    private void pollQueueRun(String id, QueueRun run) {
        long now = System.currentTimeMillis();
        List<Player> here = new ArrayList<>();
        for (UUID u : run.participants) plugin.proxy.getPlayer(u).ifPresent(o -> { if (plugin.serverOf(u).equalsIgnoreCase(run.mode.server())) here.add(o); });
        boolean everyone = here.size() == run.participants.size();
        if (!everyone && now < run.deadline) return;
        queueRuns.remove(id);
        if (here.isEmpty()) return;
        int needed = run.mode.needed();
        if (!(here.size() <= needed / 2 || here.size() == needed)) {
            for (Player o : here) o.sendMessage(Msg.err("Nem todos chegaram a tempo e o grupo não cabe mais nessa fila. Tentem de novo."));
            return;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(Protocol.S_QUEUE_JOIN);
            out.writeUTF(run.mode.mode());
            out.writeUTF(run.mode.queue());
            out.writeInt(here.size());
            for (Player o : here) out.writeUTF(o.getUniqueId().toString());
            if (!plugin.sendToServerOf(here.get(0), bytes.toByteArray())) here.forEach(o -> o.sendMessage(Msg.err("O servidor da partida não respondeu. Tente novamente.")));
            else if (!everyone) here.forEach(o -> o.sendMessage(Msg.warn("Alguns integrantes não chegaram a tempo e ficaram de fora desta fila.")));
        } catch (IOException ignored) { }
    }

    // ---------- ciclo ----------
    void tick() {
        long now = System.currentTimeMillis();
        tpRequests.values().removeIf(r -> r.expires() < now);
        arrivals.values().removeIf(r -> r.expires() < now);
        gathers.values().removeIf(g -> g.expires < now || g.pending.isEmpty());
        for (QueueRequest q : new ArrayList<>(queueRequests.values())) if (q.pending.isEmpty() || q.expires < now) finalizeQueue(q);
        for (Map.Entry<String, QueueRun> e : new ArrayList<>(queueRuns.entrySet())) pollQueueRun(e.getKey(), e.getValue());
    }

    // ---------- administração ----------
    void admin(CommandSource source, String[] a) {
        if (!plugin.isAdmin(source)) { source.sendMessage(Msg.err("Você não tem permissão para isso.")); return; }
        String sub = a.length == 0 ? "stats" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "stats", "estatisticas" -> {
                int inParties = 0;
                for (PartyView v : svc().allParties()) inParties += v.members().size();
                source.sendMessage(Msg.info("Parties ativas: " + svc().allParties().size() + " | jogadores em Parties: " + inParties + " | convites pendentes: " + svc().pendingInviteCount()
                        + " | filas aguardando: " + queueRequests.size() + " | transferências para fila: " + queueRuns.size()));
            }
            case "info" -> {
                if (a.length < 2) { source.sendMessage(Msg.err("Use: info <jogador>")); return; }
                Player t = plugin.proxy.getPlayer(a[1]).orElse(null);
                PartyView v = t == null ? null : svc().partyOf(t.getUniqueId());
                if (v == null) source.sendMessage(Msg.info("Esse jogador não está em uma Party (ou está offline).")); else describe(source, v);
            }
            case "inspect", "inspecionar" -> {
                PartyView v = a.length < 2 ? null : svc().party(a[1]);
                if (v == null) source.sendMessage(Msg.err("Party não encontrada.")); else describe(source, v);
            }
            case "dissolve", "dissolver" -> {
                UUID admin = source instanceof Player p ? p.getUniqueId() : new UUID(0, 0);
                if (a.length < 2 || !svc().adminDisband(a[1], admin).ok()) source.sendMessage(Msg.err("Party não encontrada."));
                else source.sendMessage(Msg.ok("Party dissolvida."));
            }
            case "reload" -> { plugin.reload(); source.sendMessage(Msg.ok("Configuração recarregada.")); }
            default -> source.sendMessage(Msg.info("Use: stats | info <jogador> | inspect <id> | dissolve <id> | reload"));
        }
    }

    private void describe(CommandSource source, PartyView v) {
        source.sendMessage(Msg.info("Party " + v.id() + " — líder " + plugin.nameOf(v.leader()) + " — " + v.members().size() + "/" + cfg().maxMembers()));
        for (UUID m : v.members()) source.sendMessage(Component.text("  " + plugin.nameOf(m) + " — " + Msg.serverLabel(plugin.serverOf(m)) + " — " + Msg.stateLabel(plugin.stateOf(m)), NamedTextColor.GRAY));
    }
}
