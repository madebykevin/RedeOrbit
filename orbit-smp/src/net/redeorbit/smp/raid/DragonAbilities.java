package net.redeorbit.smp.raid;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntConsumer;

/**
 * Habilidades dos dragões da raid: seis por elemento, cada uma com mecânica, visual e efeito no ambiente próprios.
 * Todas são avisadas antes (marca no chão desenhada pelo DragonIntelligence), nunca mudam o terreno de forma permanente
 * (blocos temporários voltam ao normal) e só dão dano depois do aviso, para o jogador sempre poder reagir.
 * Nada aqui escreve no chat: o aviso é só visual e sonoro.
 */
final class DragonAbilities {
    /** Ligação com o DragonIntelligence (agenda tarefas, aplica dano escalado, controla blocos temporários). */
    interface Env {
        List<Player> players(World world);
        EnderDragon dragon();
        void hurt(Player player, double amount);
        void later(long ticks, Runnable action);
        void repeat(long period, int times, IntConsumer step);
        void temp(Block block, Material material, long ticks);
        void cleanup(Runnable action);
        int tier();
        boolean valid();
    }

    private record Ctx(World w, Location c, double r, double base, int tier) {}

    private final Env env;

    DragonAbilities(Env env) { this.env = env; }

    /** Executa a habilidade e devolve quantos ticks ela dura (o dragão só escolhe outro ataque depois disso). */
    int run(String element, String skill, Location center, double radius, double base) {
        World w = center.getWorld();
        if (w == null) return 20;
        Ctx c = new Ctx(w, center, radius, base, env.tier());
        return switch (canon(element) + "." + skill) {
            case "fire.fissuras" -> fissuras(c);
            case "fire.sopro_solar" -> soproSolar(c);
            case "fire.chuva_brasas" -> chuvaBrasas(c);
            case "fire.nucleo_instavel" -> nucleoInstavel(c);
            case "fire.anel_cinzas" -> anelCinzas(c);
            case "fire.erupcao" -> erupcao(c);
            case "toxic.pantano" -> pantano(c);
            case "toxic.esporos" -> esporos(c);
            case "toxic.miasma" -> miasma(c);
            case "toxic.lodo" -> lodo(c);
            case "toxic.praga" -> praga(c);
            case "toxic.contagio" -> contagio(c);
            case "ice.dominio" -> dominio(c);
            case "ice.lanca_gelo" -> lancaGelo(c);
            case "ice.nevasca" -> nevasca(c);
            case "ice.prisao" -> prisao(c);
            case "ice.pulso_crio" -> pulsoCrio(c);
            case "ice.zero_absoluto" -> zeroAbsoluto(c);
            case "shadow.fenda" -> fenda(c);
            case "shadow.marca_vazio" -> marcaVazio(c);
            case "shadow.eclipse" -> eclipse(c);
            case "shadow.correntes" -> correntes(c);
            case "shadow.ruptura" -> ruptura(c);
            case "shadow.colapso" -> colapso(c);
            case "storm.descarga" -> descarga(c);
            case "storm.arco" -> arco(c);
            case "storm.tromba" -> tromba(c);
            case "storm.trovao" -> trovao(c);
            case "storm.campo" -> campo(c);
            case "storm.tempestade" -> tempestade(c);
            default -> pulso(c);
        };
    }

    /** Rugido e brasa saindo do dragão no começo do aviso, para o jogador ver quem está atacando. */
    void windupEffects(Location center, String element) {
        EnderDragon dragon = env.dragon();
        World w = center.getWorld();
        if (dragon == null || w == null) return;
        Location head = dragon.getEyeLocation();
        w.playSound(head, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.5f, 0.7f);
        switch (canon(element)) {
            case "fire" -> w.spawnParticle(Particle.FLAME, head, 40, .8, .6, .8, .05);
            case "toxic" -> dust(w, head, 40, 1.0, Color.fromRGB(105, 255, 80), 1.6f);
            case "ice" -> w.spawnParticle(Particle.SNOWFLAKE, head, 50, .9, .6, .9, .04);
            case "shadow" -> w.spawnParticle(Particle.SOUL, head, 40, .9, .6, .9, .03);
            case "storm" -> w.spawnParticle(Particle.ELECTRIC_SPARK, head, 60, 1.0, .7, 1.0, .25);
            default -> { }
        }
    }

    // =========================================================================================================
    // IGNEO
    // =========================================================================================================

    /** Rachaduras de magma abrem a partir do centro e depois explodem em gêiseres de fogo, de dentro para fora. */
    private int fissuras(Ctx c) {
        int rays = 6 + c.tier() * 2;
        double offset = rnd() * Math.PI;
        List<List<Location>> lines = new ArrayList<>();
        for (int i = 0; i < rays; i++) {
            double a = offset + i * Math.PI * 2 / rays;
            List<Location> pts = new ArrayList<>();
            for (double d = 1.5; d <= c.r(); d += 1.0) pts.add(at(c, c.c().getX() + Math.cos(a) * d, c.c().getZ() + Math.sin(a) * d));
            lines.add(pts);
        }
        int steps = (int) Math.ceil(c.r());
        env.repeat(2, steps, i -> {
            for (List<Location> pts : lines) {
                if (i >= pts.size()) continue;
                Location p = pts.get(i);
                env.temp(floor(p), Material.MAGMA_BLOCK, 80);
                c.w().spawnParticle(Particle.LAVA, p, 3, .3, .1, .3, 0);
                c.w().spawnParticle(Particle.SMOKE, p.clone().add(0, .2, 0), 4, .25, .1, .25, .01);
            }
            c.w().playSound(c.c(), Sound.BLOCK_LAVA_POP, 1f, .6f + i * .03f);
        });
        Set<UUID> hit = new HashSet<>();
        env.later(2L * steps + 12, () -> env.repeat(1, steps, i -> {
            for (List<Location> pts : lines) {
                if (i >= pts.size()) continue;
                Location p = pts.get(i);
                for (double h = 0; h < 5; h += .5) c.w().spawnParticle(Particle.FLAME, p.clone().add(0, h, 0), 3, .22, .05, .22, .02);
                c.w().spawnParticle(Particle.FALLING_LAVA, p.clone().add(0, 4, 0), 4, .4, .2, .4, 0);
                for (Player pl : env.players(c.w())) {
                    if (flat(pl.getLocation(), p) > 1.8 || Math.abs(pl.getLocation().getY() - p.getY()) > 3.5 || !hit.add(pl.getUniqueId())) continue;
                    env.hurt(pl, c.base() * 1.1);
                    burn(pl, 70);
                    push(pl, 0, .95, 0);
                }
            }
            c.w().playSound(c.c(), Sound.ENTITY_GENERIC_EXPLODE, .7f, 1.3f);
        }));
        return 2 * steps + 12 + steps + 30;
    }

