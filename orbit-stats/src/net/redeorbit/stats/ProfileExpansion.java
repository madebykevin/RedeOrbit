package net.redeorbit.stats;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * Placeholders do perfil e dos amigos, sobre a tela que o jogador abriu por último (/perfil, /amigos).
 * Campos de condição valem "1" ou vazio, para os {@code when:} do draw.
 */
final class ProfileExpansion extends PlaceholderExpansion {
    private final OrbitStats plugin;
    private final Profiles profiles;

    ProfileExpansion(OrbitStats plugin, Profiles profiles) { this.plugin = plugin; this.profiles = profiles; }

    @Override public String getIdentifier() { return "orbitprofile"; }
    @Override public String getAuthor() { return "RedeOrbit"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    static String pretty(String server) {
        if (server == null || server.isBlank()) return "";
        return switch (server.toLowerCase(Locale.ROOT)) {
            case "lobby" -> "Lobby";
            case "smp" -> "SMP";
            case "creative" -> "Creative";
            case "randomkits" -> "Random Kits";
            case "bridge" -> "The Bridge";
            default -> Character.toUpperCase(server.charAt(0)) + server.substring(1);
        };
    }

    private static String flag(boolean b) { return b ? "1" : ""; }

    private static String status(boolean online, String server) {
        return online ? "Online" + (server == null || server.isBlank() ? "" : " no " + pretty(server)) : "Offline";
    }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        if (player == null) return "";
        Profiles.View v = profiles.view(player);
        if (v == null) return "";
        String key = params.toLowerCase(Locale.ROOT);
        String[] part = key.split("_");
        Database.Profile t = v.profile;

        if (key.equals("friend_empty")) return flag(v.friends.isEmpty());
        if (key.equals("online_empty")) return flag(v.online.isEmpty());
        if (key.equals("req_empty")) return flag(v.requests.isEmpty());
        if (key.equals("online_num")) return t != null && t.online() ? "1" : "0";
        if (part[0].equals("friend") && part.length >= 2) return friendField(v, part);
        if (part[0].equals("req") && part.length >= 2) return requestField(v, part);
        if (part[0].equals("online") && part.length >= 2) return onlineField(v, part);
        if (part[0].equals("mode") && part.length == 3 && t != null) return modeField(t, part[1], part[2]);

        if (t == null) return "";
        boolean own = t.id().equals(player.getUniqueId());
        return switch (key) {
            case "name" -> t.name();
            case "rank" -> t.rank() == null || t.rank().isBlank() ? "Jogador" : t.rank();
            case "online" -> flag(t.online());
            case "online_num" -> t.online() ? "1" : "0";
            case "offline" -> flag(!t.online());
            case "status_colored" -> "● " + status(t.online(), t.server());
            case "status" -> status(t.online(), t.server());
            case "server" -> pretty(t.server());
            case "since" -> Fmt.date(t.firstSeen());
            case "playtime" -> Fmt.duration(t.playSeconds());
            case "kills" -> Long.toString(t.kills());
            case "deaths" -> Long.toString(t.deaths());
            case "kd" -> Fmt.kd(t.kills(), t.deaths());
            case "wins" -> Long.toString(t.wins());
            case "losses" -> Long.toString(t.losses());
            case "own" -> flag(own);
            case "other" -> flag(!own);
            case "action_label" -> own ? "Amigos" : v.friend ? "Remover amigo" : v.incoming ? "Aceitar pedido" : v.outgoing ? "Pedido enviado" : "Adicionar amigo";
            case "back_label" -> v.back != null ? "Voltar para amigos" : "Fechar";
            case "party_label" -> own ? "Minha party" : t.online() ? "Convidar para party" : "Jogador offline";
            case "can_add" -> flag(!own && !v.friend && !v.outgoing && !v.incoming);
            case "can_remove" -> flag(!own && v.friend);
            case "can_accept" -> flag(!own && !v.friend && v.incoming);
            case "req_sent" -> flag(!own && !v.friend && v.outgoing);
            case "can_party" -> flag(!own && t.online());
            default -> null;
        };
    }

