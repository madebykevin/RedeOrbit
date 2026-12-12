package net.redeorbit.cosmetics;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Auras: partículas vanilla mais sprites próprios ({@code item_display} com o modelo {@code orbit:aura/<id>} do resource
 * pack), desenhados a cada 2 ticks só para quem tem uma equipada (os sprites seguem o jogador a cada tick). Nenhuma textura de partícula do jogo é alterada.
 * <p>
 * Cada aura tem uma forma própria: fitas verticais, anéis e círculos mágicos deitados no chão, asas e disco atrás das
 * costas, luzes que orbitam ou sobem. Em primeira pessoa o dono só vê o que fica atrás da linha do olhar e longe dos
 * olhos (config {@code auras.raio-olhos}), para a aura não atrapalhar a visão em PvP; os outros jogadores veem tudo.
 */
final class Auras {
    private static final int BILL = 0, FLAT = 1, BACK = 2;

    private final OrbitCosmetics plugin;
    private BukkitTask task;
    private int tick;
    private final Map<UUID, Sprites> sprites = new HashMap<>();
    /** Última posição de cada jogador, para estimar o movimento e levar os sprites junto, sem ficar para trás. */
    private final Map<UUID, Location> last = new HashMap<>();

    private static final class Sprites {
        final String aura;
        final World world;
        final List<ItemDisplay> list;
        final boolean[] hidden;
        /** Sprites de prévia: invisíveis para todos, menos para o dono. */
        final boolean solo;
        Sprites(String aura, World world, List<ItemDisplay> list, boolean solo) { this.aura = aura; this.world = world; this.list = list; this.hidden = new boolean[list.size()]; this.solo = solo; }
    }

    /** Prévia de aura: só o próprio jogador vê, até {@code until} (System.currentTimeMillis). */
    private record Preview(String aura, long until) { }
    private final Map<UUID, Preview> previews = new HashMap<>();

    /** Mostra a aura só para o jogador por alguns segundos (troca a prévia anterior, se houver). */
    void preview(Player p, String aura, int seconds) { previews.put(p.getUniqueId(), new Preview(aura, System.currentTimeMillis() + seconds * 1000L)); }

    boolean blockedHere() { return plugin.getConfig().getStringList("auras.servidores-bloqueados").contains(plugin.serverName()); }

    /**
     * Posição e forma de um sprite. Em {@code BACK}, x é a direita do jogador e z é para trás. {@code spin} gira o sprite
     * deitado (FLAT) ou rola o que está nas costas (BACK); {@code tilt} inclina o plano deitado; {@code tex} troca o modelo.
     */
    private record Pose(double x, double y, double z, float scale, int mode, double spin, float sx, float sy, double tilt, String tex) { }

    private static Pose bill(double x, double y, double z, float s) { return new Pose(x, y, z, Math.max(.01f, s), BILL, 0, 1, 1, 0, null); }
    private static Pose bill(double x, double y, double z, float s, float sx, float sy) { return new Pose(x, y, z, Math.max(.01f, s), BILL, 0, sx, sy, 0, null); }
    private static Pose flat(double y, float s, double spin, double tilt, String tex) { return new Pose(0, y, 0, Math.max(.01f, s), FLAT, spin, 1, 1, tilt, tex); }
    private static Pose back(double x, double y, double z, float s, float sx, double roll, String tex) { return new Pose(x, y, z, Math.max(.01f, s), BACK, roll, sx, 1, 0, tex); }

    /** Quem recebe as partículas do jogador que está sendo desenhado agora. */
    private List<Player> everyone = List.of(), others = List.of();
    private Location eye;
    private double eyeRadius2;
    private boolean ownerFull;

    Auras(OrbitCosmetics plugin) { this.plugin = plugin; }

    // Roda a cada tick: os sprites acompanham o jogador tick a tick; as partículas continuam a cada 2 ticks.
    void start() { task = Bukkit.getScheduler().runTaskTimer(plugin, this::run, 20L, 1L); }

