package net.redeorbit.stats;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Perfil global e amigos. Os dados vêm do PostgreSQL compartilhado, então o perfil de qualquer jogador abre em qualquer servidor.
 * Telas: draw {@code orbit:perfil} e {@code orbit:amigos} (DialogEngine), CustomMenus {@code perfil} e {@code amigos} para
 * clientes sem diálogos e, na falta de ambos, um resumo no chat.
 */
final class Profiles implements TabExecutor {
    static final int FRIENDS_PER_PAGE = 5, REQUESTS_SHOWN = 3, ONLINE_PER_PAGE = 4;
    static final List<String> MODES = List.of("smp", "creative", "randomkits", "bridge");

    /** O que o jogador está vendo agora; alimenta os placeholders do draw. */
    static final class View {
        String screen = "perfil";
        Database.Profile profile;
        boolean friend, outgoing, incoming;
        List<Database.Person> friends = List.of(), requests = List.of(), online = List.of();
        int friendPage, onlinePage, reqPage;
        /** Aba da tela de amigos: amigos, pedidos ou adicionar. */
        String tab = "amigos";
        /** Tela de amigos de onde o perfil foi aberto (aba e páginas incluídas); nulo quando veio de /perfil. */
        View back;
    }

    private final OrbitStats plugin;
    private final int maxFriends;
    private final Map<UUID, View> views = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> notified = new ConcurrentHashMap<>();
    private DialogBridge dialogs;

    Profiles(OrbitStats plugin, int maxFriends) {
        this.plugin = plugin;
        this.maxFriends = maxFriends;
        if (Bukkit.getPluginManager().getPlugin("DialogEngine") != null) {
            try { dialogs = new DialogBridge(); }
            catch (RuntimeException | LinkageError e) { plugin.getLogger().warning("DialogEngine indisponível para o perfil: " + e.getMessage()); }
        }
    }

    View view(Player p) { return views.get(p.getUniqueId()); }

    void forget(UUID id) { views.remove(id); notified.remove(id); }

