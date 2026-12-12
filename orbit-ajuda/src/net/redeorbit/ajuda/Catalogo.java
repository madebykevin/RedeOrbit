package net.redeorbit.ajuda;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Catálogo de comandos para jogadores, lido de ajuda.yml (fonte: orbit-ajuda/resources/ajuda.yml). */
final class Catalogo {
    record Comando(Assunto assunto, String cmd, String uso, List<String> alias, String desc, String perm, String indice) {
        boolean visivelPara(Player p) { return perm.isEmpty() || p == null || p.hasPermission(perm); }
    }

    record Assunto(String id, String nome, String desc, String cor, List<Comando> comandos) {
        List<Comando> visiveis(Player p) { return comandos.stream().filter(c -> c.visivelPara(p)).toList(); }
    }

    private final List<Assunto> assuntos;

    private Catalogo(List<Assunto> assuntos) { this.assuntos = assuntos; }

    List<Assunto> assuntos() { return assuntos; }

    Assunto assunto(String id) {
        String chave = normalizar(id);
        for (Assunto a : assuntos) if (a.id().equals(chave)) return a;
        return null;
    }

    /** Todos os termos precisam aparecer no comando, nos aliases, na descrição, nas palavras extras ou no nome do assunto. */
    List<Comando> buscar(Player p, String texto) {
        String[] termos = normalizar(texto).split("\\s+");
        List<Comando> achados = new ArrayList<>();
        for (Assunto a : assuntos) {
            for (Comando c : a.comandos()) {
                if (!c.visivelPara(p)) continue;
                boolean todos = true;
                for (String t : termos) {
                    if (t.isEmpty()) continue;
                    if (!c.indice().contains(t)) { todos = false; break; }
                }
                if (todos) achados.add(c);
            }
        }
        return achados;
    }

    static Catalogo ler(File arquivo) {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(arquivo);
        List<Assunto> lista = new ArrayList<>();
        for (Map<?, ?> bruto : yml.getMapList("categorias")) {
            String id = limpar(String.valueOf(bruto.get("id")));
            String nome = limpar(String.valueOf(bruto.get("nome")));
            String desc = bruto.get("desc") == null ? "" : limpar(String.valueOf(bruto.get("desc")));
            String cor = bruto.get("cor") == null ? "#b273ff" : String.valueOf(bruto.get("cor"));
            List<Comando> comandos = new ArrayList<>();
            Assunto assunto = new Assunto(id, nome, desc, cor, comandos);
            Object cmds = bruto.get("comandos");
            if (cmds instanceof List<?> itens) {
                for (Object item : itens) {
                    if (!(item instanceof Map<?, ?> m) || m.get("cmd") == null) continue;
                    String cmd = limpar(String.valueOf(m.get("cmd")));
                    String uso = m.get("uso") == null ? "" : limpar(String.valueOf(m.get("uso")));
                    List<String> alias = new ArrayList<>();
                    if (m.get("alias") instanceof List<?> as) for (Object a : as) alias.add(limpar(String.valueOf(a)));
                    String d = m.get("desc") == null ? "" : limpar(String.valueOf(m.get("desc")));
                    String perm = m.get("perm") == null ? "" : String.valueOf(m.get("perm")).trim();
                    String extra = m.get("busca") == null ? "" : String.valueOf(m.get("busca"));
                    String indice = normalizar(cmd + " " + String.join(" ", alias) + " " + uso + " " + d + " " + extra + " " + nome + " " + id);
                    comandos.add(new Comando(assunto, cmd, uso, List.copyOf(alias), d, perm, indice));
                }
            }
            lista.add(assunto);
        }
        return new Catalogo(List.copyOf(lista));
    }

    /** Remove chaves (o DialogEngine as trata como marcadores) e espaços nas pontas. */
    private static String limpar(String s) { return s.replace("{", "").replace("}", "").trim(); }

    static String normalizar(String s) {
        if (s == null) return "";
        String sem = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return sem.toLowerCase(Locale.ROOT).trim();
    }
}
