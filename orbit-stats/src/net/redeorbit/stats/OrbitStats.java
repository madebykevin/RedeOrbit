package net.redeorbit.stats;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Estatísticas globais da rede, no PostgreSQL compartilhado: abates, tempo jogado e vitórias de minigames.
 * Todo backend soma no mesmo banco; o lobby mostra o pódio dos três primeiros em NPCs (FancyNpcs).
 * Configuração única em {@code network/orbit-stats.yml} (veja orbit-stats.exemplo.yml).
 */
public final class OrbitStats extends JavaPlugin implements Listener, TabExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    static final List<String> KINDS = List.of("kills", "playtime", "wins");

    private Database database;
    private boolean ready;
    private final Map<UUID, Database.Delta> pending = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastTick = new ConcurrentHashMap<>();
    private final Map<String, List<Database.Row>> top = new ConcurrentHashMap<>();
    private Podium podium;
    private NetStatus net;
    private Profiles profiles;
    private String mode = "lobby";
    private YamlConfiguration settings;
    private String lastError = "";

    @Override
    public void onEnable() {
        settings = loadSettings();
        getDataFolder().mkdirs();
        getServer().getPluginManager().registerEvents(this, this);
        var command = getCommand("orbitstats");
        if (command != null) { command.setExecutor(this); command.setTabCompleter(this); }
        long now = System.currentTimeMillis();
        for (Player online : Bukkit.getOnlinePlayers()) lastTick.put(online.getUniqueId(), now);

        if (settings == null) {
            getLogger().warning("Sem configuração do banco. Copie network/orbit-stats.exemplo.yml para network/orbit-stats.yml e preencha usuário e senha.");
            return;
        }
        mode = settings.getString("mode", new File(System.getProperty("user.dir")).getName()).toLowerCase(Locale.ROOT);
        database = new Database(settings.getString("database.host", "localhost"), settings.getInt("database.port", 5432),
                settings.getString("database.name", "orbit"), settings.getString("database.user", ""), settings.getString("database.password", ""));
        Bukkit.getScheduler().runTaskAsynchronously(this, this::connect);
        long flush = Math.max(10, settings.getLong("flush-seconds", 30)) * 20L;
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::flush, flush, flush);
        long refresh = Math.max(10, settings.getLong("refresh-seconds", 30)) * 20L;
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::refreshTop, 100L, refresh);

        profiles = new Profiles(this, settings.getInt("friends.max", 100));
        for (String name : List.of("perfil", "amigos", "amigo")) {
            var cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(profiles); cmd.setTabCompleter(profiles); }
        }
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new StatsExpansion(this).register();
            new ProfileExpansion(this, profiles).register();
        }
        if (Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
            podium = new Podium(this, settings.getString("podium.fallback-skin", "MHF_Question"));
        }
        startNetStatus();
    }

    /** Estado dos servidores para o draw de modos. Só roda no servidor indicado em network.enabled-on (padrão: lobby). */
    private void startNetStatus() {
        String here = new File(System.getProperty("user.dir")).getName();
        if (!here.equalsIgnoreCase(settings.getString("network.enabled-on", "lobby"))) return;
        Map<String, Integer> ports = new java.util.LinkedHashMap<>(Map.of());
        var section = settings.getConfigurationSection("network.servers");
        if (section != null) for (String key : section.getKeys(false)) ports.put(key.toLowerCase(Locale.ROOT), section.getInt(key));
        else { ports.put("smp", 25567); ports.put("creative", 25568); ports.put("randomkits", 25569); ports.put("bridge", 25570); }
        Map<String, List<String>> groups = new java.util.LinkedHashMap<>();
        var cats = settings.getConfigurationSection("network.categories");
        if (cats != null) for (String key : cats.getKeys(false)) groups.put(key.toLowerCase(Locale.ROOT), cats.getStringList(key));
        else { groups.put("aventura", List.of("smp")); groups.put("minigames", List.of("randomkits", "bridge")); groups.put("sandbox", List.of("creative")); }
        net = new NetStatus(ports, groups);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, net::poll, 20L, 100L);
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) new NetExpansion(this, net).register();
        getLogger().info("Estado dos servidores ligado: " + ports.keySet());
    }

    @Override
    public void onDisable() {
        if (podium != null) podium.clear();
        collectPlaytime();
        if (ready) {
            flush();
            try { for (Player online : Bukkit.getOnlinePlayers()) database.markOffline(online.getUniqueId(), mode); }
            catch (SQLException e) { getLogger().warning("Não consegui marcar os jogadores como offline: " + e.getMessage()); }
        }
    }

    Database database() { return ready ? database : null; }

    String mode() { return mode; }

    /** Lê network/orbit-stats.yml (uma só para todos os servidores) ou, se não existir, plugins/OrbitStats/config.yml. */
    private YamlConfiguration loadSettings() {
        File shared = new File(getServer().getWorldContainer(), "../../orbit-stats.yml");
        File local = new File(getDataFolder(), "config.yml");
        File use = shared.isFile() ? shared : local.isFile() ? local : null;
        if (use == null) return null;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(use);
        if (yaml.getString("database.user", "").isBlank()) return null;
        return yaml;
    }

    private void connect() {
        try {
            database.init();
            ready = true;
            lastError = "";
            database.markServerOffline(mode);
            getLogger().info("Banco de estatísticas conectado (" + database.count() + " jogador(es)).");
            if (!new File(getDataFolder(), "importado.flag").exists()) importOld();
            if (!new File(getDataFolder(), "importado-perfil.flag").exists()) importProfile();
            refreshTop();
        } catch (SQLException e) {
            lastError = e.getMessage();
            getLogger().warning("Não consegui conectar ao PostgreSQL de estatísticas: " + e.getMessage());
        }
    }

    // ---------- coleta ----------
    private Database.Delta delta(UUID id, String name) {
        Database.Delta d = pending.computeIfAbsent(id, k -> new Database.Delta(name));
        if (name != null) d.name = name;
        return d;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        lastTick.put(p.getUniqueId(), System.currentTimeMillis());
        delta(p.getUniqueId(), p.getName());
        Bukkit.getScheduler().runTaskLaterAsynchronously(this, this::heartbeat, 40L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        collect(p.getUniqueId(), p.getName());
        lastTick.remove(p.getUniqueId());
        if (profiles != null) profiles.forget(p.getUniqueId());
        if (ready) Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try { flush(); database.markOffline(p.getUniqueId(), mode); } catch (SQLException e) { getLogger().warning("Falha ao marcar offline: " + e.getMessage()); }
        });
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity(), killer = victim.getKiller();
        delta(victim.getUniqueId(), victim.getName()).deaths++;
        if (killer == null || killer.equals(victim)) return;
        delta(killer.getUniqueId(), killer.getName()).kills++;
    }

    /** Soma o tempo jogado desde a última coleta. */
    private void collect(UUID id, String name) {
        Long last = lastTick.get(id);
        long now = System.currentTimeMillis();
        if (last != null) delta(id, name).playSeconds += Math.max(0, (now - last) / 1000);
        lastTick.put(id, now);
    }

    private void collectPlaytime() {
        for (Player p : Bukkit.getOnlinePlayers()) collect(p.getUniqueId(), p.getName());
    }

    /** API para outros plugins (Bridge): soma uma vitória de minigame. */
    public void recordMinigameWin(UUID id, String name) { delta(id, name).wins++; }

    /** API para outros plugins (Bridge): soma uma derrota de minigame. */
    public void recordMinigameLoss(UUID id, String name) { delta(id, name).losses++; }

    /** Batimento: marca quem está online neste servidor, atualiza o cargo e avisa de pedidos de amizade. */
    private void heartbeat() {
        if (!ready) return;
        Map<UUID, String[]> players = new HashMap<>();
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        for (Player p : online) players.put(p.getUniqueId(), new String[] { p.getName(), rankOf(p) });
        try { database.touch(players, mode); }
        catch (SQLException e) { lastError = e.getMessage(); getLogger().warning("Falha ao atualizar quem está online: " + e.getMessage()); return; }
        if (profiles != null) profiles.notifyRequests(online);
    }

    /** Cargo principal do LuckPerms (PlaceholderAPI), com a primeira letra maiúscula. */
    private String rankOf(Player p) {
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return null;
        try {
            String group = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(p, "%luckperms_primary_group_name%");
            if (group == null || group.isBlank() || group.startsWith("%")) return null;
            return Character.toUpperCase(group.charAt(0)) + group.substring(1);
        } catch (RuntimeException | LinkageError e) { return null; }
    }

    /** API para o importador. */
    void addImported(UUID id, String name, long kills, long playSeconds) {
        Database.Delta d = delta(id, name);
        d.kills += kills; d.playSeconds += playSeconds;
    }

    private synchronized void flush() {
        if (!ready) return;
        collectPlaytime();
        heartbeat();
        Map<UUID, Database.Delta> batch = new HashMap<>();
        for (UUID id : new ArrayList<>(pending.keySet())) {
            Database.Delta d = pending.remove(id);
            if (d != null && !d.empty()) batch.put(id, d);
        }
        if (batch.isEmpty()) return;
        try { database.addDeltas(batch, mode); }
        catch (SQLException e) {
            lastError = e.getMessage();
            getLogger().warning("Falha ao salvar estatísticas (vou tentar de novo): " + e.getMessage());
            for (Map.Entry<UUID, Database.Delta> en : batch.entrySet()) delta(en.getKey(), en.getValue().name).add(en.getValue());
        }
    }

    // ---------- ranking ----------
    void refreshTop() {
        if (!ready) return;
        flush();
        try {
            for (String kind : KINDS) top.put(kind, database.top(kind, 10));
        } catch (SQLException e) {
            lastError = e.getMessage();
            getLogger().warning("Falha ao ler o ranking: " + e.getMessage());
            return;
        }
        if (podium != null) {
            for (String kind : KINDS) podium.resolve(topOf(kind));
            Bukkit.getScheduler().runTask(this, () -> podium.update());
        }
    }

    List<Database.Row> topOf(String kind) { return top.getOrDefault(kind, List.of()); }

    Database.Row row(String kind, int position) {
        List<Database.Row> rows = topOf(kind);
        return position >= 1 && position <= rows.size() ? rows.get(position - 1) : null;
    }

    // ---------- importação dos dados antigos ----------
    private void importOld() {
        try {
            int n = Importer.run(this);
            new File(getDataFolder(), "importado.flag").createNewFile();
            getLogger().info("Dados antigos importados: " + n + " jogador(es).");
        } catch (IOException | RuntimeException e) {
            getLogger().warning("Importação dos dados antigos falhou: " + e.getMessage());
        }
    }

    private void importProfile() {
        try {
            int n = Importer.runProfile(this, database, mode);
            new File(getDataFolder(), "importado-perfil.flag").createNewFile();
            getLogger().info("Dados de perfil importados (mortes, primeiro acesso e modalidade): " + n + " jogador(es).");
        } catch (IOException | RuntimeException e) {
            getLogger().warning("Importação dos dados de perfil falhou: " + e.getMessage());
        }
    }

    // ---------- comando ----------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> {
                say(sender, ready ? "<green>Banco conectado." : "<red>Banco desconectado." + (lastError.isBlank() ? "" : " <gray>" + lastError));
                say(sender, "<gray>Pendentes para salvar: <white>" + pending.size() + "<gray> | Pódio: <white>" + (podium != null ? "ligado" : "desligado"));
            }
            case "top", "ranking" -> {
                String kind = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "kills";
                if (!KINDS.contains(kind)) { say(sender, "<red>Use: /orbitstats top <kills|playtime|wins>"); return true; }
                List<Database.Row> rows = topOf(kind);
                if (rows.isEmpty()) say(sender, "<gray>Ninguém no ranking ainda.");
                for (int i = 0; i < rows.size(); i++) say(sender, Fmt.label(kind, i + 1, rows.get(i)));
            }
            case "importar", "import" -> {
                if (!ready) { say(sender, "<red>Banco desconectado."); return true; }
                Bukkit.getScheduler().runTaskAsynchronously(this, () -> { importOld(); flush(); refreshTop(); say(sender, "<green>Importação concluída."); });
                say(sender, "<gray>Importando dados antigos deste servidor...");
            }
            case "atualizar", "refresh" -> {
                Bukkit.getScheduler().runTaskAsynchronously(this, this::refreshTop);
                say(sender, "<gray>Ranking e pódio sendo atualizados.");
            }
            default -> say(sender, "<gray>Use <white>/orbitstats status</white>, <white>top</white>, <white>importar</white> ou <white>atualizar</white>.");
        }
        return true;
    }

    static void say(CommandSender sender, String text) {
        sender.sendMessage(MM.deserialize("<dark_purple>✦ <light_purple>Estatísticas <dark_gray>» " + text));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("status", "top", "importar", "atualizar");
        if (args.length == 2 && args[0].equalsIgnoreCase("top")) return KINDS;
        return List.of();
    }
}
