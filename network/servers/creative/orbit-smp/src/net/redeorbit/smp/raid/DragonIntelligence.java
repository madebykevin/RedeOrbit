package net.redeorbit.smp.raid;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Hybrid ODI core: vanilla dragon flight stays in control; Orbit chooses targets and executes warned arena abilities. */
public final class DragonIntelligence implements AutoCloseable {
    public record View(World world, EnderDragon dragon, List<Player> participants, String element,
                       int dangerTier, int participantCount) {}

    public interface Host {
        View view();
        void announce(String miniMessage);
        void damage(Player player, EnderDragon source, double amount);
    }

    private enum Phase { AWAKENING, FURY, DESPAIR }
    private record Skill(String key, String title, int pattern) {}
    private record Threat(double damage, long updatedAt) {}
    private record Patch(Block block, BlockData before, Material placed) {}

    private final JavaPlugin plugin;
    private final Host host;
    private final Map<UUID, Threat> threat = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<Block, Patch> patches = new HashMap<>();
    private final Set<BukkitTask> tasks = new HashSet<>();
    private final BukkitTask decisionTask;
    private final BukkitTask elementalTrailTask;
    private UUID lastTarget;
    private UUID forcedTarget;
    private long forcedTargetUntil;
    private long lastTargetAt;
    private long nextGlobalActionAt;
    private boolean attackInProgress;
    private boolean debug;
    private Phase phase;
    private String lastAbility = "nenhuma";
    private String lastDecision = "aguardando raid";
    private String lastTargetName = "nenhum";
    private int decisions;

    public DragonIntelligence(JavaPlugin plugin, Host host) {
        this.plugin = plugin;
        this.host = host;
        int interval = Math.max(10, plugin.getConfig().getInt("dragon-raids.intelligence.decisions.interval-ticks", 20));
        this.debug = plugin.getConfig().getBoolean("dragon-raids.intelligence.debug.enabled", false);
        this.decisionTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
        this.elementalTrailTask = Bukkit.getScheduler().runTaskTimer(plugin, this::showElementalFlightTrail, 10L, 5L);
    }

    private void showElementalFlightTrail() {
        if (!plugin.getConfig().getBoolean("dragon-raids.enabled", true)) return;
        View view = host.view();
        if (view == null || view.world() == null || view.dragon() == null || view.dragon().isDead()) return;
        BoundingBox box = view.dragon().getBoundingBox();
        double x = box.getMinX() + ThreadLocalRandom.current().nextDouble() * box.getWidthX();
        double y = box.getMinY() + ThreadLocalRandom.current().nextDouble() * box.getHeight();
        double z = box.getMinZ() + ThreadLocalRandom.current().nextDouble() * box.getWidthZ();
        Location point = new Location(view.world(), x, y, z);
        switch (normalize(view.element())) {
            case "fire", "igneo" -> view.world().spawnParticle(Particle.FLAME, point, 3, .12, .12, .12, .005);
            case "toxic", "toxico" -> view.world().spawnParticle(Particle.DUST, point, 3, .14, .12, .14, 0,
                    new Particle.DustOptions(Color.fromRGB(102, 235, 91), 1.15f));
            case "ice", "glacial" -> view.world().spawnParticle(Particle.SNOWFLAKE, point, 3, .14, .12, .14, .005);
            case "shadow", "sombrio" -> view.world().spawnParticle(Particle.SOUL, point, 3, .14, .12, .14, .005);
            case "storm", "tempestuoso" -> {
                view.world().spawnParticle(Particle.ELECTRIC_SPARK, point, 3, .14, .12, .14, .02);
                view.world().spawnParticle(Particle.DUST, point, 1, .1, .1, .1, 0,
                        new Particle.DustOptions(Color.fromRGB(255, 230, 92), 1.0f));
            }
            default -> { }
        }
    }

