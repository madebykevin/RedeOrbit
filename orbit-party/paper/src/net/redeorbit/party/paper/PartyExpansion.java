package net.redeorbit.party.paper;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.redeorbit.party.common.Protocol;
import org.bukkit.OfflinePlayer;

import java.util.List;
import java.util.Locale;

/**
 * Placeholders da Party para TAB, scoreboards e menus: %orbitparty_in_party%, _size, _max, _leader, _is_leader,
 * _member_1.._member_4, _member_1_server, _hud_title, _hud_line_1.._hud_line_4. Respeita a preferência de HUD (OFF = vazio).
 */
final class PartyExpansion extends PlaceholderExpansion {
    private final OrbitPartyPaper plugin;

    PartyExpansion(OrbitPartyPaper plugin) { this.plugin = plugin; }

    @Override public String getIdentifier() { return "orbitparty"; }
    @Override public String getAuthor() { return "Rede Orbit"; }
    @Override public String getVersion() { return plugin.getPluginMeta().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) return "";
        Protocol.Snapshot s = plugin.cache.get(player.getUniqueId());
        boolean has = s != null && s.hasParty();
        String key = params.toLowerCase(Locale.ROOT);
        switch (key) {
            case "in_party": return String.valueOf(has);
            case "size": return has ? String.valueOf(s.members().size()) : "0";
            case "max": return s == null ? "4" : String.valueOf(s.capacity());
            case "leader": return has ? s.members().stream().filter(Protocol.MemberInfo::leader).map(Protocol.MemberInfo::name).findFirst().orElse("") : "";
            case "is_leader": return String.valueOf(has && player.getUniqueId().equals(s.leader()));
            case "hud_mode": return s == null ? "ON" : s.hud();
            default: break;
        }
        boolean visible = has && !"OFF".equals(s.hud());
        if (key.equals("hud_title")) return visible ? "&d✦ PARTY &7" + s.members().size() + "/" + s.capacity() : "";
        List<Protocol.MemberInfo> members = has ? s.members() : List.of();
        if (key.startsWith("hud_line_")) {
            Protocol.MemberInfo m = member(members, key.substring(9));
            if (!visible || m == null) return "";
            boolean compact = "COMPACT".equals(s.hud());
            return (m.leader() ? "&6★ " : "&a● ") + "&f" + m.name() + (compact ? "" : " &8" + stateLabel(m.state()));
        }
        if (key.startsWith("online_")) {
            java.util.UUID id = player.getUniqueId();
            switch (key) {
                case "online_page": return String.valueOf(plugin.currentPage(id) + 1);
                case "online_pages": return String.valueOf(plugin.pageCount(id));
                case "online_total": return String.valueOf(plugin.visibleOnline(id).size());
                default: break;
            }
            boolean server = key.endsWith("_server");
            String number = key.substring(7, server ? key.length() - 7 : key.length());
            try {
                int index = plugin.currentPage(id) * OrbitPartyPaper.PAGE_SIZE + Integer.parseInt(number) - 1;
                List<Protocol.OnlineInfo> list = plugin.visibleOnline(id);
                if (index < 0 || index >= list.size()) return "";
                return server ? list.get(index).server() : list.get(index).name();
            } catch (NumberFormatException e) { return null; }
        }
        if (key.startsWith("member_") && key.endsWith("_state")) {
            Protocol.MemberInfo m = member(members, key.substring(7, key.length() - 6));
            return m == null ? "" : stateLabel(m.state());
        }
        if (key.startsWith("member_")) {
            String rest = key.substring(7);
            boolean server = rest.endsWith("_server");
            Protocol.MemberInfo m = member(members, server ? rest.substring(0, rest.length() - 7) : rest);
            if (m == null) return "";
            return server ? m.server() : m.name();
        }
        return null;
    }

    private static Protocol.MemberInfo member(List<Protocol.MemberInfo> members, String index) {
        try {
            int i = Integer.parseInt(index) - 1;
            return i >= 0 && i < members.size() ? members.get(i) : null;
        } catch (NumberFormatException e) { return null; }
    }

    static String stateLabel(String state) {
        return switch (state) {
            case "OFFLINE" -> "offline";
            case "IN_QUEUE" -> "na fila";
            case "IN_MATCH" -> "em partida";
            case "TRANSFERRING" -> "viajando";
            default -> "online";
        };
    }
}