    private String modeField(Database.Profile t, String mode, String field) {
        Database.ModeLine m = t.modes().get(mode);
        long kills = m == null ? 0 : m.kills(), deaths = m == null ? 0 : m.deaths(), wins = m == null ? 0 : m.wins();
        long losses = m == null ? 0 : m.losses(), seconds = m == null ? 0 : m.playSeconds();
        return switch (field) {
            case "kills" -> Long.toString(kills);
            case "deaths" -> Long.toString(deaths);
            case "wins" -> Long.toString(wins);
            case "losses" -> Long.toString(losses);
            case "time" -> Fmt.duration(seconds);
            case "kd" -> Fmt.kd(kills, deaths);
            case "line" -> switch (mode) {
                case "bridge" -> wins + " vitórias · " + losses + " derrotas · " + Fmt.duration(seconds);
                case "creative" -> Fmt.duration(seconds) + " de jogo";
                default -> kills + " abates · " + deaths + " mortes · K/D " + Fmt.kd(kills, deaths) + " · " + Fmt.duration(seconds);
            };
            default -> null;
        };
    }

    private static Database.Person pick(List<Database.Person> list, int index) {
        return index >= 0 && index < list.size() ? list.get(index) : null;
    }

    private static int number(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return -1; }
    }

    /** friend_N, friend_N_status, friend_N_online, friend_page, friend_pages. */
    private String friendField(Profiles.View v, String[] part) {
        if (part[1].equals("count")) return Integer.toString(v.friends.size());
        if (part[1].equals("page")) return Integer.toString(v.friendPage + 1);
        if (part[1].equals("pages")) return Integer.toString(Profiles.pages(v.friends.size(), Profiles.FRIENDS_PER_PAGE));
        int n = number(part[1]);
        if (n < 1) return null;
        Database.Person p = pick(v.friends, v.friendPage * Profiles.FRIENDS_PER_PAGE + n - 1);
        String what = part.length > 2 ? part[2] : "name";
        if (p == null) return "";
        return switch (what) {
            case "name" -> p.name();
            case "status" -> status(p.online(), p.server());
            case "online" -> flag(p.online());
            case "offline" -> flag(!p.online());
            case "rank" -> p.rank() == null ? "" : p.rank();
            default -> null;
        };
    }

    /** req_count, req_N. */
    private String requestField(Profiles.View v, String[] part) {
        if (part[1].equals("count")) return Integer.toString(v.requests.size());
        if (part[1].equals("page")) return Integer.toString(v.reqPage + 1);
        if (part[1].equals("pages")) return Integer.toString(Profiles.pages(v.requests.size(), Profiles.REQUESTS_SHOWN));
        int n = number(part[1]);
        if (n < 1 || n > Profiles.REQUESTS_SHOWN) return n < 1 ? null : "";
        Database.Person p = pick(v.requests, v.reqPage * Profiles.REQUESTS_SHOWN + n - 1);
        return p == null ? "" : p.name();
    }

    /** online_N, online_N_server, online_page, online_pages, online_count (jogadores da rede que ainda não são amigos). */
    private String onlineField(Profiles.View v, String[] part) {
        if (part[1].equals("page")) return Integer.toString(v.onlinePage + 1);
        if (part[1].equals("pages")) return Integer.toString(Profiles.pages(v.online.size(), Profiles.ONLINE_PER_PAGE));
        if (part[1].equals("count")) return Integer.toString(v.online.size());
        int n = number(part[1]);
        if (n < 1) return null;
        Database.Person p = pick(v.online, v.onlinePage * Profiles.ONLINE_PER_PAGE + n - 1);
        if (p == null) return "";
        return part.length > 2 && part[2].equals("server") ? pretty(p.server()) : p.name();
    }
}