    /** Called from EntityDamageByEntityEvent for damage against the active raid dragon. */
    public void recordDamage(Player player, double amount) {
        if (player == null || amount <= 0 || !Double.isFinite(amount)) return;
        long now = System.currentTimeMillis();
        Threat old = threat.get(player.getUniqueId());
        double recent = old == null ? 0 : old.damage() * Math.exp(-Math.max(0, now - old.updatedAt()) / 45_000.0);
        threat.put(player.getUniqueId(), new Threat(Math.min(500, recent + amount), now));
    }

    private void tick() {
        if (!plugin.getConfig().getBoolean("dragon-raids.intelligence.enabled", true)) return;
        View view = host.view();
        if (view == null || view.world() == null || view.dragon() == null || view.dragon().isDead()) return;
        List<Player> alive = view.participants().stream().filter(p -> p.isOnline() && !p.isDead()
                && p.getWorld().equals(view.world())).toList();
        if (alive.isEmpty()) return;
        updatePhase(view);
        long now = System.currentTimeMillis();
        if (attackInProgress || now < nextGlobalActionAt) return;

        Player target = forcedTarget == null || now >= forcedTargetUntil ? null
                : alive.stream().filter(p -> p.getUniqueId().equals(forcedTarget)).findFirst().orElse(null);
        if (target == null) {
            forcedTarget = null;
            forcedTargetUntil = 0;
            target = chooseTarget(alive, view.element(), now);
        }
        if (target == null) return;
        String element = normalize(view.element());
        Skill skill = chooseSkill(element, now, view.dangerTier());
        if (skill == null) return;
        String ability = element + "." + skill.key();

        Location impact = chooseImpact(alive, target, element).getBlock().getLocation().add(0.5, 0, 0.5);
        if (!insideWorldBorder(view.world(), impact)) return;
        double baseCooldown = plugin.getConfig().getDouble("dragon-raids.intelligence.abilities." + element + "." + skill.key() + ".cooldown-seconds",
                plugin.getConfig().getDouble("dragon-raids.intelligence.abilities." + element + ".cooldown-seconds", 26.0 + skill.pattern() * 2));
        double phaseFactor = phase == Phase.DESPAIR ? 0.88 : phase == Phase.FURY ? 0.95 : 1.0;
        double dangerFactor = Math.max(0.75, 1.0 - Math.min(4, Math.max(0, view.dangerTier())) * 0.035);
        long cooldown = (long) (Math.max(12, baseCooldown) * phaseFactor * dangerFactor * 1000);
        cooldowns.put(ability, now + cooldown);
        nextGlobalActionAt = now + Math.max(8_000, (long) (cooldown * 0.72));
        lastTarget = target.getUniqueId();
        lastTargetAt = now;
        lastTargetName = target.getName();
        lastAbility = ability;
        lastDecision = target.getUniqueId().equals(forcedTarget) ? "perseguição de jogador em fuga"
                : decisionReason(alive, target, element);
        decisions++;
        beginTelegraphedAbility(view, impact, element, skill, target.getName());
        if (debug) plugin.getLogger().info("[ODI] " + ability + " alvo=" + target.getName() + " motivo=" + lastDecision + " fase=" + phase);
    }

    private Skill chooseSkill(String element, long now, int dangerTier) {
        List<Skill> ready = skillsFor(element).stream().filter(skill -> now >= cooldowns.getOrDefault(element + "." + skill.key(), 0L)).toList();
        if (ready.isEmpty()) return null;
        int preferred = phase == Phase.DESPAIR ? 5 : phase == Phase.FURY ? 3 : 0;
        Skill chosen = ready.stream().filter(skill -> skill.pattern() == preferred).findFirst().orElse(null);
        if (chosen != null && ThreadLocalRandom.current().nextDouble() < Math.min(0.72, 0.28 + dangerTier * 0.08)) return chosen;
        return ready.get(ThreadLocalRandom.current().nextInt(ready.size()));
    }

