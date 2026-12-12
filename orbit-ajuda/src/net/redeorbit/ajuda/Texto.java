package net.redeorbit.ajuda;

/** Formatação MiniMessage das linhas do guia (usada pelo diálogo e pelo chat). */
final class Texto {
    private Texto() { }

    /** Escapa todo sinal de menor, para que usos como <jogador> apareçam literais no MiniMessage. */
    static String esc(String s) { return s.replace("\\", "\\\\").replace("<", "\\<"); }

    /** Texto digitado pelo jogador: só letras, números, espaço, barra e hífen, no máximo 24 caracteres. */
    static String termo(String bruto) {
        if (bruto == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : bruto.trim().toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == ' ' || c == '/' || c == '-' || c == '_') sb.append(c);
            if (sb.length() >= 24) break;
        }
        return sb.toString().trim();
    }

    /** Um comando em três linhas: nome e uso, descrição, outros nomes. Com assunto, prefixa o nome do assunto. */
    static String comando(Catalogo.Comando c, boolean comAssunto) {
        StringBuilder sb = new StringBuilder();
        if (comAssunto) sb.append("<dark_gray>[").append(esc(c.assunto().nome())).append("]<newline>");
        sb.append("<").append(c.assunto().cor()).append("><bold>").append(esc(c.cmd())).append("</bold>");
        if (!c.uso().isEmpty()) sb.append(" <white>").append(esc(c.uso()));
        sb.append("<newline><gray>").append(esc(c.desc()));
        if (!c.alias().isEmpty()) sb.append("<newline><dark_gray>Também: ").append(esc(String.join("  ", c.alias())));
        return sb.toString();
    }

    /** Versão curta para o chat (clientes sem diálogos): clicar sugere o comando. */
    static String comandoChat(Catalogo.Comando c) {
        String sugestao = c.cmd().replace("'", "");
        StringBuilder sb = new StringBuilder();
        sb.append("<click:suggest_command:'").append(sugestao).append(" '>");
        sb.append("<hover:show_text:'<gray>Clique para colocar no chat'>");
        sb.append("<").append(c.assunto().cor()).append(">").append(esc(c.cmd()));
        if (!c.uso().isEmpty()) sb.append(" <white>").append(esc(c.uso()));
        sb.append("</hover></click>");
        sb.append(" <dark_gray>- <gray>").append(esc(c.desc()));
        if (!c.alias().isEmpty()) sb.append(" <dark_gray>(").append(esc(String.join(" ", c.alias()))).append(")");
        return sb.toString();
    }
}
