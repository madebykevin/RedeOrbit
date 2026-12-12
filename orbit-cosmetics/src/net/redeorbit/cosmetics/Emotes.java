package net.redeorbit.cosmetics;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Emotes de partícula, suaves e curtos. Cancelam ao andar ou levar dano; não rodam em combate, em modos de PvP
 * ({@code emotes.servidores-bloqueados}) nem durante outra animação. Emotes em dupla pedem aceite do outro jogador.
 */
final class Emotes implements Listener {
    private interface Anim { void frame(Session s, int t); }

    private record Request(UUID from, String id, long expires) { }

    private final class Session {
        final Player p, q;
        final Location bp, bq;
        final float yawP, yawQ;
        BukkitRunnable task;
        Session(Player p, Player q) {
            this.p = p; this.q = q;
            this.bp = p.getLocation().clone(); this.yawP = bp.getYaw();
            this.bq = q == null ? null : q.getLocation().clone(); this.yawQ = bq == null ? 0 : bq.getYaw();
        }
        World world() { return p.getWorld(); }
    }

    private final OrbitCosmetics plugin;
    private final Map<UUID, Session> active = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Map<UUID, Long> combat = new HashMap<>();
    private final Map<UUID, Request> requests = new HashMap<>();
    private final Map<String, Anim> anims = new HashMap<>();
    private final Map<String, Integer> duration = new HashMap<>();

    Emotes(OrbitCosmetics plugin) {
        this.plugin = plugin;
        register("acenar", 60, this::acenar);
        register("reverencia", 60, this::reverencia);
        register("aplauso", 40, this::aplauso);
        register("girar", 50, this::girar);
        register("meditar", 100, this::meditar);
        register("coracao-orbital", 90, this::coracao);
        register("danca-estelar", 100, this::dancaEstelar);
        register("nebulosa-viva", 100, this::nebulosaViva);
        register("aperto-de-maos", 60, this::aperto);
        register("danca-sincronizada", 120, this::dancaSincronizada);
    }

    private void register(String id, int ticks, Anim anim) { anims.put(id, anim); duration.put(id, ticks); }

    boolean has(String id) { return anims.containsKey(id); }

    // ---------- regras ----------
    /** Motivo do bloqueio (texto para o jogador) ou {@code null} se pode fazer emote. */
    String blocked(Player p) {
        if (plugin.getConfig().getStringList("emotes.servidores-bloqueados").contains(plugin.serverName()))
            return "Emotes ficam desativados neste modo de jogo.";
        long window = plugin.getConfig().getLong("emotes.combate-segundos", 15) * 1000L;
        if (System.currentTimeMillis() - combat.getOrDefault(p.getUniqueId(), 0L) < window) return "Você não pode usar emotes em combate.";
        if (p.isDead() || p.isInsideVehicle() || p.isGliding() || p.isSleeping() || p.isSwimming() || p.isFlying())
            return "Você não pode usar emotes agora.";
        if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return "Você não pode usar emotes agora.";
        if (System.currentTimeMillis() < cooldown.getOrDefault(p.getUniqueId(), 0L)) return "Aguarde um instante para usar outro emote.";
        return null;
    }

    // ---------- iniciar ----------
    void play(Player p, Catalog.Item item, Player partner) {
        String reason = blocked(p);
        if (reason != null) { plugin.say(p, "<red>" + reason); return; }
        Anim anim = anims.get(item.id());
        if (anim == null) return;
        if (item.duo()) {
            if (partner == null) { plugin.say(p, "<yellow>Esse emote é em dupla. Use <white>/emote " + item.id() + " <jogador></white>."); return; }
            request(p, partner, item);
            return;
        }
        start(new Session(p, null), item.id(), anim);
    }

    private void request(Player from, Player to, Catalog.Item item) {
        if (from.equals(to)) { plugin.say(from, "<red>Escolha outro jogador para o emote em dupla."); return; }
        if (!from.getWorld().equals(to.getWorld()) || from.getLocation().distanceSquared(to.getLocation()) > 36) {
            plugin.say(from, "<red>" + to.getName() + " precisa estar a até 6 blocos de você."); return;
        }
        String reason = blocked(to);
        if (reason != null) { plugin.say(from, "<red>" + to.getName() + " não pode participar agora."); return; }
        requests.put(to.getUniqueId(), new Request(from.getUniqueId(), item.id(), System.currentTimeMillis() + 20_000L));
        plugin.say(from, "<gray>Convite de <white>" + item.name() + "<gray> enviado para <white>" + to.getName() + "<gray>.");
        plugin.say(to, "<light_purple>" + from.getName() + " <gray>convidou você para <white>" + item.name() + "<gray>. "
                + "<click:run_command:/emote aceitar><green><bold>[ACEITAR]</bold></green></click> <gray>(20 segundos)");
    }

