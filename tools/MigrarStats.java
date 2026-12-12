import java.sql.*;
import java.util.*;

/** Copia as tabelas do OrbitStats/OrbitCosmetics do MariaDB para o PostgreSQL. Seguro rodar mais de uma vez. */
public class MigrarStats {
    static final String[] TABELAS = {"orbit_player_stats", "orbit_mode_stats", "orbit_friends", "orbit_friend_requests", "orbit_cosmetics_owned", "orbit_cosmetics_equip"};

    public static void main(String[] a) throws Exception {
        String mUser = env("MARIADB_USER"), mPass = env("MARIADB_PASSWORD"), mDb = env("MARIADB_DB");
        String pUser = env("PG_USER"), pPass = env("PG_PASSWORD"), pDb = env("PG_DB");
        try (Connection m = DriverManager.getConnection("jdbc:mariadb://127.0.0.1:3306/" + mDb, mUser, mPass);
             Connection p = DriverManager.getConnection("jdbc:postgresql://127.0.0.1:5432/" + pDb, pUser, pPass)) {
            p.setAutoCommit(false);
            for (String t : TABELAS) copiar(m, p, t);
            p.commit();
            System.out.println("Concluído.");
        }
    }

    static String env(String k) {
        String v = System.getenv(k);
        if (v == null || v.isEmpty()) throw new IllegalStateException("Variável de ambiente ausente: " + k);
        return v;
    }

    static void copiar(Connection m, Connection p, String tabela) throws SQLException {
        // colunas e chave primária do destino
        List<String> cols = new ArrayList<>(); Map<String, Integer> tipos = new HashMap<>(); Set<String> pk = new LinkedHashSet<>();
        try (ResultSet rs = p.getMetaData().getColumns(null, "public", tabela, null)) {
            while (rs.next()) { cols.add(rs.getString("COLUMN_NAME")); tipos.put(rs.getString("COLUMN_NAME"), rs.getInt("DATA_TYPE")); }
        }
        if (cols.isEmpty()) { System.out.println(tabela + ": não existe no PostgreSQL (suba o servidor uma vez para criar). Pulada."); return; }
        try (ResultSet rs = p.getMetaData().getPrimaryKeys(null, "public", tabela)) { while (rs.next()) pk.add(rs.getString("COLUMN_NAME")); }
        // só colunas que também existem na origem
        Set<String> origem = new HashSet<>();
        try (Statement s = m.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM " + tabela + " LIMIT 0")) {
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) origem.add(md.getColumnName(i));
        } catch (SQLException e) { System.out.println(tabela + ": não existe no MariaDB. Pulada."); return; }
        cols.retainAll(origem);
        StringBuilder sql = new StringBuilder("INSERT INTO " + tabela + " (" + String.join(",", cols) + ") VALUES (" + "?,".repeat(cols.size()));
        sql.setLength(sql.length() - 1); sql.append(") ON CONFLICT (").append(String.join(",", pk)).append(") ");
        List<String> contadores = new ArrayList<>();
        for (String c : cols) if (!pk.contains(c) && tipos.get(c) == Types.BIGINT) contadores.add(c);
        if (contadores.isEmpty()) sql.append("DO NOTHING");
        else {
            sql.append("DO UPDATE SET ");
            for (int i = 0; i < contadores.size(); i++) { String c = contadores.get(i); sql.append(i > 0 ? "," : "").append(c).append("=GREATEST(").append(tabela).append(".").append(c).append(",EXCLUDED.").append(c).append(")"); }
        }
        int n = 0;
        try (Statement s = m.createStatement(); ResultSet rs = s.executeQuery("SELECT " + String.join(",", cols) + " FROM " + tabela);
             PreparedStatement ins = p.prepareStatement(sql.toString())) {
            while (rs.next()) {
                for (int i = 0; i < cols.size(); i++) ins.setObject(i + 1, rs.getObject(i + 1));
                ins.addBatch(); n++;
                if (n % 500 == 0) ins.executeBatch();
            }
            ins.executeBatch();
        }
        System.out.println(tabela + ": " + n + " linha(s) copiada(s).");
    }
}
