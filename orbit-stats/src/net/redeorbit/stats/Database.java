package net.redeorbit.stats;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/** Acesso ao PostgreSQL compartilhado. Carrega o driver pela biblioteca do plugin (plugin.yml {@code libraries}). */
final class Database {
    /** Soma pendente de um jogador, enviada ao banco em lote. */
    static final class Delta {
        String name;
        long kills, deaths, playSeconds, wins, losses;
        Delta(String name) { this.name = name; }
        boolean empty() { return kills == 0 && deaths == 0 && playSeconds == 0 && wins == 0 && losses == 0; }
        void add(Delta other) {
            kills += other.kills; deaths += other.deaths; playSeconds += other.playSeconds; wins += other.wins; losses += other.losses;
            if (other.name != null) name = other.name;
        }
    }

    /** Linha de ranking. */
    record Row(UUID id, String name, long value) { }

    /** Números de uma modalidade (servidor). */
    record ModeLine(String mode, long kills, long deaths, long wins, long losses, long playSeconds) { }

    /** Perfil global de um jogador. */
    record Profile(UUID id, String name, String rank, boolean online, String server, Timestamp firstSeen, Timestamp lastSeen,
                   long kills, long deaths, long wins, long losses, long playSeconds, Map<String, ModeLine> modes) { }

    /** Amigo, pedido ou jogador online da lista. */
    record Person(UUID id, String name, String rank, boolean online, String server) { }

    private final String host, database, user, password, schema;
    private final int port;
    private Driver driver;

    Database(String host, int port, String database, String user, String password) { this(host, port, database, user, password, null); }

    /** {@code schema} só é usado em testes (schema descartável); em produção fica nulo e vale o padrão (public). */
    Database(String host, int port, String database, String user, String password, String schema) {
        this.host = host; this.port = port; this.database = database; this.user = user; this.password = password; this.schema = schema;
    }

    private Connection open(boolean withDatabase) throws SQLException {
        try {
            if (driver == null) driver = (Driver) Class.forName("org.postgresql.Driver", true, Database.class.getClassLoader()).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) { throw new SQLException("Driver do PostgreSQL indisponível: " + e.getMessage(), e); }
        Properties props = new Properties();
        props.setProperty("user", user);
        props.setProperty("password", password);
        props.setProperty("connectTimeout", "4"); // segundos
        props.setProperty("socketTimeout", "8"); // segundos
        if (schema != null) props.setProperty("currentSchema", schema);
        Connection connection = driver.connect("jdbc:postgresql://" + host + ":" + port + "/" + database, props);
        if (connection == null) throw new SQLException("URL JDBC recusada pelo driver.");
        return connection;
    }

