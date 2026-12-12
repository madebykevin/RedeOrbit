package net.redeorbit.stats;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/**
 * Teste de fumaça do SQL contra um PostgreSQL real, em um schema descartável (criado e apagado pelo teste).
 * Não toca nas tabelas reais. Configuração por variáveis de ambiente: PG_HOST, PG_PORT, PG_DB, PG_USER, PG_PASSWORD.
 */
public final class DatabaseSmokeTest {
    public static void main(String[] args) throws Exception {
        String host = env("PG_HOST", "127.0.0.1"), db = env("PG_DB", "orbit"), user = env("PG_USER", "orbit"), pass = env("PG_PASSWORD", "");
        int port = Integer.parseInt(env("PG_PORT", "5432"));
        String schema = "orbit_smoke_" + Long.toHexString(System.nanoTime());
        Driver driver = (Driver) Class.forName("org.postgresql.Driver").getDeclaredConstructor().newInstance();
        Properties props = new Properties();
        props.setProperty("user", user); props.setProperty("password", pass);
        String url = "jdbc:postgresql://" + host + ":" + port + "/" + db;
        try (Connection c = driver.connect(url, props); Statement s = c.createStatement()) { s.executeUpdate("CREATE SCHEMA " + schema); }
        try {
            Database d = new Database(host, port, db, user, pass, schema);
            d.init();
            d.init(); // idempotente
            UUID a = UUID.randomUUID(), b = UUID.randomUUID();
            Database.Delta da = new Database.Delta("Alice"); da.kills = 3; da.deaths = 1; da.playSeconds = 60; da.wins = 1;
            Database.Delta db2 = new Database.Delta("Bob"); db2.kills = 1; db2.playSeconds = 30;
            d.addDeltas(Map.of(a, da, b, db2), "bridge");
            d.addDeltas(Map.of(a, da), "bridge"); // soma
            Database.Profile pa = d.profile(a);
            check(pa != null && pa.kills() == 6 && pa.deaths() == 2 && pa.wins() == 2 && pa.playSeconds() == 120, "soma de deltas: " + pa);
            check(pa.modes().get("bridge").kills() == 6, "modalidade soma");
            d.touch(Map.of(a, new String[]{"Alice", "Dono"}, b, new String[]{"Bob", null}), "lobby");
            check(d.profile(a).online() && "lobby".equals(d.profile(a).server()) && "Dono".equals(d.profile(a).rank()), "online após touch");
            d.markOffline(a, "lobby");
            check(!d.profile(a).online(), "offline após markOffline");
            d.markServerOffline("lobby");
            List<Database.Row> top = d.top("kills", 10);
            check(top.size() == 2 && top.get(0).id().equals(a) && top.get(0).value() == 6, "ranking de abates: " + top);
            check(d.top("wins", 10).size() == 1 && d.top("playtime", 10).size() == 2, "rankings wins/playtime");
            check(a.equals(d.findByName("Alice")) && d.findByName("Ninguem") == null, "findByName");
            check(d.count() == 2, "count");
            d.importMode(a, "Alice", "smp", 10, 4, 500, System.currentTimeMillis() - 100000);
            d.importMode(a, "Alice", "smp", 10, 4, 500, System.currentTimeMillis()); // idempotente nos valores da modalidade
            check(d.profile(a).modes().get("smp").kills() == 10, "importMode define modalidade");

            check(d.friendCount(a) == 0 && !d.hasRequest(a, b), "sem amizade no início");
            d.sendRequest(a, b);
            d.sendRequest(a, b); // duplicado ignorado
            check(d.hasRequest(a, b) && d.incomingRequests(b).size() == 1 && d.requestCounts(List.of(b)).get(b) == 1, "pedido enviado");
            d.accept(b, a);
            check(d.areFriends(a, b) && d.areFriends(b, a) && !d.hasRequest(a, b), "amizade nos dois sentidos");
            check(d.friends(a).size() == 1 && d.friends(a).get(0).id().equals(b) && d.friendCount(b) == 1, "lista de amigos");
            check(d.onlineToAdd(a).isEmpty(), "onlineToAdd vazio");
            d.removeFriend(a, b);
            check(!d.areFriends(a, b) && d.friendCount(a) == 0, "amizade removida");
            d.sendRequest(b, a); d.deny(a, b);
            check(!d.hasRequest(b, a), "pedido negado");
            System.out.println("OK DatabaseSmokeTest (schema " + schema + ")");
        } finally {
            try (Connection c = driver.connect(url, props); Statement s = c.createStatement()) { s.executeUpdate("DROP SCHEMA IF EXISTS " + schema + " CASCADE"); }
        }
    }

    static String env(String k, String def) { String v = System.getenv(k); return v == null || v.isEmpty() ? def : v; }
    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
}
