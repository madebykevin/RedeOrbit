package net.redeorbit.admin;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Saldo de Éteres, a moeda global da rede.
 *
 * Com o PostgreSQL compartilhado (network/orbit-stats.yml) disponível, o saldo fica na tabela orbit_eteres e é o mesmo
 * em todos os servidores: depósitos e saques são atômicos no banco, e o saldo de quem está online fica em cache,
 * renovado a cada poucos segundos para refletir o que foi gasto ou ganho em outro servidor.
 * Sem banco, usa o arquivo local economy/ethers.yml (comportamento antigo, por servidor).
 *
 * Na primeira inicialização com banco, os saldos do arquivo local são importados mantendo o maior valor de cada
 * jogador entre os servidores; o arquivo local não é apagado.
 */
final class OrbiesLedger implements OrbiesService, EthersService, Listener {
    private static final String MIGRATED_FLAG = "eteres.migrado-para-banco";

    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private final OrbitDatabase db;
    private final Map<UUID, Long> cache = new ConcurrentHashMap<>();
    private Connection connection;
    private volatile boolean global;
    private BukkitTask refresher;

    OrbiesLedger(JavaPlugin plugin) {
        this.plugin = plugin;
        File primary = new File(plugin.getDataFolder(), "economy/ethers.yml");
        File legacy = new File(plugin.getDataFolder(), "economy/orbies.yml");
        this.file = !primary.exists() && legacy.exists() ? legacy : primary;
        this.data = YamlConfiguration.loadConfiguration(file);
        this.db = OrbitDatabase.load(plugin);
        if (db == null) {
            plugin.getLogger().warning("Éteres: network/orbit-stats.yml não encontrado; usando saldo local deste servidor.");
            return;
        }
        try {
            Connection c = connection();
            try (Statement s = c.createStatement()) {
                s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_eteres (uuid CHAR(36) PRIMARY KEY, saldo BIGINT NOT NULL DEFAULT 0 CHECK (saldo >= 0), "
                        + "atualizado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            }
            if (!plugin.getConfig().getBoolean(MIGRATED_FLAG, false)) importLocalBalances(c);
            global = true;
            plugin.getLogger().info("Éteres: saldo global ativo (PostgreSQL compartilhado).");
        } catch (SQLException error) {
            plugin.getLogger().warning("Éteres: banco indisponível (" + error.getMessage() + "); usando saldo local deste servidor.");
            closeQuietly();
        }
    }

    /** Começa a renovar o cache de quem está online (gastos e ganhos feitos em outros servidores). */
    void start() {
        if (!global) return;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        refresher = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::refreshOnline, 20L * 5, 20L * 5);
    }

    void stop() {
        if (refresher != null) refresher.cancel();
        synchronized (this) { closeQuietly(); }
    }

    // ---------- serviço ----------

    @Override public long balance(UUID playerId) {
        if (playerId == null) return 0;
        if (!global) synchronized (this) { return Math.max(0, data.getLong("balances." + playerId, 0)); }
        Long cached = cache.get(playerId);
        if (cached != null) return cached;
        long value = query(playerId);
        if (Bukkit.getPlayer(playerId) != null) cache.put(playerId, value);
        return value;
    }

    @Override public synchronized boolean deposit(UUID playerId, long amount) {
        if (playerId == null || amount <= 0) return false;
        if (!global) {
            long current = balance(playerId);
            if (Long.MAX_VALUE - current < amount) return false;
            data.set("balances." + playerId, current + amount);
            return save();
        }
        try {
            Long result = add(connection(), playerId, amount);
            if (result == null) return false;
            remember(playerId, result);
            return true;
        } catch (SQLException error) {
            fail("depositar", error);
            return false;
        }
    }

    @Override public synchronized boolean withdraw(UUID playerId, long amount) {
        if (playerId == null || amount <= 0) return false;
        if (!global) {
            long current = balance(playerId);
            if (current < amount) return false;
            data.set("balances." + playerId, current - amount);
            return save();
        }
        try {
            Long result = subtract(connection(), playerId, amount);
            if (result == null) { cache.remove(playerId); return false; }
            remember(playerId, result);
            return true;
        } catch (SQLException error) {
            fail("descontar", error);
            return false;
        }
    }

    @Override public synchronized boolean transfer(UUID from, UUID to, long amount) {
        if (from == null || to == null || from.equals(to) || amount <= 0) return false;
        if (!global) {
            long source = balance(from), target = balance(to);
            if (source < amount || Long.MAX_VALUE - target < amount) return false;
            data.set("balances." + from, source - amount);
            data.set("balances." + to, target + amount);
            return save();
        }
        Connection c = null;
        try {
            c = connection();
            c.setAutoCommit(false);
            Long source = subtract(c, from, amount);
            Long target = source == null ? null : add(c, to, amount);
            if (source == null || target == null) { c.rollback(); return false; }
            c.commit();
            remember(from, source);
            remember(to, target);
            return true;
        } catch (SQLException error) {
            try { if (c != null) c.rollback(); } catch (SQLException ignored) { }
            fail("transferir", error);
            return false;
        } finally {
            try { if (c != null && !c.isClosed()) c.setAutoCommit(true); } catch (SQLException ignored) { }
        }
    }

    // ---------- cache ----------

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            long value = query(id);
            if (Bukkit.getPlayer(id) != null) cache.put(id, value);
        });
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) { cache.remove(event.getPlayer().getUniqueId()); }

    private void refreshOnline() {
        List<String> online = Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).map(UUID::toString).toList();
        if (online.isEmpty()) return;
        synchronized (this) {
            try (PreparedStatement p = connection().prepareStatement("SELECT uuid, saldo FROM orbit_eteres WHERE uuid = ANY (?)")) {
                p.setArray(1, connection().createArrayOf("varchar", online.toArray()));
                Map<UUID, Long> found = new java.util.HashMap<>();
                try (ResultSet r = p.executeQuery()) { while (r.next()) found.put(UUID.fromString(r.getString(1).trim()), r.getLong(2)); }
                for (String raw : online) {
                    UUID id = UUID.fromString(raw);
                    if (Bukkit.getPlayer(id) != null) cache.put(id, found.getOrDefault(id, 0L));
                }
            } catch (SQLException error) {
                closeQuietly();
            }
        }
    }

    private void remember(UUID id, long value) {
        if (Bukkit.getPlayer(id) != null) cache.put(id, value); else cache.remove(id);
    }

    // ---------- banco ----------

    private synchronized long query(UUID id) {
        try (PreparedStatement p = connection().prepareStatement("SELECT saldo FROM orbit_eteres WHERE uuid = ?")) {
            p.setString(1, id.toString());
            try (ResultSet r = p.executeQuery()) { return r.next() ? Math.max(0, r.getLong(1)) : 0; }
        } catch (SQLException error) {
            closeQuietly();
            return cache.getOrDefault(id, 0L);
        }
    }

    /** Soma ao saldo; devolve o novo saldo ou null se passaria do limite. */
    private static Long add(Connection c, UUID id, long amount) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO orbit_eteres (uuid, saldo) VALUES (?, ?) ON CONFLICT (uuid) DO UPDATE "
                + "SET saldo = orbit_eteres.saldo + EXCLUDED.saldo, atualizado = CURRENT_TIMESTAMP "
                + "WHERE orbit_eteres.saldo <= 9223372036854775807 - EXCLUDED.saldo RETURNING saldo")) {
            p.setString(1, id.toString()); p.setLong(2, amount);
            try (ResultSet r = p.executeQuery()) { return r.next() ? r.getLong(1) : null; }
        }
    }

    /** Desconta só se houver saldo; devolve o novo saldo ou null se não havia o suficiente. */
    private static Long subtract(Connection c, UUID id, long amount) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("UPDATE orbit_eteres SET saldo = saldo - ?, atualizado = CURRENT_TIMESTAMP "
                + "WHERE uuid = ? AND saldo >= ? RETURNING saldo")) {
            p.setLong(1, amount); p.setString(2, id.toString()); p.setLong(3, amount);
            try (ResultSet r = p.executeQuery()) { return r.next() ? r.getLong(1) : null; }
        }
    }

    private void importLocalBalances(Connection c) throws SQLException {
        ConfigurationSection balances = data.getConfigurationSection("balances");
        int imported = 0;
        if (balances != null) {
            try (PreparedStatement p = c.prepareStatement("INSERT INTO orbit_eteres (uuid, saldo) VALUES (?, ?) ON CONFLICT (uuid) DO UPDATE "
                    + "SET saldo = GREATEST(orbit_eteres.saldo, EXCLUDED.saldo), atualizado = CURRENT_TIMESTAMP")) {
                for (String key : balances.getKeys(false)) {
                    long value = balances.getLong(key, 0);
                    try { UUID.fromString(key); } catch (IllegalArgumentException invalid) { continue; }
                    if (value <= 0) continue;
                    p.setString(1, key); p.setLong(2, value); p.addBatch(); imported++;
                }
                p.executeBatch();
            }
        }
        plugin.getConfig().set(MIGRATED_FLAG, true);
        plugin.saveConfig();
        plugin.getLogger().info("Éteres: " + imported + " saldos locais importados para o banco (o arquivo local foi mantido).");
    }

    private Connection connection() throws SQLException {
        if (connection == null || !connection.isValid(2)) { closeQuietly(); connection = db.open(); }
        return connection;
    }

    private void closeQuietly() {
        try { if (connection != null) connection.close(); } catch (SQLException ignored) { }
        connection = null;
    }

    private void fail(String action, SQLException error) {
        plugin.getLogger().warning("Éteres: falha ao " + action + " no banco: " + error.getMessage());
        closeQuietly();
    }

    private boolean save() {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Não foi possível criar pasta de economia");
            data.save(file);
            return true;
        } catch (IOException error) {
            plugin.getLogger().warning("Falha ao salvar saldo de Éteres: " + error.getMessage());
            return false;
        }
    }
}
