package net.redeorbit.notificacoes;

import ai.resourcepack.dialogs.api.DialogContext;
import ai.resourcepack.dialogs.api.DialogEngine;
import ai.resourcepack.dialogs.api.DialogEngineAPI;
import org.bukkit.entity.Player;

import java.io.File;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ligação com o DialogEngine: lista de notificações e detalhe de uma. Só é carregada se o DialogEngine existir. */
final class Dialogos {
    private final OrbitNotificacoes plugin;
    private final DialogEngineAPI api;

    Dialogos(OrbitNotificacoes plugin) {
        this.plugin = plugin;
        this.api = DialogEngine.api();
        if (api == null) throw new IllegalStateException("API do DialogEngine indisponível");
        File pasta = new File(plugin.getDataFolder(), "dialogs");
        pasta.mkdirs();
        plugin.saveResource("dialogs/notificacoes.yml", true); // arquivo gerado: mantém o layout alinhado com a versão do plugin
        api.registerList(plugin, "notif_lista", (viewer, ctx) -> lista(viewer));
        api.registerList(plugin, "notif_resumo", (viewer, ctx) -> resumo(viewer));
        api.registerList(plugin, "notif_detalhe", (viewer, ctx) -> detalhe(viewer, ctx));
        api.registerFolder(plugin, "notificacoes", pasta);
    }

    void desligar() { try { api.unregister(plugin); } catch (RuntimeException ignored) { } }

    boolean abrirLista(Player p) { return api.open(p, "notificacoes:menu", new HashMap<>()); }

    boolean abrirDetalhe(Player p, long id) {
        Map<String, String> v = new HashMap<>();
        v.put("id", String.valueOf(id));
        return api.open(p, "notificacoes:ver", v);
    }

    private List<Map<String, String>> lista(Player p) {
        List<Map<String, String>> linhas = new ArrayList<>();
        for (Notificacao n : plugin.cacheDe(p.getUniqueId())) {
            Map<String, String> l = new HashMap<>();
            l.put("id", String.valueOf(n.id()));
            l.put("label", (n.lida() ? "<gray>○ " : "<light_purple>● <white>") + Texto.esc(n.titulo()));
            l.put("tip", Texto.esc(n.texto()) + " (" + Texto.idade(n.criada().toInstant(), Instant.now()) + ")");
            linhas.add(l);
        }
        return linhas;
    }

    private List<Map<String, String>> resumo(Player p) {
        List<Notificacao> todas = plugin.cacheDe(p.getUniqueId());
        long novas = todas.stream().filter(n -> !n.lida()).count();
        String texto = todas.isEmpty()
                ? "<gray>Você não tem notificações."
                : "<gray>Não lidas: <white>" + novas + "<gray> de <white>" + todas.size() + "<gray>. Elas somem sozinhas em "
                + plugin.getConfig().getInt("dias-ate-sumir", 10) + " dias.";
        Map<String, String> l = new HashMap<>();
        l.put("text", texto);
        return List.of(l);
    }

    private List<Map<String, String>> detalhe(Player p, DialogContext ctx) {
        Notificacao n = null;
        try {
            String v = ctx == null ? null : ctx.get("id");
            if (v != null) n = plugin.achar(p, Long.parseLong(v));
        } catch (NumberFormatException ignored) { }
        Map<String, String> l = new HashMap<>();
        if (n == null) {
            l.put("id", "0");
            l.put("titulo", "<red>Notificação não encontrada");
            l.put("texto", "<gray>Ela pode ter sumido. Volte para a lista.");
            l.put("quando", "");
            l.put("tem1", "");
            l.put("tem2", "");
            l.put("rot1", "");
            l.put("rot2", "");
            return List.of(l);
        }
        l.put("id", String.valueOf(n.id()));
        l.put("titulo", "<light_purple><bold>" + Texto.esc(n.titulo()));
        l.put("texto", "<gray>" + Texto.esc(n.texto()));
        l.put("quando", "<dark_gray>" + Texto.idade(n.criada().toInstant(), Instant.now()));
        boolean a1 = !n.acao1().isBlank() && !plugin.rotulo(n.acao1()).isBlank();
        boolean a2 = !n.acao2().isBlank() && !plugin.rotulo(n.acao2()).isBlank();
        l.put("tem1", a1 ? "1" : "");
        l.put("tem2", a2 ? "1" : "");
        l.put("rot1", a1 ? plugin.rotulo(n.acao1()) : "");
        l.put("rot2", a2 ? plugin.rotulo(n.acao2()) : "");
        return List.of(l);
    }
}