    /** Cria as tabelas e as colunas novas. O banco precisa existir (criado pelo administrador). Lança exceção com a causa se falhar. */
    void init() throws SQLException {
        try (Connection connection = open(true); Statement s = connection.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_player_stats ("
                    + "uuid CHAR(36) NOT NULL PRIMARY KEY, name VARCHAR(16) NOT NULL, "
                    + "kills BIGINT NOT NULL DEFAULT 0, playtime_seconds BIGINT NOT NULL DEFAULT 0, minigame_wins BIGINT NOT NULL DEFAULT 0, "
                    + "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_kills ON orbit_player_stats (kills)");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_play ON orbit_player_stats (playtime_seconds)");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_wins ON orbit_player_stats (minigame_wins)");
            s.executeUpdate("ALTER TABLE orbit_player_stats ADD COLUMN IF NOT EXISTS deaths BIGINT NOT NULL DEFAULT 0");
            s.executeUpdate("ALTER TABLE orbit_player_stats ADD COLUMN IF NOT EXISTS minigame_losses BIGINT NOT NULL DEFAULT 0");
            s.executeUpdate("ALTER TABLE orbit_player_stats ADD COLUMN IF NOT EXISTS first_seen TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP");
            s.executeUpdate("ALTER TABLE orbit_player_stats ADD COLUMN IF NOT EXISTS last_seen TIMESTAMP NULL DEFAULT NULL");
            s.executeUpdate("ALTER TABLE orbit_player_stats ADD COLUMN IF NOT EXISTS online_server VARCHAR(32) NULL DEFAULT NULL");
            s.executeUpdate("ALTER TABLE orbit_player_stats ADD COLUMN IF NOT EXISTS rank_name VARCHAR(48) NULL DEFAULT NULL");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_mode_stats ("
                    + "uuid CHAR(36) NOT NULL, mode VARCHAR(32) NOT NULL, "
                    + "kills BIGINT NOT NULL DEFAULT 0, deaths BIGINT NOT NULL DEFAULT 0, wins BIGINT NOT NULL DEFAULT 0, "
                    + "losses BIGINT NOT NULL DEFAULT 0, playtime_seconds BIGINT NOT NULL DEFAULT 0, "
                    + "PRIMARY KEY (uuid, mode))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_friends ("
                    + "uuid CHAR(36) NOT NULL, friend CHAR(36) NOT NULL, since TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "PRIMARY KEY (uuid, friend))");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_friend ON orbit_friends (friend)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_friend_requests ("
                    + "from_uuid CHAR(36) NOT NULL, to_uuid CHAR(36) NOT NULL, created TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "PRIMARY KEY (from_uuid, to_uuid))");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_to ON orbit_friend_requests (to_uuid)");
        }
    }

    // ---------- gravação ----------
    /** Soma os números no total do jogador e na linha da modalidade (servidor) onde aconteceram. */
    void addDeltas(Map<UUID, Delta> deltas, String mode) throws SQLException {
        if (deltas.isEmpty()) return;
        try (Connection c = open(true);
             PreparedStatement total = c.prepareStatement(
                     "INSERT INTO orbit_player_stats (uuid, name, kills, deaths, playtime_seconds, minigame_wins, minigame_losses) VALUES (?,?,?,?,?,?,?) "
                             + "ON CONFLICT (uuid) DO UPDATE SET name=EXCLUDED.name, kills=orbit_player_stats.kills+EXCLUDED.kills, deaths=orbit_player_stats.deaths+EXCLUDED.deaths, "
                             + "playtime_seconds=orbit_player_stats.playtime_seconds+EXCLUDED.playtime_seconds, minigame_wins=orbit_player_stats.minigame_wins+EXCLUDED.minigame_wins, "
                             + "minigame_losses=orbit_player_stats.minigame_losses+EXCLUDED.minigame_losses");
             PreparedStatement byMode = c.prepareStatement(
                     "INSERT INTO orbit_mode_stats (uuid, mode, kills, deaths, wins, losses, playtime_seconds) VALUES (?,?,?,?,?,?,?) "
                             + "ON CONFLICT (uuid, mode) DO UPDATE SET kills=orbit_mode_stats.kills+EXCLUDED.kills, deaths=orbit_mode_stats.deaths+EXCLUDED.deaths, wins=orbit_mode_stats.wins+EXCLUDED.wins, "
                             + "losses=orbit_mode_stats.losses+EXCLUDED.losses, playtime_seconds=orbit_mode_stats.playtime_seconds+EXCLUDED.playtime_seconds")) {
            for (Map.Entry<UUID, Delta> e : deltas.entrySet()) {
                Delta d = e.getValue();
                String id = e.getKey().toString();
                total.setString(1, id);
                total.setString(2, safeName(d.name, id));
                total.setLong(3, d.kills); total.setLong(4, d.deaths); total.setLong(5, d.playSeconds); total.setLong(6, d.wins); total.setLong(7, d.losses);
                total.addBatch();
                byMode.setString(1, id); byMode.setString(2, mode);
                byMode.setLong(3, d.kills); byMode.setLong(4, d.deaths); byMode.setLong(5, d.wins); byMode.setLong(6, d.losses); byMode.setLong(7, d.playSeconds);
                byMode.addBatch();
            }
            total.executeBatch();
            byMode.executeBatch();
        }
    }

    private static String safeName(String name, String id) { return name == null || name.isBlank() ? id.substring(0, 8) : name; }

    /** Marca o jogador como online neste servidor e atualiza o cargo (batimento a cada ciclo de gravação). */
    void touch(Map<UUID, String[]> players, String server) throws SQLException {
        if (players.isEmpty()) return;
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO orbit_player_stats (uuid, name, online_server, last_seen, rank_name) VALUES (?,?,?,NOW(),?) "
                        + "ON CONFLICT (uuid) DO UPDATE SET name=EXCLUDED.name, online_server=EXCLUDED.online_server, last_seen=NOW(), rank_name=EXCLUDED.rank_name")) {
            for (Map.Entry<UUID, String[]> e : players.entrySet()) {
                ps.setString(1, e.getKey().toString());
                ps.setString(2, safeName(e.getValue()[0], e.getKey().toString()));
                ps.setString(3, server);
                ps.setString(4, e.getValue()[1] == null || e.getValue()[1].isBlank() ? null : e.getValue()[1]);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    void markOffline(UUID id, String server) throws SQLException {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement(
                "UPDATE orbit_player_stats SET online_server=NULL, last_seen=NOW() WHERE uuid=? AND online_server=?")) {
            ps.setString(1, id.toString()); ps.setString(2, server);
            ps.executeUpdate();
        }
    }

    /** Limpa quem ficou como online neste servidor (queda do servidor). */
    void markServerOffline(String server) throws SQLException {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement("UPDATE orbit_player_stats SET online_server=NULL WHERE online_server=?")) {
            ps.setString(1, server);
            ps.executeUpdate();
        }
    }

    /** Importação idempotente de dados antigos: define o valor da modalidade e só aumenta o total se o antigo for maior. */
    void importMode(UUID id, String name, String mode, long kills, long deaths, long playSeconds, long firstPlayedMillis) throws SQLException {
        try (Connection c = open(true)) {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO orbit_mode_stats (uuid, mode, kills, deaths, playtime_seconds) VALUES (?,?,?,?,?) "
                            + "ON CONFLICT (uuid, mode) DO UPDATE SET kills=GREATEST(orbit_mode_stats.kills,EXCLUDED.kills), deaths=GREATEST(orbit_mode_stats.deaths,EXCLUDED.deaths), "
                            + "playtime_seconds=GREATEST(orbit_mode_stats.playtime_seconds,EXCLUDED.playtime_seconds)")) {
                ps.setString(1, id.toString()); ps.setString(2, mode); ps.setLong(3, kills); ps.setLong(4, deaths); ps.setLong(5, playSeconds);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO orbit_player_stats (uuid, name, deaths, first_seen) VALUES (?,?,?,?) "
                            + "ON CONFLICT (uuid) DO UPDATE SET deaths=orbit_player_stats.deaths+EXCLUDED.deaths, "
                            + "first_seen=LEAST(orbit_player_stats.first_seen, EXCLUDED.first_seen)")) {
                ps.setString(1, id.toString()); ps.setString(2, safeName(name, id.toString())); ps.setLong(3, deaths);
                ps.setTimestamp(4, new Timestamp(firstPlayedMillis > 0 ? firstPlayedMillis : System.currentTimeMillis()));
                ps.executeUpdate();
            }
        }
    }

    // ---------- ranking ----------
    /** kind: kills, playtime ou wins. */
    List<Row> top(String kind, int limit) throws SQLException {
        String column = switch (kind) {
            case "kills" -> "kills";
            case "playtime" -> "playtime_seconds";
            case "wins" -> "minigame_wins";
            default -> throw new SQLException("Tipo de ranking desconhecido: " + kind);
        };
        List<Row> rows = new ArrayList<>();
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement(
                "SELECT uuid, name, " + column + " FROM orbit_player_stats WHERE " + column + " > 0 ORDER BY " + column + " DESC, name ASC LIMIT ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try { rows.add(new Row(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getLong(3))); }
                    catch (IllegalArgumentException ignored) { }
                }
            }
        }
        return rows;
    }

    long count() throws SQLException {
        try (Connection c = open(true); Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM orbit_player_stats")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    // ---------- perfil ----------
    private static final String ONLINE = "(online_server IS NOT NULL AND last_seen > NOW() - INTERVAL '150 seconds')";

    UUID findByName(String name) throws SQLException {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement("SELECT uuid FROM orbit_player_stats WHERE name = ? ORDER BY last_seen DESC NULLS LAST LIMIT 1")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                try { return UUID.fromString(rs.getString(1)); } catch (IllegalArgumentException e) { return null; }
            }
        }
    }

    Profile profile(UUID id) throws SQLException {
        try (Connection c = open(true)) {
            Profile base;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT name, rank_name, " + ONLINE + ", online_server, first_seen, last_seen, kills, deaths, minigame_wins, minigame_losses, playtime_seconds "
                            + "FROM orbit_player_stats WHERE uuid = ?")) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return null;
                    base = new Profile(id, rs.getString(1), rs.getString(2), rs.getBoolean(3), rs.getString(4), rs.getTimestamp(5), rs.getTimestamp(6),
                            rs.getLong(7), rs.getLong(8), rs.getLong(9), rs.getLong(10), rs.getLong(11), new LinkedHashMap<>());
                }
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT mode, kills, deaths, wins, losses, playtime_seconds FROM orbit_mode_stats WHERE uuid = ?")) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) base.modes().put(rs.getString(1), new ModeLine(rs.getString(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5), rs.getLong(6)));
                }
            }
            return base;
        }
    }

    // ---------- amigos ----------
    private List<Person> people(String sql, String... args) throws SQLException {
        List<Person> list = new ArrayList<>();
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setString(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try { list.add(new Person(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getString(3), rs.getBoolean(4), rs.getString(5))); }
                    catch (IllegalArgumentException ignored) { }
                }
            }
        }
        return list;
    }

    private static final String PERSON = "SELECT s.uuid, s.name, s.rank_name, " + ONLINE.replace("online_server", "s.online_server").replace("last_seen", "s.last_seen")
            + " AS online, s.online_server FROM orbit_player_stats s ";

    /** Amigos: online primeiro, depois por nome. */
    List<Person> friends(UUID id) throws SQLException {
        return people(PERSON + "JOIN orbit_friends f ON f.friend = s.uuid WHERE f.uuid = ? ORDER BY online DESC, s.name ASC", id.toString());
    }

    /** Pedidos recebidos. */
    List<Person> incomingRequests(UUID id) throws SQLException {
        return people(PERSON + "JOIN orbit_friend_requests r ON r.from_uuid = s.uuid WHERE r.to_uuid = ? ORDER BY r.created ASC", id.toString());
    }

    /** Jogadores online na rede que ainda não são amigos nem têm pedido pendente com o jogador. */
    List<Person> onlineToAdd(UUID id) throws SQLException {
        String me = id.toString();
        return people(PERSON + "WHERE " + ONLINE.replace("online_server", "s.online_server").replace("last_seen", "s.last_seen") + " AND s.uuid <> ? "
                + "AND s.uuid NOT IN (SELECT friend FROM orbit_friends WHERE uuid = ?) "
                + "AND s.uuid NOT IN (SELECT to_uuid FROM orbit_friend_requests WHERE from_uuid = ?) "
                + "AND s.uuid NOT IN (SELECT from_uuid FROM orbit_friend_requests WHERE to_uuid = ?) ORDER BY s.name ASC LIMIT 60", me, me, me, me);
    }

    boolean areFriends(UUID a, UUID b) throws SQLException {
        return exists("SELECT 1 FROM orbit_friends WHERE uuid = ? AND friend = ?", a, b);
    }

    boolean hasRequest(UUID from, UUID to) throws SQLException {
        return exists("SELECT 1 FROM orbit_friend_requests WHERE from_uuid = ? AND to_uuid = ?", from, to);
    }

    private boolean exists(String sql, UUID a, UUID b) throws SQLException {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, a.toString()); ps.setString(2, b.toString());
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    int friendCount(UUID id) throws SQLException {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM orbit_friends WHERE uuid = ?")) {
            ps.setString(1, id.toString());
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
        }
    }

    void sendRequest(UUID from, UUID to) throws SQLException {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement("INSERT INTO orbit_friend_requests (from_uuid, to_uuid) VALUES (?,?) ON CONFLICT DO NOTHING")) {
            ps.setString(1, from.toString()); ps.setString(2, to.toString());
            ps.executeUpdate();
        }
    }

    /**
     * Cria uma notificação na central do OrbitNotificacoes (tabela orbit_notifications). Se o plugin ainda não criou a tabela,
     * ou o banco falhar, devolve false e o pedido de amizade segue valendo; o aviso no chat continua existindo.
     */
    boolean notificar(UUID para, String tipo, String titulo, String texto, String acao1, String acao2, String alvo) {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO orbit_notifications (uuid, tipo, titulo, texto, origem, acao1, acao2, alvo) VALUES (?,?,?,?,?,?,?,?)")) {
            ps.setString(1, para.toString()); ps.setString(2, tipo); ps.setString(3, titulo); ps.setString(4, texto);
            ps.setString(5, "amigos"); ps.setString(6, acao1); ps.setString(7, acao2); ps.setString(8, alvo);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) { return false; }
    }

    /** Aceita o pedido de {@code from} para {@code to}: vira amizade nos dois sentidos. */
    void accept(UUID to, UUID from) throws SQLException {
        try (Connection c = open(true)) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO orbit_friends (uuid, friend) VALUES (?,?),(?,?) ON CONFLICT DO NOTHING")) {
                ps.setString(1, to.toString()); ps.setString(2, from.toString()); ps.setString(3, from.toString()); ps.setString(4, to.toString());
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM orbit_friend_requests WHERE (from_uuid=? AND to_uuid=?) OR (from_uuid=? AND to_uuid=?)")) {
                ps.setString(1, from.toString()); ps.setString(2, to.toString()); ps.setString(3, to.toString()); ps.setString(4, from.toString());
                ps.executeUpdate();
            }
            c.commit();
        }
    }

    void deny(UUID to, UUID from) throws SQLException {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement("DELETE FROM orbit_friend_requests WHERE from_uuid=? AND to_uuid=?")) {
            ps.setString(1, from.toString()); ps.setString(2, to.toString());
            ps.executeUpdate();
        }
    }

    void removeFriend(UUID a, UUID b) throws SQLException {
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement("DELETE FROM orbit_friends WHERE (uuid=? AND friend=?) OR (uuid=? AND friend=?)")) {
            ps.setString(1, a.toString()); ps.setString(2, b.toString()); ps.setString(3, b.toString()); ps.setString(4, a.toString());
            ps.executeUpdate();
        }
    }

    /** Quantos pedidos pendentes cada jogador da lista tem. */
    Map<UUID, Integer> requestCounts(List<UUID> ids) throws SQLException {
        Map<UUID, Integer> counts = new LinkedHashMap<>();
        if (ids.isEmpty()) return counts;
        StringBuilder marks = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) marks.append(i == 0 ? "?" : ",?");
        try (Connection c = open(true); PreparedStatement ps = c.prepareStatement(
                "SELECT to_uuid, COUNT(*) FROM orbit_friend_requests WHERE to_uuid IN (" + marks + ") GROUP BY to_uuid")) {
            for (int i = 0; i < ids.size(); i++) ps.setString(i + 1, ids.get(i).toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try { counts.put(UUID.fromString(rs.getString(1)), rs.getInt(2)); } catch (IllegalArgumentException ignored) { }
                }
            }
        }
        return counts;
    }
}
