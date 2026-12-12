package net.redeorbit.admin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.Locale;

/**
 * Centralização de mensagens automáticas no chat, em pixels exatos da fonte padrão do Minecraft.
 * O preenchimento usa espaços normais (4px) e em negrito (5px) para acertar o pixel, em vez de só múltiplos de 4.
 * O OrbitChat chama estes métodos no lugar das suas medições antigas (veja orbit-admin/tools/PatchChatCenter.java).
 */
public final class OrbitChatCenter {
    private OrbitChatCenter() { }

    /** Largura, em pixels da GUI, de um caractere sem negrito. */
    static int glyphWidth(char c) {
        switch (c) {
            case ' ': return 4;
            case '!': case '\'': case ',': case '.': case ':': case ';': case 'i': case '|': return 2;
            case 'l': case '`': case 'í': case 'ì': return 3;
            case 'I': case '[': case ']': case 't': case 'î': case 'ï': return 4;
            case 'f': case 'k': case '<': case '>': case '(': case ')': case '{': case '}': case '"': case '*': return 5;
            case '@': case '~': return 7;
            default: break;
        }
        // símbolos (✦ ✧ ◉ ★ ...) vêm da fonte unicode: caractere largo
        return c >= 0x2190 ? 9 : 6;
    }

    private static int walk(Component component, boolean inheritedBold) {
        TextDecoration.State state = component.style().decoration(TextDecoration.BOLD);
        boolean bold = state == TextDecoration.State.NOT_SET ? inheritedBold : state == TextDecoration.State.TRUE;
        int total = 0;
        if (component instanceof TextComponent text) {
            String content = text.content();
            for (int i = 0; i < content.length(); ++i) total += glyphWidth(content.charAt(i)) + (bold ? 1 : 0);
        }
        for (Component child : component.children()) total += walk(child, bold);
        return total;
    }

    /** Largura visual do componente; o texto de origem (MiniMessage) força negrito quando contém uma tag de negrito. */
    public static int width(Component component, String source) {
        String lower = source == null ? "" : source.toLowerCase(Locale.ROOT);
        return walk(component, lower.contains("<bold>") || lower.contains("<b>"));
    }

    public static Component center(Component component, String source, YamlConfiguration config) {
        int reference = Math.max(80, config.getInt("announcements.layout.reference-width", 320));
        int offset = config.getInt("announcements.layout.horizontal-offset", 0);
        int pad = Math.max(0, (reference - width(component, source)) / 2 + offset);
        int bold = pad % 4;                 // cada espaço em negrito vale 5px (= 4px + 1px de ajuste)
        int normal = (pad - 5 * bold) / 4;
        if (normal < 0) { normal = pad / 4; bold = 0; }
        Component padding = Component.text(" ".repeat(Math.min(80, normal)));
        if (bold > 0) padding = padding.append(Component.text(" ".repeat(Math.min(8, bold)), Style.style(TextDecoration.BOLD)));
        return padding.append(component);
    }
}
