package net.redeorbit.notificacoes;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;

/**
 * Central de notificações da Rede Orbit. Qualquer plugin cria uma notificação para um jogador (online em qualquer servidor ou
 * offline) pelo método {@link #enviar}; ela fica no PostgreSQL compartilhado por {@code dias-ate-sumir} dias. Ao autenticar, o
 * jogador vê boas-vindas (primeira vez ou retorno) e quantas notificações tem. {@code /notificacoes} abre a lista num diálogo
 * nativo (1.21.6 ou mais novo) ou, em cliente antigo, no chat.
 */
public final class OrbitNotificacoes extends JavaPlugin implements Listener, TabExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIXO = "<dark_purple>✦ <light_purple>Notificações <dark_gray>» ";

    private Db db;
    private boolean pronto;
    private Dialogos dialogos;
    private long ultimoId;
    private BukkitTask tarefaVerificar, tarefaLimpar;
    private final Map<UUID, List<Notificacao>> cache = new ConcurrentHashMap<>();
    private final Set<UUID> novos = ConcurrentHashMap.newKeySet();
    /** Jogadores cujo resource pack já teve um resultado final (carregado, recusado ou falhou) nesta conexão. */
    private final Set<UUID> packResolvido = ConcurrentHashMap.newKeySet();

    List<Notificacao> cacheDe(UUID id) { return cache.getOrDefault(id, List.of()); }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        var comando = getCommand("notificacoes");
        if (comando != null) { comando.setExecutor(this); comando.setTabCompleter(this); }

        YamlConfiguration cfg = carregarBanco();
        if (cfg == null) {
            getLogger().warning("Sem configuração do banco. Preencha network/orbit-stats.yml (o mesmo do OrbitStats).");
            return;
        }
        db = new Db(cfg.getString("database.host", "localhost"), cfg.getInt("database.port", 5432), cfg.getString("database.name", "orbit"),
                cfg.getString("database.user", ""), cfg.getString("database.password", ""));
        Bukkit.getScheduler().runTaskAsynchronously(this, this::conectar);

        if (getServer().getPluginManager().getPlugin("DialogEngine") != null) {
            try { dialogos = new Dialogos(this); }
            catch (RuntimeException | LinkageError e) { getLogger().warning("Diálogos indisponíveis, usando o chat: " + e.getMessage()); }
        }
        if (getServer().getPluginManager().getPlugin("AuthMe") != null) {
            try { getServer().getPluginManager().registerEvents(new LoginListener(this), this); }
            catch (RuntimeException | LinkageError e) { getLogger().warning("Não foi possível ouvir o login do AuthMe: " + e.getMessage()); }
        }
    }

    @Override
    public void onDisable() {
        if (tarefaVerificar != null) tarefaVerificar.cancel();
        if (tarefaLimpar != null) tarefaLimpar.cancel();
        if (dialogos != null) dialogos.desligar();
    }

    /** Lê network/orbit-stats.yml (uma só para todos os servidores). */
    private YamlConfiguration carregarBanco() {
        File compartilhado = new File(getServer().getWorldContainer(), "../../orbit-stats.yml");
        File local = new File(getDataFolder(), "banco.yml");
        File usar = compartilhado.isFile() ? compartilhado : local.isFile() ? local : null;
        if (usar == null) return null;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(usar);
        return yaml.getString("database.user", "").isBlank() ? null : yaml;
    }

    private void conectar() {
        try {
            db.iniciar();
            ultimoId = db.maiorId();
            pronto = true;
            int dias = getConfig().getInt("dias-ate-sumir", 10);
            int removidas = db.limpar(dias);
            if (removidas > 0) getLogger().info("Notificações antigas removidas: " + removidas);
            long segundos = Math.max(3, getConfig().getInt("segundos-entre-verificacoes", 8));
            Bukkit.getScheduler().runTask(this, () -> {
                tarefaVerificar = Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::verificarNovas, segundos * 20, segundos * 20);
                tarefaLimpar = Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::limparAntigas, 20L * 3600, 20L * 3600);
            });
            getLogger().info("OrbitNotificacoes conectado ao PostgreSQL.");
        } catch (SQLException e) {
            getLogger().warning("Não foi possível iniciar as notificações: " + e.getMessage());
        }
    }

    private void limparAntigas() {
        try { db.limpar(getConfig().getInt("dias-ate-sumir", 10)); } catch (SQLException e) { getLogger().warning("Limpeza falhou: " + e.getMessage()); }
    }

    /** Avisa os jogadores deste servidor sobre notificações criadas em qualquer servidor. */
    private void verificarNovas() {
        List<UUID> aqui = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) aqui.add(p.getUniqueId());
        if (aqui.isEmpty()) return;
        try {
            List<long[]> novas = db.novas(ultimoId, aqui);
            if (novas.isEmpty()) return;
            Set<UUID> avisados = new java.util.HashSet<>();
            for (long[] n : novas) {
                ultimoId = Math.max(ultimoId, n[0]);
                avisados.add(new UUID(n[1], n[2]));
            }
            Bukkit.getScheduler().runTask(this, () -> {
                for (UUID id : avisados) {
                    Player p = Bukkit.getPlayer(id);
                    if (p == null) continue;
                    p.sendActionBar(MM.deserialize("<light_purple>Você tem uma nova notificação. <white>/notificacoes"));
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.4f);
                }
            });
        } catch (SQLException e) { getLogger().warning("Verificação de notificações falhou: " + e.getMessage()); }
    }

    // ---------- API para outros plugins ----------

    /**
     * Cria uma notificação. {@code acao1}/{@code acao2} são ids de {@code acoes} no config.yml (vazio para nenhuma) e {@code alvo} o nick usado
     * no comando. Funciona com o jogador offline ou em outro servidor. Falha sem lançar exceção (a causa vai ao log).
     */
    public CompletableFuture<Boolean> enviar(UUID jogador, String tipo, String titulo, String texto, String origem, String acao1, String acao2, String alvo) {
        CompletableFuture<Boolean> f = new CompletableFuture<>();
        if (!pronto) { f.complete(false); return f; }
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                db.criar(jogador, tipo, titulo, texto, origem, acao1 == null ? "" : acao1, acao2 == null ? "" : acao2, alvo == null ? "" : alvo);
                f.complete(true);
            } catch (SQLException e) {
                getLogger().warning("Não foi possível criar a notificação: " + e.getMessage());
                f.complete(false);
            }
        });
        return f;
    }

    // ---------- boas-vindas ----------

    @EventHandler
    public void aoEntrar(PlayerJoinEvent e) {
        if (!e.getPlayer().hasPlayedBefore()) novos.add(e.getPlayer().getUniqueId());
        if (getServer().getPluginManager().getPlugin("AuthMe") == null) boasVindas(e.getPlayer());
    }

    @EventHandler
    public void aoSair(PlayerQuitEvent e) {
        cache.remove(e.getPlayer().getUniqueId());
        novos.remove(e.getPlayer().getUniqueId());
        packResolvido.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void aoStatusDoPack(PlayerResourcePackStatusEvent e) {
        switch (e.getStatus()) {
            case ACCEPTED, DOWNLOADED -> { } // ainda carregando
            default -> packResolvido.add(e.getPlayer().getUniqueId());
        }
    }

    /** Chamado quando o jogador termina de autenticar (ou entra, sem AuthMe). */
    void boasVindas(Player p) {
        if (!getConfig().getBoolean("boas-vindas.ativo", true) || !pronto) return;
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                boolean registrou = db.registrarBoasVindas(id);
                boolean primeira = novos.remove(id) && registrou;
                int n = db.naoLidas(id);
                Bukkit.getScheduler().runTask(this, () -> esperarPack(p, n, primeira, 0));
            } catch (SQLException e) { getLogger().warning("Boas-vindas falharam: " + e.getMessage()); }
        });
    }

    /**
     * O título some se aparecer durante o carregamento das texturas. Espera o resultado do resource pack (carregado, recusado ou falhou)
     * e mostra em seguida; sem resultado, mostra depois de {@code boas-vindas.espera-maxima-segundos}.
     */
    private void esperarPack(Player p, int n, boolean primeira, int tentativas) {
        if (!p.isOnline()) return;
        long maximo = Math.max(1, getConfig().getInt("boas-vindas.espera-maxima-segundos", 12)) * 2L; // verifica a cada 10 ticks
        if (!packResolvido.contains(p.getUniqueId()) && tentativas < maximo) {
            Bukkit.getScheduler().runTaskLater(this, () -> esperarPack(p, n, primeira, tentativas + 1), 10L);
            return;
        }
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            if (primeira) mostrarPrimeiraVez(p, n); else mostrarRetorno(p, n);
        }, 30L); // pequena folga depois de a tela de carregamento fechar
    }

    private void mostrarPrimeiraVez(Player p, int n) {
        ConfigurationSection s = getConfig().getConfigurationSection("boas-vindas.primeira-vez");
        if (s == null) return;
        titulo(p, s.getString("titulo", ""), s.getString("subtitulo", ""));
        for (String linha : s.getStringList("chat")) p.sendMessage(MM.deserialize(linha));
        if (contaPirata(p)) for (String linha : s.getStringList("aviso-pirata")) p.sendMessage(MM.deserialize(linha.replace("{nick}", Texto.esc(p.getName()))));
        if (n > 0) avisoContagem(p, n);
    }

    private void mostrarRetorno(Player p, int n) {
        ConfigurationSection s = getConfig().getConfigurationSection("boas-vindas.retorno");
        if (s == null) return;
        String sub = n > 0 ? s.getString("subtitulo-com-notificacoes", "").replace("{n}", String.valueOf(n)).replace("{notificacoes}", Texto.plural(n, "notificação", "notificações"))
                : s.getString("subtitulo-sem-notificacoes", "");
        titulo(p, s.getString("titulo", ""), sub);
        if (n > 0) avisoContagem(p, n);
    }

    private void avisoContagem(Player p, int n) {
        p.sendMessage(MM.deserialize(PREFIXO + "<gray>Você tem <white>" + n + "<gray> " + Texto.plural(n, "notificação não lida", "notificações não lidas") + ". "
                + "<click:run_command:'/notificacoes'><hover:show_text:'<gray>Abrir suas notificações'><green>[Abrir]</green></hover></click>"));
    }

    private void titulo(Player p, String titulo, String subtitulo) {
        p.showTitle(Title.title(MM.deserialize(titulo), MM.deserialize(subtitulo),
                Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(5000), Duration.ofMillis(1000))));
    }

    /** Verdadeiro só quando o placeholder do FastLogin diz explicitamente que a conta não é original. Se não resolve, não assume. */
    private boolean contaPirata(Player p) {
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) return false;
        String placeholder = getConfig().getString("boas-vindas.premium-placeholder", "");
        if (placeholder.isBlank()) return false;
        String valor = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(p, placeholder);
        return valor != null && valor.equalsIgnoreCase(getConfig().getString("boas-vindas.pirata-valor", "cracked"));
    }

    // ---------- comando ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && Set.of("enviar", "send").contains(args[0].toLowerCase(Locale.ROOT))) { enviarComando(sender, args); return true; }
        if (args.length > 0 && Set.of("recarregar", "reload").contains(args[0].toLowerCase(Locale.ROOT))) {
            if (!sender.hasPermission("orbitnotificacoes.admin")) { dizer(sender, "<red>Você não tem permissão para recarregar."); return true; }
            reloadConfig();
            dizer(sender, "<green>Configuração recarregada.");
            return true;
        }
        if (!(sender instanceof Player p)) { dizer(sender, "<red>Só jogadores usam as notificações."); return true; }
        if (!pronto) { dizer(sender, "<red>As notificações estão indisponíveis agora. Tente de novo em instantes."); return true; }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "lidas", "read" -> executar(p, () -> db.marcarTodasLidas(p.getUniqueId()), true);
            case "limpar", "clear" -> executar(p, () -> db.apagarTodas(p.getUniqueId()), true);
            case "apagar", "delete" -> {
                Long id = numero(args, 1);
                if (id == null) { dizer(p, "<red>Uso: /notificacoes apagar <número>"); return true; }
                executar(p, () -> db.apagar(p.getUniqueId(), id), true);
            }
            case "ver", "view" -> { Long id = numero(args, 1); if (id != null) ver(p, id); }
            case "agir", "act" -> {
                Long id = numero(args, 1);
                Long qual = numero(args, 2);
                if (id == null || qual == null || (qual != 1 && qual != 2)) return true;
                agir(p, id, qual.intValue());
            }
            default -> abrir(p);
        }
        return true;
    }

    private interface Acao { void roda() throws SQLException; }

    /** Roda a mudança no banco fora da thread principal e reabre a lista. */
    private void executar(Player p, Acao acao, boolean reabrir) {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try { acao.roda(); }
            catch (SQLException e) { falhou(p, e); return; }
            if (reabrir) carregarEAbrir(p);
        });
    }

    void abrir(Player p) { Bukkit.getScheduler().runTaskAsynchronously(this, () -> carregarEAbrir(p)); }

    private void carregarEAbrir(Player p) {
        try {
            List<Notificacao> lista = db.listar(p.getUniqueId(), Math.max(1, getConfig().getInt("maximo-por-jogador", 60)));
            cache.put(p.getUniqueId(), lista);
            Bukkit.getScheduler().runTask(this, () -> {
                if (!p.isOnline()) return;
                if (dialogos != null && clienteAceitaDialogo(p) && dialogos.abrirLista(p)) return;
                listarNoChat(p, lista);
            });
        } catch (SQLException e) { falhou(p, e); }
    }

    private void ver(Player p, long id) {
        Notificacao n = achar(p, id);
        if (n == null) { abrir(p); return; }
        if (!n.lida()) {
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                try { db.marcarLida(p.getUniqueId(), id); } catch (SQLException e) { falhou(p, e); }
            });
            cache.put(p.getUniqueId(), marcarLocal(cacheDe(p.getUniqueId()), id));
        }
        if (dialogos != null && clienteAceitaDialogo(p) && dialogos.abrirDetalhe(p, id)) return;
        detalheNoChat(p, achar(p, id));
    }

    private static List<Notificacao> marcarLocal(List<Notificacao> lista, long id) {
        List<Notificacao> nova = new ArrayList<>(lista.size());
        for (Notificacao n : lista) nova.add(n.id() == id ? new Notificacao(n.id(), n.tipo(), n.titulo(), n.texto(), n.origem(), n.criada(), true, n.acao1(), n.acao2(), n.alvo()) : n);
        return nova;
    }

    Notificacao achar(Player p, long id) {
        for (Notificacao n : cacheDe(p.getUniqueId())) if (n.id() == id) return n;
        return null;
    }

    /** Botão de uma notificação. O comando vem do config.yml (nunca do banco) e só o nick do alvo é validado e substituído. */
    private void agir(Player p, long id, int qual) {
        Notificacao n = achar(p, id);
        if (n == null) { dizer(p, "<red>Essa notificação não existe mais."); return; }
        String acaoId = qual == 1 ? n.acao1() : n.acao2();
        String comando = getConfig().getString("acoes." + acaoId + ".comando", "");
        if (acaoId.isBlank() || comando.isBlank()) { dizer(p, "<red>Essa ação não está disponível."); return; }
        if (comando.contains("{alvo}") && !Texto.nickValido(n.alvo())) { dizer(p, "<red>Essa ação não está disponível."); return; }
        Bukkit.dispatchCommand(p, comando.replace("{alvo}", n.alvo()));
        executar(p, () -> db.apagar(p.getUniqueId(), id), false);
        Bukkit.getScheduler().runTaskLater(this, () -> abrir(p), 15L);
    }

    String rotulo(String acaoId) { return getConfig().getString("acoes." + acaoId + ".rotulo", ""); }

    private void enviarComando(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orbitnotificacoes.admin")) { dizer(sender, "<red>Você não tem permissão para enviar notificações."); return; }
        if (args.length < 3) { dizer(sender, "<red>Uso: /notificacoes enviar <jogador> <texto>"); return; }
        @SuppressWarnings("deprecation") var alvo = Bukkit.getOfflinePlayer(args[1]);
        if (!alvo.hasPlayedBefore() && !alvo.isOnline()) { dizer(sender, "<red>Jogador não encontrado: " + Texto.esc(args[1])); return; }
        String texto = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        enviar(alvo.getUniqueId(), "aviso", "Aviso da Orbit", texto, "staff", "", "", "")
                .thenAccept(ok -> dizer(sender, ok ? "<green>Notificação enviada." : "<red>Não foi possível enviar."));
    }

    // ---------- chat (cliente sem diálogo) ----------

    private void listarNoChat(Player p, List<Notificacao> lista) {
        if (lista.isEmpty()) { dizer(p, "<gray>Você não tem notificações."); return; }
        dizer(p, "<gradient:#c084fc:#7c3aed><bold>✦ NOTIFICAÇÕES ✦</bold></gradient>");
        int max = Math.min(lista.size(), 8);
        for (int i = 0; i < max; i++) {
            Notificacao n = lista.get(i);
            p.sendMessage(MM.deserialize("<click:run_command:'/notificacoes ver " + n.id() + "'><hover:show_text:'<gray>Clique para abrir'>"
                    + (n.lida() ? "<dark_gray>○ <gray>" : "<light_purple>● <white>") + Texto.esc(n.titulo()) + " <dark_gray>"
                    + Texto.idade(n.criada().toInstant(), java.time.Instant.now()) + "</hover></click>"));
        }
        if (lista.size() > max) dizer(p, "<dark_gray>... e mais " + (lista.size() - max) + ". Elas somem em " + getConfig().getInt("dias-ate-sumir", 10) + " dias.");
        p.sendMessage(MM.deserialize("<click:run_command:'/notificacoes lidas'><green>[Marcar todas como lidas]</green></click> <click:run_command:'/notificacoes limpar'><red>[Apagar todas]</red></click>"));
    }

    private void detalheNoChat(Player p, Notificacao n) {
        if (n == null) return;
        dizer(p, "<light_purple><bold>" + Texto.esc(n.titulo()));
        dizer(p, "<gray>" + Texto.esc(n.texto()));
        StringBuilder botoes = new StringBuilder();
        for (int i = 1; i <= 2; i++) {
            String acao = i == 1 ? n.acao1() : n.acao2();
            if (acao.isBlank() || rotulo(acao).isBlank()) continue;
            botoes.append("<click:run_command:'/notificacoes agir ").append(n.id()).append(' ').append(i).append("'>[").append(rotulo(acao)).append("]</click> ");
        }
        botoes.append("<click:run_command:'/notificacoes apagar ").append(n.id()).append("'><gray>[Apagar]</gray></click>");
        p.sendMessage(MM.deserialize(botoes.toString()));
    }

    // ---------- util ----------

    private void falhou(Player p, SQLException e) {
        getLogger().warning("Falha no banco de notificações: " + e.getMessage());
        Bukkit.getScheduler().runTask(this, () -> dizer(p, "<red>Não foi possível acessar suas notificações agora. Tente de novo em instantes."));
    }

    private static Long numero(String[] args, int i) {
        if (args.length <= i) return null;
        try { return Long.parseLong(args[i]); } catch (NumberFormatException e) { return null; }
    }

    void dizer(CommandSender s, String texto) { s.sendMessage(MM.deserialize(PREFIXO + texto)); }

    /** Diálogos nativos existem a partir do 1.21.6 (protocolo 771). Sem ViaVersion, presume que o cliente aceita. */
    private boolean clienteAceitaDialogo(Player p) {
        var via = Bukkit.getPluginManager().getPlugin("ViaVersion");
        if (via == null || !via.isEnabled()) return true;
        try {
            Object api = Class.forName("com.viaversion.viaversion.api.Via").getMethod("getAPI").invoke(null);
            Object versao = api.getClass().getMethod("getPlayerVersion", UUID.class).invoke(api, p.getUniqueId());
            return !(versao instanceof Integer n) || n >= 771;
        } catch (ReflectiveOperationException | RuntimeException ex) { return true; }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        List<String> opcoes = new ArrayList<>(List.of("lidas", "limpar"));
        if (sender.hasPermission("orbitnotificacoes.admin")) opcoes.addAll(List.of("enviar", "recarregar"));
        String prefixo = args[0].toLowerCase(Locale.ROOT);
        opcoes.removeIf(o -> !o.startsWith(prefixo));
        return opcoes;
    }
}