    // ---------- comandos ----------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Use este comando dentro do jogo."); return true; }
        if (plugin.database() == null) { OrbitStats.say(p, "<red>Perfil indisponível: banco de dados desconectado."); return true; }
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("perfil")) {
            openProfile(p, args.length == 0 ? null : args[0]);
        } else if (name.equals("amigos")) {
            openFriends(p);
        } else {
            friendCommand(p, args);
        }
        return true;
    }

    private void friendCommand(Player p, String[] args) {
        if (args.length == 0) { openFriends(p); return; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String arg = args.length > 1 ? args[1] : null;
        switch (sub) {
            case "lista", "list", "amigos", "friends" -> openFriends(p);
            case "ver", "perfil", "profile" -> openProfile(p, arg);
            case "add", "adicionar", "pedir", "convidar", "invite" -> { if (needName(p, arg, sub)) async(() -> withName(p, arg, (id, real) -> addFriend(p, id, real))); }
            case "aceitar", "accept" -> { if (needName(p, arg, sub)) async(() -> withName(p, arg, (id, real) -> accept(p, id, real))); }
            case "negar", "recusar", "deny" -> { if (needName(p, arg, sub)) async(() -> withName(p, arg, (id, real) -> deny(p, id, real))); }
            case "remover", "remove", "desfazer", "excluir" -> { if (needName(p, arg, sub)) async(() -> withName(p, arg, (id, real) -> remove(p, id, real))); }
            case "slot" -> slot(p, args);
            case "aba", "tab" -> tab(p, arg);
            case "alvo", "target" -> target(p, arg);
            default -> OrbitStats.say(p, "<gray>Use <white>/amigo add|remover|aceitar|negar <jogador></white>, <white>/amigos</white> ou <white>/perfil [jogador]</white>.");
        }
    }

    private boolean needName(Player p, String arg, String sub) {
        if (arg != null && !arg.isBlank()) return true;
        OrbitStats.say(p, "<red>Use: /amigo " + sub + " <jogador>");
        return false;
    }

    /** /amigo aba &lt;amigos|pedidos|adicionar&gt;: troca de aba (cada aba é um draw). */
    private void tab(Player p, String tab) {
        View v = views.get(p.getUniqueId());
        if (v == null || !v.screen.equals("amigos")) { openFriends(p); return; }
        if (tab == null || !List.of("amigos", "pedidos", "adicionar").contains(tab.toLowerCase(Locale.ROOT))) return;
        v.tab = tab.toLowerCase(Locale.ROOT);
        Bukkit.getScheduler().runTask(plugin, () -> show(p, "amigos"));
    }

    /** /amigo slot &lt;perfil|remover|aceitar|negar|add&gt; N e /amigo slot pagina &lt;amigos|online&gt; &lt;ant|prox&gt;. */
    private void slot(Player p, String[] args) {
        View v = views.get(p.getUniqueId());
        if (v == null || args.length < 3) return;
        String kind = args[1].toLowerCase(Locale.ROOT);
        if (kind.equals("pagina") && args.length >= 4) {
            boolean next = args[3].equalsIgnoreCase("prox");
            if (args[2].equalsIgnoreCase("amigos")) v.friendPage = clamp(v.friendPage + (next ? 1 : -1), pages(v.friends.size(), FRIENDS_PER_PAGE));
            else if (args[2].equalsIgnoreCase("pedidos")) v.reqPage = clamp(v.reqPage + (next ? 1 : -1), pages(v.requests.size(), REQUESTS_SHOWN));
            else v.onlinePage = clamp(v.onlinePage + (next ? 1 : -1), pages(v.online.size(), ONLINE_PER_PAGE));
            Bukkit.getScheduler().runTask(plugin, () -> show(p, v.screen));
            return;
        }
        int n;
        try { n = Integer.parseInt(args[2]); } catch (NumberFormatException e) { return; }
        Database.Person person = switch (kind) {
            case "perfil", "remover" -> at(v.friends, v.friendPage * FRIENDS_PER_PAGE + n - 1);
            case "verpedido" -> at(v.requests, v.reqPage * REQUESTS_SHOWN + n - 1);
            case "veronline" -> at(v.online, v.onlinePage * ONLINE_PER_PAGE + n - 1);
            case "aceitar", "negar" -> at(v.requests, v.reqPage * REQUESTS_SHOWN + n - 1);
            case "add" -> at(v.online, v.onlinePage * ONLINE_PER_PAGE + n - 1);
            default -> null;
        };
        if (person == null) return;
        switch (kind) {
            case "perfil", "verpedido", "veronline" -> async(() -> loadProfile(p, person.name(), v));
            case "remover" -> async(() -> remove(p, person.id(), person.name()));
            case "aceitar" -> async(() -> accept(p, person.id(), person.name()));
            case "negar" -> async(() -> deny(p, person.id(), person.name()));
            case "add" -> async(() -> addFriend(p, person.id(), person.name()));
            default -> { }
        }
    }

    /** /amigo alvo &lt;acao|add|remover|aceitar|negar|party&gt;: age sobre o jogador cujo perfil está aberto. */
    private void target(Player p, String action) {
        View v = views.get(p.getUniqueId());
        if (v == null || v.profile == null || action == null) return;
        Database.Profile t = v.profile;
        switch (action.toLowerCase(Locale.ROOT)) {
            case "add" -> async(() -> addFriend(p, t.id(), t.name()));
            case "remover" -> async(() -> remove(p, t.id(), t.name()));
            case "aceitar" -> async(() -> accept(p, t.id(), t.name()));
            case "negar" -> async(() -> deny(p, t.id(), t.name()));
            case "voltar" -> {
                if (v.back != null) { views.put(p.getUniqueId(), v.back); openFriends(p); }
                else Bukkit.getScheduler().runTask(plugin, () -> { if (dialogs != null) dialogs.close(p); });
            }
            case "acao" -> {
                if (t.id().equals(p.getUniqueId())) openFriends(p);
                else if (v.friend) async(() -> remove(p, t.id(), t.name()));
                else if (v.incoming) async(() -> accept(p, t.id(), t.name()));
                else if (v.outgoing) OrbitStats.say(p, "<gray>O pedido para <white>" + t.name() + "<gray> já foi enviado.");
                else async(() -> addFriend(p, t.id(), t.name()));
            }
            case "party" -> {
                if (t.id().equals(p.getUniqueId())) Bukkit.getScheduler().runTask(plugin, () -> p.performCommand("party"));
                else if (!t.online()) OrbitStats.say(p, "<gray><white>" + t.name() + "<gray> está offline.");
                else Bukkit.getScheduler().runTask(plugin, () -> p.performCommand("party convidar " + t.name()));
            }
            default -> { }
        }
    }

    // ---------- ações (fora da thread principal) ----------
    private interface Named { void run(UUID id, String name) throws SQLException; }

    private void withName(Player p, String name, Named action) {
        try {
            UUID id = plugin.database().findByName(name);
            if (id == null) { OrbitStats.say(p, "<red>Não encontrei o jogador <white>" + name + "<red> na Rede Orbit."); return; }
            Database.Profile found = plugin.database().profile(id);
            action.run(id, found == null ? name : found.name());
        } catch (SQLException e) { failed(p, e); }
    }

    private void addFriend(Player p, UUID id, String name) {
        try {
            Database db = plugin.database();
            if (id.equals(p.getUniqueId())) { OrbitStats.say(p, "<red>Você não pode adicionar a si mesmo."); return; }
            if (db.areFriends(p.getUniqueId(), id)) { OrbitStats.say(p, "<gray>Vocês já são amigos."); return; }
            if (db.hasRequest(id, p.getUniqueId())) { accept(p, id, name); return; }
            if (db.hasRequest(p.getUniqueId(), id)) { OrbitStats.say(p, "<gray>O pedido para <white>" + name + "<gray> já foi enviado."); return; }
            if (db.friendCount(p.getUniqueId()) >= maxFriends) { OrbitStats.say(p, "<red>Você chegou ao limite de " + maxFriends + " amigos."); return; }
            db.sendRequest(p.getUniqueId(), id);
            db.notificar(id, "amizade", "Pedido de amizade", p.getName() + " quer ser seu amigo.", "amigo_aceitar", "amigo_negar", p.getName());
            OrbitStats.say(p, "<green>Pedido de amizade enviado para <white>" + name + "<green>.");
            Player there = Bukkit.getPlayer(id);
            if (there != null) {
                OrbitStats.say(there, "<white>" + p.getName() + "<light_purple> quer ser seu amigo. <click:run_command:'/amigo aceitar " + p.getName()
                        + "'><green>[Aceitar]</green></click> <click:run_command:'/amigo negar " + p.getName() + "'><red>[Recusar]</red></click>");
            }
            refresh(p, name);
        } catch (SQLException e) { failed(p, e); }
    }

    private void accept(Player p, UUID id, String name) {
        try {
            Database db = plugin.database();
            if (!db.hasRequest(id, p.getUniqueId())) { OrbitStats.say(p, "<red>Não há pedido de <white>" + name + "<red>."); return; }
            if (db.friendCount(p.getUniqueId()) >= maxFriends) { OrbitStats.say(p, "<red>Você chegou ao limite de " + maxFriends + " amigos."); return; }
            db.accept(p.getUniqueId(), id);
            db.notificar(id, "amizade", "Pedido aceito", p.getName() + " aceitou seu pedido de amizade.", "", "", "");
            OrbitStats.say(p, "<green>Agora você e <white>" + name + "<green> são amigos.");
            Player there = Bukkit.getPlayer(id);
            if (there != null) OrbitStats.say(there, "<white>" + p.getName() + "<green> aceitou seu pedido de amizade.");
            refresh(p, name);
        } catch (SQLException e) { failed(p, e); }
    }

    private void deny(Player p, UUID id, String name) {
        try {
            plugin.database().deny(p.getUniqueId(), id);
            OrbitStats.say(p, "<gray>Pedido de <white>" + name + "<gray> recusado.");
            refresh(p, name);
        } catch (SQLException e) { failed(p, e); }
    }

    private void remove(Player p, UUID id, String name) {
        try {
            plugin.database().removeFriend(p.getUniqueId(), id);
            OrbitStats.say(p, "<gray><white>" + name + "<gray> não é mais seu amigo.");
            refresh(p, name);
        } catch (SQLException e) { failed(p, e); }
    }

    private void failed(Player p, SQLException e) {
        plugin.getLogger().warning("Falha no perfil/amigos: " + e.getMessage());
        OrbitStats.say(p, "<red>Não consegui falar com o banco de dados. Tente de novo em instantes.");
    }

    /** Reabre a tela atual com os dados novos. */
    private void refresh(Player p, String targetName) {
        View v = views.get(p.getUniqueId());
        if (v == null || v.screen.equals("amigos")) loadFriends(p);
        else loadProfile(p, v.profile == null ? targetName : v.profile.name(), v.back);
    }

    private void async(Runnable r) { Bukkit.getScheduler().runTaskAsynchronously(plugin, r); }

    // ---------- telas ----------
    void openProfile(Player p, String name) { async(() -> loadProfile(p, name == null ? p.getName() : name, null)); }

    void openFriends(Player p) { async(() -> loadFriends(p)); }

    private void loadProfile(Player p, String name, View back) {
        try {
            Database db = plugin.database();
            UUID id = name.equalsIgnoreCase(p.getName()) ? p.getUniqueId() : db.findByName(name);
            Database.Profile profile = id == null ? null : db.profile(id);
            if (profile == null) { OrbitStats.say(p, "<red>Não encontrei o jogador <white>" + name + "<red> na Rede Orbit."); return; }
            View v = new View();
            v.screen = "perfil";
            v.profile = profile;
            v.back = back;
            if (!id.equals(p.getUniqueId())) {
                v.friend = db.areFriends(p.getUniqueId(), id);
                v.outgoing = db.hasRequest(p.getUniqueId(), id);
                v.incoming = db.hasRequest(id, p.getUniqueId());
            }
            views.put(p.getUniqueId(), v);
            Bukkit.getScheduler().runTask(plugin, () -> show(p, "perfil"));
        } catch (SQLException e) { failed(p, e); }
    }

    private void loadFriends(Player p) {
        try {
            Database db = plugin.database();
            View old = views.get(p.getUniqueId());
            View v = new View();
            v.screen = "amigos";
            v.profile = db.profile(p.getUniqueId());
            v.friends = db.friends(p.getUniqueId());
            v.requests = db.incomingRequests(p.getUniqueId());
            v.online = db.onlineToAdd(p.getUniqueId());
            if (old != null && old.screen.equals("amigos")) {
                v.friendPage = clamp(old.friendPage, pages(v.friends.size(), FRIENDS_PER_PAGE));
                v.onlinePage = clamp(old.onlinePage, pages(v.online.size(), ONLINE_PER_PAGE));
                v.reqPage = clamp(old.reqPage, pages(v.requests.size(), REQUESTS_SHOWN));
                v.tab = old.tab;
            }
            views.put(p.getUniqueId(), v);
            Bukkit.getScheduler().runTask(plugin, () -> show(p, "amigos"));
        } catch (SQLException e) { failed(p, e); }
    }

    /** Thread principal. Draw, depois CustomMenus, depois chat. */
    private void show(Player p, String screen) {
        if (!p.isOnline()) return;
        View current = views.get(p.getUniqueId());
        String id = "orbit:" + (screen.equals("amigos") && current != null ? current.tab : screen);
        if (dialogs != null && supportsDialogs(p) && dialogs.has(id)) {
            try { if (dialogs.open(p, id, targetName(p))) return; }
            catch (RuntimeException | LinkageError e) { plugin.getLogger().warning("Não consegui abrir " + id + ": " + e.getMessage()); }
        }
        if (openMenu(p, screen)) return;
        chatSummary(p, screen);
    }

    private String targetName(Player p) {
        View v = views.get(p.getUniqueId());
        return v == null || v.profile == null ? p.getName() : v.profile.name();
    }

    private boolean openMenu(Player p, String id) {
        org.bukkit.plugin.Plugin menus = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (menus == null || !menus.isEnabled()) return false;
        try { return Boolean.TRUE.equals(menus.getClass().getMethod("openMenu", Player.class, String.class).invoke(menus, p, id)); }
        catch (ReflectiveOperationException | LinkageError e) { return false; }
    }

    /** Diálogos nativos existem a partir do 1.21.6 (protocolo 771). Sem ViaVersion, presume que o cliente aceita. */
    private boolean supportsDialogs(Player p) {
        org.bukkit.plugin.Plugin via = Bukkit.getPluginManager().getPlugin("ViaVersion");
        if (via == null || !via.isEnabled()) return true;
        try {
            Object api = Class.forName("com.viaversion.viaversion.api.Via", true, via.getClass().getClassLoader()).getMethod("getAPI").invoke(null);
            Object version = api.getClass().getMethod("getPlayerVersion", UUID.class).invoke(api, p.getUniqueId());
            return !(version instanceof Integer n) || n >= 771;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) { return true; }
    }

    private void chatSummary(Player p, String screen) {
        View v = views.get(p.getUniqueId());
        if (v == null) return;
        if (screen.equals("perfil") && v.profile != null) {
            Database.Profile t = v.profile;
            OrbitStats.say(p, "<white>" + t.name() + " <gray>— " + (t.online() ? "<green>online" : "<gray>offline") + " <gray>| membro desde " + Fmt.date(t.firstSeen()));
            OrbitStats.say(p, "<gray>Jogo: <white>" + Fmt.duration(t.playSeconds()) + " <gray>| Abates: <white>" + t.kills() + " <gray>| Mortes: <white>" + t.deaths()
                    + " <gray>| K/D: <white>" + Fmt.kd(t.kills(), t.deaths()) + " <gray>| Vitórias: <white>" + t.wins() + " <gray>| Derrotas: <white>" + t.losses());
        } else {
            OrbitStats.say(p, "<gray>Amigos (<white>" + v.friends.size() + "<gray>): <white>" + names(v.friends));
            if (!v.requests.isEmpty()) OrbitStats.say(p, "<gray>Pedidos: <white>" + names(v.requests) + " <gray>— use <white>/amigo aceitar <jogador>");
        }
    }

    private static String names(List<Database.Person> list) {
        List<String> out = new ArrayList<>();
        for (Database.Person person : list) out.add(person.name());
        return out.isEmpty() ? "ninguém" : String.join(", ", out);
    }

    // ---------- avisos de pedido (cada ciclo de gravação) ----------
    void notifyRequests(List<Player> players) {
        Database db = plugin.database();
        if (db == null || players.isEmpty()) return;
        try {
            List<UUID> ids = new ArrayList<>();
            for (Player p : players) ids.add(p.getUniqueId());
            Map<UUID, Integer> counts = db.requestCounts(ids);
            for (Player p : players) {
                int now = counts.getOrDefault(p.getUniqueId(), 0);
                int before = notified.getOrDefault(p.getUniqueId(), 0);
                notified.put(p.getUniqueId(), now);
                if (now > before) {
                    OrbitStats.say(p, "<light_purple>Você tem <white>" + now + "<light_purple> pedido(s) de amizade. <click:run_command:'/amigos'><green>[Ver pedidos]</green></click>");
                }
            }
        } catch (SQLException e) { plugin.getLogger().warning("Falha ao ler pedidos de amizade: " + e.getMessage()); }
    }

    // ---------- util ----------
    static int pages(int size, int per) { return Math.max(1, (size + per - 1) / per); }

    private static int clamp(int page, int pages) { return Math.max(0, Math.min(pages - 1, page)); }

    private static <T> T at(List<T> list, int index) { return index >= 0 && index < list.size() ? list.get(index) : null; }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("amigos")) return List.of();
        if (name.equals("amigo") && args.length == 1) return List.of("lista", "add", "remover", "aceitar", "negar", "ver");
        List<String> players = new ArrayList<>();
        if (args.length == (name.equals("perfil") ? 1 : 2)) for (Player p : Bukkit.getOnlinePlayers()) players.add(p.getName());
        return players;
    }

    /** Ponte para o DialogEngine; só é carregada quando o plugin existe. */
    private static final class DialogBridge {
        private final ai.resourcepack.dialogs.api.DialogEngineAPI api;

        DialogBridge() {
            api = ai.resourcepack.dialogs.api.DialogEngine.api();
            if (api == null) throw new IllegalStateException("API do DialogEngine indisponível");
        }

        boolean has(String id) { return api.ids().contains(id); }

        void close(Player p) { api.close(p); }

        boolean open(Player p, String id, String target) {
            Map<String, String> values = new HashMap<>();
            values.put("target", target);
            return api.open(p, id, values);
        }
    }
}
