package net.redeorbit.ajuda;

import java.io.File;
import java.util.List;

public final class CatalogoTest {
    public static void main(String[] args) {
        Catalogo c = Catalogo.ler(new File(args[0]));
        int total = 0;
        for (Catalogo.Assunto a : c.assuntos()) {
            total += a.comandos().size();
            if (a.comandos().isEmpty()) throw new AssertionError("assunto vazio: " + a.id());
        }
        check(c.assuntos().size() == 11, "assuntos=" + c.assuntos().size());
        check(total > 80, "comandos=" + total);
        check(has(c.buscar(null, "skin"), "/skin"), "busca skin");
        check(has(c.buscar(null, "como volto pro lobby"), "/lobby") || has(c.buscar(null, "lobby"), "/lobby"), "busca lobby");
        check(has(c.buscar(null, "Sobrevivência"), "/smp"), "busca com acento");
        check(has(c.buscar(null, "party convidar"), "/party convidar"), "busca multi-termo");
        check(c.buscar(null, "xyzzy").isEmpty(), "busca vazia");
        check(c.assunto("Bridge") != null, "assunto por id");
        String t = Texto.comando(c.assuntos().get(0).comandos().get(3), true);
        check(t.contains("\\<modo>"), "uso escapado: " + t);
        String plano = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(t));
        check(plano.contains("/jogar <modo>"), "render: " + plano);
        String chat = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(Texto.comandoChat(c.assuntos().get(0).comandos().get(3))));
        check(chat.contains("/jogar <modo>"), "chat: " + chat);
        System.out.println(plano.replace('\n', '|'));
        System.out.println("OK assuntos=" + c.assuntos().size() + " comandos=" + total);
    }
    static boolean has(List<Catalogo.Comando> l, String cmd) { return l.stream().anyMatch(x -> x.cmd().equals(cmd)); }
    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
}
