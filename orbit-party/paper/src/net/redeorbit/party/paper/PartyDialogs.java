package net.redeorbit.party.paper;

import ai.resourcepack.dialogs.api.DialogContext;
import ai.resourcepack.dialogs.api.DialogEngine;
import ai.resourcepack.dialogs.api.DialogEngineAPI;
import net.redeorbit.party.common.Protocol;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Integração com o DialogEngine existente: painel da Party (esquerda: sua Party, direita: jogadores online) e ficha do integrante. */
final class PartyDialogs {
    private static final int SEARCH_LIMIT = 200;
    private final OrbitPartyPaper plugin;
    private final DialogEngineAPI api;
    private final Map<UUID, String> signatures = new ConcurrentHashMap<>();

    PartyDialogs(OrbitPartyPaper plugin) {
        this.plugin = plugin;
        this.api = DialogEngine.api();
        if (api == null) throw new IllegalStateException("API do DialogEngine indisponível");
        File folder = new File(plugin.getDataFolder(), "dialogs");
        folder.mkdirs();
        plugin.saveResource("dialogs/party.yml", true); // arquivo gerado: mantém o painel alinhado com a versão do plugin
        api.registerList(plugin, "party_members", (viewer, ctx) -> memberRows(viewer, false));
        api.registerList(plugin, "party_others", (viewer, ctx) -> memberRows(viewer, true));
        api.registerList(plugin, "party_online", this::onlineRows);
        api.registerFolder(plugin, "orbitparty", folder);
    }

    void shutdown() { try { api.unregister(plugin); } catch (RuntimeException ignored) { } }

    void forget(UUID id) { signatures.remove(id); }

    boolean open(Player player, String id) {
        String target = id;
        if (id.equals("orbitparty:party") && api.ids().contains("orbit:party")) target = "orbit:party"; // painel desenhado, quando existir
        return api.open(player, target, values(player));
    }

    /** Redesenha o painel atual (o desenhado não atualiza sozinho). */
    void reopen(Player player) {
        String current = api.current(player).orElse(null);
        if (current != null && (current.equals("orbit:party") || current.startsWith("orbitparty:"))) api.open(player, current, values(player));
    }

    boolean openMember(Player player, String name) {
        Map<String, String> v = values(player);
        v.put("target", name);
        return api.open(player, "orbitparty:integrante", v);
    }

    /** Atualiza o painel aberto quando a Party muda (entrada, saída, líder, estado), sem redesenhar por causa da lista online. */
    void onSnapshot(Player player) {
        Protocol.Snapshot snap = plugin.cache.get(player.getUniqueId());
        String signature = signature(snap);
        String before = signatures.put(player.getUniqueId(), signature);
        if (before == null || before.equals(signature)) return;
        String current = api.current(player).orElse("");
        if (!current.startsWith("orbitparty:") && !current.equals("orbit:party")) return;
        values(player).forEach((k, v) -> api.set(player, k, v));
        api.refresh(player);
    }

    private static String signature(Protocol.Snapshot s) {
        if (s == null || !s.hasParty()) return "-";
        StringBuilder sb = new StringBuilder(s.partyId()).append('|').append(s.leader());
        for (Protocol.MemberInfo m : s.members()) sb.append('|').append(m.uuid()).append(':').append(m.state()).append(':').append(m.server());
        return sb.toString();
    }

    private Map<String, String> values(Player player) {
        Protocol.Snapshot s = plugin.cache.get(player.getUniqueId());
        boolean has = s != null && s.hasParty();
        Map<String, String> v = new LinkedHashMap<>();
        v.put("has_party", has ? "true" : "");
        v.put("is_leader", has && player.getUniqueId().equals(s.leader()) ? "true" : "");
        v.put("party_size", has ? String.valueOf(s.members().size()) : "0");
        v.put("party_max", s == null ? "4" : String.valueOf(s.capacity()));
        v.put("online_total", s == null ? "0" : String.valueOf(s.online().size()));
        return v;
    }

    private List<Map<String, String>> memberRows(Player viewer, boolean othersOnly) {
        Protocol.Snapshot s = plugin.cache.get(viewer.getUniqueId());
        List<Map<String, String>> rows = new ArrayList<>();
        if (s == null || !s.hasParty()) return rows;
        for (Protocol.MemberInfo m : s.members()) {
            boolean self = m.uuid().equals(viewer.getUniqueId());
            if (othersOnly && self) continue;
            Map<String, String> row = new HashMap<>();
            row.put("name", m.name());
            row.put("server", pretty(m.server()));
            row.put("state", PartyExpansion.stateLabel(m.state()));
            String color = m.state().equals("OFFLINE") ? "<dark_gray>" : m.leader() ? "<gold>" : "<green>";
            String where = m.state().equals("OFFLINE") ? "offline" : pretty(m.server()) + " <dark_gray>·</dark_gray> " + PartyExpansion.stateLabel(m.state());
            row.put("line", color + (m.leader() ? "★ " : "● ") + "<white>" + m.name() + (self ? " <gray>(você)" : "") + " <gray>— " + where);
            rows.add(row);
        }
        return rows;
    }

    private List<Map<String, String>> onlineRows(Player viewer, DialogContext ctx) {
        Protocol.Snapshot s = plugin.cache.get(viewer.getUniqueId());
        List<Map<String, String>> rows = new ArrayList<>();
        if (s == null) return rows;
        String search = clean(ctx == null ? "" : ctx.get("search"));
        for (Protocol.OnlineInfo o : s.online()) {
            if (o.inParty()) continue;
            if (!search.isEmpty() && !o.name().toLowerCase(Locale.ROOT).contains(search)) continue;
            Map<String, String> row = new HashMap<>();
            row.put("name", o.name());
            row.put("server", pretty(o.server()));
            row.put("label", "<green>+ <white>" + o.name() + " <dark_gray>(" + pretty(o.server()) + ")");
            rows.add(row);
            if (rows.size() >= SEARCH_LIMIT) break;
        }
        return rows;
    }

    private static String clean(String raw) {
        if (raw == null) return "";
        String text = raw.trim().toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) if (Character.isLetterOrDigit(c) || c == '_' || c == '.') sb.append(c);
        return sb.length() > 16 ? sb.substring(0, 16) : sb.toString();
    }

    private static String pretty(String server) {
        if (server == null || server.isEmpty()) return "?";
        return switch (server.toLowerCase(Locale.ROOT)) {
            case "lobby" -> "Lobby";
            case "smp" -> "SMP";
            case "creative" -> "Creative";
            case "randomkits" -> "Random Kits";
            case "bridge" -> "The Bridge";
            default -> Character.toUpperCase(server.charAt(0)) + server.substring(1);
        };
    }
}
