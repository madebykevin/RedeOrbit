package net.redeorbit.admin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.scheduler.BukkitTask;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Jogadores suspeitos: denúncias de jogadores (/denunciar) e alertas automáticos do anticheat (NetworkGuard + GrimAC),
 * guardados no PostgreSQL compartilhado (network/orbit-stats.yml). A equipe vê a lista em /admin → Jogadores suspeitos:
 * cabeça, servidor atual, denúncias e motivo; o clique leva até o jogador, mesmo em outro servidor da rede.
 *
 * Tabelas: orbit_presenca (onde cada jogador está), orbit_denuncias (uma por autor e alvo), orbit_suspeitos_auto
 * (alertas do anticheat) e orbit_tp_staff (teleporte pendente entre servidores).
 */
final class Suspects implements Listener, TabExecutor, SuspectsService {
    private static final int PAGE = 45;
    private final OrbitAdmin plugin;
    private final String server;
    private final int reportsToList;
    private final long reporterCooldownMillis;
    private final Map<UUID, Long> lastReport = new ConcurrentHashMap<>();
    private OrbitDatabase db;
    private volatile boolean ready;
    private volatile long lastSeenReportId = -1;
    private BukkitTask heartbeat, alerts;

    Suspects(OrbitAdmin plugin) {
        this.plugin = plugin;
        String configured = plugin.getConfig().getString("suspeitos.servidor", "").trim();
        // A pasta do backend tem o mesmo nome do servidor no velocity.toml (lobby, smp, creative, randomkits, bridge).
        this.server = configured.isEmpty() ? new File(System.getProperty("user.dir")).getName().toLowerCase(Locale.ROOT) : configured;
        this.reportsToList = Math.max(1, plugin.getConfig().getInt("suspeitos.denuncias-para-lista", 2));
        this.reporterCooldownMillis = Math.max(10, plugin.getConfig().getInt("suspeitos.intervalo-entre-denuncias-segundos", 60)) * 1000L;
    }

    // ---------- ciclo de vida ----------

