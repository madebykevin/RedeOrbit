package net.redeorbit.cosmetics;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.Statement;
import java.util.Properties;
import java.util.UUID;

/** Teste de fumaça do SQL de cosméticos em um schema descartável. Variáveis: PG_HOST, PG_PORT, PG_DB, PG_USER, PG_PASSWORD. */
public final class DbSmokeTest {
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
            Db d = new Db(host, port, db, user, pass, schema);
            d.init();
            d.init();
            UUID u = UUID.randomUUID();
            d.addOwned(u, "aura_teste");
            d.addOwned(u, "aura_teste"); // duplicado ignorado
            d.addOwned(u, "emote_teste");
            check(d.owned(u).size() == 2, "posse: " + d.owned(u));
            check(d.aura(u) == null, "sem aura");
            d.setAura(u, "aura_teste");
            d.setAura(u, "emote_teste"); // atualiza
            check("emote_teste".equals(d.aura(u)), "aura atualizada");
            d.setAura(u, null);
            check(d.aura(u) == null, "aura removida");
            d.removeOwned(u, "aura_teste");
            check(d.owned(u).size() == 1, "posse removida");
            System.out.println("OK DbSmokeTest (schema " + schema + ")");
        } finally {
            try (Connection c = driver.connect(url, props); Statement s = c.createStatement()) { s.executeUpdate("DROP SCHEMA IF EXISTS " + schema + " CASCADE"); }
        }
    }

    static String env(String k, String def) { String v = System.getenv(k); return v == null || v.isEmpty() ? def : v; }
    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
}
