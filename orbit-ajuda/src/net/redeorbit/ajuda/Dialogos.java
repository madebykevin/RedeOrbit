package net.redeorbit.ajuda;

import ai.resourcepack.dialogs.api.DialogContext;
import ai.resourcepack.dialogs.api.DialogEngine;
import ai.resourcepack.dialogs.api.DialogEngineAPI;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ligação com o DialogEngine: registra as listas (assuntos, comandos, busca) e abre os diálogos. Só é carregada se o DialogEngine existir. */
final class Dialogos {
    private final OrbitAjuda plugin;
    private final DialogEngineAPI api;

    Dialogos(OrbitAjuda plugin) {
        this.plugin = plugin;
        this.api = DialogEngine.api();
        if (api == null) throw new IllegalStateException("API do DialogEngine indisponível");
        File pasta = new File(plugin.getDataFolder(), "dialogs");
        pasta.mkdirs();
        plugin.saveResource("dialogs/ajuda.yml", true); // arquivo gerado: mantém o layout alinhado com a versão do plugin
        api.registerList(plugin, "ajuda_categorias", (viewer, ctx) -> categorias(viewer));
        api.registerList(plugin, "ajuda_cabecalho", (viewer, ctx) -> cabecalho(ctx));
        api.registerList(plugin, "ajuda_comandos", (viewer, ctx) -> comandos(viewer, ctx));
        api.registerList(plugin, "ajuda_resumo", (viewer, ctx) -> resumo(viewer, ctx));
        api.registerList(plugin, "ajuda_busca", (viewer, ctx) -> busca(viewer, ctx));
        api.registerFolder(plugin, "ajuda", pasta);
    }

    void desligar() { try { api.unregister(plugin); } catch (RuntimeException ignored) { } }

    boolean abrirMenu(Player p) { return api.open(p, "ajuda:menu", new HashMap<>()); }

    boolean abrirAssunto(Player p, String id) {
        Map<String, String> v = new HashMap<>();
        v.put("cat", id);
        return api.open(p, "ajuda:categoria", v);
    }

    boolean abrirBusca(Player p, String texto) {
        Map<String, String> v = new HashMap<>();
        v.put("search", texto);
        return api.open(p, "ajuda:busca", v);
    }

    private List<Map<String, String>> categorias(Player viewer) {
        List<Map<String, String>> linhas = new ArrayList<>();
        for (Catalogo.Assunto a : plugin.catalogo().assuntos()) {
            int n = a.visiveis(viewer).size();
            if (n == 0) continue;
            Map<String, String> l = new HashMap<>();
            l.put("id", a.id());
            l.put("label", "<" + a.cor() + ">" + esc(a.nome()));
            l.put("tip", esc(a.desc()) + " (" + n + (n == 1 ? " comando)" : " comandos)"));
            linhas.add(l);
        }
        return linhas;
    }

    private List<Map<String, String>> cabecalho(DialogContext ctx) {
        Catalogo.Assunto a = plugin.catalogo().assunto(valor(ctx, "cat"));
        String texto = a == null
                ? "<red>Assunto não encontrado. <gray>Volte e escolha outro."
                : "<" + a.cor() + "><bold>" + esc(a.nome()) + "</bold><newline><gray>" + esc(a.desc());
        return List.of(linha(texto));
    }

    private List<Map<String, String>> comandos(Player viewer, DialogContext ctx) {
        Catalogo.Assunto a = plugin.catalogo().assunto(valor(ctx, "cat"));
        List<Map<String, String>> linhas = new ArrayList<>();
        if (a == null) return linhas;
        for (Catalogo.Comando c : a.visiveis(viewer)) linhas.add(linha(Texto.comando(c, false)));
        return linhas;
    }

    private List<Map<String, String>> resumo(Player viewer, DialogContext ctx) {
        String termo = Texto.termo(valor(ctx, "search"));
        int n = plugin.catalogo().buscar(viewer, termo).size();
        String total = " <gray>(" + n + (n == 1 ? " comando)" : " comandos)");
        return List.of(linha(termo.isEmpty()
                ? "<aqua><bold>Todos os comandos</bold>" + total
                : "<aqua><bold>Resultados para</bold> <white>" + esc(termo) + total));
    }

    private List<Map<String, String>> busca(Player viewer, DialogContext ctx) {
        List<Map<String, String>> linhas = new ArrayList<>();
        for (Catalogo.Comando c : plugin.catalogo().buscar(viewer, Texto.termo(valor(ctx, "search")))) linhas.add(linha(Texto.comando(c, true)));
        if (linhas.isEmpty()) linhas.add(linha("<yellow>Nenhum comando encontrado. <gray>Tente outra palavra, como skin, casa, party ou loja."));
        return linhas;
    }

    private static Map<String, String> linha(String texto) {
        Map<String, String> l = new HashMap<>();
        l.put("text", texto);
        return l;
    }

    private static String valor(DialogContext ctx, String chave) {
        if (ctx == null) return "";
        String v = ctx.get(chave);
        return v == null ? "" : v;
    }

    private static String esc(String s) { return Texto.esc(s); }
}