    /** Raio de fogo desce do dragão e varre o chão de um lado ao outro, queimando o que cruzar. */
    private int soproSolar(Ctx c) {
        EnderDragon dragon = env.dragon();
        Location origin = dragon != null ? dragon.getEyeLocation() : c.c().clone().add(0, 16, 0);
        double dx = c.c().getX() - origin.getX(), dz = c.c().getZ() - origin.getZ();
        double len = Math.max(.01, Math.hypot(dx, dz));
        Vector perp = new Vector(-dz / len, 0, dx / len);
        int sweep = 26 + c.tier() * 6;
        Map<UUID, Integer> last = new HashMap<>();
        c.w().playSound(c.c(), Sound.ENTITY_BLAZE_SHOOT, 2f, .5f);
        env.repeat(2, sweep, i -> {
            double s = -1 + 2.0 * i / (sweep - 1);
            Location t = at(c, c.c().getX() + perp.getX() * s * c.r() * .8, c.c().getZ() + perp.getZ() * s * c.r() * .8);
            Location from = dragon != null && !dragon.isDead() ? dragon.getEyeLocation() : origin;
            line(from, t.clone().add(0, .5, 0), .9, p -> {
                c.w().spawnParticle(Particle.FLAME, p, 2, .12, .12, .12, .01);
                dust(c.w(), p, 1, .1, Color.fromRGB(255, 190, 60), 1.4f);
            });
            c.w().spawnParticle(Particle.LAVA, t, 6, .6, .1, .6, 0);
            c.w().spawnParticle(Particle.EXPLOSION, t, 1, .3, .1, .3, 0);
            env.temp(floor(t), Material.MAGMA_BLOCK, 70);
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), t) > 2.4 || i - last.getOrDefault(pl.getUniqueId(), -99) < 5) continue;
                last.put(pl.getUniqueId(), i);
                env.hurt(pl, c.base() * .6);
                burn(pl, 60);
            }
            if (i % 3 == 0) c.w().playSound(t, Sound.BLOCK_FIRE_AMBIENT, 1.5f, .7f);
        });
        return sweep * 2 + 30;
    }

    /** Meteoros caem do céu em pontos marcados; cada um deixa uma poça de magma por alguns segundos. */
    private int chuvaBrasas(Ctx c) {
        int count = 14 + c.tier() * 6;
        int span = 70;
        List<Player> players = env.players(c.w());
        for (int i = 0; i < count; i++) {
            long delay = (long) (i * (double) span / count);
            Location target;
            if (!players.isEmpty() && i % 3 == 0) {
                Location pl = players.get(rndInt(players.size())).getLocation();
                target = flat(pl, c.c()) <= c.r() * 1.2 ? at(c, pl.getX(), pl.getZ()) : randomIn(c, c.r());
            } else target = randomIn(c, c.r());
            Location t = target;
            env.later(delay, () -> meteor(c, t, 18, 1.0));
        }
        return span + 40;
    }

    /** Uma esfera de fogo se forma no alto, puxa todo mundo para dentro e detona. */
    private int nucleoInstavel(Ctx c) {
        Location core = c.c().clone().add(0, 3.2, 0);
        int charge = 55;
        c.w().playSound(core, Sound.BLOCK_BEACON_ACTIVATE, 2f, .5f);
        env.repeat(1, charge, i -> {
            double rad = 1.0 + i * .035;
            sphere(core, rad, 28, p -> c.w().spawnParticle(Particle.FLAME, p, 1, 0, 0, 0, .01));
            dust(c.w(), core, 6, rad * .6, Color.fromRGB(255, 120, 30), 1.8f);
            if (i % 4 == 0) {
                double a = rnd() * Math.PI * 2;
                Location edge = at(c, c.c().getX() + Math.cos(a) * c.r(), c.c().getZ() + Math.sin(a) * c.r()).add(0, 1, 0);
                line(edge, core, 1.1, p -> c.w().spawnParticle(Particle.FLAME, p, 1, .05, .05, .05, 0));
            }
            double strength = .045 + i * .0018;
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r()) continue;
                Vector toward = c.c().toVector().subtract(pl.getLocation().toVector()).setY(0);
                if (toward.lengthSquared() < 4) continue;
                setVel(pl, pl.getVelocity().add(toward.normalize().multiply(strength)));
            }
        });
        env.later(charge + 6, () -> {
            c.w().spawnParticle(Particle.EXPLOSION_EMITTER, core, 2, .5, .5, .5, 0);
            c.w().spawnParticle(Particle.FLAME, core, 160, 3.5, 2.5, 3.5, .25);
            c.w().playSound(core, Sound.ENTITY_GENERIC_EXPLODE, 3f, .6f);
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r() * .85) continue;
                env.hurt(pl, c.base() * 1.6);
                burn(pl, 80);
                Vector away = pl.getLocation().toVector().subtract(c.c().toVector()).setY(0);
                if (away.lengthSquared() < .01) away = new Vector(0, 0, 1);
                away.normalize().multiply(1.4).setY(.55);
                setVel(pl, away);
            }
            ring(c.c().clone().add(0, .2, 0), c.r() * .85, 64, p -> c.w().spawnParticle(Particle.FLAME, p, 2, .1, .3, .1, .02));
        });
        return charge + 40;
    }

    /** Ondas de cinzas quentes se expandem pelo chão; só quem estiver no ar (pulando) escapa. */
    private int anelCinzas(Ctx c) {
        int rings = 3 + (c.tier() > 0 ? 1 : 0);
        int travel = 30;
        for (int n = 0; n < rings; n++) {
            long start = n * 26L;
            Set<UUID> hit = new HashSet<>();
            env.later(start, () -> {
                c.w().playSound(c.c(), Sound.ENTITY_BLAZE_SHOOT, 1.5f, .6f);
                env.repeat(1, travel, i -> {
                    double rad = 1.5 + (c.r() - 1.5) * i / (travel - 1.0);
                    int pts = Math.max(24, (int) (rad * 7));
                    ring(c.c(), rad, pts, p -> {
                        Location g = at(c, p.getX(), p.getZ()).add(0, .15, 0);
                        c.w().spawnParticle(Particle.FLAME, g, 1, .1, .05, .1, .01);
                        c.w().spawnParticle(Particle.ASH, g, 2, .2, .3, .2, 0);
                    });
                    for (Player pl : env.players(c.w())) {
                        double dist = flat(pl.getLocation(), c.c());
                        if (Math.abs(dist - rad) > 1.3 || hit.contains(pl.getUniqueId())) continue;
                        double above = pl.getLocation().getY() - groundY(c.w(), pl.getLocation().getX(), pl.getLocation().getZ(), pl.getLocation().getY());
                        if (above > .6) continue;
                        hit.add(pl.getUniqueId());
                        env.hurt(pl, c.base() * .9);
                        burn(pl, 50);
                    }
                });
            });
        }
        return rings * 26 + travel + 20;
    }

    /** Um vulcão brota no centro: cone de magma temporário, tremor, erupção que lança quem estiver perto e bombas de lava. */
    private int erupcao(Ctx c) {
        double cr = 4;
        for (int dy = 0; dy < 4; dy++) {
            double layer = cr - dy;
            for (int x = -(int) layer; x <= layer; x++) for (int z = -(int) layer; z <= layer; z++) {
                if (x * x + z * z > layer * layer) continue;
                Location p = at(c, c.c().getX() + x, c.c().getZ() + z);
                Block b = new Location(c.w(), p.getX(), p.getY() + dy - 1, p.getZ()).getBlock();
                env.temp(b, dy == 3 ? Material.MAGMA_BLOCK : (dy % 2 == 0 ? Material.BASALT : Material.BLACKSTONE), 150);
            }
        }
        env.repeat(2, 20, i -> {
            c.w().spawnParticle(Particle.FALLING_LAVA, c.c().clone().add(0, 5, 0), 6, 2.5, .5, 2.5, 0);
            c.w().spawnParticle(Particle.LARGE_SMOKE, c.c().clone().add(0, 4, 0), 4, 1.2, .5, 1.2, .02);
            c.w().playSound(c.c(), Sound.ENTITY_WARDEN_HEARTBEAT, 2f, .5f);
        });
        env.later(44, () -> {
            Location top = c.c().clone().add(0, 4, 0);
            c.w().spawnParticle(Particle.EXPLOSION_EMITTER, top, 1, 0, 0, 0, 0);
            c.w().spawnParticle(Particle.LAVA, top, 80, 2, 2, 2, 0);
            c.w().spawnParticle(Particle.FLAME, top, 120, 1.5, 4, 1.5, .3);
            c.w().playSound(top, Sound.ENTITY_GENERIC_EXPLODE, 3f, .5f);
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > cr + 3.5) continue;
                env.hurt(pl, c.base() * 1.8);
                burn(pl, 90);
                Vector away = pl.getLocation().toVector().subtract(c.c().toVector()).setY(0);
                if (away.lengthSquared() < .01) away = new Vector(1, 0, 0);
                setVel(pl, away.normalize().multiply(.7).setY(1.2));
            }
            int bombs = 10 + c.tier() * 4;
            for (int i = 0; i < bombs; i++) {
                Location t = randomIn(c, c.r());
                env.later(i * 4L, () -> meteor(c, t, 14, 1.2));
            }
        });
        return 44 + 10 * 4 + 50;
    }

    // =========================================================================================================
    // TOXICO
    // =========================================================================================================

    /** O chão vira lama borbulhante: lento, veneno e bolhas que estouram em jatos tóxicos. */
    private int pantano(Ctx c) {
        int total = 90;
        disc(c, c.r(), p -> env.temp(floor(p), Material.MUD, total + 15));
        Map<UUID, Integer> last = new HashMap<>();
        env.repeat(5, total / 5, i -> {
            for (int k = 0; k < 14; k++) {
                Location p = randomIn(c, c.r());
                c.w().spawnParticle(Particle.BUBBLE_POP, p.clone().add(0, .3, 0), 3, .3, .1, .3, 0);
                dust(c.w(), p.clone().add(0, .4, 0), 2, .3, Color.fromRGB(90, 200, 70), 1.3f);
            }
            if (i % 3 == 1) {
                Location geyser = randomIn(c, c.r());
                for (double h = 0; h < 3.5; h += .5) dust(c.w(), geyser.clone().add(0, h, 0), 4, .25, Color.fromRGB(110, 255, 90), 1.5f);
                c.w().playSound(geyser, Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT, 1.5f, .8f);
                for (Player pl : env.players(c.w())) if (flat(pl.getLocation(), geyser) <= 1.8) { env.hurt(pl, c.base() * .5); potion(pl, PotionEffectType.POISON, 60, 0); }
            }
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r()) continue;
                potion(pl, PotionEffectType.SLOWNESS, 25, 0);
                if (i - last.getOrDefault(pl.getUniqueId(), -9) >= 4) {
                    last.put(pl.getUniqueId(), i);
                    env.hurt(pl, c.base() * .3);
                    potion(pl, PotionEffectType.POISON, 40, 0);
                }
            }
        });
        return total + 20;
    }

    /** Nuvens de esporos nascem na borda e perseguem devagar os jogadores. */
    private int esporos(Ctx c) {
        int clouds = 3 + c.tier();
        int life = 95;
        for (int n = 0; n < clouds; n++) {
            double a = n * Math.PI * 2 / clouds + rnd();
            Location pos = at(c, c.c().getX() + Math.cos(a) * c.r() * .9, c.c().getZ() + Math.sin(a) * c.r() * .9).add(0, 1.2, 0);
            Map<UUID, Integer> last = new HashMap<>();
            env.repeat(1, life, i -> {
                Player nearest = nearest(env.players(c.w()), pos);
                if (nearest != null) {
                    Vector step = nearest.getLocation().add(0, 1, 0).toVector().subtract(pos.toVector());
                    if (step.lengthSquared() > .25) pos.add(step.normalize().multiply(.17));
                }
                sphere(pos, 2.1, 16, p -> c.w().spawnParticle(Particle.SPORE_BLOSSOM_AIR, p, 1, .1, .1, .1, 0));
                dust(c.w(), pos, 5, 1.2, Color.fromRGB(120, 230, 70), 1.7f);
                if (i % 10 != 0) return;
                for (Player pl : env.players(c.w())) {
                    if (pl.getLocation().add(0, 1, 0).distance(pos) > 2.5) continue;
                    if (i - last.getOrDefault(pl.getUniqueId(), -99) < 10) continue;
                    last.put(pl.getUniqueId(), i);
                    env.hurt(pl, c.base() * .3);
                    potion(pl, PotionEffectType.POISON, 60, c.tier() > 1 ? 1 : 0);
                    potion(pl, PotionEffectType.NAUSEA, 80, 0);
                }
            });
        }
        return life + 15;
    }

    /** Uma cúpula de gás verde cresce e fica; sair dela é a única defesa. */
    private int miasma(Ctx c) {
        int grow = 40, hold = 70;
        Map<UUID, Integer> last = new HashMap<>();
        c.w().playSound(c.c(), Sound.ENTITY_WITHER_AMBIENT, 1.5f, .5f);
        env.repeat(1, grow + hold, i -> {
            double rad = i < grow ? 2 + (c.r() - 2) * i / (double) grow : c.r();
            for (int k = 0; k < 34; k++) {
                double a = rnd() * Math.PI * 2, e = rnd() * Math.PI / 2;
                Location p = c.c().clone().add(Math.cos(a) * Math.cos(e) * rad, Math.sin(e) * rad * .65, Math.sin(a) * Math.cos(e) * rad);
                dust(c.w(), p, 1, 0, Color.fromRGB(100, 210, 70), 2.2f);
            }
            c.w().spawnParticle(Particle.WARPED_SPORE, c.c().clone().add(0, 1, 0), 12, rad * .5, .8, rad * .5, 0);
            if (i % 10 != 0) return;
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > rad) continue;
                potion(pl, PotionEffectType.POISON, 50, 0);
                potion(pl, PotionEffectType.NAUSEA, 90, 0);
                if (i - last.getOrDefault(pl.getUniqueId(), -99) >= 10) { last.put(pl.getUniqueId(), i); env.hurt(pl, c.base() * .35); }
            }
        });
        return grow + hold + 15;
    }

    /** Poças de ácido aparecem sob os jogadores e em pontos aleatórios, avisadas por um anel antes de ferver. */
    private int lodo(Ctx c) {
        int pools = 6 + c.tier() * 2;
        List<Location> centers = new ArrayList<>();
        List<Player> players = env.players(c.w());
        for (int i = 0; i < pools; i++) {
            if (i < players.size() && flat(players.get(i).getLocation(), c.c()) <= c.r() * 1.2) centers.add(at(c, players.get(i).getLocation().getX(), players.get(i).getLocation().getZ()));
            else centers.add(randomIn(c, c.r()));
        }
        env.repeat(3, 10, i -> { for (Location p : centers) ring(p.clone().add(0, .1, 0), 2.3, 22, q -> dust(c.w(), q, 1, 0, Color.fromRGB(150, 255, 90), 1.2f)); });
        env.later(30, () -> {
            for (Location p : centers) disc(c, p, 2.3, q -> env.temp(floor(q), Material.LIME_CONCRETE, 65));
            c.w().playSound(c.c(), Sound.BLOCK_LAVA_EXTINGUISH, 1.5f, .6f);
            Map<UUID, Integer> last = new HashMap<>();
            env.repeat(5, 12, i -> {
                for (Location p : centers) {
                    c.w().spawnParticle(Particle.BUBBLE_POP, p.clone().add(0, .3, 0), 5, 1.2, .1, 1.2, 0);
                    dust(c.w(), p.clone().add(0, .4, 0), 3, 1.1, Color.fromRGB(150, 255, 90), 1.4f);
                }
                for (Player pl : env.players(c.w())) {
                    for (Location p : centers) {
                        if (flat(pl.getLocation(), p) > 2.4) continue;
                        potion(pl, PotionEffectType.POISON, 50, 0);
                        if (i - last.getOrDefault(pl.getUniqueId(), -9) >= 2) { last.put(pl.getUniqueId(), i); env.hurt(pl, c.base() * .45); }
                        break;
                    }
                }
            });
        });
        return 30 + 60 + 20;
    }

    /** Marca alguns jogadores com a praga: quem fica perto de um marcado adoece, e no fim a marca explode. */
    private int praga(Ctx c) {
        List<Player> candidates = new ArrayList<>(env.players(c.w()));
        candidates.removeIf(p -> flat(p.getLocation(), c.c()) > c.r() * 1.4);
        candidates.sort(Comparator.comparingDouble(p -> flat(p.getLocation(), c.c())));
        int marks = Math.min(candidates.size(), 3 + c.tier());
        List<Player> marked = new ArrayList<>(candidates.subList(0, marks));
        int life = 70;
        env.repeat(2, life / 2, i -> {
            for (Player pl : marked) {
                if (!pl.isOnline() || pl.isDead()) continue;
                Location f = pl.getLocation();
                ring(f.clone().add(0, .1, 0), 5, 30, p -> dust(c.w(), p, 1, 0, Color.fromRGB(110, 255, 80), 1.1f));
                for (double h = 0; h < 2.8; h += .4) dust(c.w(), f.clone().add(0, h, 0), 2, .3, Color.fromRGB(80, 200, 60), 1.4f);
                c.w().spawnParticle(Particle.SCULK_SOUL, f.clone().add(0, 2.6, 0), 2, .2, .1, .2, 0);
                if (i % 5 == 0) for (Player other : env.players(c.w())) {
                    if (other.equals(pl) || flat(other.getLocation(), f) > 3.2) continue;
                    potion(other, PotionEffectType.POISON, 50, 0);
                    env.hurt(other, c.base() * .25);
                }
            }
            c.w().playSound(c.c(), Sound.BLOCK_SCULK_SENSOR_CLICKING, 1.5f, .6f + i * .02f);
        });
        env.later(life + 4, () -> {
            for (Player pl : marked) {
                if (!pl.isOnline() || pl.isDead()) continue;
                Location f = pl.getLocation();
                c.w().spawnParticle(Particle.EXPLOSION, f, 3, 1, .5, 1, 0);
                dust(c.w(), f.clone().add(0, 1, 0), 70, 2.2, Color.fromRGB(100, 255, 70), 2.0f);
                c.w().playSound(f, Sound.ENTITY_SPLASH_POTION_BREAK, 2f, .6f);
                for (Player other : env.players(c.w())) {
                    if (flat(other.getLocation(), f) > 5) continue;
                    env.hurt(other, c.base() * 1.2);
                    potion(other, PotionEffectType.POISON, 80, 1);
                }
            }
        });
        return life + 30;
    }

    /** Onda de contágio: quem for atingido passa a doença a quem ficar perto. Entrar na água cura. */
    private int contagio(Ctx c) {
        Set<UUID> infected = new HashSet<>();
        int expand = 22, duration = 110;
        c.w().playSound(c.c(), Sound.ENTITY_ZOMBIE_VILLAGER_CURE, 1.5f, .5f);
        env.repeat(1, expand, i -> {
            double rad = 1 + (c.r() - 1) * i / (expand - 1.0);
            ring(c.c().clone().add(0, .3, 0), rad, Math.max(24, (int) (rad * 6)), p -> {
                dust(c.w(), p, 1, .1, Color.fromRGB(120, 255, 70), 1.5f);
                c.w().spawnParticle(Particle.SPORE_BLOSSOM_AIR, p, 1, .1, .3, .1, 0);
            });
            for (Player pl : env.players(c.w())) if (flat(pl.getLocation(), c.c()) <= rad) infected.add(pl.getUniqueId());
        });
        env.later(expand, () -> env.repeat(5, duration / 5, i -> {
            List<Player> players = env.players(c.w());
            Set<UUID> fresh = new HashSet<>();
            for (Player pl : players) {
                if (!infected.contains(pl.getUniqueId())) continue;
                if (pl.isInWater()) { infected.remove(pl.getUniqueId()); c.w().spawnParticle(Particle.BUBBLE_POP, pl.getLocation().add(0, 1, 0), 20, .4, .6, .4, 0); continue; }
                dust(c.w(), pl.getLocation().add(0, 1.2, 0), 8, .45, Color.fromRGB(110, 230, 60), 1.4f);
                c.w().spawnParticle(Particle.WARPED_SPORE, pl.getLocation().add(0, 1.2, 0), 4, .35, .5, .35, 0);
                if (i % 3 == 0) { env.hurt(pl, c.base() * .3); potion(pl, PotionEffectType.POISON, 40, 0); }
                for (Player other : players)
                    if (!other.equals(pl) && !infected.contains(other.getUniqueId()) && flat(other.getLocation(), pl.getLocation()) <= 3.5) fresh.add(other.getUniqueId());
            }
            infected.addAll(fresh);
        }));
        return expand + duration + 15;
    }

    // =========================================================================================================
    // GLACIAL
    // =========================================================================================================

    /** O chão vira gelo azul escorregadio, com pilares de gelo no caminho, e o frio sobe a cada segundo. */
    private int dominio(Ctx c) {
        int total = 110;
        disc(c, c.r(), p -> env.temp(floor(p), Material.BLUE_ICE, total + 20));
        int pillars = 4 + c.tier() * 2;
        for (int i = 0; i < pillars; i++) {
            Location p = randomIn(c, c.r() * .85);
            for (int h = 0; h < 3; h++) env.temp(new Location(c.w(), p.getX(), p.getY() + h, p.getZ()).getBlock(), Material.PACKED_ICE, total);
            c.w().spawnParticle(Particle.SNOWFLAKE, p.clone().add(0, 1.5, 0), 25, .5, 1, .5, .02);
        }
        c.w().playSound(c.c(), Sound.BLOCK_GLASS_BREAK, 2f, .5f);
        env.repeat(5, total / 5, i -> {
            c.w().spawnParticle(Particle.SNOWFLAKE, c.c().clone().add(0, 1, 0), 40, c.r() * .5, .8, c.r() * .5, .01);
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r()) continue;
                pl.setFreezeTicks(Math.min(160, pl.getFreezeTicks() + 30));
                if (i % 4 == 3) env.hurt(pl, c.base() * .4);
            }
        });
        return total + 25;
    }

    /** Lanças de gelo marcadas no chão despencam do céu e deixam espetos de gelo. */
    private int lancaGelo(Ctx c) {
        int lances = 5 + c.tier() * 2;
        List<Player> players = env.players(c.w());
        for (int i = 0; i < lances; i++) {
            Location t;
            if (!players.isEmpty() && i % 2 == 0) {
                Location pl = players.get(rndInt(players.size())).getLocation();
                t = flat(pl, c.c()) <= c.r() * 1.2 ? at(c, pl.getX(), pl.getZ()) : randomIn(c, c.r());
            } else t = randomIn(c, c.r());
            Location target = t;
            env.later(i * 9L, () -> {
                env.repeat(3, 8, k -> {
                    ring(target.clone().add(0, .1, 0), 2.0, 20, p -> dust(c.w(), p, 1, 0, Color.fromRGB(120, 230, 255), 1.2f));
                    for (double h = 1; h < 14; h += 1.5) dust(c.w(), target.clone().add(0, h, 0), 1, .05, Color.fromRGB(200, 245, 255), .9f);
                });
                c.w().playSound(target, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, .6f);
                env.later(26, () -> {
                    for (double h = 16; h > 0; h -= 1.4) c.w().spawnParticle(Particle.SNOWFLAKE, target.clone().add(0, h, 0), 3, .05, .2, .05, 0);
                    c.w().spawnParticle(Particle.BLOCK, target.clone().add(0, .5, 0), 60, 1, .5, 1, 0, Material.ICE.createBlockData());
                    c.w().spawnParticle(Particle.SNOWFLAKE, target.clone().add(0, 1, 0), 40, 1.2, .8, 1.2, .08);
                    c.w().playSound(target, Sound.BLOCK_GLASS_BREAK, 2f, .7f);
                    for (int h = 0; h < 2; h++) env.temp(new Location(c.w(), target.getX(), target.getY() + h, target.getZ()).getBlock(), Material.PACKED_ICE, 60);
                    for (Player pl : env.players(c.w())) {
                        if (flat(pl.getLocation(), target) > 2.3) continue;
                        env.hurt(pl, c.base() * 1.1);
                        potion(pl, PotionEffectType.SLOWNESS, 60, 1);
                        pl.setFreezeTicks(Math.min(160, pl.getFreezeTicks() + 60));
                    }
                });
            });
        }
        return lances * 9 + 26 + 30;
    }

    /** Nevasca: vento forte empurra todos em uma direção que muda, enquanto o frio cobre a tela. */
    private int nevasca(Ctx c) {
        int total = 100;
        double start = rnd() * Math.PI * 2;
        double turn = (rnd() < .5 ? 1 : -1) * Math.PI / 1.5;
        c.w().playSound(c.c(), Sound.ITEM_ELYTRA_FLYING, 2f, .4f);
        env.repeat(2, total / 2, i -> {
            double angle = start + turn * i / (total / 2.0);
            Vector wind = new Vector(Math.cos(angle), 0, Math.sin(angle));
            for (int k = 0; k < 8; k++) {
                Location p = randomIn(c, c.r()).add(0, 1 + rnd() * 3, 0);
                for (int s = 0; s < 4; s++) c.w().spawnParticle(Particle.SNOWFLAKE, p.clone().add(wind.clone().multiply(s * .8)), 1, .1, .1, .1, 0);
                c.w().spawnParticle(Particle.WHITE_ASH, p, 5, 1.5, 1, 1.5, 0);
            }
            c.w().spawnParticle(Particle.CLOUD, c.c().clone().add(0, 2, 0), 10, c.r() * .5, 1.2, c.r() * .5, 0);
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r() * 1.1) continue;
                setVel(pl, pl.getVelocity().add(wind.clone().multiply(.11)));
                pl.setFreezeTicks(Math.min(170, pl.getFreezeTicks() + 14));
                potion(pl, PotionEffectType.SLOWNESS, 30, 0);
                if (i % 10 == 9) env.hurt(pl, c.base() * .35);
            }
        });
        return total + 15;
    }

    /** Prende jogadores em uma gaiola de gelo compacto; dá para quebrar, mas o frio machuca enquanto isso. */
    private int prisao(Ctx c) {
        List<Player> candidates = new ArrayList<>(env.players(c.w()));
        candidates.removeIf(p -> flat(p.getLocation(), c.c()) > c.r() * 1.2);
        candidates.sort(Comparator.comparingDouble(p -> flat(p.getLocation(), c.c())));
        int cages = Math.min(candidates.size(), 1 + c.tier());
        int life = 90;
        for (int n = 0; n < cages; n++) {
            Player target = candidates.get(n);
            Location base = target.getLocation();
            env.repeat(3, 8, i -> ring(base.clone().add(0, .1, 0), 1.6, 16, p -> dust(c.w(), p, 1, 0, Color.fromRGB(150, 240, 255), 1.2f)));
            env.later(24, () -> {
                if (!target.isOnline() || target.isDead()) return;
                Location f = target.getLocation();
                int bx = f.getBlockX(), by = f.getBlockY(), bz = f.getBlockZ();
                for (int x = -1; x <= 1; x++) for (int y = 0; y <= 2; y++) for (int z = -1; z <= 1; z++) {
                    boolean shell = Math.abs(x) == 1 || Math.abs(z) == 1 || y == 2;
                    if (!shell) continue;
                    Block b = c.w().getBlockAt(bx + x, by + y, bz + z);
                    if (b.getType().isAir() || b.isPassable()) env.temp(b, Material.PACKED_ICE, life);
                }
                c.w().spawnParticle(Particle.BLOCK, f.clone().add(0, 1, 0), 80, 1, 1, 1, 0, Material.PACKED_ICE.createBlockData());
                c.w().playSound(f, Sound.BLOCK_GLASS_BREAK, 2f, .5f);
                env.repeat(10, life / 10, i -> {
                    if (!target.isOnline() || target.isDead()) return;
                    target.setFreezeTicks(Math.min(170, target.getFreezeTicks() + 50));
                    potion(target, PotionEffectType.SLOWNESS, 25, 1);
                    env.hurt(target, c.base() * .3);
                    c.w().spawnParticle(Particle.SNOWFLAKE, target.getLocation().add(0, 1, 0), 10, .6, .8, .6, .02);
                });
            });
        }
        return 24 + life + 15;
    }

    /** Anéis de frio fecham de fora para dentro; pule por cima deles. */
    private int pulsoCrio(Ctx c) {
        int rings = 3 + (c.tier() > 1 ? 1 : 0);
        int travel = 32;
        for (int n = 0; n < rings; n++) {
            Set<UUID> hit = new HashSet<>();
            env.later(n * 22L, () -> {
                c.w().playSound(c.c(), Sound.BLOCK_POWDER_SNOW_BREAK, 2f, .5f);
                env.repeat(1, travel, i -> {
                    double rad = c.r() - (c.r() - 1.5) * i / (travel - 1.0);
                    ring(c.c(), rad, Math.max(28, (int) (rad * 7)), p -> {
                        Location g = at(c, p.getX(), p.getZ()).add(0, .2, 0);
                        c.w().spawnParticle(Particle.SNOWFLAKE, g, 1, .1, .1, .1, .01);
                        dust(c.w(), g, 1, .05, Color.fromRGB(130, 225, 255), 1.3f);
                        if (i % 4 == 0) c.w().spawnParticle(Particle.END_ROD, g.clone().add(0, .3, 0), 1, 0, 0, 0, 0);
                    });
                    for (Player pl : env.players(c.w())) {
                        if (Math.abs(flat(pl.getLocation(), c.c()) - rad) > 1.3 || hit.contains(pl.getUniqueId())) continue;
                        double above = pl.getLocation().getY() - groundY(c.w(), pl.getLocation().getX(), pl.getLocation().getZ(), pl.getLocation().getY());
                        if (above > .6) continue;
                        hit.add(pl.getUniqueId());
                        env.hurt(pl, c.base() * .8);
                        pl.setFreezeTicks(Math.min(170, pl.getFreezeTicks() + 100));
                        potion(pl, PotionEffectType.SLOWNESS, 45, 1);
                    }
                });
            });
        }
        return rings * 22 + travel + 20;
    }

    /** O frio absoluto sobe em espiral, congela todos por um instante e estilhaços de gelo despencam sobre cada um. */
    private int zeroAbsoluto(Ctx c) {
        int charge = 40;
        c.w().playSound(c.c(), Sound.ENTITY_PLAYER_HURT_FREEZE, 2f, .5f);
        env.repeat(1, charge, i -> {
            for (int arm = 0; arm < 3; arm++) {
                double a = i * .28 + arm * Math.PI * 2 / 3;
                double rad = c.r() * (1 - i / (double) charge * .85);
                Location p = c.c().clone().add(Math.cos(a) * rad, i * .22, Math.sin(a) * rad);
                c.w().spawnParticle(Particle.SNOWFLAKE, p, 3, .15, .15, .15, 0);
                dust(c.w(), p, 2, .1, Color.fromRGB(190, 245, 255), 1.5f);
            }
            for (Player pl : env.players(c.w())) if (flat(pl.getLocation(), c.c()) <= c.r()) pl.setFreezeTicks(Math.min(120, pl.getFreezeTicks() + 6));
        });
        env.later(charge, () -> {
            c.w().spawnParticle(Particle.FLASH, c.c().clone().add(0, 2, 0), 1, 0, 0, 0, 0);
            c.w().spawnParticle(Particle.SNOWFLAKE, c.c().clone().add(0, 1.5, 0), 200, c.r() * .5, 2, c.r() * .5, .08);
            c.w().playSound(c.c(), Sound.BLOCK_GLASS_BREAK, 3f, .4f);
            List<Player> frozen = new ArrayList<>();
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r()) continue;
                frozen.add(pl);
                env.hurt(pl, c.base() * .8);
                potion(pl, PotionEffectType.SLOWNESS, 32, 3);
                pl.setFreezeTicks(170);
            }
            int shards = 0;
            for (Player pl : frozen) {
                Location t = at(c, pl.getLocation().getX(), pl.getLocation().getZ());
                long delay = 14L + shards++ * 3L;
                env.repeat(3, 5, k -> ring(t.clone().add(0, .1, 0), 1.7, 16, p -> dust(c.w(), p, 1, 0, Color.fromRGB(190, 245, 255), 1.2f)));
                env.later(delay + 12, () -> {
                    for (double h = 14; h > 0; h -= 1.4) c.w().spawnParticle(Particle.SNOWFLAKE, t.clone().add(0, h, 0), 3, .05, .1, .05, 0);
                    c.w().spawnParticle(Particle.BLOCK, t.clone().add(0, .5, 0), 50, .9, .4, .9, 0, Material.PACKED_ICE.createBlockData());
                    c.w().playSound(t, Sound.BLOCK_GLASS_BREAK, 2f, .6f);
                    for (Player other : env.players(c.w())) if (flat(other.getLocation(), t) <= 2.2) env.hurt(other, c.base() * 1.4);
                });
            }
        });
        return charge + 14 + 40 + 20;
    }

    // =========================================================================================================
    // SOMBRIO
    // =========================================================================================================

    /** Uma fenda no vazio rasga o chão em raios, puxa todos e explode. */
    private int fenda(Ctx c) {
        int pull = 55;
        Location eye = c.c().clone().add(0, 1.6, 0);
        int rays = 6;
        double off = rnd() * Math.PI;
        int steps = (int) Math.ceil(c.r());
        env.repeat(2, steps, i -> {
            for (int r = 0; r < rays; r++) {
                double a = off + r * Math.PI * 2 / rays;
                Location p = at(c, c.c().getX() + Math.cos(a) * (i + 1.5), c.c().getZ() + Math.sin(a) * (i + 1.5));
                env.temp(floor(p), Material.CRYING_OBSIDIAN, pull + 40);
                c.w().spawnParticle(Particle.REVERSE_PORTAL, p.clone().add(0, .3, 0), 4, .2, .2, .2, .05);
            }
        });
        c.w().playSound(eye, Sound.BLOCK_PORTAL_TRIGGER, 1.2f, .5f);
        env.repeat(1, pull, i -> {
            double rad = 1.2 + i * .02;
            ring(eye, rad, 24, p -> c.w().spawnParticle(Particle.PORTAL, p, 2, .1, .1, .1, .3));
            c.w().spawnParticle(Particle.REVERSE_PORTAL, eye, 18, c.r() * .35, 1.2, c.r() * .35, .2);
            dust(c.w(), eye, 8, rad, Color.fromRGB(70, 0, 110), 2.0f);
            double strength = .05 + i * .0016;
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r()) continue;
                Vector toward = c.c().toVector().subtract(pl.getLocation().toVector()).setY(0);
                if (toward.lengthSquared() < 2.25) continue;
                setVel(pl, pl.getVelocity().add(toward.normalize().multiply(strength)));
            }
        });
        env.later(pull + 4, () -> {
            c.w().spawnParticle(Particle.EXPLOSION_EMITTER, eye, 1, 0, 0, 0, 0);
            c.w().spawnParticle(Particle.SOUL_FIRE_FLAME, eye, 120, 2.5, 1.5, 2.5, .2);
            c.w().playSound(eye, Sound.ENTITY_WARDEN_SONIC_BOOM, 3f, .8f);
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > 4.2) continue;
                env.hurt(pl, c.base() * 1.5);
                potion(pl, PotionEffectType.DARKNESS, 70, 0);
                setVel(pl, new Vector(0, .9, 0));
            }
        });
        return pull + 4 + 30;
    }

    /** Marcas do vazio seguem os alvos e depois implodem, puxando para o centro antes de estourar. */
    private int marcaVazio(Ctx c) {
        List<Player> pool = new ArrayList<>(env.players(c.w()));
        pool.removeIf(p -> flat(p.getLocation(), c.c()) > c.r() * 1.4);
        java.util.Collections.shuffle(pool);
        int marks = Math.min(pool.size(), 2 + c.tier());
        List<Player> marked = new ArrayList<>(pool.subList(0, marks));
        int follow = 60;
        env.repeat(2, follow / 2, i -> {
            for (Player pl : marked) {
                if (!pl.isOnline() || pl.isDead()) continue;
                Location f = pl.getLocation();
                double shrink = 4.5 - 2.0 * i / (follow / 2.0);
                ring(f.clone().add(0, .1, 0), shrink, 28, p -> dust(c.w(), p, 1, 0, Color.fromRGB(150, 60, 255), 1.3f));
                c.w().spawnParticle(Particle.SCULK_SOUL, f.clone().add(0, 2.4, 0), 2, .15, .1, .15, 0);
                c.w().spawnParticle(Particle.REVERSE_PORTAL, f.clone().add(0, 1, 0), 6, .4, .8, .4, .05);
            }
            c.w().playSound(c.c(), Sound.BLOCK_BEACON_AMBIENT, 1.5f, .5f + i * .03f);
        });
        env.later(follow + 2, () -> {
            for (Player pl : marked) {
                if (!pl.isOnline() || pl.isDead()) continue;
                Location f = pl.getLocation().clone();
                env.repeat(1, 10, i -> {
                    c.w().spawnParticle(Particle.REVERSE_PORTAL, f.clone().add(0, 1, 0), 25, 3, 1, 3, .15);
                    for (Player other : env.players(c.w())) {
                        if (flat(other.getLocation(), f) > 6.5) continue;
                        Vector toward = f.toVector().subtract(other.getLocation().toVector()).setY(0);
                        if (toward.lengthSquared() < 1) continue;
                        setVel(other, other.getVelocity().add(toward.normalize().multiply(.14)));
                    }
                });
                env.later(12, () -> {
                    c.w().spawnParticle(Particle.EXPLOSION, f.clone().add(0, 1, 0), 3, 1, .5, 1, 0);
                    c.w().spawnParticle(Particle.SOUL_FIRE_FLAME, f.clone().add(0, 1, 0), 60, 1.8, 1, 1.8, .15);
                    c.w().playSound(f, Sound.ENTITY_ENDERMAN_SCREAM, 1.5f, .5f);
                    for (Player other : env.players(c.w())) {
                        if (flat(other.getLocation(), f) > 3.6) continue;
                        env.hurt(other, c.base() * 1.3);
                        potion(other, PotionEffectType.DARKNESS, 50, 0);
                    }
                });
            }
        });
        return follow + 2 + 12 + 20;
    }

    /** O céu escurece com um disco negro; feixes sombrios giram como ponteiros de relógio a partir do centro. */
    private int eclipse(Ctx c) {
        int total = 100;
        int arms = 3 + (c.tier() > 1 ? 1 : 0);
        double a0 = rnd() * Math.PI * 2;
        double dir = rnd() < .5 ? 1 : -1;
        Location disc = c.c().clone().add(0, 13, 0);
        c.w().playSound(c.c(), Sound.ENTITY_WITHER_SPAWN, 1.2f, .5f);
        for (Player pl : env.players(c.w())) if (flat(pl.getLocation(), c.c()) <= c.r() * 1.2) potion(pl, PotionEffectType.DARKNESS, total + 20, 0);
        Map<UUID, Integer> last = new HashMap<>();
        env.repeat(1, total, i -> {
            ring(disc, 5.5, 40, p -> dust(c.w(), p, 1, 0, Color.fromRGB(255, 150, 60), 1.4f));
            for (int k = 0; k < 20; k++) {
                double a = rnd() * Math.PI * 2, d = Math.sqrt(rnd()) * 5;
                dust(c.w(), disc.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d), 1, 0, Color.fromRGB(10, 0, 20), 2.5f);
            }
            if (i < 20) return;
            double angle = a0 + dir * (i - 20) * Math.toRadians(4.0);
            for (int arm = 0; arm < arms; arm++) {
                double a = angle + arm * Math.PI * 2 / arms;
                for (double d = 1.5; d <= c.r(); d += 1.0) {
                    Location p = at(c, c.c().getX() + Math.cos(a) * d, c.c().getZ() + Math.sin(a) * d).add(0, .6, 0);
                    c.w().spawnParticle(Particle.SOUL_FIRE_FLAME, p, 1, .08, .4, .08, 0);
                    dust(c.w(), p, 1, .15, Color.fromRGB(60, 0, 100), 1.6f);
                }
                for (Player pl : env.players(c.w())) {
                    Location l = pl.getLocation();
                    double px = l.getX() - c.c().getX(), pz = l.getZ() - c.c().getZ();
                    double along = px * Math.cos(a) + pz * Math.sin(a);
                    double across = Math.abs(-px * Math.sin(a) + pz * Math.cos(a));
                    if (along < 1 || along > c.r() || across > 1.3 || i - last.getOrDefault(pl.getUniqueId(), -99) < 15) continue;
                    last.put(pl.getUniqueId(), i);
                    env.hurt(pl, c.base() * .8);
                    setVel(pl, pl.getVelocity().add(new Vector(-Math.sin(a) * dir, .25, Math.cos(a) * dir).multiply(.7)));
                }
            }
            if (i % 12 == 0) c.w().playSound(c.c(), Sound.ENTITY_PHANTOM_SWOOP, 1.5f, .5f);
        });
        return total + 20;
    }

    /** Correntes de sombra prendem alguns jogadores e os arrastam até o centro. */
    private int correntes(Ctx c) {
        List<Player> pool = new ArrayList<>(env.players(c.w()));
        pool.removeIf(p -> flat(p.getLocation(), c.c()) > c.r() * 1.3);
        pool.sort(Comparator.comparingDouble((Player p) -> flat(p.getLocation(), c.c())).reversed());
        int chains = Math.min(pool.size(), 2 + c.tier());
        List<Player> bound = new ArrayList<>(pool.subList(0, chains));
        Location hub = c.c().clone().add(0, 1.4, 0);
        int total = 55;
        c.w().playSound(hub, Sound.BLOCK_CHAIN_PLACE, 2f, .5f);
        env.repeat(2, total / 2, i -> {
            for (Player pl : bound) {
                if (!pl.isOnline() || pl.isDead()) continue;
                Location to = pl.getLocation().add(0, 1, 0);
                line(hub, to, .6, p -> {
                    dust(c.w(), p, 1, 0, Color.fromRGB(70, 60, 90), 1.2f);
                    if (rnd() < .3) c.w().spawnParticle(Particle.SOUL, p, 1, 0, 0, 0, 0);
                });
                potion(pl, PotionEffectType.SLOWNESS, 12, 2);
                Vector toward = c.c().toVector().subtract(pl.getLocation().toVector()).setY(0);
                if (toward.lengthSquared() > 6) setVel(pl, pl.getVelocity().add(toward.normalize().multiply(.2)));
                if (i % 5 == 4) env.hurt(pl, c.base() * .35);
            }
        });
        env.later(total, () -> {
            for (Player pl : bound) {
                if (!pl.isOnline()) continue;
                c.w().spawnParticle(Particle.SOUL, pl.getLocation().add(0, 1, 0), 30, .4, .6, .4, .08);
                c.w().playSound(pl.getLocation(), Sound.BLOCK_CHAIN_BREAK, 1.5f, .8f);
            }
        });
        return total + 20;
    }

    /** Fendas retas cortam a arena; cada uma é marcada antes e depois explode em colunas de fogo-alma. */
    private int ruptura(Ctx c) {
        int cracks = 4 + c.tier();
        for (int n = 0; n < cracks; n++) {
            double angle = rnd() * Math.PI;
            double shift = (rnd() - .5) * c.r() * .8;
            double ox = c.c().getX() + Math.cos(angle + Math.PI / 2) * shift;
            double oz = c.c().getZ() + Math.sin(angle + Math.PI / 2) * shift;
            List<Location> pts = new ArrayList<>();
            for (double d = -c.r(); d <= c.r(); d += 1.4) pts.add(at(c, ox + Math.cos(angle) * d, oz + Math.sin(angle) * d));
            long start = n * 12L;
            env.later(start, () -> {
                env.repeat(3, 8, i -> {
                    for (Location p : pts) {
                        dust(c.w(), p.clone().add(0, .15, 0), 1, .1, Color.fromRGB(160, 70, 255), 1.3f);
                        dust(c.w(), p.clone().add(Math.cos(angle + Math.PI / 2) * 1.2, .15, Math.sin(angle + Math.PI / 2) * 1.2), 1, 0, Color.fromRGB(80, 20, 140), 1.0f);
                        dust(c.w(), p.clone().add(-Math.cos(angle + Math.PI / 2) * 1.2, .15, -Math.sin(angle + Math.PI / 2) * 1.2), 1, 0, Color.fromRGB(80, 20, 140), 1.0f);
                    }
                });
                c.w().playSound(c.c(), Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 1f, .6f);
                env.later(26, () -> {
                    Set<UUID> hit = new HashSet<>();
                    for (Location p : pts) {
                        env.temp(floor(p), Material.CRYING_OBSIDIAN, 70);
                        for (double h = 0; h < 5; h += .5) c.w().spawnParticle(Particle.SOUL_FIRE_FLAME, p.clone().add(0, h, 0), 2, .3, .05, .3, .03);
                        c.w().spawnParticle(Particle.REVERSE_PORTAL, p.clone().add(0, 1, 0), 10, .5, 1, .5, .1);
                        for (Player pl : env.players(c.w())) {
                            if (flat(pl.getLocation(), p) > 1.7 || !hit.add(pl.getUniqueId())) continue;
                            env.hurt(pl, c.base() * 1.2);
                            setVel(pl, new Vector(0, 1.0, 0));
                        }
                    }
                    c.w().playSound(c.c(), Sound.ENTITY_GENERIC_EXPLODE, 1.5f, .6f);
                });
            });
        }
        return cracks * 12 + 26 + 40;
    }

    /** Um buraco negro cresce no alto, puxa cada vez mais forte e colapsa numa onda de choque. */
    private int colapso(Ctx c) {
        Location core = c.c().clone().add(0, 3.2, 0);
        int charge = 65;
        disc(c, 3.5, p -> env.temp(floor(p), Material.CRYING_OBSIDIAN, charge + 50));
        c.w().playSound(core, Sound.BLOCK_END_PORTAL_SPAWN, 2f, .5f);
        Map<UUID, Integer> last = new HashMap<>();
        env.repeat(1, charge, i -> {
            double size = .8 + i * .02;
            sphere(core, size, 26, p -> dust(c.w(), p, 1, 0, Color.fromRGB(10, 0, 20), 2.6f));
            for (int k = 0; k < 28; k++) {
                double a = i * .35 + k * Math.PI * 2 / 28;
                dust(c.w(), core.clone().add(Math.cos(a) * 3.2, 0, Math.sin(a) * 3.2), 1, .05, k % 3 == 0 ? Color.fromRGB(255, 140, 60) : Color.fromRGB(150, 60, 255), 1.4f);
            }
            for (int k = 0; k < 3; k++) {
                double a = rnd() * Math.PI * 2;
                Location edge = core.clone().add(Math.cos(a) * c.r(), (rnd() - .5) * 3, Math.sin(a) * c.r());
                line(edge, core, 1.3, p -> c.w().spawnParticle(Particle.REVERSE_PORTAL, p, 1, 0, 0, 0, 0));
            }
            double strength = .04 + i * .0025;
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r()) continue;
                Vector toward = c.c().toVector().subtract(pl.getLocation().toVector()).setY(0);
                double dist = toward.length();
                if (dist > 1.5) setVel(pl, pl.getVelocity().add(toward.normalize().multiply(strength)));
                if (dist < 2.6 && i - last.getOrDefault(pl.getUniqueId(), -99) >= 10) { last.put(pl.getUniqueId(), i); env.hurt(pl, c.base() * .5); }
            }
        });
        env.later(charge + 4, () -> {
            c.w().spawnParticle(Particle.FLASH, core, 1, 0, 0, 0, 0);
            c.w().spawnParticle(Particle.EXPLOSION_EMITTER, core, 2, .5, .5, .5, 0);
            c.w().spawnParticle(Particle.SOUL_FIRE_FLAME, core, 200, 3, 2, 3, .35);
            c.w().playSound(core, Sound.ENTITY_WARDEN_SONIC_BOOM, 3f, .5f);
            c.w().playSound(core, Sound.ENTITY_GENERIC_EXPLODE, 3f, .5f);
            ring(c.c().clone().add(0, .3, 0), c.r() * .7, 64, p -> c.w().spawnParticle(Particle.SOUL_FIRE_FLAME, p, 2, .1, .3, .1, .02));
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), c.c()) > c.r() * .7) continue;
                env.hurt(pl, c.base() * 2.0);
                Vector away = pl.getLocation().toVector().subtract(c.c().toVector()).setY(0);
                if (away.lengthSquared() < .01) away = new Vector(1, 0, 0);
                setVel(pl, away.normalize().multiply(1.6).setY(.6));
            }
        });
        return charge + 4 + 30;
    }

    // =========================================================================================================
    // TEMPESTUOSO
    // =========================================================================================================

    /** Raios caem um a um sobre jogadores e pontos aleatórios, cada um avisado por uma coluna de faíscas. */
    private int descarga(Ctx c) {
        int strikes = 6 + c.tier() * 3;
        List<Player> players = env.players(c.w());
        for (int i = 0; i < strikes; i++) {
            Location t;
            if (!players.isEmpty() && rnd() < .7) {
                Location pl = players.get(rndInt(players.size())).getLocation();
                t = flat(pl, c.c()) <= c.r() * 1.2 ? at(c, pl.getX(), pl.getZ()) : randomIn(c, c.r());
            } else t = randomIn(c, c.r());
            Location target = t;
            env.later(i * 11L, () -> strike(c, target, 20, 1.0));
        }
        return strikes * 11 + 20 + 25;
    }

    /** Um arco elétrico salta do dragão para o jogador mais próximo e depois de jogador em jogador. Quem está longe escapa. */
    private int arco(Ctx c) {
        int chains = 1 + (c.tier() > 0 ? 1 : 0);
        int hops = 6 + c.tier() * 2;
        for (int n = 0; n < chains; n++) {
            env.later(n * 12L, () -> {
                EnderDragon dragon = env.dragon();
                Location from = dragon != null ? dragon.getEyeLocation() : c.c().clone().add(0, 15, 0);
                List<Player> remaining = new ArrayList<>(env.players(c.w()));
                remaining.removeIf(p -> flat(p.getLocation(), c.c()) > c.r() * 1.5);
                Player first = nearest(remaining, c.c());
                if (first == null) return;
                jump(c, from, first, remaining, hops, 1.0, 0);
            });
        }
        return chains * 12 + hops * 6 + 30;
    }

    private void jump(Ctx c, Location from, Player target, List<Player> remaining, int hopsLeft, double factor, int index) {
        if (hopsLeft <= 0 || target == null || !target.isOnline() || target.isDead()) return;
        remaining.remove(target);
        Location to = target.getLocation().add(0, 1, 0);
        line(from, to, .5, p -> {
            c.w().spawnParticle(Particle.ELECTRIC_SPARK, p, 2, .12, .12, .12, .02);
            dust(c.w(), p, 1, 0, Color.fromRGB(110, 240, 255), 1.2f);
        });
        c.w().spawnParticle(Particle.ELECTRIC_SPARK, to, 25, .4, .6, .4, .15);
        c.w().playSound(to, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, .8f, 1.4f + index * .05f);
        env.hurt(target, c.base() * Math.max(.45, factor));
        potion(target, PotionEffectType.SLOWNESS, 20, 0);
        Player next = null;
        double best = 49;
        for (Player candidate : remaining) {
            double d = candidate.getLocation().distanceSquared(target.getLocation());
            if (d < best) { best = d; next = candidate; }
        }
        Player chosen = next;
        if (chosen != null) env.later(6, () -> jump(c, to, chosen, remaining, hopsLeft - 1, factor - .08, index + 1));
    }

    /** Um tornado nasce no centro e anda atrás do jogador mais próximo, jogando para o alto quem pegar. */
    private int tromba(Ctx c) {
        Location pos = c.c().clone();
        int life = 105;
        double[] spin = {0};
        Map<UUID, Integer> last = new HashMap<>();
        c.w().playSound(c.c(), Sound.ENTITY_PHANTOM_FLAP, 2f, .4f);
        env.repeat(1, life, i -> {
            Player nearest = nearest(env.players(c.w()), pos);
            if (nearest != null) {
                Vector step = nearest.getLocation().toVector().subtract(pos.toVector()).setY(0);
                if (step.lengthSquared() > 1) pos.add(step.normalize().multiply(.13));
            }
            double gy = groundY(c.w(), pos.getX(), pos.getZ(), pos.getY());
            spin[0] += .45;
            for (double h = 0; h < 12; h += .8) {
                double rad = .6 + h * .26;
                for (int k = 0; k < 3; k++) {
                    double a = spin[0] + h * .5 + k * Math.PI * 2 / 3;
                    Location p = new Location(c.w(), pos.getX() + Math.cos(a) * rad, gy + h, pos.getZ() + Math.sin(a) * rad);
                    c.w().spawnParticle(Particle.CLOUD, p, 1, .05, .05, .05, 0);
                    if (k == 0) dust(c.w(), p, 1, 0, Color.fromRGB(190, 200, 210), 1.8f);
                }
            }
            c.w().spawnParticle(Particle.ELECTRIC_SPARK, new Location(c.w(), pos.getX(), gy + 6, pos.getZ()), 4, 1.5, 4, 1.5, .1);
            for (Player pl : env.players(c.w())) {
                double dist = flat(pl.getLocation(), pos);
                if (dist > 3.4) continue;
                double side = spin[0];
                Vector tangent = new Vector(-Math.sin(side), 0, Math.cos(side)).multiply(.25);
                setVel(pl, pl.getVelocity().multiply(.6).add(new Vector(0, .5, 0)).add(tangent));
                if (i - last.getOrDefault(pl.getUniqueId(), -99) >= 12) { last.put(pl.getUniqueId(), i); env.hurt(pl, c.base() * .35); }
            }
        });
        return life + 15;
    }

    /** O céu pisca, e um trovão colossal cai no centro com onda de choque, deixando o chão chamuscado. */
    private int trovao(Ctx c) {
        int warn = 42;
        Location sky = c.c().clone().add(0, 18, 0);
        env.repeat(3, warn / 3, i -> {
            ring(c.c().clone().add(0, .15, 0), c.r() * .5 * (1 - i / (warn / 3.0) * .4), 40, p -> dust(c.w(), p, 1, 0, Color.fromRGB(255, 240, 120), 1.3f));
            c.w().spawnParticle(Particle.ELECTRIC_SPARK, sky, 30, c.r() * .4, 1.5, c.r() * .4, .25);
            c.w().spawnParticle(Particle.CLOUD, sky, 20, c.r() * .5, 1, c.r() * .5, 0);
            c.w().playSound(c.c(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, .8f, .5f + i * .06f);
        });
        env.later(warn, () -> {
            c.w().spawnParticle(Particle.FLASH, sky, 1, 0, 0, 0, 0);
            for (int k = 0; k < 3; k++) c.w().strikeLightningEffect(c.c().clone().add((rnd() - .5) * 2, 0, (rnd() - .5) * 2));
            for (double h = 0; h < 18; h += .7) c.w().spawnParticle(Particle.ELECTRIC_SPARK, c.c().clone().add(0, h, 0), 6, .35, .1, .35, .15);
            disc(c, 3.2, p -> env.temp(floor(p), Material.BLACKSTONE, 110));
            c.w().spawnParticle(Particle.EXPLOSION_EMITTER, c.c(), 1, 0, 0, 0, 0);
            Set<UUID> hit = new HashSet<>();
            env.repeat(1, 14, i -> {
                double rad = 1.5 + (c.r() - 1.5) * i / 13.0;
                ring(c.c().clone().add(0, .2, 0), rad, Math.max(28, (int) (rad * 6)), p -> c.w().spawnParticle(Particle.ELECTRIC_SPARK, p, 1, .1, .2, .1, .05));
                for (Player pl : env.players(c.w())) {
                    double dist = flat(pl.getLocation(), c.c());
                    if (Math.abs(dist - rad) > 1.5 || !hit.add(pl.getUniqueId())) continue;
                    env.hurt(pl, c.base() * (dist < c.r() * .45 ? 1.8 : .9));
                    potion(pl, PotionEffectType.SLOWNESS, 40, 1);
                    Vector away = pl.getLocation().toVector().subtract(c.c().toVector()).setY(0);
                    if (away.lengthSquared() < .01) away = new Vector(1, 0, 0);
                    setVel(pl, away.normalize().multiply(1.0).setY(.45));
                }
            });
        });
        return warn + 14 + 30;
    }

    /** Quatro hastes de ferro surgem no chão e ligam feixes elétricos entre si; cruzar um feixe dá choque. */
    private int campo(Ctx c) {
        int total = 130;
        double ring = c.r() * .68;
        double off = rnd() * Math.PI;
        List<Location> rods = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            double a = off + i * Math.PI / 2;
            Location p = at(c, c.c().getX() + Math.cos(a) * ring, c.c().getZ() + Math.sin(a) * ring);
            rods.add(p);
            for (int h = 0; h < 2; h++) env.temp(new Location(c.w(), p.getX(), p.getY() + h, p.getZ()).getBlock(), Material.LIGHTNING_ROD, total);
            c.w().strikeLightningEffect(p);
        }
        Map<UUID, Integer> last = new HashMap<>();
        env.repeat(2, total / 2, i -> {
            boolean live = i >= 12;
            boolean diagonals = (i / 15) % 2 == 1;
            for (int a = 0; a < 4; a++) {
                int b = diagonals ? (a + 2) % 4 : (a + 1) % 4;
                if (diagonals && a > b) continue;
                Location from = rods.get(a).clone().add(0, 1.5, 0), to = rods.get(b).clone().add(0, 1.5, 0);
                if (!live) {
                    line(from, to, 1.6, p -> dust(c.w(), p, 1, 0, Color.fromRGB(150, 220, 255), .9f));
                    continue;
                }
                line(from, to, .5, p -> {
                    c.w().spawnParticle(Particle.ELECTRIC_SPARK, p, 1, .06, .5, .06, .02);
                    dust(c.w(), p, 1, .05, Color.fromRGB(110, 240, 255), 1.3f);
                });
                for (Player pl : env.players(c.w())) {
                    Location l = pl.getLocation();
                    if (l.getY() - rods.get(a).getY() > 3.2 || l.getY() < rods.get(a).getY() - 1) continue;
                    if (distToSegment(l.getX(), l.getZ(), from.getX(), from.getZ(), to.getX(), to.getZ()) > 1.0) continue;
                    if (i - last.getOrDefault(pl.getUniqueId(), -99) < 8) continue;
                    last.put(pl.getUniqueId(), i);
                    env.hurt(pl, c.base() * .9);
                    potion(pl, PotionEffectType.SLOWNESS, 25, 1);
                    c.w().spawnParticle(Particle.ELECTRIC_SPARK, l.clone().add(0, 1, 0), 30, .4, .7, .4, .2);
                    c.w().playSound(l, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, .8f, 1.6f);
                }
            }
            if (i % 8 == 0) c.w().playSound(c.c(), Sound.BLOCK_BEACON_AMBIENT, 1.5f, 1.4f);
        });
        return total + 20;
    }

    /** Tempestade de verdade: o clima da arena muda, o céu escurece, o vento empurra e raios caem sem parar. */
    private int tempestade(Ctx c) {
        int total = 130;
        boolean hadStorm = c.w().hasStorm(), hadThunder = c.w().isThundering();
        c.w().setStorm(true);
        c.w().setThundering(true);
        c.w().setWeatherDuration(total + 40);
        c.w().setThunderDuration(total + 40);
        Runnable restore = () -> { c.w().setStorm(hadStorm); c.w().setThundering(hadThunder); };
        env.cleanup(restore);
        env.later(total + 10, restore);
        int strikes = 12 + c.tier() * 4;
        for (int i = 0; i < strikes; i++) {
            Location t = randomIn(c, c.r());
            env.later(10L + i * (total - 20L) / strikes, () -> strike(c, t, 14, .9));
        }
        double start = rnd() * Math.PI * 2;
        env.repeat(2, total / 2, i -> {
            double angle = start + i * .06;
            Vector wind = new Vector(Math.cos(angle), 0, Math.sin(angle));
            c.w().spawnParticle(Particle.CLOUD, c.c().clone().add(0, 14, 0), 25, c.r() * .6, 1.2, c.r() * .6, 0);
            c.w().spawnParticle(Particle.LARGE_SMOKE, c.c().clone().add(0, 13, 0), 10, c.r() * .6, 1, c.r() * .6, 0);
            for (int k = 0; k < 10; k++) {
                Location p = randomIn(c, c.r()).add(0, 2 + rnd() * 4, 0);
                c.w().spawnParticle(Particle.ELECTRIC_SPARK, p, 1, .1, .1, .1, .02);
            }
            for (Player pl : env.players(c.w())) if (flat(pl.getLocation(), c.c()) <= c.r() * 1.1) setVel(pl, pl.getVelocity().add(wind.clone().multiply(.07)));
        });
        return total + 20;
    }

    // =========================================================================================================
    // Comum
    // =========================================================================================================

    /** Pulso simples para elementos sem habilidades próprias. */
    private int pulso(Ctx c) {
        ring(c.c().clone().add(0, .3, 0), c.r(), 48, p -> c.w().spawnParticle(Particle.PORTAL, p, 3, .1, .2, .1, .1));
        c.w().playSound(c.c(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1.5f, .8f);
        for (Player pl : env.players(c.w())) if (flat(pl.getLocation(), c.c()) <= c.r()) env.hurt(pl, c.base());
        return 30;
    }

    /** Meteoro: marca no chão, queda em coluna de fogo e poça de magma temporária. */
    private void meteor(Ctx c, Location target, int height, double power) {
        env.repeat(2, 6, i -> ring(target.clone().add(0, .1, 0), 2.6, 20, p -> dust(c.w(), p, 1, 0, Color.fromRGB(255, 90, 30), 1.2f)));
        int fall = 8;
        env.later(12, () -> {
            c.w().playSound(target, Sound.ENTITY_BLAZE_SHOOT, 1.2f, .6f);
            env.repeat(1, fall, i -> {
                double y = height * (1 - (i + 1) / (double) fall);
                Location p = target.clone().add(0, y, 0);
                c.w().spawnParticle(Particle.FLAME, p, 12, .4, .5, .4, .03);
                c.w().spawnParticle(Particle.LAVA, p, 2, .3, .3, .3, 0);
                c.w().spawnParticle(Particle.LARGE_SMOKE, p.clone().add(0, 1.2, 0), 3, .3, .6, .3, .01);
            });
            env.later(fall + 1, () -> {
                c.w().spawnParticle(Particle.EXPLOSION, target.clone().add(0, .5, 0), 2, .4, .3, .4, 0);
                c.w().spawnParticle(Particle.FLAME, target.clone().add(0, .5, 0), 40, 1.3, .3, 1.3, .12);
                c.w().playSound(target, Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 1.1f);
                disc(c, target, 2.0, q -> env.temp(floor(q), Material.MAGMA_BLOCK, 55));
                for (Player pl : env.players(c.w())) {
                    if (flat(pl.getLocation(), target) > 2.9) continue;
                    env.hurt(pl, c.base() * .8 * power);
                    burn(pl, 60);
                    Vector away = pl.getLocation().toVector().subtract(target.toVector()).setY(0);
                    if (away.lengthSquared() < .01) away = new Vector(1, 0, 0);
                    setVel(pl, away.normalize().multiply(.55).setY(.45));
                }
            });
        });
    }

    /** Raio avisado por anel e coluna de faíscas; o dano só acontece quando o raio cai. */
    private void strike(Ctx c, Location target, int warnTicks, double power) {
        env.repeat(3, Math.max(2, warnTicks / 3), i -> {
            ring(target.clone().add(0, .1, 0), 2.8, 24, p -> dust(c.w(), p, 1, 0, Color.fromRGB(255, 240, 110), 1.3f));
            for (double h = 1; h < 16; h += 1.6) c.w().spawnParticle(Particle.ELECTRIC_SPARK, target.clone().add(0, h, 0), 1, .05, .1, .05, 0);
        });
        c.w().playSound(target, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.4f, 1.6f);
        env.later(warnTicks, () -> {
            c.w().strikeLightningEffect(target);
            c.w().spawnParticle(Particle.ELECTRIC_SPARK, target.clone().add(0, 1, 0), 50, 1.2, 1, 1.2, .2);
            for (Player pl : env.players(c.w())) {
                if (flat(pl.getLocation(), target) > 3.0) continue;
                env.hurt(pl, c.base() * power);
                potion(pl, PotionEffectType.SLOWNESS, 25, 0);
            }
        });
    }

    // ---- utilidades -----------------------------------------------------------------------------------------

    private static String canon(String element) {
        return switch (element) {
            case "fire", "igneo" -> "fire";
            case "toxic", "toxico" -> "toxic";
            case "ice", "glacial" -> "ice";
            case "shadow", "sombrio" -> "shadow";
            case "storm", "tempestuoso" -> "storm";
            default -> element;
        };
    }

    private static double rnd() { return ThreadLocalRandom.current().nextDouble(); }
    private static int rndInt(int bound) { return ThreadLocalRandom.current().nextInt(Math.max(1, bound)); }

    private static double flat(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }

    /** Distância horizontal de um ponto a um segmento. */
    private static double distToSegment(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az;
        double len2 = dx * dx + dz * dz;
        double t = len2 < 1e-6 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len2));
        return Math.hypot(px - (ax + dx * t), pz - (az + dz * t));
    }

    private static double groundY(World w, double x, double z, double ref) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int y = (int) Math.floor(ref) + 3; y >= ref - 14 && y >= w.getMinHeight(); y--) {
            Block b = w.getBlockAt(bx, y, bz);
            if (!b.isPassable() && !b.isLiquid()) return y + 1.0;
        }
        return ref;
    }

    private static Location at(Ctx c, double x, double z) { return new Location(c.w(), x, groundY(c.w(), x, z, c.c().getY()), z); }

    private static Block floor(Location surface) { return new Location(surface.getWorld(), surface.getX(), surface.getY() - .5, surface.getZ()).getBlock(); }

    private static Location randomIn(Ctx c, double maxRadius) {
        double a = rnd() * Math.PI * 2, d = Math.sqrt(rnd()) * maxRadius;
        return at(c, c.c().getX() + Math.cos(a) * d, c.c().getZ() + Math.sin(a) * d);
    }

    private static Player nearest(List<Player> players, Location from) {
        Player best = null;
        double d = Double.MAX_VALUE;
        for (Player p : players) {
            double x = flat(p.getLocation(), from);
            if (x < d) { d = x; best = p; }
        }
        return best;
    }

    private void disc(Ctx c, double radius, java.util.function.Consumer<Location> each) { disc(c, c.c(), radius, each); }

    private void disc(Ctx c, Location center, double radius, java.util.function.Consumer<Location> each) {
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            if (x * x + z * z > radius * radius) continue;
            each.accept(at(c, center.getX() + x, center.getZ() + z));
        }
    }

    private static void ring(Location center, double radius, int points, java.util.function.Consumer<Location> each) {
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            each.accept(center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius));
        }
    }

    private static void sphere(Location center, double radius, int points, java.util.function.Consumer<Location> each) {
        for (int i = 0; i < points; i++) {
            double y = 1 - 2.0 * (i + .5) / points;
            double r = Math.sqrt(1 - y * y), a = i * 2.399963;
            each.accept(center.clone().add(Math.cos(a) * r * radius, y * radius, Math.sin(a) * r * radius));
        }
    }

    private static void line(Location a, Location b, double step, java.util.function.Consumer<Location> each) {
        Vector v = b.toVector().subtract(a.toVector());
        double len = v.length();
        if (len < .01) return;
        v.normalize().multiply(step);
        Location p = a.clone();
        for (double d = 0; d <= len; d += step) { each.accept(p.clone()); p.add(v); }
    }

    private static void dust(World w, Location l, int count, double spread, Color color, float size) {
        w.spawnParticle(Particle.DUST, l, count, spread, spread, spread, 0, new Particle.DustOptions(color, size));
    }

    private static void burn(Player p, int ticks) { p.setFireTicks(Math.max(p.getFireTicks(), ticks)); }

    // Limites de empurrão: os golpes antigos jogavam o jogador para fora da arena. Horizontal e vertical são limitados
    // em toda habilidade, inclusive nos puxões que se somam a cada tick.
    private static final double MAX_HORIZONTAL = 0.55;
    private static final double MAX_UP = 0.6;
    private static final double MAX_DOWN = -0.8;

    private static void setVel(Player p, Vector v) {
        Vector out = v.clone();
        double horizontal = Math.hypot(out.getX(), out.getZ());
        if (horizontal > MAX_HORIZONTAL) { double scale = MAX_HORIZONTAL / horizontal; out.setX(out.getX() * scale); out.setZ(out.getZ() * scale); }
        out.setY(Math.max(MAX_DOWN, Math.min(MAX_UP, out.getY())));
        p.setVelocity(out);
    }

    private static void push(Player p, double x, double y, double z) {
        setVel(p, new Vector(x, y, z));
    }

    private static void potion(Player p, PotionEffectType type, int ticks, int amplifier) {
        p.addPotionEffect(new PotionEffect(type, ticks, amplifier, false, true, true));
    }
}
