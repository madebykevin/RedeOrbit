package net.redeorbit.bridge;

import java.util.List;

/** Ranks de progressão do The Bridge, por número de vitórias. O texto sai como prefixo (TAB, nametag e chat). */
final class BridgeRanks {
    /** Um rank: vitórias necessárias, nome e cor (hexadecimal). */
    record Rank(long wins, String name, String color) {
        /** Prefixo pronto para TAB/LPC: cor hexadecimal com {@code &#RRGGBB}, colchetes e espaço final. */
        String tag() { return "&#" + color.substring(1) + "[" + name + "]&r "; }
        /** Versão para MiniMessage (mensagens do plugin). */
        String mini() { return "<" + color + ">" + name + "</" + color + ">"; }
    }

    static final List<Rank> ALL = List.of(
            new Rank(0, "Novato", "#9CA3AF"),
            new Rank(5, "Aprendiz", "#86EFAC"),
            new Rank(15, "Construtor", "#FBBF24"),
            new Rank(30, "Engenheiro", "#38BDF8"),
            new Rank(60, "Arquiteto", "#818CF8"),
            new Rank(100, "Mestre de Obras", "#F97316"),
            new Rank(175, "Estrategista", "#EC4899"),
            new Rank(300, "Guardião da Ponte", "#A855F7"),
            new Rank(500, "Lenda da Ponte", "#FACC15"),
            new Rank(1000, "Soberano da Ponte", "#EF4444"));

    private BridgeRanks() { }

    static Rank of(long wins) {
        Rank current = ALL.get(0);
        for (Rank rank : ALL) if (wins >= rank.wins()) current = rank;
        return current;
    }

    /** Próximo rank, ou {@code null} no último. */
    static Rank next(long wins) {
        for (Rank rank : ALL) if (rank.wins() > wins) return rank;
        return null;
    }
}
