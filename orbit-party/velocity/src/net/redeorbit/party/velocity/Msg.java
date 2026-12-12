package net.redeorbit.party.velocity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** Textos para o jogador (português do Brasil). Nunca interpreta MiniMessage vindo de jogadores. */
final class Msg {
    static final TextColor PURPLE = TextColor.fromHexString("#B273FF");
    static final TextColor CYAN = TextColor.fromHexString("#67E8F9");
    static final TextColor MUTED = NamedTextColor.GRAY;

    private Msg() { }

    static Component prefix() {
        return Component.text("✦ PARTY ", PURPLE, TextDecoration.BOLD).append(Component.text("» ", NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false));
    }

    static Component line(Component body) { return prefix().append(body); }
    static Component info(String text) { return line(Component.text(text, NamedTextColor.GRAY)); }
    static Component ok(String text) { return line(Component.text(text, NamedTextColor.GREEN)); }
    static Component warn(String text) { return line(Component.text(text, NamedTextColor.YELLOW)); }
    static Component err(String text) { return line(Component.text(text, NamedTextColor.RED)); }

    static Component name(String name) { return Component.text(name, NamedTextColor.WHITE); }

    static Component button(String label, String command, String hover, TextColor color) {
        return Component.text("[" + label + "]", color, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(hover, NamedTextColor.GRAY)));
    }

    static Component suggest(String label, String command, String hover, TextColor color) {
        return Component.text("[" + label + "]", color, TextDecoration.BOLD)
                .clickEvent(ClickEvent.suggestCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(hover, NamedTextColor.GRAY)));
    }

    static Component space() { return Component.text(" "); }

    /** Remove controles e limita o tamanho. O texto resultante é sempre exibido como texto puro. */
    static String clean(String raw, int max) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < max; i++) {
            char c = raw.charAt(i);
            if (c < 32 || c == 127 || c == '§') continue;
            sb.append(c);
        }
        return sb.toString().trim();
    }

    static String serverLabel(String server) {
        if (server == null || server.isEmpty()) return "Conectando";
        return switch (server.toLowerCase(java.util.Locale.ROOT)) {
            case "lobby" -> "Lobby";
            case "smp" -> "SMP";
            case "creative" -> "Creative";
            case "randomkits" -> "RandomKits";
            case "bridge" -> "Bridge";
            default -> server;
        };
    }

    static String stateLabel(String state) {
        return switch (state) {
            case "OFFLINE" -> "offline";
            case "IN_MATCH" -> "em partida";
            case "IN_QUEUE" -> "em fila";
            case "TRANSFERRING" -> "transferindo";
            default -> "online";
        };
    }
}