    private List<Skill> skillsFor(String element) {
        return switch (element) {
            case "fire", "igneo" -> List.of(new Skill("fissuras", "Fissuras de Magma", 0), new Skill("sopro_solar", "Sopro Solar", 1), new Skill("chuva_brasas", "Chuva de Brasas", 2), new Skill("nucleo_instavel", "Núcleo Instável", 3), new Skill("anel_cinzas", "Anel de Cinzas", 4), new Skill("erupcao", "Erupção", 5));
            case "toxic", "toxico" -> List.of(new Skill("pantano", "Pântano da Pestilência", 0), new Skill("esporos", "Nuvem de Esporos", 1), new Skill("miasma", "Miasma Venenoso", 2), new Skill("lodo", "Lodo Corrosivo", 3), new Skill("praga", "Praga Verde", 4), new Skill("contagio", "Contágio", 5));
            case "ice", "glacial" -> List.of(new Skill("dominio", "Domínio Congelado", 0), new Skill("lanca_gelo", "Lança de Gelo", 1), new Skill("nevasca", "Nevasca", 2), new Skill("prisao", "Prisão de Gelo", 3), new Skill("pulso_crio", "Pulso Criogênico", 4), new Skill("zero_absoluto", "Zero Absoluto", 5));
            case "shadow", "sombrio" -> List.of(new Skill("fenda", "Fenda do Vazio", 0), new Skill("marca_vazio", "Marca do Vazio", 1), new Skill("eclipse", "Eclipse", 2), new Skill("correntes", "Correntes Sombrias", 3), new Skill("ruptura", "Ruptura Umbral", 4), new Skill("colapso", "Colapso", 5));
            case "storm", "tempestuoso" -> List.of(new Skill("descarga", "Descarga Celestial", 0), new Skill("arco", "Arco Elétrico", 1), new Skill("tromba", "Tromba de Vento", 2), new Skill("trovao", "Trovão de Impacto", 3), new Skill("campo", "Campo Magnético", 4), new Skill("tempestade", "Tempestade", 5));
            default -> List.of(new Skill("pulso", "Pulso Elemental", 0));
        };
    }

    private void updatePhase(View view) {
        double ratio = Math.max(0, Math.min(1, view.dragon().getHealth() / Math.max(1, view.dragon().getMaxHealth())));
        Phase next = ratio <= plugin.getConfig().getDouble("dragon-raids.intelligence.phases.despair-at", 0.35)
                ? Phase.DESPAIR : ratio <= plugin.getConfig().getDouble("dragon-raids.intelligence.phases.fury-at", 0.70)
                ? Phase.FURY : Phase.AWAKENING;
        if (next == phase) return;
        Phase previous = phase;
        phase = next;
        if (previous != null) {
            String label = switch (phase) { case AWAKENING -> "Despertar"; case FURY -> "Fúria"; case DESPAIR -> "Desespero"; };
            host.announce("<light_purple>✦ O dragão entrou na fase <white><bold>" + label + "</bold></white>! ✦");
        }
    }

    private Player chooseTarget(List<Player> players, String element, long now) {
        double best = Double.NEGATIVE_INFINITY;
        Player selected = null;
        for (Player candidate : players) {
            double closest = Double.POSITIVE_INFINITY;
            int nearby = 0;
            for (Player other : players) {
                if (other.equals(candidate)) continue;
                double distance = candidate.getLocation().distanceSquared(other.getLocation());
                closest = Math.min(closest, distance);
                if (distance <= 100) nearby++;
            }
            double isolated = players.size() <= 1 ? 0 : Math.min(4, Math.sqrt(closest) / 8.0);
            double grouped = Math.min(4, nearby * 1.35);
            Threat score = threat.get(candidate.getUniqueId());
            double contribution = score == null ? 0 : score.damage() * Math.exp(-Math.max(0, now - score.updatedAt()) / 45_000.0) * 0.12;
            double utility = contribution + personalityScore(element, grouped, isolated);
            if (candidate.getUniqueId().equals(lastTarget) && now - lastTargetAt < 18_000) utility -= 3.0;
            // Slight deterministic variation prevents identical target loops without making choices random.
            utility += (Math.abs(candidate.getUniqueId().hashCode() % 17) / 100.0);
            if (utility > best) { best = utility; selected = candidate; }
        }
        return selected;
    }

    /** Temporarily prioritizes a raid participant detected trying to escape. */
    public void forceTarget(Player player, long durationMillis) {
        if (player == null || !player.isOnline() || durationMillis <= 0) return;
        forcedTarget = player.getUniqueId();
        forcedTargetUntil = System.currentTimeMillis() + durationMillis;
    }