    void stop() { if (task != null) task.cancel(); clearSprites(); }

    private void clearSprites() {
        for (Sprites s : sprites.values()) for (ItemDisplay d : s.list) if (d.isValid()) d.remove();
        sprites.clear();
    }

    private void dropSprites(UUID id) {
        Sprites s = sprites.remove(id);
        last.remove(id);
        if (s != null) for (ItemDisplay d : s.list) if (d.isValid()) d.remove();
    }

    private void run() {
        tick++;
        boolean particles = (tick & 1) == 0;
        if (blockedHere()) { clearSprites(); previews.clear(); return; }
        previews.keySet().removeIf(id -> { Player gone = Bukkit.getPlayer(id); return gone == null || !gone.isOnline(); });
        for (UUID id : new ArrayList<>(sprites.keySet())) { Player gone = Bukkit.getPlayer(id); if (gone == null || !gone.isOnline()) dropSprites(id); }
        boolean useSprites = plugin.getConfig().getBoolean("auras.sprites", true);
        boolean ownerSees = plugin.getConfig().getBoolean("auras.sprites-visiveis-para-dono", true);
        double radius = plugin.getConfig().getDouble("auras.raio-olhos", .8);
        eyeRadius2 = radius * radius;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Preview preview = previews.get(p.getUniqueId());
            if (preview != null && now > preview.until()) {
                previews.remove(p.getUniqueId());
                Catalog.Item item = Catalog.byId(preview.aura());
                plugin.say(p, "<gray>A prévia da aura <white>" + (item == null ? preview.aura() : item.name()) + "<gray> terminou. Compre em <white>/eterloja<gray>.");
                preview = null;
            }
            boolean solo = preview != null;
            String id = solo ? preview.aura() : plugin.store().aura(p.getUniqueId());
            if (id == null || p.isInvisible() || p.getGameMode() == GameMode.SPECTATOR || p.isDead()) { dropSprites(p.getUniqueId()); continue; }
            List<Player> near = new ArrayList<>();
            for (Player o : p.getWorld().getPlayers()) if (o != p && o.getLocation().distanceSquared(p.getLocation()) < 2304) near.add(o);
            List<Player> all = new ArrayList<>(near);
            if (ownerSees) all.add(p);
            // Prévia: só o dono recebe as partículas e vê a aura inteira, também em primeira pessoa.
            others = solo ? List.of() : near;
            everyone = solo ? List.of(p) : all;
            eye = p.getEyeLocation();
            ownerFull = solo || plugin.fullView(p);
            if (particles) draw(id, p, tick);
            if (useSprites) sprite(id, p, tick, solo || ownerSees, solo); else dropSprites(p.getUniqueId());
        }
    }

    // ---------- partículas ----------
    /**
     * Em primeira pessoa o que está perto dos olhos, ao lado ou na frente da câmera cobre a tela. O dono só vê o que
     * fica atrás da linha do olhar; os outros jogadores veem tudo.
     */
    private boolean inOwnerView(Location l) {
        if (ownerFull || eyeRadius2 <= 0 || eye == null || l.getWorld() != eye.getWorld()) return false;
        double dx = l.getX() - eye.getX(), dy = l.getY() - eye.getY(), dz = l.getZ() - eye.getZ();
        if (dx * dx + dy * dy + dz * dz < eyeRadius2) return true;
        Vector look = eye.getDirection();
        return dx * look.getX() + dy * look.getY() + dz * look.getZ() > -.35;
    }

    private void part(Particle type, Location l, int count, double dx, double dy, double dz, double extra, Object data) {
        List<Player> to = inOwnerView(l) ? others : everyone;
        if (to.isEmpty()) return;
        l.getWorld().spawnParticle(type, to, null, l.getX(), l.getY(), l.getZ(), count, dx, dy, dz, extra, data);
    }
    private void spark(Particle type, Location l) { part(type, l, 1, 0, 0, 0, 0, null); }
    private void dust(Location l, Color c, float size) { part(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(c, size)); }
    private void trans(Location l, Color a, Color b, float size) { part(Particle.DUST_COLOR_TRANSITION, l, 1, 0, 0, 0, 0, new Particle.DustTransition(a, b, size)); }
    private static Color rgb(int r, int g, int b) { return Color.fromRGB(r, g, b); }

    // ---------- geometria dos sprites ----------
    private static int count(String id) {
        return switch (id) {
            case "aurora" -> 4; case "nebulosa" -> 4; case "chuva-de-estrelas" -> 5; case "anel-orbital" -> 2; case "pulso-solar" -> 3;
            case "halo-celestial" -> 2; case "vaga-lumes" -> 7; case "lotus-lunar" -> 4; case "cometas" -> 3; case "runas-arcanas" -> 5;
            case "cristais-de-gelo" -> 4; case "brasas-vivas" -> 6; case "eclipse" -> 1; case "mare-cristalina" -> 6; case "constelacao" -> 6;
            case "asas-celestiais" -> 2;
            default -> 0;
        };
    }

    private static float fade(double ph) { return (float) Math.max(.01, Math.min(1, Math.min(ph * 6, (1 - ph) * 6))); }

    private static Pose pose(String id, int i, int t) {
        switch (id) {
            case "aurora": {
                // quatro fitas verticais que balançam em volta do corpo
                double an = t * .035 + i * Math.PI / 2, r = .85 + .1 * Math.sin(t * .05 + i);
                return bill(Math.cos(an) * r, .95 + Math.sin(t * .04 + i * 1.7) * .12, Math.sin(an) * r, .6f, .5f, 2.4f);
            }
            case "nebulosa": {
                double an = t * .04 + i * Math.PI / 2, r = .8 + .12 * Math.sin(t * .07 + i);
                return bill(Math.cos(an) * r, .85 + Math.sin(t * .05 + i * 1.3) * .15, Math.sin(an) * r, .95f + .1f * (float) Math.sin(t * .09 + i));
            }
            case "chuva-de-estrelas": {
                double ph = ((t * .02) + i * .2) % 1.0, a = i * 1.9 + .7;
                return bill(Math.cos(a) * .8, 3.0 - ph * 2.9, Math.sin(a) * .8, .42f * fade(ph));
            }
            case "anel-orbital": {
                // anel de planeta inclinado em volta da cintura e uma lua que corre pelo anel
                double tilt = .32 + .06 * Math.sin(t * .03);
                if (i == 0) return flat(1.0, 2.5f, t * .03, tilt, null);
                double an = t * .09, x = Math.cos(an) * 1.02, z = Math.sin(an) * 1.02;
                return new Pose(x * Math.cos(tilt), 1.0 + x * Math.sin(tilt), z, .42f, BILL, 0, 1, 1, 0, "anel-orbital-lua");
            }
            case "pulso-solar": {
                // emblema de sol no chão e dois anéis de luz que se expandem
                if (i == 0) return flat(.03, 1.75f + .06f * (float) Math.sin(t * .1), t * .02, 0, "pulso-solar");
                double ph = ((t % 64) / 64.0 + (i - 1) * .5) % 1.0;
                return flat(.05 + i * .01, ph > .9 ? .01f : (float) (.7 + ph * 3.1), 0, 0, "pulso-solar-anel");
            }
            case "halo-celestial":
                return i == 0 ? flat(2.4 + Math.sin(t * .07) * .03, 1.05f, t * .07, .05 * Math.sin(t * .05), null)
                        : flat(2.47 + Math.sin(t * .07 + 1) * .03, .72f, -t * .11, -.06 * Math.sin(t * .06), "halo-celestial-fino");
            case "vaga-lumes": {
                double a = t * .03 * (1 + i * .18) + i * 1.3, b = t * .027 * (1 + i * .13) + i * 2.1, r = .8 + .3 * Math.sin(i * 1.7);
                return bill(Math.cos(a) * r, .5 + i * .26 + Math.sin(t * .05 + i) * .25, Math.sin(b) * r, .22f + .1f * (float) Math.sin(t * .22 + i * 2));
            }
            case "lotus-lunar": {
                // lótus que abre e fecha no chão e luas crescentes que sobem
                if (i == 0) return flat(.04, 1.9f + .12f * (float) Math.sin(t * .06), t * .015, 0, "lotus-lunar-flor");
                double ph = ((t * .012) + i / 3.0) % 1.0, an = i * 2.1 + ph * 3;
                return bill(Math.cos(an) * .62, .2 + ph * 1.8, Math.sin(an) * .62, .42f * fade(ph));
            }
            case "cometas": {
                double an = t * .09 + i * Math.PI * 2 / 3, r = 1.1 + .15 * i;
                return bill(Math.cos(an) * r, 1.0 + Math.sin(an * .7 + i * 2) * .55, Math.sin(an) * r, .78f);
            }
            case "runas-arcanas": {
                // círculo mágico no chão e runas que flutuam em volta
                if (i == 0) return flat(.04, 2.6f, t * .02, 0, "runas-arcanas-circulo");
                double an = -t * .05 + i * Math.PI / 2;
                return bill(Math.cos(an) * 1.0, .45 + i * .3 + Math.sin(t * .06 + i) * .08, Math.sin(an) * 1.0, .46f + .05f * (float) Math.sin(t * .12 + i));
            }
            case "cristais-de-gelo": {
                double an = t * .07 + i * Math.PI / 2;
                return bill(Math.cos(an) * .85, 1.1 + Math.sin(t * .06 + i) * .25, Math.sin(an) * .85, .62f, .5f, 1.0f);
            }
            case "brasas-vivas": {
                double ph = ((t * .02) + i / 6.0) % 1.0, an = i * 1.7 + ph * 2, r = .5 + .3 * ph;
                return bill(Math.cos(an) * r, .1 + ph * 2.0, Math.sin(an) * r, .36f * fade(ph) * (.85f + .15f * (float) Math.sin(t * .6 + i)));
            }
            case "eclipse":
                // disco escuro atrás das costas, com a coroa girando devagar
                return back(0, 1.4, .62, 2.3f + .08f * (float) Math.sin(t * .07), 1, t * .012, null);
            case "mare-cristalina": {
                double ph = ((t * .015) + i / 6.0) % 1.0, an = t * .08 + i * 1.05;
                return bill(Math.cos(an) * .7, ph * 2.2, Math.sin(an) * .7, .34f * fade(ph));
            }
            case "constelacao": {
                double an = t * .012 + i * 1.05, r = 1.0 + .2 * (i % 2);
                return bill(Math.cos(an) * r, .4 + i * .3, Math.sin(an) * r, .22f + .12f * (float) Math.sin(t * .15 + i * 1.7));
            }
            case "asas-celestiais": {
                // asas de penas nas costas que batem devagar (i=0 direita, i=1 esquerda)
                double flap = .86 + .14 * Math.sin(t * .1);
                float scale = 1.75f;
                double side = i == 0 ? 1 : -1, root = .1, cx = root + .375 * scale * flap;
                // a textura tem a raiz embaixo à esquerda: espelho invertido (-side) põe a raiz nas costas e as penas para fora
                return back(side * cx, 1.27 + .28 * scale, .22, scale, (float) (-side * flap), .1 * Math.sin(t * .1), "asas-celestiais"); // a asa espelhada inverte o giro sozinha
            }
            default:
                return bill(0, 2.55 + Math.sin(t * .08) * .1, 0, .6f);
        }
    }

    /** Posição no mundo de um sprite; em BACK, x segue a direita do jogador e z fica atrás dele. */
    private static Location place(Location base, double yawDeg, Pose pose) {
        if (pose.mode() != BACK) return base.clone().add(pose.x(), pose.y(), pose.z());
        double yaw = Math.toRadians(yawDeg);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw), bx = Math.sin(yaw), bz = -Math.cos(yaw);
        return base.clone().add(rx * pose.x() + bx * pose.z(), pose.y(), rz * pose.x() + bz * pose.z());
    }

    private ItemStack spriteItem(String model) {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(new NamespacedKey("orbit", "aura/" + model));
        stack.setItemMeta(meta);
        return stack;
    }

    private static Transformation transformation(Pose pose) {
        Quaternionf rot = new Quaternionf();
        switch (pose.mode()) {
            case FLAT -> rot.rotateZ((float) pose.tilt()).rotateY((float) pose.spin()).rotateX((float) (-Math.PI / 2));
            // Espelhar com escala negativa não funciona num plano de duas faces (o jogo mostra a outra face, já espelhada).
            // Para espelhar (sx < 0), o sprite gira 180° no eixo vertical: assim a outra face aparece de verdade.
            case BACK -> { if (pose.sx() < 0) rot.rotateY((float) Math.PI); rot.rotateZ((float) pose.spin()); }
            default -> { }
        }
        float s = pose.scale();
        return new Transformation(new Vector3f(), rot, new Vector3f(s * Math.abs(pose.sx()), s * pose.sy(), s), new Quaternionf());
    }

    private void sprite(String id, Player p, int t, boolean ownerSees, boolean solo) {
        int total = count(id);
        if (total == 0) { dropSprites(p.getUniqueId()); return; }
        Sprites current = sprites.get(p.getUniqueId());
        if (current != null && (!current.aura.equals(id) || current.solo != solo || current.world != p.getWorld() || current.list.stream().anyMatch(d -> !d.isValid()))) {
            dropSprites(p.getUniqueId());
            current = null;
        }
        Location now = p.getLocation();
        Location before = last.put(p.getUniqueId(), now.clone());
        // Teleporte ou troca de mundo: sem antecipação e sem animação, o sprite vai direto para o lugar novo.
        boolean jump = before == null || before.getWorld() != now.getWorld() || before.distanceSquared(now) > 4;
        double lead = jump ? 0 : Math.max(0, plugin.getConfig().getDouble("auras.antecipacao-ticks", 2.0));
        Location b = jump ? now : now.clone().add(now.toVector().subtract(before.toVector()).multiply(lead));
        float yaw = b.getYaw();
        if (current == null) {
            List<ItemDisplay> list = new ArrayList<>();
            for (int i = 0; i < total; i++) {
                Pose pose = pose(id, i, t);
                Location at = place(b, yaw, pose);
                at.setYaw(pose.mode() == BACK ? yaw : 0f);
                at.setPitch(0f);
                ItemDisplay display = b.getWorld().spawn(at, ItemDisplay.class, d -> {
                    d.setItemStack(spriteItem(pose.tex() == null ? id : pose.tex()));
                    d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    d.setBillboard(pose.mode() == BILL ? Display.Billboard.CENTER : Display.Billboard.FIXED);
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setPersistent(false);
                    d.setViewRange(.6f);
                    d.setTeleportDuration(2);
                    d.setInterpolationDuration(2);
                    d.setTransformation(transformation(new Pose(0, 0, 0, .01f, pose.mode(), 0, 1, 1, 0, null)));
                    if (solo) d.setVisibleByDefault(false);
                });
                if (solo) p.showEntity(plugin, display);
                list.add(display);
            }
            current = new Sprites(id, b.getWorld(), list, solo);
            sprites.put(p.getUniqueId(), current);
        }
        for (int i = 0; i < current.list.size(); i++) {
            ItemDisplay d = current.list.get(i);
            Pose pose = pose(id, i, t);
            Location at = place(b, yaw, pose);
            at.setYaw(pose.mode() == BACK ? yaw : 0f);
            at.setPitch(0f);
            int smooth = jump ? 0 : 2;
            if (d.getTeleportDuration() != smooth) d.setTeleportDuration(smooth);
            d.teleport(at);
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(2);
            d.setTransformation(transformation(pose));
            boolean hide = !ownerSees || inOwnerView(at);
            if (hide != current.hidden[i]) {
                current.hidden[i] = hide;
                if (hide) p.hideEntity(plugin, d); else p.showEntity(plugin, d);
            }
        }
    }

    // ---------- partículas de cada aura ----------
    private void draw(String id, Player p, int t) {
        Location b = p.getLocation();
        float yaw = b.getYaw();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        switch (id) {
            case "aurora" -> {
                double rise = (t * .03) % 2.0;
                for (int i = 0; i < 2; i++) {
                    double an = t * .12 + i * Math.PI, y = (rise + i) % 2.0;
                    Location l = b.clone().add(Math.cos(an) * .7, y, Math.sin(an) * .7);
                    trans(l, rgb(80, 255, 170), rgb(170, 110, 255), 1.1f);
                    if (t % 8 == 0) spark(Particle.END_ROD, l);
                }
            }
            case "nebulosa" -> {
                Color pink = rgb(255, 110, 200), blue = rgb(90, 140, 255);
                for (int k = 0; k < 4; k++) {
                    double rad = .25 + k * .25, an = t * .09 + k * .8;
                    trans(b.clone().add(Math.cos(an) * rad, .12 + k * .03, Math.sin(an) * rad), pink, blue, 1f);
                    trans(b.clone().add(Math.cos(an + Math.PI) * rad, .12 + k * .03, Math.sin(an + Math.PI) * rad), blue, pink, 1f);
                }
            }
            case "chuva-de-estrelas" -> {
                if (t % 4 == 0) {
                    Location l = b.clone().add(rnd.nextDouble(-.9, .9), 2.8, rnd.nextDouble(-.9, .9));
                    part(Particle.END_ROD, l, 0, 0, -.12, 0, 1, null);
                    dust(l.clone().add(0, -.2, 0), rgb(255, 235, 150), .8f);
                }
            }
            case "anel-orbital" -> {
                for (int k = 1; k <= 4; k++) {
                    Pose q = pose(id, 1, t - k * 3);
                    dust(b.clone().add(q.x(), q.y(), q.z()), rgb(200 - k * 12, 175 - k * 10, 255), Math.max(.4f, 1f - k * .15f));
                }
            }
            case "pulso-solar" -> {
                if (t % 4 == 0) spark(Particle.END_ROD, b.clone().add(rnd.nextDouble(-.6, .6), .1, rnd.nextDouble(-.6, .6)));
                if (t % 6 == 0) part(Particle.DUST, b.clone().add(0, .1 + (t * .03) % 1.8, 0), 1, .25, 0, .25, 0, new Particle.DustOptions(rgb(255, 205, 80), .8f));
            }
            case "halo-celestial" -> {
                if (t % 6 == 0) {
                    double an = rnd.nextDouble() * Math.PI * 2;
                    spark(Particle.END_ROD, b.clone().add(Math.cos(an) * .45, 2.4, Math.sin(an) * .45));
                }
            }
            case "vaga-lumes" -> {
                if (t % 6 == 0) for (int i = 0; i < 7; i++) {
                    Pose q = pose(id, i, t);
                    dust(b.clone().add(q.x(), q.y(), q.z()), rgb(210, 255, 110), .55f);
                }
            }
            case "lotus-lunar" -> {
                if (t % 4 == 0) {
                    double an = rnd.nextDouble() * Math.PI * 2;
                    spark(Particle.CHERRY_LEAVES, b.clone().add(Math.cos(an) * .7, 1.8, Math.sin(an) * .7));
                }
            }
            case "cometas" -> {
                for (int i = 0; i < 3; i++) for (int k = 1; k <= 4; k++) {
                    Pose q = pose(id, i, t - k * 2);
                    dust(b.clone().add(q.x(), q.y(), q.z()), rgb(150 + k * 10, 200 + k * 8, 255), Math.max(.4f, 1f - k * .15f));
                }
            }
            case "runas-arcanas" -> {
                for (int i = 1; i < 5; i++) if ((t / 2 + i) % 5 == 0) {
                    Pose q = pose(id, i, t);
                    part(Particle.ENCHANT, b.clone().add(q.x(), q.y(), q.z()), 2, .15, .15, .15, .3, null);
                }
                double an = t * .06;
                dust(b.clone().add(Math.cos(an) * 1.15, .08, Math.sin(an) * 1.15), rgb(210, 180, 255), .8f);
                dust(b.clone().add(Math.cos(an + Math.PI) * 1.15, .08, Math.sin(an + Math.PI) * 1.15), rgb(210, 180, 255), .8f);
            }
            case "cristais-de-gelo" -> {
                if (t % 4 == 0) {
                    double an = rnd.nextDouble() * Math.PI * 2;
                    part(Particle.SNOWFLAKE, b.clone().add(Math.cos(an) * .8, 1.6 + rnd.nextDouble(.6), Math.sin(an) * .8), 1, 0, -.05, 0, .01, null);
                }
            }
            case "brasas-vivas" -> {
                for (int i = 0; i < 6; i++) if ((t / 2 + i) % 3 == 0) {
                    Pose q = pose(id, i, t);
                    dust(b.clone().add(q.x(), q.y(), q.z()), rgb(255, 130 + rnd.nextInt(80), 40), .6f);
                }
                if (t % 12 == 0) spark(Particle.SMALL_FLAME, b.clone().add(rnd.nextDouble(-.4, .4), .1, rnd.nextDouble(-.4, .4)));
            }
            case "eclipse" -> {
                Location c = place(b, yaw, pose(id, 0, t));
                if (t % 4 == 0) for (int i = 0; i < 10; i++) {
                    double an = i * Math.PI / 5 + t * .03;
                    Location l = place(b, yaw, back(Math.cos(an) * .95, 1.4 + Math.sin(an) * .95, .62, 1, 1, 0, null));
                    dust(l, rgb(255, 150 + (int) (Math.sin(t * .1 + i) * 50), 60), .6f);
                }
                if (t % 10 == 0) spark(Particle.SMALL_FLAME, c.clone().add(rnd.nextDouble(-.7, .7), rnd.nextDouble(-.7, .7), rnd.nextDouble(-.2, .2)));
            }
            case "mare-cristalina" -> {
                if (t % 6 == 0) for (int i = 0; i < 6; i++) {
                    Pose q = pose(id, i, t);
                    dust(b.clone().add(q.x(), q.y(), q.z()), rgb(150, 230, 255), .55f);
                }
                if (t % 14 == 0) spark(Particle.BUBBLE_POP, b.clone().add(rnd.nextDouble(-.5, .5), 1.0 + rnd.nextDouble(.8), rnd.nextDouble(-.5, .5)));
            }
            case "constelacao" -> {
                if (t % 10 == 0) for (int i = 0; i < 6; i++) {
                    Pose q = pose(id, i, t), n = pose(id, (i + 1) % 6, t);
                    for (int k = 1; k <= 3; k++) {
                        double f = k / 4.0;
                        dust(b.clone().add(q.x() + (n.x() - q.x()) * f, q.y() + (n.y() - q.y()) * f, q.z() + (n.z() - q.z()) * f), rgb(170, 195, 255), .45f);
                    }
                }
            }
            case "asas-celestiais" -> {
                if (t % 3 == 0) for (int i = 0; i < 2; i++) {
                    Pose w = pose(id, i, t);
                    double side = i == 0 ? 1 : -1, reach = .25 + rnd.nextDouble() * 1.1;
                    Location l = place(b, yaw, back(side * reach, 1.2 + rnd.nextDouble() * .9, .25, 1, 1, 0, null));
                    if (rnd.nextInt(3) == 0) spark(Particle.END_ROD, l); else dust(l, rgb(215, 228, 255), .6f);
                }
            }
            default -> { }
        }
    }
}
