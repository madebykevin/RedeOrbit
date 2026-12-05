package net.redeorbit.smp.bounty;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Dynamic, config-backed bounty tiers. Stored totals are cents; configured limits are whole Lumens. */
public final class WantedLevels {
    public static final List<String> ORDER = List.of("wanted", "hunted", "priority", "public-enemy");

    public record Level(String id, String name, long minCents, long maxCents, String color,
                        int minIntervalMinutes, int maxIntervalMinutes,
                        String levelUpMessage, String completionMessage) {}

    private WantedLevels() {}

    public static List<Level> load(Object root) {
        Map<?, ?> rootMap = map(root, "config");
        Map<?, ?> settings = map(rootMap.get("wanted-levels"), "wanted-levels");
        if (!Boolean.TRUE.equals(settings.get("enabled"))) return List.of();
        Map<?, ?> configured = map(settings.get("levels"), "wanted-levels.levels");
        List<Level> result = new ArrayList<>();
        long previous = -1;
        for (int i = 0; i < ORDER.size(); i++) {
            String id = ORDER.get(i);
            Map<?, ?> raw = map(configured.get(id), "wanted-levels.levels." + id);
            String name = string(raw.get("display-name"), "display-name", id);
            String color = string(raw.get("color"), "color", id);
            if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Cor inválida no nível " + id);
            long minLumens = number(raw.get("min-lumens"), "min-lumens", id);
            long minCents;
            try { minCents = Math.multiplyExact(minLumens, 100L); }
            catch (ArithmeticException ex) { throw new IllegalArgumentException("Limite alto demais no nível " + id); }
            if (minLumens < 1 || minCents <= previous) throw new IllegalArgumentException("Limites de nível devem ser positivos e crescentes: " + id);
            Map<?, ?> sightings = map(raw.get("sightings"), "sightings do nível " + id);
            int min = Math.toIntExact(number(sightings.get("min-interval-minutes"), "min-interval-minutes", id));
            int max = Math.toIntExact(number(sightings.get("max-interval-minutes"), "max-interval-minutes", id));
            if (min < 1 || max < min || max > 10080) throw new IllegalArgumentException("Intervalo de avistamento inválido no nível " + id);
            String up = string(raw.get("level-up-message"), "level-up-message", id);
            String completion = string(raw.get("completion-message"), "completion-message", id);
            long maxCents = Long.MAX_VALUE;
            if (i + 1 < ORDER.size()) {
                String nextId = ORDER.get(i + 1);
                Map<?, ?> next = map(configured.get(nextId), "wanted-levels.levels." + nextId);
                maxCents = Math.subtractExact(Math.multiplyExact(number(next.get("min-lumens"), "min-lumens", nextId), 100L), 1L);
            }
            result.add(new Level(id, name, minCents, maxCents, color.toUpperCase(), min, max, up, completion));
            previous = minCents;
        }
        return List.copyOf(result);
    }

    public static Level classify(List<Level> levels, long totalCents) {
        if (totalCents <= 0 || levels == null || levels.isEmpty()) return null;
        for (int i = levels.size() - 1; i >= 0; i--) {
            Level level = levels.get(i);
            if (totalCents >= level.minCents()) return level;
        }
        return null;
    }

    private static Map<?, ?> map(Object value, String path) {
        if (value instanceof org.bukkit.configuration.ConfigurationSection section) return section.getValues(false);
        if (!(value instanceof Map<?, ?> result)) throw new IllegalArgumentException("Configuração ausente ou inválida: " + path);
        return result;
    }

    private static long number(Object value, String key, String id) {
        if (!(value instanceof Number number)) throw new IllegalArgumentException("Valor numérico ausente: " + id + "." + key);
        return number.longValue();
    }

    private static String string(Object value, String key, String id) {
        if (!(value instanceof String text) || text.isBlank()) throw new IllegalArgumentException("Texto ausente: " + id + "." + key);
        return text.trim();
    }
}
