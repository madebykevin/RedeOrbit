package net.redeorbit.cosmetics;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

/** PostgreSQL compartilhado (mesmo banco do OrbitStats): cosméticos desbloqueados e aura equipada, globais para toda a rede. */
final class Db {
    private final String host, database, user, password, schema;
    private final int port;
    private Driver driver;

    Db(String host, int port, String database, String user, String password) { this(host, port, database, user, password, null); }

    /** {@code schema} só é usado em testes (schema descartável); em produção fica nulo e vale o padrão (public). */
    Db(String host, int port, String database, String user, String password, String schema) {
        this.host = host; this.port = port; this.database = database; this.user = user; this.password = password; this.schema = schema;
    }

    private Connection open() throws SQLException {
        try {
            if (driver == null) driver = (Driver) Class.forName("org.postgresql.Driver", true, Db.class.getClassLoader()).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) { throw new SQLException("Driver do PostgreSQL indisponível: " + e.getMessage(), e); }
        Properties props = new Properties();
        props.setProperty("user", user);
        props.setProperty("password", password);
        props.setProperty("connectTimeout", "4"); // segundos
        props.setProperty("socketTimeout", "8"); // segundos
        if (schema != null) props.setProperty("currentSchema", schema);
        Connection c = driver.connect("jdbc:postgresql://" + host + ":" + port + "/" + database, props);
        if (c == null) throw new SQLException("Conexão recusada pelo driver");
        return c;
    }

    void init() throws SQLException {
        try (Connection c = open(); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_cosmetics_owned (uuid CHAR(36) NOT NULL, item_id VARCHAR(48) NOT NULL, acquired_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY (uuid, item_id))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_cosmetics_equip (uuid CHAR(36) NOT NULL PRIMARY KEY, aura VARCHAR(48) NULL)");
        }
    }

    Set<String> owned(UUID id) throws SQLException {
        Set<String> out = new HashSet<>();
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("SELECT item_id FROM orbit_cosmetics_owned WHERE uuid=?")) {
            p.setString(1, id.toString());
            try (ResultSet rs = p.executeQuery()) { while (rs.next()) out.add(rs.getString(1)); }
        }
        return out;
    }

    String aura(UUID id) throws SQLException {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("SELECT aura FROM orbit_cosmetics_equip WHERE uuid=?")) {
            p.setString(1, id.toString());
            try (ResultSet rs = p.executeQuery()) { return rs.next() ? rs.getString(1) : null; }
        }
    }

    void addOwned(UUID id, String item) throws SQLException {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("INSERT INTO orbit_cosmetics_owned (uuid, item_id) VALUES (?, ?) ON CONFLICT DO NOTHING")) {
            p.setString(1, id.toString()); p.setString(2, item); p.executeUpdate();
        }
    }

    void removeOwned(UUID id, String item) throws SQLException {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("DELETE FROM orbit_cosmetics_owned WHERE uuid=? AND item_id=?")) {
            p.setString(1, id.toString()); p.setString(2, item); p.executeUpdate();
        }
    }

    void setAura(UUID id, String aura) throws SQLException {
        try (Connection c = open(); PreparedStatement p = c.prepareStatement("INSERT INTO orbit_cosmetics_equip (uuid, aura) VALUES (?, ?) ON CONFLICT (uuid) DO UPDATE SET aura=EXCLUDED.aura")) {
            p.setString(1, id.toString());
            if (aura == null) p.setNull(2, java.sql.Types.VARCHAR); else p.setString(2, aura);
            p.executeUpdate();
        }
    }
}
