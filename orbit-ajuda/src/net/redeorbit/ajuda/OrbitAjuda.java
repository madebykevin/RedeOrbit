package net.redeorbit.ajuda;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Guia de comandos para jogadores. {@code /ajuda} e {@code /help} abrem um diálogo nativo (1.21.6 ou mais novo)
 * com assuntos, páginas e pesquisa; clientes antigos recebem o mesmo conteúdo no chat.
 * Todo comando novo para jogador deve ser acrescentado em resources/ajuda.yml.
 */
public final class OrbitAjuda extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {
    private static final int POR_PAGINA_CHAT = 6;
    private static final Set<String> NOMES_HELP = Set.of("/help", "/?", "/minecraft:help", "/bukkit:help", "/bukkit:?");

    private final MiniMessage mm = MiniMessage.miniMessage();
    private volatile Catalogo catalogo;
    private Dialogos dialogos;

    Catalogo catalogo() { return catalogo; }

    @Override
    public void onEnable() {
        carregarCatalogo();
        iniciarDialogos();
        var cmd = getCommand("ajuda");
        if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("OrbitAjuda ativo: " + catalogo.assuntos().size() + " assuntos" + (dialogos != null ? ", diálogo ligado." : ", só chat (DialogEngine ausente)."));
    }

    @Override
    public void onDisable() {
        if (dialogos != null) dialogos.desligar();
    }

    private void carregarCatalogo() {
        saveResource("ajuda.yml", true); // arquivo gerado: o catálogo mora no código-fonte do plugin
        catalogo = Catalogo.ler(new File(getDataFolder(), "ajuda.yml"));
    }

    private void iniciarDialogos() {
        var de = Bukkit.getPluginManager().getPlugin("DialogEngine");
        if (de == null || !de.isEnabled()) return;
        try { dialogos = new Dialogos(this); }
        catch (Throwable e) { getLogger().warning("DialogEngine indisponível, usando só o chat: " + e.getMessage()); dialogos = null; }
    }

    /** /help e /? são comandos do próprio servidor: assumimos aqui, antes de qualquer outro tratamento. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void aoDigitar(PlayerCommandPreprocessEvent e) {
        String[] partes = e.getMessage().trim().split("\\s+");
        if (partes.length == 0 || !NOMES_HELP.contains(partes[0].toLowerCase(Locale.ROOT))) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        String[] args = Arrays.copyOfRange(partes, 1, partes.length);
        Bukkit.getScheduler().runTask(this, () -> executar(p, args));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        executar(sender, args);
        return true;
    }

    private void executar(CommandSender sender, String[] args) {
        if (args.length > 0 && Set.of("recarregar", "reload").contains(args[0].toLowerCase(Locale.ROOT))) {
            if (!sender.hasPermission("orbitajuda.admin")) { dizer(sender, "<red>Você não tem permissão para recarregar o guia."); return; }
            carregarCatalogo();
            dizer(sender, "<green>Guia recarregado: " + catalogo.assuntos().size() + " assuntos.");
            return;
        }
        Player p = sender instanceof Player pl ? pl : null;
        String primeiro = args.length == 0 ? "" : args[0];
        boolean numero = primeiro.chars().allMatch(Character::isDigit);
        if (args.length == 0 || numero) { menu(sender, p); return; }

        String buscaPalavra = Set.of("buscar", "pesquisar", "search", "procurar").contains(Catalogo.normalizar(primeiro)) ? "" : null;
        if (buscaPalavra != null) {
            String termo = Texto.termo(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            buscar(sender, p, termo);
            return;
        }
        Catalogo.Assunto assunto = catalogo.assunto(primeiro);
        if (assunto != null) { assunto(sender, p, assunto, args.length > 1 ? pagina(args[1]) : 1); return; }
        buscar(sender, p, Texto.termo(String.join(" ", args)));
    }

    private void menu(CommandSender sender, Player p) {
        if (p != null && dialogosOk(p) && dialogos.abrirMenu(p)) return;
        dizer(sender, "<gradient:#c084fc:#7c3aed><bold>✦ AJUDA ORBIT ✦</bold></gradient>");
        dizer(sender, "<gray>Escolha um assunto ou use <white>/ajuda <palavra><gray> para pesquisar.");
        for (Catalogo.Assunto a : catalogo.assuntos()) {
            int n = a.visiveis(p).size();
            if (n == 0) continue;
            dizer(sender, "<click:run_command:'/ajuda " + a.id() + "'><hover:show_text:'<gray>" + Texto.esc(a.desc()) + "'><" + a.cor() + ">● <white>"
                    + Texto.esc(a.nome()) + " <dark_gray>(" + n + ")</hover></click>");
        }
    }

    private void assunto(CommandSender sender, Player p, Catalogo.Assunto a, int pagina) {
        if (p != null && pagina == 1 && dialogosOk(p) && dialogos.abrirAssunto(p, a.id())) return;
        List<Catalogo.Comando> lista = a.visiveis(p);
        dizer(sender, "<" + a.cor() + "><bold>" + Texto.esc(a.nome()) + "</bold> <gray>- " + Texto.esc(a.desc()));
        listarChat(sender, lista, pagina, "/ajuda " + a.id());
    }

    private void buscar(CommandSender sender, Player p, String termo) {
        if (p != null && dialogosOk(p) && dialogos.abrirBusca(p, termo)) return;
        List<Catalogo.Comando> lista = catalogo.buscar(p, termo);
        if (lista.isEmpty()) { dizer(sender, "<yellow>Nenhum comando encontrado para <white>" + Texto.esc(termo) + "<yellow>. Tente outra palavra ou use /ajuda."); return; }
        dizer(sender, "<aqua><bold>Resultados para</bold> <white>" + Texto.esc(termo) + " <gray>(" + lista.size() + ")");
        listarChat(sender, lista, 1, "/ajuda buscar " + termo);
    }

    private void listarChat(CommandSender sender, List<Catalogo.Comando> lista, int pagina, String base) {
        int paginas = Math.max(1, (lista.size() + POR_PAGINA_CHAT - 1) / POR_PAGINA_CHAT);
        int pg = Math.min(Math.max(1, pagina), paginas);
        for (Catalogo.Comando c : lista.subList((pg - 1) * POR_PAGINA_CHAT, Math.min(lista.size(), pg * POR_PAGINA_CHAT))) dizer(sender, Texto.comandoChat(c));
        if (paginas > 1) dizer(sender, "<dark_gray>Página " + pg + " de " + paginas + (pg < paginas ? " - use <white>" + base + " " + (pg + 1) : ""));
    }

    private boolean dialogosOk(Player p) { return dialogos != null && clienteAceitaDialogo(p); }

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

    private static int pagina(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 1; } }

    private void dizer(CommandSender sender, String texto) { sender.sendMessage(mm.deserialize(texto)); }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        String prefixo = Catalogo.normalizar(args[0]);
        List<String> opcoes = new ArrayList<>();
        Player p = sender instanceof Player pl ? pl : null;
        for (Catalogo.Assunto a : catalogo.assuntos()) if (!a.visiveis(p).isEmpty() && a.id().startsWith(prefixo)) opcoes.add(a.id());
        if ("buscar".startsWith(prefixo)) opcoes.add("buscar");
        return opcoes;
    }
}
