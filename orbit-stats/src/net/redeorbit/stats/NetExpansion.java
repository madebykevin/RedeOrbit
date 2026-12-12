package net.redeorbit.stats;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;

import java.util.Locale;

/** %orbitnet_&lt;servidor|categoria|total&gt;_online% e %orbitnet_&lt;servidor&gt;_status% (on ou off); %orbitnet_&lt;servidor&gt;_estado% é o texto pronto (MiniMessage) para o menu de inventário; _texto (número ou MANUTENÇÃO), _botao (Entrar ou Indisponível) e _aviso servem ao draw; _up e _down valem 1 ou vazio, para as condições do draw. */
final class NetExpansion extends PlaceholderExpansion {
    private final OrbitStats plugin;
    private final NetStatus net;

    NetExpansion(OrbitStats plugin, NetStatus net) { this.plugin = plugin; this.net = net; }

    @Override public String getIdentifier() { return "orbitnet"; }
    @Override public String getAuthor() { return "RedeOrbit"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        String text = params.toLowerCase(Locale.ROOT);
        int cut = text.lastIndexOf('_');
        if (cut <= 0) return null;
        String key = text.substring(0, cut), what = text.substring(cut + 1);
        if (!net.known(key)) return null;
        return switch (what) {
            case "online" -> Integer.toString(net.onlineOf(key));
            case "status" -> net.isServer(key) ? (net.of(key).up() ? "on" : "off") : "on";
            case "up" -> net.of(key).up() ? "1" : "";
            case "estado" -> !net.isServer(key) ? null : net.of(key).up()
                    ? "<green>Aberto: " + net.onlineOf(key) + " jogando.</green>"
                    : "<red><bold>MANUTENÇÃO</bold></red>";
            case "texto" -> !net.isServer(key) ? null : net.of(key).up() ? Integer.toString(net.onlineOf(key)) : "MANUTENÇÃO";
            case "botao" -> !net.isServer(key) ? null : net.of(key).up() ? "Entrar" : "Indisponível";
            case "aviso" -> !net.isServer(key) ? null : net.of(key).up() ? "" : "<red>Este modo está em manutenção no momento.</red>";
            case "down" -> net.isServer(key) && !net.of(key).up() ? "1" : "";
            default -> null;
        };
    }
}