    public void clearForcedTarget(UUID playerId) {
        if (playerId == null || !playerId.equals(forcedTarget)) return;
        forcedTarget = null;
        forcedTargetUntil = 0;
    }

    private double personalityScore(String element, double grouped, double isolated) {
        return switch (element) {
            case "fire", "igneo" -> grouped * 1.25 + isolated * 0.35;
            case "toxic", "toxico" -> grouped * 1.0 + isolated * 0.65;
            case "ice", "glacial" -> isolated * 1.35 + grouped * 0.25;
            case "shadow", "sombrio" -> isolated * 1.15 + grouped * 0.45;
            case "storm", "tempestuoso" -> grouped * 1.3 + isolated * 0.2;
            default -> grouped + isolated;
        };
    }

    private Location chooseImpact(List<Player> players, Player target, String element) {
        boolean prefersGroup = Set.of("fire", "igneo", "toxic", "toxico", "storm", "tempestuoso").contains(element);
        if (!prefersGroup) return target.getLocation().clone();
        List<Player> cluster = players.stream().filter(p -> p.getWorld().equals(target.getWorld())
                && p.getLocation().distanceSquared(target.getLocation()) <= 100).toList();
        if (cluster.size() < 2) return target.getLocation().clone();
        Vector center = new Vector();
        for (Player p : cluster) center.add(p.getLocation().toVector());
        Vector average = center.multiply(1.0 / cluster.size());
        Location targetLocation = target.getLocation();
        return new Location(target.getWorld(), average.getX(), targetLocation.getY(), average.getZ(),
                targetLocation.getYaw(), targetLocation.getPitch());
    }

    private String decisionReason(List<Player> players, Player target, String element) {
        long contributors = players.stream().filter(p -> threat.containsKey(p.getUniqueId())).count();
        int clustered = (int) players.stream().filter(p -> p.getLocation().distanceSquared(target.getLocation()) <= 100).count();
        return contributors > 0 ? "ameaça e padrão de " + (clustered > 1 ? "agrupamento" : "isolamento")
                : "perfil " + element + " e " + (clustered > 1 ? "grupo" : "alvo isolado");
    }

