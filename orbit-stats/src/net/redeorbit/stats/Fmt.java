package net.redeorbit.stats;

import java.util.Locale;

/** Formatação dos valores do ranking (abates, tempo e vitórias). */
final class Fmt {
    private Fmt() { }

    /** 950 vira "950"; 10000 vira "10k"; 1500 vira "1,5k"; 2500000 vira "2,5M". */
    static String compact(long n) {
        if (n < 1000) return Long.toString(n);
        double v; String suffix;
        if (n < 1_000_000) { v = n / 1000.0; suffix = "k"; } else { v = n / 1_000_000.0; suffix = "M"; }
        String s = String.format(Locale.ROOT, "%.1f", Math.floor(v * 10) / 10.0);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s.replace('.', ',') + suffix;
    }

    static String value(String kind, long raw) {
        return switch (kind) {
            case "kills" -> compact(raw) + (raw == 1 ? " abate" : " abates");
            case "wins" -> compact(raw) + (raw == 1 ? " Vitória" : " Vitórias");
            case "playtime" -> {
                long hours = raw / 3600;
                yield hours >= 1 ? "+" + hours + "Hrs" : Math.max(1, raw / 60) + " min";
            }
            default -> Long.toString(raw);
        };
    }

    /** 3 h 20 min vira "3h 20min"; menos de uma hora vira "20 min". */
    static String duration(long seconds) {
        long minutes = Math.max(0, seconds) / 60;
        if (minutes < 60) return minutes + " min";
        return (minutes / 60) + "h " + (minutes % 60) + "min";
    }

    static String date(java.sql.Timestamp t) {
        if (t == null) return "-";
        return java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy").format(t.toInstant().atZone(java.time.ZoneId.systemDefault()));
    }

    /** Abates por morte, com duas casas e vírgula: 25 abates e 82 mortes viram "0,30". */
    static String kd(long kills, long deaths) {
        return String.format(Locale.ROOT, "%.2f", deaths <= 0 ? (double) kills : (double) kills / deaths).replace('.', ',');
    }

    /** Cor da posição (MiniMessage). */
    static String color(int position) {
        return switch (position) { case 1 -> "<gold>"; case 2 -> "<gray>"; case 3 -> "<#cd7f32>"; default -> "<light_purple>"; };
    }

    /** Texto do NPC: "#1 Crownlez - 10k abates" ou "#1 Sem posição". */
    static String label(String kind, int position, Database.Row row) {
        String color = color(position);
        if (row == null) return color + "#" + position + " <dark_gray>Sem posição";
        return color + "#" + position + " <white>" + row.name() + " <dark_gray>- <yellow>" + value(kind, row.value());
    }
}
