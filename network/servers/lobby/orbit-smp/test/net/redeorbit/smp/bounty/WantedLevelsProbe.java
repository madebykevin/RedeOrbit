package net.redeorbit.smp.bounty;

import org.yaml.snakeyaml.Yaml;

import java.io.FileInputStream;
import java.util.List;
import java.util.Map;

public final class WantedLevelsProbe {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Passe o arquivo config.yml");
        Map<?, ?> config;
        try (FileInputStream input = new FileInputStream(args[0])) { config = new Yaml().load(input); }
        List<WantedLevels.Level> levels = WantedLevels.load(config);
        check(levels.size() == 4, "quatro níveis carregados");
        check(level(WantedLevels.classify(levels, 9_999)).equals(""), "abaixo do mínimo sem classificação");
        check(level(WantedLevels.classify(levels, 10_000)).equals("wanted"), "100 Lumens = Procurado");
        check(level(WantedLevels.classify(levels, 499_900)).equals("wanted"), "4.999 Lumens = Procurado");
        check(level(WantedLevels.classify(levels, 500_000)).equals("hunted"), "5.000 Lumens = Caçado");
        check(level(WantedLevels.classify(levels, 2_499_900)).equals("hunted"), "24.999 Lumens = Caçado");
        check(level(WantedLevels.classify(levels, 2_500_000)).equals("priority"), "25.000 Lumens = Alvo Prioritário");
        check(level(WantedLevels.classify(levels, 9_999_900)).equals("priority"), "99.999 Lumens = Alvo Prioritário");
        check(level(WantedLevels.classify(levels, 10_000_000)).equals("public-enemy"), "100.000 Lumens = Inimigo Público");
        check(level(WantedLevels.classify(levels, Long.MAX_VALUE)).equals("public-enemy"), "acima de 100.000 Lumens permanece Inimigo Público");
        check(levels.get(0).maxCents() == 499_999, "limite máximo deriva do próximo nível sem lacuna");
        check(levels.get(0).color().equals("#C6A56B"), "cor configurável carregada");
        check(levels.get(3).minIntervalMinutes() == 10 && levels.get(3).maxIntervalMinutes() == 18, "intervalo de nível carregado");
        check(BountyText.sanitizeMiniMessage("Ca\u00c3\u00a7ada").equals("Ca\u00e7ada"), "acentuação corrompida não aciona código legado do MiniMessage");
        check(BountyText.sanitizeMiniMessage("Ca\u00c3\u0192\u00c2\u00a7ada").equals("Ca\u00e7ada"), "acentuação dupla corrompida é normalizada");

        @SuppressWarnings("unchecked") Map<String, Object> wanted = (Map<String, Object>) config.get("wanted-levels");
        @SuppressWarnings("unchecked") Map<String, Object> configured = (Map<String, Object>) wanted.get("levels");
        @SuppressWarnings("unchecked") Map<String, Object> hunted = (Map<String, Object>) configured.get("hunted");
        hunted.put("min-lumens", 100);
        boolean rejected = false;
        try { WantedLevels.load(config); } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "limites sobrepostos rejeitados");
        System.out.println("Orbit Bounty wanted levels probe: 16 checks passed");
    }

    private static String level(WantedLevels.Level value) { return value == null ? "" : value.id(); }
    private static void check(boolean condition, String label) { if (!condition) throw new AssertionError(label); }
}
