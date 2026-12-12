package net.redeorbit.notificacoes;

import java.time.Duration;
import java.time.Instant;
import java.util.regex.Pattern;

/** Pequenos utilitários de texto. */
final class Texto {
    private static final Pattern NICK = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private Texto() { }

    /** Escapa texto de dados para o MiniMessage: barra invertida e '<'. */
    static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("<", "\\<");
    }

    static boolean nickValido(String s) { return s != null && NICK.matcher(s).matches(); }

    /** "agora", "há 5 min", "há 3 h", "há 2 dias". */
    static String idade(Instant criada, Instant agora) {
        long s = Math.max(0, Duration.between(criada, agora).getSeconds());
        if (s < 60) return "agora";
        if (s < 3600) return "há " + (s / 60) + " min";
        if (s < 86400) return "há " + (s / 3600) + " h";
        long d = s / 86400;
        return "há " + d + (d == 1 ? " dia" : " dias");
    }

    static String plural(int n, String um, String varios) { return n == 1 ? um : varios; }
}