    boolean accept(Player to) {
        Request request = requests.remove(to.getUniqueId());
        if (request == null || request.expires() < System.currentTimeMillis()) { plugin.say(to, "<red>Você não tem convite de emote pendente."); return false; }
        Player from = org.bukkit.Bukkit.getPlayer(request.from());
        Catalog.Item item = Catalog.byId(request.id());
        if (from == null || item == null || !from.isOnline()) { plugin.say(to, "<red>Quem convidou não está mais disponível."); return false; }
        if (!from.getWorld().equals(to.getWorld()) || from.getLocation().distanceSquared(to.getLocation()) > 64) {
            plugin.say(to, "<red>Vocês ficaram longe demais um do outro."); return false;
        }
        String a = blocked(from), b = blocked(to);
        if (a != null || b != null) { plugin.say(to, "<red>" + (a != null ? a : b)); return false; }
        start(new Session(from, to), item.id(), anims.get(item.id()));
        return true;
    }

    private void start(Session s, String id, Anim anim) {
        stop(s.p.getUniqueId());
        if (s.q != null) stop(s.q.getUniqueId());
        long gap = System.currentTimeMillis() + plugin.getConfig().getLong("emotes.recarga-segundos", 3) * 1000L;
        cooldown.put(s.p.getUniqueId(), gap);
        active.put(s.p.getUniqueId(), s);
        if (s.q != null) { cooldown.put(s.q.getUniqueId(), gap); active.put(s.q.getUniqueId(), s); }
        int total = duration.getOrDefault(id, 60);
        s.task = new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (t >= total || !valid(s)) { end(s); return; }
                anim.frame(s, t++);
            }
        };
        s.task.runTaskTimer(plugin, 0L, 1L);
    }

    private boolean valid(Session s) { return still(s.p, s.bp) && (s.q == null || still(s.q, s.bq)); }

    private boolean still(Player p, Location base) {
        if (!p.isOnline() || p.isDead() || !p.getWorld().equals(base.getWorld())) return false;
        Location now = p.getLocation();
        double dx = now.getX() - base.getX(), dz = now.getZ() - base.getZ();
        return dx * dx + dz * dz <= 0.16 && Math.abs(now.getY() - base.getY()) <= 0.6;
    }

    private void end(Session s) {
        if (s.task != null) { try { s.task.cancel(); } catch (IllegalStateException ignored) { } }
        active.remove(s.p.getUniqueId(), s);
        if (s.q != null) active.remove(s.q.getUniqueId(), s);
    }

    void stop(UUID id) {
        Session s = active.get(id);
        if (s != null) end(s);
    }

    boolean running(UUID id) { return active.containsKey(id); }

    void stopAll() { for (Session s : new java.util.ArrayList<>(active.values())) end(s); requests.clear(); }

    // ---------- eventos ----------
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = event.getDamager() instanceof Player p ? p
                : event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p ? p : null;
        if (attacker == null || attacker.equals(victim)) return;
        long now = System.currentTimeMillis();
        combat.put(victim.getUniqueId(), now);
        combat.put(attacker.getUniqueId(), now);
        stop(victim.getUniqueId());
        stop(attacker.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p) stop(p.getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        stop(id);
        requests.remove(id);
        combat.remove(id);
        cooldown.remove(id);
    }

    // ---------- geometria ----------
    private static Vector fwd(float yaw) { double r = Math.toRadians(yaw); return new Vector(-Math.sin(r), 0, Math.cos(r)); }
    private static Vector right(float yaw) { double r = Math.toRadians(yaw); return new Vector(-Math.cos(r), 0, -Math.sin(r)); }
    private static Location rel(Location o, double r, double u, double f) {
        return o.clone().add(right(o.getYaw()).multiply(r)).add(fwd(o.getYaw()).multiply(f)).add(0, u, 0);
    }
    private static void dust(World w, Location l, Color c, float size) { w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(c, size)); }
    private static Color mix(Color a, Color b, double k) {
        k = Math.max(0, Math.min(1, k));
        return Color.fromRGB((int) (a.getRed() + (b.getRed() - a.getRed()) * k), (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * k), (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }
    private static Location lerp(Location a, Location b, double k) { return a.clone().add(b.clone().subtract(a).toVector().multiply(k)); }
    private static float faceYaw(Location from, Location to) { return (float) Math.toDegrees(Math.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ())); }

    // ---------- animações ----------
    private void acenar(Session s, int t) {
        World w = s.world(); Location b = s.bp;
        double sw = Math.sin(t * .55) * .3;
        w.spawnParticle(Particle.END_ROD, rel(b, .5 + sw * .35, 1.7 + Math.abs(sw) * .15, .2), 1, 0, 0, 0, 0);
        dust(w, rel(b, .5 + sw * .2, 1.62, .2), Color.fromRGB(180, 220, 255), 1f);
        if (t == 0) w.playSound(b, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .8f, 1.4f);
    }

    private void reverencia(Session s, int t) {
        World w = s.world(); Location b = s.bp;
        double r = .7 + .15 * Math.sin(t * .1), y = t * .035;
        for (int i = 0; i < 2; i++) {
            double an = t * .22 + i * Math.PI;
            w.spawnParticle(Particle.CHERRY_LEAVES, b.clone().add(Math.cos(an) * r, y, Math.sin(an) * r), 1, 0, 0, 0, 0);
        }
        if (t == 0) w.playSound(b, Sound.BLOCK_CHERRY_LEAVES_PLACE, 1f, .9f);
    }

    private void aplauso(Session s, int t) {
        if (t % 5 != 0) return;
        World w = s.world(); Location c = rel(s.bp, 0, 1.3, .45);
        w.spawnParticle(Particle.FIREWORK, c, 4, .12, .1, .12, .02);
        w.playSound(c, Sound.BLOCK_NOTE_BLOCK_CHIME, .6f, 1.2f + (t / 5 % 3) * .15f);
    }

    private void girar(Session s, int t) {
        World w = s.world(); Location b = s.bp;
        if (t <= 36) {
            double k = t / 36.0, e = k * k * (3 - 2 * k);
            s.p.setRotation((float) (s.yawP + e * 360), s.p.getLocation().getPitch());
            double r = .4 + t * .025;
            for (int i = 0; i < 8; i++) {
                double an = i * Math.PI / 4 + t * .2;
                dust(w, b.clone().add(Math.cos(an) * r, .1, Math.sin(an) * r), Color.fromRGB(190, 160, 255), 1f);
            }
        }
        if (t == 0) w.playSound(b, Sound.ENTITY_PLAYER_ATTACK_SWEEP, .6f, 1.6f);
    }

    private void meditar(Session s, int t) {
        World w = s.world(); Location b = s.bp;
        if (t % 4 == 0) for (int i = 0; i < 12; i++) {
            double an = i * Math.PI / 6;
            dust(w, b.clone().add(Math.cos(an) * .9, .05, Math.sin(an) * .9), Color.fromRGB(170, 140, 255), 1f);
        }
        w.spawnParticle(Particle.END_ROD, b.clone().add(0, (t * .025) % 2.0, 0), 1, .02, 0, .02, 0);
        for (int i = 0; i < 2; i++) {
            double an = t * .1 + i * Math.PI;
            w.spawnParticle(Particle.ENCHANT, b.clone().add(Math.cos(an) * .8, .2 + (t * .03) % 1.8, Math.sin(an) * .8), 1, 0, 0, 0, 0);
        }
        if (t == 0) w.playSound(b, Sound.BLOCK_BEACON_AMBIENT, .6f, 1.5f);
    }

    private void coracao(Session s, int t) {
        World w = s.world(); Location c = rel(s.bp, 0, 1.75, 1.4);
        Vector r = right(s.bp.getYaw());
        double progress = Math.min(1, t / 40.0), beat = t > 40 ? 1 + .08 * Math.sin(t * .4) : 1;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int k = 0; k < 8; k++) {
            double a = rnd.nextDouble() * Math.PI * 2 * progress;
            double x = 16 * Math.pow(Math.sin(a), 3) * .05 * beat;
            double y = (13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a)) * .05 * beat;
            dust(w, c.clone().add(r.clone().multiply(x)).add(0, y, 0), Color.fromRGB(255, 95, 168), 1.1f);
        }
        if (t == 40) { w.spawnParticle(Particle.HEART, c, 5, .3, .3, .3, 0); w.playSound(c, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, .8f, 1.3f); }
    }

    private void dancaEstelar(Session s, int t) {
        World w = s.world(); Location b = s.bp;
        for (int i = 0; i < 4; i++) {
            double an = t * .15 + i * Math.PI / 2, y = 1.0 + Math.sin(t * .1 + i) * .3;
            w.spawnParticle(Particle.END_ROD, b.clone().add(Math.cos(an) * .9, y, Math.sin(an) * .9), 1, 0, 0, 0, 0);
            dust(w, b.clone().add(Math.cos(an - .25) * .9, y, Math.sin(an - .25) * .9), Color.fromRGB(255, 220, 120), .9f);
        }
        for (int i = 0; i < 2; i++) {
            double an = -t * .1 + i * Math.PI;
            dust(w, b.clone().add(Math.cos(an) * 1.3, .15, Math.sin(an) * 1.3), Color.fromRGB(190, 160, 255), 1f);
        }
        if (t == 0) w.playSound(b, Sound.BLOCK_AMETHYST_CLUSTER_STEP, 1f, 1.2f);
    }

    private void nebulosaViva(Session s, int t) {
        World w = s.world(); Location b = s.bp;
        Color pink = Color.fromRGB(255, 110, 200), blue = Color.fromRGB(90, 140, 255);
        for (int arm = 0; arm < 2; arm++) for (int k = 0; k < 6; k++) {
            double rad = .3 + k * .25, an = t * .08 + k * .55 + arm * Math.PI;
            dust(w, b.clone().add(Math.cos(an) * rad, .15 + k * .05 + .1 * Math.sin(t * .1 + k), Math.sin(an) * rad), mix(pink, blue, k / 5.0), 1.1f);
        }
        if (t % 6 == 0) w.spawnParticle(Particle.END_ROD, b.clone().add(0, 1, 0), 2, .4, .5, .4, .01);
        if (t == 0) w.playSound(b, Sound.BLOCK_RESPAWN_ANCHOR_AMBIENT, .7f, 1.4f);
    }

    private void aperto(Session s, int t) {
        if (s.q == null) return;
        World w = s.world(); Location a = s.p.getLocation().add(0, 1.1, 0), c = s.q.getLocation().add(0, 1.1, 0);
        if (t < 6) { s.p.setRotation(faceYaw(a, c), 0); s.q.setRotation(faceYaw(c, a), 0); }
        w.spawnParticle(Particle.END_ROD, lerp(a, c, (Math.sin(t * .2) + 1) / 2), 1, 0, 0, 0, 0);
        for (int i = 0; i <= 8; i++) dust(w, lerp(a, c, i / 8.0), Color.fromRGB(255, 215, 120), .8f);
        if (t == 30) {
            Location mid = lerp(a, c, .5);
            w.spawnParticle(Particle.FIREWORK, mid, 12, .2, .2, .2, .05);
            w.spawnParticle(Particle.HEART, mid.clone().add(0, .4, 0), 3, .2, .1, .2, 0);
            w.playSound(mid, Sound.ENTITY_PLAYER_LEVELUP, .7f, 1.5f);
        }
    }

    private void dancaSincronizada(Session s, int t) {
        if (s.q == null) return;
        World w = s.world(); Location a = s.p.getLocation().add(0, 1.0, 0), c = s.q.getLocation().add(0, 1.0, 0);
        float spin = Math.min(t, 90) * 4f;
        s.p.setRotation(s.yawP + spin, s.p.getLocation().getPitch());
        s.q.setRotation(s.yawQ - spin, s.q.getLocation().getPitch());
        Vector dir = c.toVector().subtract(a.toVector());
        if (dir.lengthSquared() < .01) return;
        Vector perp = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (perp.lengthSquared() < .0001) perp = new Vector(1, 0, 0);
        perp.normalize();
        for (int strand = 0; strand < 2; strand++) for (int j = 0; j <= 10; j++) {
            double sj = j / 10.0, amp = Math.sin(sj * Math.PI) * .5, an = t * .25 + sj * 4 + strand * Math.PI;
            Location pt = lerp(a, c, sj).add(perp.clone().multiply(Math.cos(an) * amp)).add(0, Math.sin(an) * amp, 0);
            dust(w, pt, strand == 0 ? Color.fromRGB(190, 160, 255) : Color.fromRGB(255, 120, 200), .9f);
        }
        for (Player pl : new Player[] { s.p, s.q }) for (int i = 0; i < 4; i++) {
            double an = i * Math.PI / 2 + t * .2;
            dust(w, pl.getLocation().add(Math.cos(an) * .8, .1, Math.sin(an) * .8), Color.fromRGB(255, 220, 120), .8f);
        }
        if (t == 0) w.playSound(a, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1f);
    }
}
