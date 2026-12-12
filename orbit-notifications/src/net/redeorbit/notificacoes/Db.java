package net.redeorbit.notificacoes;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

/** Acesso ao PostgreSQL compartilhado (mesmo banco do OrbitStats). Carrega o driver pela biblioteca do plugin. */
final class Db {
    private final String host, database, user, password, schema;
    private final int port;
    private Driver driver;

    Db(String host, int port, String database, String user, String password) { this(host, port, database, user, password, null); }

    /** {@code schema} só é usado em testes; em produção fica nulo (schema padrão). */
    Db(String host, int port, String database, String user, String password, String schema) {
        this.host = host; this.port = port; this.database = database; this.user = user; this.password = password; this.schema = schema;
    }

    private Connection abrir() throws SQLException {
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
        if (c == null) throw new SQLException("URL JDBC recusada pelo driver.");
        return c;
    }

    void iniciar() throws SQLException {
        try (Connection c = abrir(); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_notifications ("
                    + "id BIGSERIAL PRIMARY KEY, uuid CHAR(36) NOT NULL, tipo VARCHAR(24) NOT NULL, titulo VARCHAR(80) NOT NULL, "
                    + "texto VARCHAR(300) NOT NULL, origem VARCHAR(24) NOT NULL DEFAULT '', criada TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "lida BOOLEAN NOT NULL DEFAULT FALSE, acao1 VARCHAR(40) NOT NULL DEFAULT '', acao2 VARCHAR(40) NOT NULL DEFAULT '', "
                    + "alvo VARCHAR(16) NOT NULL DEFAULT '')");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_notif_uuid ON orbit_notifications (uuid, criada DESC)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS orbit_notif_boasvindas (uuid CHAR(36) PRIMARY KEY, em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        }
    }

    long criar(UUID id, String tipo, String titulo, String texto, String origem, String acao1, String acao2, String alvo) throws SQLException {
        try (Connection c = abrir(); PreparedStatement p = c.prepareStatement(
                "INSERT INTO orbit_notifications (uuid, tipo, titulo, texto, origem, acao1, acao2, alvo) VALUES (?,?,?,?,?,?,?,?) RETURNING id")) {
            p.setString(1, id.toString());
            p.setString(2, corta(tipo, 24));
            p.setString(3, corta(titulo, 80));
            p.setString(4, corta(texto, 300));
            p.setString(5, corta(origem, 24));
            p.setString(6, corta(acao1, 40));
            p.setString(7, corta(acao2, 40));
            p.setString(8, corta(alvo, 16));
            try (ResultSet r = p.executeQuery()) { return r.next() ? r.getLong(1) : -1; }
        }
    }

    List<Notificacao> listar(UUID id, int limite) throws SQLException {
        try (Connection c = abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT id, tipo, titulo, texto, origem, criada, lida, acao1, acao2, alvo FROM orbit_notifications WHERE uuid = ? "
                        + "ORDER BY lida ASC, criada DESC, id DESC LIMIT ?")) {
            p.setString(1, id.toString());
            p.setInt(2, limite);
            List<Notificacao> lista = new ArrayList<>();
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) lista.add(new Notificacao(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5),
                        r.getTimestamp(6), r.getBoolean(7), r.getString(8), r.getString(9), r.getString(10)));
            }
            return lista;
        }
    }

    int naoLidas(UUID id) throws SQLException {
        try (Connection c = abrir(); PreparedStatement p = c.prepareStatement("SELECT COUNT(*) FROM orbit_notifications WHERE uuid = ? AND NOT lida")) {
            p.setString(1, id.toString());
            try (ResultSet r = p.executeQuery()) { return r.next() ? r.getInt(1) : 0; }
        }
    }

    void marcarLida(UUID dono, long id) throws SQLException { executa("UPDATE orbit_notifications SET lida = TRUE WHERE uuid = ? AND id = ?", dono, id); }

    void marcarTodasLidas(UUID dono) throws SQLException { executa("UPDATE orbit_notifications SET lida = TRUE WHERE uuid = ? AND NOT lida", dono, null); }

    void apagar(UUID dono, long id) throws SQLException { executa("DELETE FROM orbit_notifications WHERE uuid = ? AND id = ?", dono, id); }

    void apagarTodas(UUID dono) throws SQLException { executa("DELETE FROM orbit_notifications WHERE uuid = ?", dono, null); }

    private void executa(String sql, UUID dono, Long id) throws SQLException {
        try (Connection c = abrir(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1, dono.toString());
            if (id != null) p.setLong(2, id);
            p.executeUpdate();
        }
    }

    /** Remove o que passou do prazo, lido ou não. Devolve quantas linhas saíram. */
    int limpar(int dias) throws SQLException {
        try (Connection c = abrir(); PreparedStatement p = c.prepareStatement(
                "DELETE FROM orbit_notifications WHERE criada < CURRENT_TIMESTAMP - make_interval(days => ?)")) {
            p.setInt(1, Math.max(1, dias));
            return p.executeUpdate();
        }
    }

    long maiorId() throws SQLException {
        try (Connection c = abrir(); Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT COALESCE(MAX(id), 0) FROM orbit_notifications")) {
            return r.next() ? r.getLong(1) : 0;
        }
    }

    /** Notificações novas (id maior que {@code depois}) dos jogadores informados; usado para o aviso em tempo real. */
    List<long[]> novas(long depois, List<UUID> jogadores) throws SQLException {
        List<long[]> achadas = new ArrayList<>();
        if (jogadores.isEmpty()) return achadas;
        StringBuilder in = new StringBuilder();
        for (int i = 0; i < jogadores.size(); i++) in.append(i == 0 ? "?" : ",?");
        try (Connection c = abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT id, uuid FROM orbit_notifications WHERE id > ? AND NOT lida AND uuid IN (" + in + ") ORDER BY id")) {
            p.setLong(1, depois);
            for (int i = 0; i < jogadores.size(); i++) p.setString(i + 2, jogadores.get(i).toString());
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    UUID u = UUID.fromString(r.getString(2));
                    achadas.add(new long[]{r.getLong(1), u.getMostSignificantBits(), u.getLeastSignificantBits()});
                }
            }
        }
        return achadas;
    }

    /** Registra que a mensagem de primeira vez já foi mostrada. Devolve true se era a primeira vez. */
    boolean registrarBoasVindas(UUID id) throws SQLException {
        try (Connection c = abrir(); PreparedStatement p = c.prepareStatement(
                "INSERT INTO orbit_notif_boasvindas (uuid) VALUES (?) ON CONFLICT DO NOTHING")) {
            p.setString(1, id.toString());
            return p.executeUpdate() > 0;
        }
    }

    boolean jaTeveBoasVindas(UUID id) throws SQLException {
        try (Connection c = abrir(); PreparedStatement p = c.prepareStatement("SELECT 1 FROM orbit_notif_boasvindas WHERE uuid = ?")) {
            p.setString(1, id.toString());
            try (ResultSet r = p.executeQuery()) { return r.next(); }
        }
    }

    private static String corta(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    static Timestamp agora() { return new Timestamp(System.currentTimeMillis()); }
}