    private void beginTelegraphedAbility(View view, Location center, String element, Skill skill, String targetName) {
        attackInProgress = true;
        String ability = element + "." + skill.key();
        long windup = plugin.getConfig().getLong("dragon-raids.intelligence.abilities." + element + "." + skill.key() + ".telegraph-ticks",
                plugin.getConfig().getLong("dragon-raids.intelligence.abilities." + element + ".telegraph-ticks", 45 + skill.pattern() * 3L));
        windup = Math.max(20, Math.min(100, windup));
        double radius = radius(element, view.participantCount());
        String title = skill.title();
        host.announce("<yellow>O dragão prepara <white>" + title + "<yellow> perto de <white>" + targetName + "<yellow>. Afaste-se da marca!");
        center.getWorld().playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 0.75f);
        final long endAt = System.currentTimeMillis() + windup * 50L;
        final BukkitTask[] markerRef = new BukkitTask[1];
        markerRef[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!isValid(view, center)) { cancel(markerRef[0]); attackInProgress = false; return; }
            if (System.currentTimeMillis() >= endAt) { cancel(markerRef[0]); return; }
            drawTelegraph(center, radius, element);
        }, 0L, 5L);
        tasks.add(markerRef[0]);
        final long finalWindup = windup;
        schedule(() -> {
            cancel(markerRef[0]);
            if (!isValid(view, center)) { attackInProgress = false; return; }
            executeAbility(view, center, radius, element, skill, title);
            schedule(() -> attackInProgress = false, 20L);
        }, finalWindup);
    }

    private void drawTelegraph(Location center, double radius, String element) {
        World world = center.getWorld();
        if (world == null) return;
        Particle.DustOptions dust = new Particle.DustOptions(color(element), 1.25f);
        int points = Math.max(32, Math.min(96, (int) Math.ceil(Math.PI * 2 * radius / 1.25)));
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            world.spawnParticle(Particle.DUST, center.clone().add(Math.cos(angle) * radius, 0.08, Math.sin(angle) * radius), 1, 0, 0, 0, 0, dust);
        }
        world.spawnParticle(particle(element), center.clone().add(0, 0.3, 0), 4, radius * 0.25, 0.1, radius * 0.25, 0.01);
    }

    private void executeAbility(View view, Location center, double radius, String element, Skill skill, String title) {
        World world = center.getWorld();
        if (world == null) return;
        Material surface = surface(element);
        boolean surfaceAbility = skill.pattern() == 0 || skill.pattern() == 5 || Set.of("ice", "glacial").contains(element);
        Integer surfaceY = surfaceAbility ? findSurfaceY(world, center) : null;
        if (surfaceY != null) paintTemporarySurface(world, center, radius, surfaceY, surface);
        for (Player player : view.participants()) {
            if (!player.isOnline() || player.isDead() || !player.getWorld().equals(world)) continue;
            Location loc = player.getLocation();
            double horizontal = Math.pow(loc.getX() - center.getX(), 2) + Math.pow(loc.getZ() - center.getZ(), 2);
            double playerRadius = radius;
            if (horizontal > playerRadius * playerRadius || Math.abs(loc.getY() - center.getY()) > 3.5) continue;
            applyEffect(player, view.dragon(), element, skill, view.dangerTier(), center);
        }
        world.playSound(center, impactSound(element), 1.0f, 0.85f);
        world.spawnParticle(particle(element), center.clone().add(0, 0.5, 0), 35, radius * 0.5, 0.3, radius * 0.5, 0.03);
        long restoreTicks = Math.max(40, plugin.getConfig().getLong("dragon-raids.intelligence.arena.temporary-surface-ticks", 100));
        if (surfaceY != null) schedule(() -> restoreSurface(world, center, radius, surfaceY, surface), restoreTicks);
        host.announce("<light_purple>" + title + " foi liberado. <gray>O terreno marcado voltará ao normal em alguns segundos.");
    }

    private void applyEffect(Player player, EnderDragon dragon, String element, Skill skill, int dangerTier, Location center) {
        double base = plugin.getConfig().getDouble("dragon-raids.intelligence.abilities." + element + "." + skill.key() + ".damage",
                plugin.getConfig().getDouble("dragon-raids.intelligence.abilities." + element + ".damage", 2.5 + skill.pattern() * 0.2));
        double phaseScale = phase == Phase.DESPAIR ? 1.2 : phase == Phase.FURY ? 1.1 : 1.0;
        double playerScale = Math.min(plugin.getConfig().getDouble("dragon-raids.intelligence.difficulty-scaling.player-cap", 1.25),
                1.0 + Math.max(0, playerCount() - 1) * plugin.getConfig().getDouble("dragon-raids.intelligence.difficulty-scaling.damage-per-player", 0.035));
        host.damage(player, dragon, Math.max(0.5, base * phaseScale * playerScale));
        Vector direction = player.getLocation().toVector().subtract(center.toVector());
        if (direction.lengthSquared() < 0.01) direction = new Vector(0, 0, 1);
        direction.setY(0).normalize();
        switch (element) {
            case "fire", "igneo" -> player.setFireTicks(Math.max(player.getFireTicks(), 40 + Math.min(3, dangerTier) * 10));
            case "toxic", "toxico" -> player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.POISON, 50, 0, false, true, true));
            case "ice", "glacial" -> player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 50, 1, false, true, true));
            case "shadow", "sombrio" -> player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.DARKNESS, 35, 0, false, true, true));
            case "storm", "tempestuoso" -> player.getWorld().strikeLightningEffect(player.getLocation());
            default -> { }
        }
        switch (skill.pattern()) {
            case 1 -> player.setVelocity(player.getVelocity().add(direction.clone().multiply(0.55).setY(0.28)));
            case 2 -> player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.WEAKNESS, 70, 0, false, true, true));
            case 3 -> player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.DARKNESS, 45, 0, false, true, true));
            case 4 -> player.setVelocity(player.getVelocity().subtract(direction.clone().multiply(0.45).setY(-0.15)));
            case 5 -> player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 60, 1, false, true, true));
            default -> { }
        }
    }

    private Integer findSurfaceY(World world, Location center) {
        int x = center.getBlockX(), z = center.getBlockZ();
        int first = Math.min(world.getMaxHeight() - 1, center.getBlockY() - 1);
        int lowest = Math.max(world.getMinHeight(), first - 48);
        for (int y = first; y >= lowest; y--) {
            Block block = world.getBlockAt(x, y, z);
            if (block.getType().isSolid() && !block.isLiquid() && !(block.getState() instanceof TileState)) return y;
        }
        return null;
    }

    private void paintTemporarySurface(World world, Location center, double radius, int y, Material material) {
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            if (x * x + z * z > radius * radius) continue;
            Block block = world.getBlockAt(center.getBlockX() + x, y, center.getBlockZ() + z);
            if (!world.getWorldBorder().isInside(block.getLocation()) || !block.getType().isSolid() || block.isLiquid() || block.getState() instanceof TileState) continue;
            patches.computeIfAbsent(block, b -> new Patch(b, b.getBlockData().clone(), material));
            block.setType(material, false);
        }
    }

    private void restoreSurface(World world, Location center, double radius, int y, Material placed) {
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            Block block = world.getBlockAt(center.getBlockX() + x, y, center.getBlockZ() + z);
            Patch patch = patches.remove(block);
            if (patch != null && block.getType() == patch.placed()) block.setBlockData(patch.before(), false);
        }
    }

    private double radius(String element, int participants) {
        double base = plugin.getConfig().getDouble("dragon-raids.intelligence.abilities." + element + "." + lastAbility.substring(lastAbility.lastIndexOf('.') + 1) + ".radius",
                plugin.getConfig().getDouble("dragon-raids.intelligence.abilities." + element + ".radius", 15.0));
        double extra = Math.min(plugin.getConfig().getDouble("dragon-raids.intelligence.difficulty-scaling.radius-cap", 1.0),
                Math.max(0, participants - 1) * plugin.getConfig().getDouble("dragon-raids.intelligence.difficulty-scaling.radius-per-player", 0.05));
        return Math.max(4, Math.min(15, base + extra + (phase == Phase.DESPAIR ? 1.0 : 0)));
    }

    private int playerCount() { View v = host.view(); return v == null ? 1 : Math.max(1, v.participantCount()); }
    private boolean isValid(View original, Location center) {
        View current = host.view();
        return current != null && current.world().equals(original.world()) && current.dragon().equals(original.dragon())
                && !current.dragon().isDead() && center.getWorld().equals(current.world()) && insideWorldBorder(current.world(), center);
    }
    private boolean insideWorldBorder(World world, Location loc) { return world.getWorldBorder().isInside(loc); }
    private Material surface(String element) { return switch (element) {
        case "fire", "igneo" -> Material.MAGMA_BLOCK;
        case "toxic", "toxico" -> Material.SLIME_BLOCK;
        case "ice", "glacial" -> Material.BLUE_ICE;
        case "shadow", "sombrio" -> Material.CRYING_OBSIDIAN;
        case "storm", "tempestuoso" -> Material.CYAN_CONCRETE;
        default -> Material.PURPLE_CONCRETE;
    }; }
    private Particle particle(String element) { return switch (element) {
        case "fire", "igneo" -> Particle.FLAME;
        case "toxic", "toxico" -> Particle.SPORE_BLOSSOM_AIR;
        case "ice", "glacial" -> Particle.SNOWFLAKE;
        case "shadow", "sombrio" -> Particle.SOUL;
        case "storm", "tempestuoso" -> Particle.ELECTRIC_SPARK;
        default -> Particle.PORTAL;
    }; }
    private org.bukkit.Color color(String element) { return switch (element) {
        case "fire", "igneo" -> org.bukkit.Color.fromRGB(255, 80, 22);
        case "toxic", "toxico" -> org.bukkit.Color.fromRGB(105, 255, 80);
        case "ice", "glacial" -> org.bukkit.Color.fromRGB(90, 210, 255);
        case "shadow", "sombrio" -> org.bukkit.Color.fromRGB(150, 55, 255);
        case "storm", "tempestuoso" -> org.bukkit.Color.fromRGB(60, 240, 255);
        default -> org.bukkit.Color.PURPLE;
    }; }
    private Sound impactSound(String element) { return switch (element) {
        case "fire", "igneo" -> Sound.BLOCK_MANGROVE_ROOTS_BREAK;
        case "toxic", "toxico" -> Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_AMBIENT;
        case "ice", "glacial" -> Sound.BLOCK_GLASS_BREAK;
        case "shadow", "sombrio" -> Sound.ENTITY_ENDERMAN_TELEPORT;
        case "storm", "tempestuoso" -> Sound.ENTITY_LIGHTNING_BOLT_THUNDER;
        default -> Sound.ENTITY_ENDER_DRAGON_GROWL;
    }; }
    private String normalize(String value) { return value == null ? "" : value.toLowerCase(Locale.ROOT).replace("í", "i").replace("ó", "o").replace("é", "e").replace("ã", "a").replace(" ", ""); }

    private void schedule(Runnable action, long delay) {
        final BukkitTask[] ref = new BukkitTask[1];
        ref[0] = Bukkit.getScheduler().runTaskLater(plugin, () -> { tasks.remove(ref[0]); action.run(); }, Math.max(1, delay));
        tasks.add(ref[0]);
    }
    private void cancel(BukkitTask task) { if (task != null) { task.cancel(); tasks.remove(task); } }

    public void setDebug(boolean enabled) { debug = enabled; plugin.getConfig().set("dragon-raids.intelligence.debug.enabled", enabled); plugin.saveConfig(); }
    public boolean debugEnabled() { return debug; }
    public String status() {
        String phaseName = phase == null ? "Despertar" : switch (phase) { case AWAKENING -> "Despertar"; case FURY -> "Fúria"; case DESPAIR -> "Desespero"; };
        long now = System.currentTimeMillis();
        long cooldown = Math.max(0, (nextGlobalActionAt - now) / 1000);
        return "Fase=" + phaseName + "; alvo=" + lastTargetName + "; decisão=" + lastDecision + "; habilidade=" + lastAbility + "; ações=" + decisions + "; cooldown=" + cooldown + "s; debug=" + debug;
    }
    public String targetStatus() { return "Alvo=" + lastTargetName + "; motivo=" + lastDecision; }
    public String cooldownStatus() {
        long now = System.currentTimeMillis();
        return cooldowns.isEmpty() ? "Nenhuma habilidade em cooldown." : cooldowns.entrySet().stream()
                .map(e -> e.getKey() + "=" + Math.max(0, (e.getValue() - now) / 1000) + "s")
                .sorted().reduce((a, b) -> a + ", " + b).orElse("Nenhuma habilidade em cooldown.");
    }
    public boolean forceDecision() {
        View view = host.view();
        if (view == null || attackInProgress) return false;
        String element = normalize(view.element());
        for (Skill skill : skillsFor(element)) cooldowns.remove(element + "." + skill.key());
        nextGlobalActionAt = 0;
        tick();
        return attackInProgress;
    }
    public void reset() {
        for (BukkitTask task : new ArrayList<>(tasks)) task.cancel();
        tasks.clear();
        for (Patch patch : new ArrayList<>(patches.values())) if (patch.block().getType() == patch.placed()) patch.block().setBlockData(patch.before(), false);
        patches.clear();
        threat.clear(); cooldowns.clear(); lastTarget = null; lastTargetAt = 0; nextGlobalActionAt = 0;
        forcedTarget = null; forcedTargetUntil = 0;
        attackInProgress = false; phase = null; lastAbility = "nenhuma"; lastDecision = "aguardando raid"; lastTargetName = "nenhum"; decisions = 0;
    }
    @Override public void close() { decisionTask.cancel(); elementalTrailTask.cancel(); reset(); }
}