    void enable() {
        db = OrbitDatabase.load(plugin);
        if (db == null) { plugin.getLogger().warning("Suspeitos: network/orbit-stats.yml não encontrado; denúncias e lista de suspeitos desligadas."); return; }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getServicesManager().register(SuspectsService.class, this, plugin, ServicePriority.Normal);
        if (!plugin.getServer().getMessenger().isOutgoingChannelRegistered(plugin, "BungeeCord"))
            plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, "BungeeCord");
        List<Object[]> online = Bukkit.getOnlinePlayers().stream().map(p -> new Object[]{p.getUniqueId(), p.getName()}).toList();
        async(() -> {
            try (Connection c = open(); Statement s = c.createStatement()) {
                s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_presenca (uuid CHAR(36) PRIMARY KEY, nome VARCHAR(16) NOT NULL, "
                        + "nome_min VARCHAR(16) NOT NULL, servidor VARCHAR(32) NOT NULL, atualizado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
                s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_presenca_nome ON orbit_presenca (nome_min)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_denuncias (id BIGSERIAL PRIMARY KEY, alvo CHAR(36) NOT NULL, alvo_nome VARCHAR(16) NOT NULL, "
                        + "autor CHAR(36) NOT NULL, autor_nome VARCHAR(16) NOT NULL, motivo VARCHAR(100) NOT NULL DEFAULT '', servidor VARCHAR(32) NOT NULL DEFAULT '', "
                        + "criada TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE (alvo, autor))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_suspeitos_auto (uuid CHAR(36) PRIMARY KEY, nome VARCHAR(16) NOT NULL, motivo VARCHAR(160) NOT NULL, "
                        + "alertas INT NOT NULL DEFAULT 1, servidor VARCHAR(32) NOT NULL DEFAULT '', atualizado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_tp_staff (staff CHAR(36) PRIMARY KEY, alvo CHAR(36) NOT NULL, criado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
                // Linhas deste servidor que sobraram de uma parada brusca.
                try (PreparedStatement p = c.prepareStatement("DELETE FROM orbit_presenca WHERE servidor = ?")) { p.setString(1, server); p.executeUpdate(); }
                for (Object[] player : online) upsertPresence(c, (UUID) player[0], (String) player[1]);
                try (ResultSet r = s.executeQuery("SELECT COALESCE(MAX(id), 0) FROM orbit_denuncias")) { if (r.next()) lastSeenReportId = r.getLong(1); }
                ready = true;
            } catch (SQLException error) {
                plugin.getLogger().warning("Suspeitos: banco indisponível (" + error.getMessage() + "); denúncias e lista desligadas.");
            }
        });
        // Presença: renova a cada minuto; quem some sem sair (queda do servidor) deixa de contar depois de 3 minutos.
        heartbeat = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!ready) return;
            List<Object[]> players = Bukkit.getOnlinePlayers().stream().map(p -> new Object[]{p.getUniqueId(), p.getName()}).toList();
            async(() -> { try (Connection c = open()) { for (Object[] p : players) upsertPresence(c, (UUID) p[0], (String) p[1]); } catch (SQLException ignored) { } });
        }, 20L * 60, 20L * 60);
        // Alerta de denúncia nova para a equipe deste servidor, venha de qualquer servidor da rede.
        alerts = Bukkit.getScheduler().runTaskTimer(plugin, this::pollReports, 20L * 15, 20L * 15);
    }

    void disable() {
        if (heartbeat != null) heartbeat.cancel();
        if (alerts != null) alerts.cancel();
        if (!ready) return;
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("DELETE FROM orbit_presenca WHERE servidor = ?")) { p.setString(1, server); p.executeUpdate(); }
        catch (SQLException ignored) { }
    }

    // ---------- banco ----------

    private Connection open() throws SQLException { return db.open(); }

    private void upsertPresence(Connection c, UUID id, String name) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO orbit_presenca (uuid, nome, nome_min, servidor, atualizado) VALUES (?,?,?,?,CURRENT_TIMESTAMP) "
                + "ON CONFLICT (uuid) DO UPDATE SET nome = EXCLUDED.nome, nome_min = EXCLUDED.nome_min, servidor = EXCLUDED.servidor, atualizado = CURRENT_TIMESTAMP")) {
            p.setString(1, id.toString()); p.setString(2, name); p.setString(3, name.toLowerCase(Locale.ROOT)); p.setString(4, server);
            p.executeUpdate();
        }
    }

    /** Servidor onde o jogador está agora, ou null se estiver offline. */
    private String serverOf(Connection c, UUID id) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT servidor FROM orbit_presenca WHERE uuid = ? AND atualizado > CURRENT_TIMESTAMP - INTERVAL '3 minutes'")) {
            p.setString(1, id.toString());
            try (ResultSet r = p.executeQuery()) { return r.next() ? r.getString(1) : null; }
        }
    }

    private void async(Runnable task) { Bukkit.getScheduler().runTaskAsynchronously(plugin, task); }
    private void sync(Runnable task) { Bukkit.getScheduler().runTask(plugin, task); }

    // ---------- presença e teleporte pendente ----------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (!ready) return;
        Player player = event.getPlayer(); UUID id = player.getUniqueId(); String name = player.getName();
        async(() -> {
            try (Connection c = open()) {
                upsertPresence(c, id, name);
                UUID target = null;
                try (PreparedStatement p = c.prepareStatement("DELETE FROM orbit_tp_staff WHERE staff = ? AND criado > CURRENT_TIMESTAMP - INTERVAL '60 seconds' RETURNING alvo")) {
                    p.setString(1, id.toString());
                    try (ResultSet r = p.executeQuery()) { if (r.next()) target = UUID.fromString(r.getString(1).trim()); }
                }
                if (target == null) return;
                UUID finalTarget = target;
                // Espera o jogador terminar de entrar (login, pack) antes de teleportar.
                Bukkit.getScheduler().runTaskLater(plugin, () -> teleportLocal(player, finalTarget), 40L);
            } catch (SQLException error) { plugin.getLogger().warning("Suspeitos: presença de " + name + " não registrada: " + error.getMessage()); }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        if (!ready) return;
        UUID id = event.getPlayer().getUniqueId();
        async(() -> {
            try (Connection c = open(); PreparedStatement p = c.prepareStatement("DELETE FROM orbit_presenca WHERE uuid = ? AND servidor = ?")) {
                p.setString(1, id.toString()); p.setString(2, server); p.executeUpdate();
            } catch (SQLException ignored) { }
        });
    }

    private void teleportLocal(Player staff, UUID targetId) {
        if (!staff.isOnline()) return;
        Player target = Bukkit.getPlayer(targetId);
        if (target == null) { plugin.tell(staff, "O jogador saiu deste servidor antes do teleporte."); return; }
        if (plugin.queueAdminTeleport(staff, target)) {
            plugin.audit(staff, "suspeito-tp", target.getName(), "servidor " + server);
            plugin.tell(staff, "Você foi até " + target.getName() + ".");
        } else plugin.tell(staff, "Teleporte cancelado.");
    }

    /** Leva a equipe até o suspeito: direto se ele está aqui; senão manda para o servidor dele e teleporta ao chegar. */
    private void goTo(Player staff, UUID targetId, String targetName) {
        if (Bukkit.getPlayer(targetId) != null) { teleportLocal(staff, targetId); return; }
        UUID staffId = staff.getUniqueId();
        async(() -> {
            try (Connection c = open()) {
                String where = serverOf(c, targetId);
                if (where == null) { sync(() -> plugin.tell(staff, targetName + " está offline.")); return; }
                if (where.equalsIgnoreCase(server)) { sync(() -> teleportLocal(staff, targetId)); return; }
                try (PreparedStatement p = c.prepareStatement("INSERT INTO orbit_tp_staff (staff, alvo, criado) VALUES (?,?,CURRENT_TIMESTAMP) "
                        + "ON CONFLICT (staff) DO UPDATE SET alvo = EXCLUDED.alvo, criado = CURRENT_TIMESTAMP")) {
                    p.setString(1, staffId.toString()); p.setString(2, targetId.toString()); p.executeUpdate();
                }
                sync(() -> {
                    if (!staff.isOnline()) return;
                    plugin.tell(staff, targetName + " está em " + where + ". Levando você até lá...");
                    try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
                        out.writeUTF("Connect"); out.writeUTF(where); out.flush();
                        staff.sendPluginMessage(plugin, "BungeeCord", bytes.toByteArray());
                    } catch (Exception error) { plugin.tell(staff, "Não foi possível mudar de servidor agora."); }
                });
            } catch (SQLException error) { sync(() -> plugin.tell(staff, "Banco indisponível; tente de novo.")); }
        });
    }

    // ---------- /denunciar ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player reporter)) { sender.sendMessage("Use /denunciar dentro do jogo."); return true; }
        if (args.length == 0) { plugin.tell(reporter, "Use /denunciar <jogador> [motivo]. Exemplo: /denunciar Fulano voando"); return true; }
        if (!ready) { plugin.tell(reporter, "As denúncias estão indisponíveis agora. Tente de novo em instantes."); return true; }
        String targetName = args[0];
        if (!targetName.matches("[A-Za-z0-9_]{1,16}")) { plugin.tell(reporter, "Nick inválido: " + targetName); return true; }
        if (targetName.equalsIgnoreCase(reporter.getName())) { plugin.tell(reporter, "Você não pode denunciar a si mesmo."); return true; }
        long now = System.currentTimeMillis(); Long previous = lastReport.get(reporter.getUniqueId());
        if (previous != null && now - previous < reporterCooldownMillis) {
            plugin.tell(reporter, "Aguarde " + ((reporterCooldownMillis - (now - previous) + 999) / 1000) + "s para fazer outra denúncia."); return true;
        }
        String reason = cleanReason(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
        Player localTarget = Bukkit.getPlayerExact(targetName);
        UUID reporterId = reporter.getUniqueId(); String reporterName = reporter.getName();
        UUID localId = localTarget == null ? null : localTarget.getUniqueId();
        String localName = localTarget == null ? null : localTarget.getName();
        @SuppressWarnings("deprecation") OfflinePlayer cached = localTarget == null ? Bukkit.getOfflinePlayerIfCached(targetName) : null;
        lastReport.put(reporterId, now);
        async(() -> {
            try (Connection c = open()) {
                UUID targetId = localId; String name = localName;
                if (targetId == null) try (PreparedStatement p = c.prepareStatement("SELECT uuid, nome FROM orbit_presenca WHERE nome_min = ? AND atualizado > CURRENT_TIMESTAMP - INTERVAL '3 minutes'")) {
                    p.setString(1, targetName.toLowerCase(Locale.ROOT));
                    try (ResultSet r = p.executeQuery()) { if (r.next()) { targetId = UUID.fromString(r.getString(1).trim()); name = r.getString(2); } }
                }
                if (targetId == null && cached != null) { targetId = cached.getUniqueId(); name = cached.getName() == null ? targetName : cached.getName(); }
                if (targetId == null) { lastReport.remove(reporterId); sync(() -> plugin.tell(reporter, "Jogador não encontrado: " + targetName + ".")); return; }
                if (targetId.equals(reporterId)) { lastReport.remove(reporterId); sync(() -> plugin.tell(reporter, "Você não pode denunciar a si mesmo.")); return; }
                int inserted;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO orbit_denuncias (alvo, alvo_nome, autor, autor_nome, motivo, servidor) VALUES (?,?,?,?,?,?) ON CONFLICT (alvo, autor) DO NOTHING")) {
                    p.setString(1, targetId.toString()); p.setString(2, name); p.setString(3, reporterId.toString()); p.setString(4, reporterName);
                    p.setString(5, reason); p.setString(6, server); inserted = p.executeUpdate();
                }
                String finalName = name;
                if (inserted == 0) { lastReport.remove(reporterId); sync(() -> plugin.tell(reporter, "Você já denunciou " + finalName + ". A equipe vai analisar.")); return; }
                sync(() -> plugin.tell(reporter, "Denúncia contra " + finalName + " enviada. Obrigado por ajudar a manter a Orbit justa!"));
            } catch (SQLException error) {
                lastReport.remove(reporterId);
                sync(() -> plugin.tell(reporter, "Não foi possível enviar a denúncia agora. Tente de novo em instantes."));
            }
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(n -> !n.equalsIgnoreCase(sender.getName()))
                .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))).sorted().toList();
        if (args.length == 2) return List.of("voando", "velocidade", "killaura", "xray", "alcance", "autoclick", "ofensa", "bug").stream()
                .filter(n -> n.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }

    /** Motivo vira texto simples: sem códigos de cor, tags ou quebras; até 100 caracteres. */
    private static String cleanReason(String raw) {
        String text = raw.replaceAll("[§&][0-9A-Fa-fK-Ok-oRrXx#]", "").replaceAll("[<>\\p{Cntrl}]", "").replaceAll("\\s+", " ").trim();
        if (text.isEmpty()) return "Sem motivo";
        return text.length() > 100 ? text.substring(0, 100) : text;
    }

    private void pollReports() {
        if (!ready || lastSeenReportId < 0) return;
        boolean staffOnline = Bukkit.getOnlinePlayers().stream().anyMatch(p -> p.hasPermission("orbitadmin.suspeitos"));
        long since = lastSeenReportId;
        async(() -> {
            List<String[]> fresh = new ArrayList<>(); long max = since;
            try (Connection c = open(); PreparedStatement p = c.prepareStatement(
                    "SELECT d.id, d.autor_nome, d.alvo_nome, d.motivo, d.servidor, (SELECT COUNT(*) FROM orbit_denuncias x WHERE x.alvo = d.alvo) "
                    + "FROM orbit_denuncias d WHERE d.id > ? ORDER BY d.id LIMIT 20")) {
                p.setLong(1, since);
                try (ResultSet r = p.executeQuery()) {
                    while (r.next()) { max = Math.max(max, r.getLong(1)); fresh.add(new String[]{r.getString(2), r.getString(3), r.getString(4), r.getString(5), String.valueOf(r.getLong(6))}); }
                }
            } catch (SQLException ignored) { return; }
            lastSeenReportId = max;
            if (!staffOnline || fresh.isEmpty()) return;
            sync(() -> {
                for (String[] f : fresh) {
                    long count = Long.parseLong(f[4]);
                    Component line = Component.text("[Denúncia] ", NamedTextColor.RED)
                            .append(Component.text(f[0], NamedTextColor.WHITE)).append(Component.text(" denunciou ", NamedTextColor.GRAY))
                            .append(Component.text(f[1], NamedTextColor.YELLOW)).append(Component.text(" (" + f[2] + ") em " + f[3] + ". ", NamedTextColor.GRAY))
                            .append(Component.text(count + (count == 1 ? " denúncia" : " denúncias"), count >= reportsToList ? NamedTextColor.RED : NamedTextColor.GRAY))
                            .hoverEvent(HoverEvent.showText(Component.text("Abrir a lista de suspeitos", NamedTextColor.GRAY)))
                            .clickEvent(ClickEvent.runCommand("/admin suspeitos"));
                    for (Player staff : Bukkit.getOnlinePlayers()) if (staff.hasPermission("orbitadmin.suspeitos")) staff.sendMessage(line);
                }
            });
        });
    }

    // ---------- alerta automático (NetworkGuard) ----------

    @Override
    public void flagAutomatic(UUID player, String name, String reason) {
        if (!ready || player == null) return;
        String safeName = name == null ? "?" : name.length() > 16 ? name.substring(0, 16) : name;
        String safeReason = reason == null || reason.isBlank() ? "Alerta do anticheat" : reason.length() > 160 ? reason.substring(0, 160) : reason;
        async(() -> {
            try (Connection c = open(); PreparedStatement p = c.prepareStatement("INSERT INTO orbit_suspeitos_auto (uuid, nome, motivo, alertas, servidor, atualizado) VALUES (?,?,?,1,?,CURRENT_TIMESTAMP) "
                    + "ON CONFLICT (uuid) DO UPDATE SET nome = EXCLUDED.nome, motivo = EXCLUDED.motivo, alertas = orbit_suspeitos_auto.alertas + 1, servidor = EXCLUDED.servidor, atualizado = CURRENT_TIMESTAMP")) {
                p.setString(1, player.toString()); p.setString(2, safeName); p.setString(3, safeReason); p.setString(4, server); p.executeUpdate();
            } catch (SQLException error) { plugin.getLogger().warning("Suspeitos: alerta automático de " + safeName + " não gravado: " + error.getMessage()); }
        });
    }

    // ---------- menu ----------

    private record Suspect(UUID id, String name, long reports, String lastReason, int alerts, String autoReason, String server, long lastActivity) {
        long score() { return reports * 3 + alerts; }
    }

    private static final class SuspectsMenu implements InventoryHolder {
        final UUID owner; final int page; final Map<Integer, Suspect> slots = new HashMap<>(); Inventory inventory;
        SuspectsMenu(UUID owner, int page) { this.owner = owner; this.page = page; }
        @Override public Inventory getInventory() { return inventory; }
    }

    void open(Player staff, int page) {
        if (!ready) { plugin.tell(staff, "A lista de suspeitos está indisponível: banco desconectado."); return; }
        async(() -> {
            List<Suspect> list;
            try (Connection c = open()) { list = load(c); }
            catch (SQLException error) { sync(() -> plugin.tell(staff, "Não foi possível carregar a lista agora.")); return; }
            sync(() -> { if (staff.isOnline()) render(staff, list, page); });
        });
    }

    private List<Suspect> load(Connection c) throws SQLException {
        Map<UUID, String> where = new HashMap<>();
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT uuid, servidor FROM orbit_presenca WHERE atualizado > CURRENT_TIMESTAMP - INTERVAL '3 minutes'")) {
            while (r.next()) where.put(UUID.fromString(r.getString(1).trim()), r.getString(2));
        }
        Map<UUID, Suspect> merged = new LinkedHashMap<>();
        try (PreparedStatement p = c.prepareStatement("SELECT alvo, MAX(alvo_nome), COUNT(*), (ARRAY_AGG(motivo ORDER BY criada DESC))[1], MAX(criada) "
                + "FROM orbit_denuncias GROUP BY alvo HAVING COUNT(*) >= ?")) {
            p.setInt(1, reportsToList);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    UUID id = UUID.fromString(r.getString(1).trim()); Timestamp at = r.getTimestamp(5);
                    merged.put(id, new Suspect(id, r.getString(2), r.getLong(3), r.getString(4), 0, null, where.get(id), at == null ? 0 : at.getTime()));
                }
            }
        }
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT uuid, nome, motivo, alertas, atualizado FROM orbit_suspeitos_auto")) {
            while (r.next()) {
                UUID id = UUID.fromString(r.getString(1).trim()); Timestamp at = r.getTimestamp(5); long time = at == null ? 0 : at.getTime();
                Suspect old = merged.get(id);
                merged.put(id, old == null ? new Suspect(id, r.getString(2), 0, null, r.getInt(4), r.getString(3), where.get(id), time)
                        : new Suspect(id, old.name(), old.reports(), old.lastReason(), r.getInt(4), r.getString(3), old.server(), Math.max(old.lastActivity(), time)));
            }
        }
        List<Suspect> list = new ArrayList<>(merged.values());
        // Online primeiro; depois quem tem mais denúncias e alertas; depois o mais recente.
        list.sort(Comparator.comparing((Suspect s) -> s.server() == null).thenComparing(Comparator.comparingLong(Suspect::score).reversed())
                .thenComparing(Comparator.comparingLong(Suspect::lastActivity).reversed()));
        return list;
    }

    private void render(Player staff, List<Suspect> list, int requestedPage) {
        int pages = Math.max(1, (list.size() + PAGE - 1) / PAGE); int page = Math.max(0, Math.min(requestedPage, pages - 1));
        SuspectsMenu menu = new SuspectsMenu(staff.getUniqueId(), page);
        menu.inventory = Bukkit.createInventory(menu, 54, text("Suspeitos • " + (page + 1) + "/" + pages, NamedTextColor.DARK_RED));
        for (int i = page * PAGE; i < Math.min(list.size(), page * PAGE + PAGE); i++) {
            Suspect s = list.get(i); int slot = i - page * PAGE;
            menu.inventory.setItem(slot, head(s, staff.hasPermission("orbitadmin.suspeitos.arquivar"))); menu.slots.put(slot, s);
        }
        if (list.isEmpty()) menu.inventory.setItem(22, item(Material.LIME_DYE, text("Nenhum suspeito agora", NamedTextColor.GREEN),
                List.of(text("Denúncias e alertas do", NamedTextColor.GRAY), text("anticheat aparecem aqui.", NamedTextColor.GRAY))));
        if (page > 0) menu.inventory.setItem(45, item(Material.ARROW, text("Página anterior", NamedTextColor.WHITE), List.of()));
        menu.inventory.setItem(49, item(Material.NETHER_STAR, text("Painel principal", NamedTextColor.WHITE), List.of()));
        menu.inventory.setItem(50, item(Material.BOOK, text("Como funciona", NamedTextColor.YELLOW), List.of(
                text("Entra na lista com " + reportsToList + "+ denúncias", NamedTextColor.GRAY),
                text("ou alerta do anticheat.", NamedTextColor.GRAY),
                text("Cada jogador denuncia", NamedTextColor.GRAY),
                text("o mesmo alvo uma vez.", NamedTextColor.GRAY))));
        if (page + 1 < pages) menu.inventory.setItem(53, item(Material.ARROW, text("Próxima página", NamedTextColor.WHITE), List.of()));
        staff.openInventory(menu.inventory);
    }

    private ItemStack head(Suspect s, boolean canArchive) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setPlayerProfile(Bukkit.createProfile(s.id(), s.name()));
        meta.displayName(text(s.name(), s.server() == null ? NamedTextColor.GRAY : NamedTextColor.YELLOW));
        List<Component> lore = new ArrayList<>();
        lore.add(s.server() == null ? text("Offline", NamedTextColor.DARK_GRAY) : text("Online em " + s.server(), NamedTextColor.GREEN));
        lore.add(Component.empty());
        if (s.reports() > 0) {
            lore.add(text("Denúncias: " + s.reports(), NamedTextColor.RED));
            lore.add(text("Último motivo:", NamedTextColor.GRAY));
            for (String line : wrap(s.lastReason(), 28)) lore.add(text(" " + line, NamedTextColor.WHITE));
        }
        if (s.alerts() > 0) {
            if (s.reports() > 0) lore.add(Component.empty());
            lore.add(text("Anticheat: " + s.alerts() + (s.alerts() == 1 ? " alerta" : " alertas"), NamedTextColor.GOLD));
            for (String line : wrap(s.autoReason(), 28)) lore.add(text(" " + line, NamedTextColor.WHITE));
        }
        lore.add(Component.empty());
        lore.add(text(s.server() == null ? "Offline: sem teleporte" : "Clique: ir até o jogador", s.server() == null ? NamedTextColor.DARK_GRAY : NamedTextColor.AQUA));
        if (canArchive) lore.add(text("Shift + direito: arquivar", NamedTextColor.DARK_GRAY));
        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }

    private static List<String> wrap(String value, int max) {
        List<String> lines = new ArrayList<>(); StringBuilder line = new StringBuilder();
        for (String word : (value == null ? "" : value).split(" ")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > max) { lines.add(line.toString()); line.setLength(0); }
            if (line.length() > 0) line.append(' ');
            line.append(word.length() > max ? word.substring(0, max) : word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines.size() > 4 ? lines.subList(0, 4) : lines;
    }

    private static Component text(String value, NamedTextColor color) { return Component.text(value, color).decoration(TextDecoration.ITALIC, false); }

    private static ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta(); meta.displayName(name); meta.lore(lore); item.setItemMeta(meta); return item;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof SuspectsMenu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player staff) || !menu.owner.equals(staff.getUniqueId()) || event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot(); ClickType click = event.getClick();
        // Nunca troque ou feche inventário dentro do evento de clique.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!staff.isOnline() || !plugin.staffAllowed(staff, "suspeitos")) return;
            if (slot == 45 && menu.page > 0) { open(staff, menu.page - 1); return; }
            if (slot == 53) { open(staff, menu.page + 1); return; }
            if (slot == 49) { plugin.openAdminPanel(staff); return; }
            Suspect s = menu.slots.get(slot); if (s == null) return;
            if (click == ClickType.SHIFT_RIGHT) {
                if (!plugin.staffAllowed(staff, "suspeitos.arquivar")) return;
                archive(staff, s, menu.page); return;
            }
            if (!plugin.staffAllowed(staff, "teleport")) return;
            staff.closeInventory();
            goTo(staff, s.id(), s.name());
        });
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent event) { if (event.getView().getTopInventory().getHolder() instanceof SuspectsMenu) event.setCancelled(true); }

    private void archive(Player staff, Suspect s, int page) {
        async(() -> {
            try (Connection c = open()) {
                try (PreparedStatement p = c.prepareStatement("DELETE FROM orbit_denuncias WHERE alvo = ?")) { p.setString(1, s.id().toString()); p.executeUpdate(); }
                try (PreparedStatement p = c.prepareStatement("DELETE FROM orbit_suspeitos_auto WHERE uuid = ?")) { p.setString(1, s.id().toString()); p.executeUpdate(); }
                sync(() -> {
                    plugin.audit(staff, "suspeito-arquivar", s.id() + "/" + s.name(), s.reports() + " denúncias, " + s.alerts() + " alertas");
                    plugin.tell(staff, s.name() + " saiu da lista de suspeitos. As denúncias dele foram apagadas.");
                    open(staff, page);
                });
            } catch (SQLException error) { sync(() -> plugin.tell(staff, "Não foi possível arquivar agora.")); }
        });
    }
}
