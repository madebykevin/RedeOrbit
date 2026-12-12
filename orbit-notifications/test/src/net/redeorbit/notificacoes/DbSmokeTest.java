package net.redeorbit.notificacoes;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.Statement;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

/**
 * Teste de fumaça do SQL do OrbitNotificacoes contra um PostgreSQL real, em um schema descartável (criado e apagado pelo teste).
 * Variáveis de ambiente: PG_HOST, PG_PORT, PG_DB, PG_USER, PG_PASSWORD.
 */
public final class DbSmokeTest {
    public static void main(String[] args) throws Exception {
        String host = env("PG_HOST", "127.0.0.1"), dbn = env("PG_DB", "orbit"), user = env("PG_USER", "orbit"), pass = env("PG_PASSWORD", "");
        int port = Integer.parseInt(env("PG_PORT", "5432"));
        String schema = "orbit_notif_smoke_" + Long.toHexString(System.nanoTime());
        Driver driver = (Driver) Class.forName("org.postgresql.Driver").getDeclaredConstructor().newInstance();
        Properties props = new Properties();
        props.setProperty("user", user); props.setProperty("password", pass);
        String url = "jdbc:postgresql://" + host + ":" + port + "/" + dbn;
        try (Connection c = driver.connect(url, props); Statement s = c.createStatement()) { s.executeUpdate("CREATE SCHEMA " + schema); }
        try {
            Db db = new Db(host, port, dbn, user, pass, schema);
            db.iniciar();
            db.iniciar(); // idempotente
            UUID a = UUID.randomUUID(), b = UUID.randomUUID();
            long base = db.maiorId();
            check(base == 0, "tabela nova vazia");
            long id1 = db.criar(a, "amizade", "Pedido de amizade", "Bob quer ser seu amigo.", "amigos", "amigo_aceitar", "amigo_negar", "Bob");
            long id2 = db.criar(a, "aviso", "Aviso", "Texto", "staff", "", "", "");
            db.criar(b, "aviso", "Outro", "Texto", "staff", "", "", "");
            check(id2 > id1, "ids crescem");
            check(db.naoLidas(a) == 2, "duas não lidas");
            List<Notificacao> lista = db.listar(a, 10);
            check(lista.size() == 2 && lista.stream().anyMatch(n -> n.alvo().equals("Bob") && n.acao1().equals("amigo_aceitar")), "lista traz as do dono");
            check(db.novas(0, List.of(a)).size() == 2 && db.novas(id1, List.of(a)).size() == 1, "novas depois do id");
            check(db.novas(0, List.of()).isEmpty(), "sem jogadores não consulta");
            db.marcarLida(b, id1); // outro dono: não pode mexer
            check(db.naoLidas(a) == 2, "não marca de outro dono");
            db.marcarLida(a, id1);
            check(db.naoLidas(a) == 1, "marcar lida");
            db.marcarTodasLidas(a);
            check(db.naoLidas(a) == 0, "marcar todas");
            db.apagar(b, id2); // outro dono
            check(db.listar(a, 10).size() == 2, "não apaga de outro dono");
            db.apagar(a, id2);
            check(db.listar(a, 10).size() == 1, "apagar");
            check(db.limpar(10) == 0, "nada antigo ainda");
            try (Connection c = driver.connect(url, props); Statement s = c.createStatement()) {
                s.executeUpdate("UPDATE " + schema + ".orbit_notifications SET criada = CURRENT_TIMESTAMP - INTERVAL '11 days' WHERE id = " + id1);
            }
            check(db.limpar(10) == 1, "limpa o que passou de 10 dias");
            db.apagarTodas(b);
            check(db.listar(b, 10).isEmpty(), "apagar todas");
            check(db.registrarBoasVindas(a) && !db.registrarBoasVindas(a), "boas-vindas só na primeira vez");
            check(db.jaTeveBoasVindas(a) && !db.jaTeveBoasVindas(b), "consulta de boas-vindas");
            System.out.println("DbSmokeTest OK");
        } finally {
            try (Connection c = driver.connect(url, props); Statement s = c.createStatement()) { s.executeUpdate("DROP SCHEMA " + schema + " CASCADE"); }
        }
    }

    private static String env(String k, String d) { String v = System.getenv(k); return v == null || v.isBlank() ? d : v; }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError("FALHOU: " + what);
        System.out.println("ok - " + what);
    }
}
