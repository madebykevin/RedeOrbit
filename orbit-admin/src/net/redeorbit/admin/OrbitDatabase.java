package net.redeorbit.admin;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Acesso ao PostgreSQL compartilhado da rede (network/orbit-stats.yml, o mesmo do OrbitStats).
 * Usado pela lista de suspeitos e pelo saldo global de Éteres. As credenciais ficam só nesse arquivo.
 */
final class OrbitDatabase {
    private final String url;
    private final String user, password;
    private Driver driver;

    private OrbitDatabase(String url, String user, String password) {
        this.url = url; this.user = user; this.password = password;
    }

    /** Lê network/orbit-stats.yml (dois níveis acima da pasta do servidor). Devolve null se o arquivo não existir. */
    static OrbitDatabase load(JavaPlugin plugin) {
        File shared = new File(plugin.getServer().getWorldContainer(), "../../orbit-stats.yml");
        if (!shared.isFile()) return null;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(shared);
        String url = "jdbc:postgresql://" + yaml.getString("database.host", "localhost") + ":" + yaml.getInt("database.port", 5432)
                + "/" + yaml.getString("database.name", "orbit");
        return new OrbitDatabase(url, yaml.getString("database.user", "orbit"), yaml.getString("database.password", ""));
    }

    synchronized Connection open() throws SQLException {
        try {
            if (driver == null) driver = (Driver) Class.forName("org.postgresql.Driver", true, OrbitDatabase.class.getClassLoader()).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) { throw new SQLException("Driver do PostgreSQL indisponível: " + e.getMessage(), e); }
        Properties props = new Properties();
        props.setProperty("user", user); props.setProperty("password", password);
        props.setProperty("connectTimeout", "4"); props.setProperty("socketTimeout", "8");
        Connection c = driver.connect(url, props);
        if (c == null) throw new SQLException("URL JDBC recusada pelo driver.");
        return c;
    }
}
