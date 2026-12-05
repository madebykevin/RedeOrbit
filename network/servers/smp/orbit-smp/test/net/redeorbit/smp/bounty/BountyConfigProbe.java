package net.redeorbit.smp.bounty;

import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.FileInputStream;
import java.util.Map;

public final class BountyConfigProbe {
    public static void main(String[] args) {
        if (args.length != 1) throw new IllegalArgumentException("Passe o arquivo config.yml");
        Map<?, ?> config;
        try (FileInputStream input = new FileInputStream(new File(args[0]))) {
            config = new Yaml().load(input);
        } catch (Exception e) {
            throw new AssertionError("config.yml nao pode ser lido", e);
        }
        Map<?, ?> announcements = (Map<?, ?>) config.get("announcements");
        if (!Boolean.TRUE.equals(announcements.get("enabled"))) throw new AssertionError("anuncios nao habilitados");
        if (!(config.get("sightings") instanceof Map<?, ?> sightings)) throw new AssertionError("secao sightings ausente");
        if (((Number) sightings.get("delay-seconds")).intValue() != 60) throw new AssertionError("atraso deve iniciar em 60 segundos");
        if (!"APPROXIMATE".equals(sightings.get("coordinate-mode"))) throw new AssertionError("modo inicial deve arredondar coordenadas");
        if (!(config.get("wanted-levels") instanceof Map<?, ?> wanted) || !Boolean.TRUE.equals(wanted.get("enabled"))) throw new AssertionError("niveis de procurado ausentes ou desativados");
        if (!(wanted.get("levels") instanceof Map<?, ?> levels) || levels.size() != 4) throw new AssertionError("quatro niveis configuraveis devem existir");
        if (!(config.get("protection") instanceof Map<?, ?> protection) || !(protection.get("safe-regions") instanceof Map<?, ?>)) throw new AssertionError("mapa protection.safe-regions ausente");
        if (!(announcements.get("milestones-cents") instanceof Map<?, ?> milestones)) throw new AssertionError("marcos ausentes");
        if (milestones.size() < 3)
            throw new AssertionError("marcos incompletos");
        System.out.println("Orbit Bounty config probe: YAML valido; anuncios, marcos, quatro niveis e atraso presentes");
    }
}
