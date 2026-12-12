package net.redeorbit.cosmetics;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loja de Éteres da Rede Orbit: emotes, auras e skins de armas e armaduras, com combo e ofertas do dia. A posse é global
 * (PostgreSQL compartilhado); cada servidor só apresenta os efeitos. Menu principal: draw do DialogEngine, com CustomMenus
 * como alternativa para clientes sem diálogos nativos. As telas de auras e skins são só do CustomMenus, por enquanto.
 */
public final class OrbitCosmetics extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Map<String, String> SCREENS = Map.of("loja", "eterloja", "auras", "eterloja_auras", "skins", "eterloja_skins");

    private Store store;
    private Emotes emotes;
    private Auras auras;
    private Skins skins;
    private VipTridents vipTridents;
    private DialogBridge dialogs;
    private String serverName;
    private volatile boolean dbReady;

    Store store() { return store; }
    String serverName() { return serverName; }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        serverName = getConfig().getString("servidor", new File(System.getProperty("user.dir")).getName()).toLowerCase(Locale.ROOT);
        store = new Store(this);
        emotes = new Emotes(this);
        auras = new Auras(this);
        skins = new Skins(this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(emotes, this);
        getServer().getPluginManager().registerEvents(skins, this);
        vipTridents = new VipTridents(this);
        getServer().getPluginManager().registerEvents(vipTridents, this);
        vipTridents.start();
        for (String name : List.of("eterloja", "emote", "aura", "skinferramenta", "orbitcosmeticos", "visualvip")) {
            var cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
            else getLogger().warning("Comando ausente no plugin.yml: " + name);
        }
        if (Bukkit.getPluginManager().isPluginEnabled("DialogEngine")) {
            try { dialogs = new DialogBridge(); } catch (Throwable e) { getLogger().warning("DialogEngine indisponível; usando CustomMenus: " + e.getMessage()); }
        }
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) new LojaExpansion(this).register();
        auras.start();
        iconesTask = Bukkit.getScheduler().runTaskTimer(this, this::atualizarIcones, 20L, 20L);
        connect();
        getLogger().info("OrbitCosmetics ativo no servidor '" + serverName + "' (" + Catalog.ALL.size() + " itens).");
    }

    @Override
    public void onDisable() {
        if (iconesTask != null) iconesTask.cancel();
        if (vipTridents != null) vipTridents.stop();
        if (auras != null) auras.stop();
        if (emotes != null) emotes.stopAll();
    }

    /** Lê network/orbit-stats.yml (mesmo banco do OrbitStats) ou plugins/OrbitCosmetics/banco.yml. */
    private void connect() {
        File shared = new File(getServer().getWorldContainer(), "../../orbit-stats.yml");
        File local = new File(getDataFolder(), "banco.yml");
        File use = shared.isFile() ? shared : local.isFile() ? local : null;
        YamlConfiguration yaml = use == null ? null : YamlConfiguration.loadConfiguration(use);
        if (yaml == null || yaml.getString("database.user", "").isBlank()) {
            getLogger().warning("Sem configuração do banco: a loja fica indisponível. Preencha network/orbit-stats.yml.");
            return;
        }
        Db db = new Db(yaml.getString("database.host", "localhost"), yaml.getInt("database.port", 5432),
                yaml.getString("database.name", "orbit"), yaml.getString("database.user", ""), yaml.getString("database.password", ""));
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                db.init();
                store.database(db);
                dbReady = true;
                getLogger().info("Banco de cosméticos conectado.");
                Bukkit.getScheduler().runTask(this, () -> { for (Player online : Bukkit.getOnlinePlayers()) store.load(online.getUniqueId()); });
            } catch (SQLException e) {
                getLogger().warning("Não consegui conectar ao banco de cosméticos: " + e.getMessage());
            }
        });
    }

    // ---------- ícones que se alternam no menu principal (CustomMenus) ----------
    private final Set<UUID> lojaAberta = ConcurrentHashMap.newKeySet();
    private BukkitTask iconesTask;
    private int ultimoIconeAura = -1, ultimoIconeSkin = -1;

    @EventHandler
    public void onClose(InventoryCloseEvent event) { lojaAberta.remove(event.getPlayer().getUniqueId()); }

    /** Os ícones de Auras e Skins trocam a cada 3 s; quando trocam, redesenha o menu principal de quem está com ele aberto. */
    private void atualizarIcones() {
        int aura = LojaExpansion.iconIndex(LojaExpansion.AURA_ICONS.size()), skin = LojaExpansion.iconIndex(LojaExpansion.SKIN_ICONS.size());
        if (aura == ultimoIconeAura && skin == ultimoIconeSkin) return;
        ultimoIconeAura = aura; ultimoIconeSkin = skin;
        if (lojaAberta.isEmpty()) return;
        var menus = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (menus == null || !menus.isEnabled()) return;
        for (UUID id : lojaAberta) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) { lojaAberta.remove(id); continue; }
            try { menus.getClass().getMethod("refreshMenu", Player.class).invoke(menus, p); }
            catch (ReflectiveOperationException | RuntimeException e) { lojaAberta.remove(id); }
        }
    }

    void say(Player p, String text) { p.sendMessage(MINI.deserialize("<dark_gray>[<light_purple>Loja<dark_gray>] <gray>" + text)); }
    void say(CommandSender s, String text) { s.sendMessage(MINI.deserialize("<dark_gray>[<light_purple>Loja<dark_gray>] <gray>" + text)); }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { if (dbReady) store.load(event.getPlayer().getUniqueId()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { store.unload(event.getPlayer().getUniqueId()); }

    // ---------- menus ----------
    void show(Player p, String screen) {
        String id = SCREENS.getOrDefault(screen, "eterloja");
        if (id.equals("eterloja")) {
            // Só a loja principal tem draw: uma tela por banner e dia (imagens fixas dos itens). Sem ela, vai para o
            // CustomMenus, para nunca mostrar imagens de outro dia com os botões de hoje.
            String drawn = store.shopScreen();
            if (dialogs != null && supportsDialogs(p) && dialogs.has(drawn)) {
                try { if (dialogs.open(p, drawn)) return; } catch (Throwable e) { getLogger().warning("Falha ao abrir o draw " + drawn + ": " + e.getMessage()); }
            } else if (dialogs != null) getLogger().warning("Tela " + drawn + " não encontrada: rode tools/gerar-loja.mjs e /de reload.");
        } else closeDialog(p); // Auras e skins abrem no CustomMenus: fecha o draw da loja antes.
        if (openMenu(p, id)) { if (id.equals("eterloja")) lojaAberta.add(p.getUniqueId()); return; }
        chatList(p, screen);
    }

    private boolean openMenu(Player p, String id) {
        var menus = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (menus == null || !menus.isEnabled()) return false;
        try { return Boolean.TRUE.equals(menus.getClass().getMethod("openMenu", Player.class, String.class).invoke(menus, p, id)); }
        catch (ReflectiveOperationException | RuntimeException e) { return false; }
    }

    /** Diálogos nativos existem a partir do 1.21.6 (protocolo 771). Sem ViaVersion, presume que o cliente aceita. */
    private boolean supportsDialogs(Player p) {
        var via = Bukkit.getPluginManager().getPlugin("ViaVersion");
        if (via == null || !via.isEnabled()) return true;
        try {
            Object api = Class.forName("com.viaversion.viaversion.api.Via").getMethod("getAPI").invoke(null);
            Object version = api.getClass().getMethod("getPlayerVersion", UUID.class).invoke(api, p.getUniqueId());
            return !(version instanceof Integer n) || n >= 771;
        } catch (ReflectiveOperationException | RuntimeException e) { return true; }
    }

    private void closeDialog(Player p) { if (dialogs != null) { try { dialogs.close(p); } catch (Throwable ignored) { } } }

    /** Resumo em texto, quando nem o draw nem o CustomMenus abrem. */
    private void chatList(Player p, String screen) {
        UUID id = p.getUniqueId();
        say(p, "<white>Saldo: <light_purple>" + Store.fmt(store.ethers().balance(id)) + " Éteres");
        Catalog.Cat cat = Catalog.Cat.of(screen);
        if (cat == null) {
            say(p, "<white>Combo: <gray>" + store.comboLabel(id));
            List<Catalog.Item> daily = store.daily();
            for (int i = 0; i < daily.size(); i++) p.sendMessage(MINI.deserialize("<gray> " + (i + 1) + ". <white>" + store.dailyLabel(id, daily.get(i)) + " <dark_gray>(/eterloja diario " + (i + 1) + ")"));
            say(p, "<gray>Categorias: <white>/eterloja cat auras <gray>| <white>skins");
            return;
        }
        List<Catalog.Item> items = Catalog.of(cat);
        for (int i = 0; i < items.size(); i++) p.sendMessage(MINI.deserialize("<gray> " + (i + 1) + ". <white>" + store.label(id, items.get(i), store.price(id, items.get(i))) + " <dark_gray>(/eterloja item " + cat.key + " " + (i + 1) + ")"));
    }

    private String screenFor(Catalog.Cat cat) { return switch (cat) { case EMOTE -> "emotes"; case AURA -> "auras"; case SKIN -> "skins"; }; }

    // ---------- ações ----------
    /** Clique num item: usa se já é seu, compra se não for. */
    private void act(Player p, Catalog.Item item, int price, String backScreen) {
        UUID id = p.getUniqueId();
        if (store.owns(id, item.id())) { use(p, item, backScreen); return; }
        Store.Result result = store.buy(p, item, price);
        switch (result) {
            case OK -> {
                say(p, "<green>Comprado: <white>" + item.name() + " <gray>por <light_purple>" + Store.fmt(price) + " Éteres<gray>. É seu para sempre, em toda a rede.");
                Bukkit.getScheduler().runTask(this, () -> show(p, backScreen));
            }
            case NO_FUNDS -> say(p, "<red>Éteres insuficientes. Você precisa de <white>" + Store.fmt(price) + "<red> e tem <white>" + Store.fmt(store.ethers().balance(id)) + "<red>.");
            case ALREADY -> use(p, item, backScreen);
            case UNAVAILABLE -> say(p, "<yellow>A loja ainda está carregando. Tente de novo em instantes.");
            case FAILED -> say(p, "<red>Não consegui cobrar os Éteres. Nada foi comprado.");
        }
    }

    private void use(Player p, Catalog.Item item, String backScreen) {
        UUID id = p.getUniqueId();
        switch (item.cat()) {
            case EMOTE -> {
                closeDialog(p);
                if (item.duo()) say(p, "<yellow>Emote em dupla: use <white>/emote " + item.id() + " <jogador></white> perto de outro jogador.");
                else emotes.play(p, item, null);
            }
            case AURA -> {
                if (item.id().equals(store.aura(id))) { store.setAura(id, null); say(p, "<gray>Aura <white>" + item.name() + "<gray> removida."); }
                else { store.setAura(id, item.id()); say(p, "<green>Aura <white>" + item.name() + "<green> ativada."); }
                Bukkit.getScheduler().runTask(this, () -> show(p, backScreen));
            }
            case SKIN -> {
                String error = skins.apply(p, item);
                say(p, error == null ? applied(item) : "<yellow>" + error);
            }
        }
    }

    // ---------- comandos ----------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("orbitcosmeticos")) return admin(sender, args);
        if (!(sender instanceof Player p)) { sender.sendMessage("Comando disponível somente para jogadores."); return true; }
        return switch (name) {
            case "eterloja" -> shop(p, args);
            case "emote" -> emote(p, args);
            case "aura" -> aura(p, args);
            case "skinferramenta" -> skin(p, args);
            case "visualvip" -> vipVisual(p, args);
            default -> false;
        };
    }

    boolean emotesOn() { return getConfig().getBoolean("emotes.ativo", true); }

    private static final String EMOTES_OFF = "<yellow>Os emotes estão em manutenção e voltam em breve. Por enquanto a loja tem auras e skins de armas e armaduras.";

    private boolean shop(Player p, String[] args) {
        if (args.length == 0) { show(p, "loja"); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "cat", "categoria", "category" -> {
                Catalog.Cat cat = args.length > 1 ? Catalog.Cat.of(args[1]) : null;
                if (cat == Catalog.Cat.EMOTE && !emotesOn()) { say(p, EMOTES_OFF); return true; }
                show(p, cat == null ? "loja" : screenFor(cat));
            }
            case "item" -> {
                Catalog.Cat cat = args.length > 1 ? Catalog.Cat.of(args[1]) : null;
                if (cat == Catalog.Cat.EMOTE && !emotesOn()) { say(p, EMOTES_OFF); return true; }
                int n = args.length > 2 ? parse(args[2]) : -1;
                List<Catalog.Item> items = cat == null ? List.of() : Catalog.of(cat);
                if (n < 1 || n > items.size()) { say(p, "<red>Item inválido."); return true; }
                Catalog.Item item = items.get(n - 1);
                act(p, item, store.price(p.getUniqueId(), item), screenFor(cat));
            }
            case "diario", "daily" -> {
                List<Catalog.Item> daily = store.daily();
                int n = args.length > 1 ? parse(args[1]) : -1;
                if (n < 1 || n > daily.size()) { say(p, "<red>Oferta inválida."); return true; }
                Catalog.Item item = daily.get(n - 1);
                act(p, item, store.dailyPrice(p.getUniqueId(), item), "loja");
            }
            case "combo" -> {
                Store.Result result = store.buyCombo(p);
                switch (result) {
                    case OK -> { say(p, "<green>Combo comprado! Os itens são seus para sempre."); Bukkit.getScheduler().runTask(this, () -> show(p, "loja")); }
                    case ALREADY -> say(p, "<yellow>Você já tem todos os itens do combo.");
                    case NO_FUNDS -> say(p, "<red>Éteres insuficientes para o combo (<white>" + Store.fmt(store.comboPrice(p.getUniqueId())) + "<red>).");
                    case UNAVAILABLE -> say(p, "<yellow>A loja ainda está carregando. Tente de novo em instantes.");
                    case FAILED -> say(p, "<red>Não consegui cobrar os Éteres. Nada foi comprado.");
                }
            }
            case "saldo", "balance" -> say(p, "<white>Saldo: <light_purple>" + Store.fmt(store.ethers().balance(p.getUniqueId())) + " Éteres");
            default -> show(p, "loja");
        }
        return true;
    }

    private boolean emote(Player p, String[] args) {
        if (!emotesOn()) { say(p, EMOTES_OFF); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("lista") || args[0].equalsIgnoreCase("list")) { show(p, "emotes"); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("parar") || sub.equals("stop")) { emotes.stop(p.getUniqueId()); return true; }
        if (sub.equals("aceitar") || sub.equals("accept")) { emotes.accept(p); return true; }
        Catalog.Item item = Catalog.byId(sub);
        if (item == null || item.cat() != Catalog.Cat.EMOTE) { say(p, "<red>Emote não encontrado. Use <white>/emote lista<red>."); return true; }
        if (!store.owns(p.getUniqueId(), item.id())) { say(p, "<yellow>Você ainda não tem <white>" + item.name() + "<yellow>. Compre em <white>/eterloja<yellow>."); return true; }
        Player partner = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
        if (item.duo() && args.length > 1 && partner == null) { say(p, "<red>Jogador não encontrado."); return true; }
        emotes.play(p, item, partner);
        return true;
    }

    /** Modo terceira pessoa: o dono vê a aura inteira. Desligado (padrão), a aura some da frente da câmera em primeira pessoa. */
    boolean fullView(Player p) {
        return p.getPersistentDataContainer().has(new org.bukkit.NamespacedKey(this, "aura-vista"), org.bukkit.persistence.PersistentDataType.BYTE);
    }

    private boolean aura(Player p, String[] args) {
        UUID id = p.getUniqueId();
        if (args.length == 0 || args[0].equalsIgnoreCase("lista") || args[0].equalsIgnoreCase("list")) { show(p, "auras"); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("remover") || sub.equals("off") || sub.equals("desativar")) { store.setAura(id, null); say(p, "<gray>Aura removida."); return true; }
        if (sub.equals("vista") || sub.equals("ver") || sub.equals("view") || sub.equals("terceira")) {
            var key = new org.bukkit.NamespacedKey(this, "aura-vista");
            if (fullView(p)) { p.getPersistentDataContainer().remove(key); say(p, "<gray>Modo primeira pessoa: sua aura some da frente da câmera para não atrapalhar. Use <white>/aura vista<gray> para ver a aura inteira."); }
            else { p.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1); say(p, "<green>Modo terceira pessoa: você vê a sua aura inteira. Use <white>/aura vista<green> de novo antes de lutar."); }
            return true;
        }
        if (sub.equals("previa") || sub.equals("prévia") || sub.equals("preview") || sub.equals("testar")) return auraPreview(p, args);
        Catalog.Item item = Catalog.byId(sub);
        if (item == null || item.cat() != Catalog.Cat.AURA) { say(p, "<red>Aura não encontrada. Use <white>/aura lista<red>."); return true; }
        if (!store.owns(id, item.id())) { say(p, "<yellow>Você ainda não tem a aura <white>" + item.name() + "<yellow>. Compre em <white>/eterloja<yellow>."); return true; }
        store.setAura(id, item.id());
        say(p, "<green>Aura <white>" + item.name() + "<green> ativada.");
        return true;
    }

    /** /aura previa <id|número>: mostra a aura só para o jogador por auras.previa-segundos (padrão 15), mesmo sem tê-la. */
    private boolean auraPreview(Player p, String[] args) {
        if (args.length < 2) { say(p, "<gray>Uso: <white>/aura previa <aura><gray>. Veja as auras em <white>/aura lista<gray>."); return true; }
        List<Catalog.Item> list = Catalog.of(Catalog.Cat.AURA);
        int n = parse(args[1]);
        Catalog.Item item = n >= 1 && n <= list.size() ? list.get(n - 1) : Catalog.byId(args[1]);
        if (item == null || item.cat() != Catalog.Cat.AURA) { say(p, "<red>Aura não encontrada. Use <white>/aura lista<red>."); return true; }
        if (auras.blockedHere()) { say(p, "<yellow>As auras estão desligadas neste servidor."); return true; }
        int seconds = Math.max(3, Math.min(60, getConfig().getInt("auras.previa-segundos", 15)));
        auras.preview(p, item.id(), seconds);
        String buy = store.owns(p.getUniqueId(), item.id()) ? "" : " Gostou? Compre em <white>/eterloja<green>.";
        say(p, "<green>Prévia da aura <white>" + item.name() + "<green> por <white>" + seconds + " segundos<green>. Só você vê." + buy);
        return true;
    }

    private boolean skin(Player p, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("lista") || args[0].equalsIgnoreCase("list")) { show(p, "skins"); return true; }
        if (args[0].equalsIgnoreCase("remover") || args[0].equalsIgnoreCase("remove")) {
            String error = skins.remove(p);
            say(p, error == null ? "<gray>Skin removida do item." : "<yellow>" + error);
            return true;
        }
        Catalog.Item item = Catalog.byId(args[0]);
        if (item == null || item.cat() != Catalog.Cat.SKIN) { say(p, "<red>Skin não encontrada. Use <white>/skinferramenta lista<red>."); return true; }
        if (!store.owns(p.getUniqueId(), item.id())) { say(p, "<yellow>Você ainda não tem <white>" + item.name() + "<yellow>. Compre em <white>/eterloja<yellow>."); return true; }
        String error = skins.apply(p, item);
        say(p, error == null ? applied(item) : "<yellow>" + error);
        return true;
    }

    private static String applied(Catalog.Item item) {
        return "<green>Skin <white>" + item.name() + "<green> aplicada " + (Skins.isArmor(item) ? "à armadura que você está vestindo." : "ao item na sua mão.");
    }

    private boolean admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orbitcosmeticos.admin")) { sender.sendMessage("Sem permissão."); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            say(sender, "<gray>Banco: <white>" + (dbReady ? "ligado" : "desligado") + " <gray>| Éteres: <white>" + (store.ethers().available() ? "ligado" : "indisponível")
                    + " <gray>| Servidor: <white>" + serverName);
            return true;
        }
        if (args[0].equalsIgnoreCase("recarregar") || args[0].equalsIgnoreCase("reload")) { reloadConfig(); say(sender, "<green>Configuração recarregada."); return true; }
        boolean give = args[0].equalsIgnoreCase("dar") || args[0].equalsIgnoreCase("give");
        boolean take = args[0].equalsIgnoreCase("tirar") || args[0].equalsIgnoreCase("take");
        if ((give || take) && args.length >= 3) {
            @SuppressWarnings("deprecation") OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
            List<Catalog.Item> list = args[2].equalsIgnoreCase("todos") || args[2].equalsIgnoreCase("all") ? Catalog.ALL : new ArrayList<>();
            if (list.isEmpty()) { Catalog.Item one = Catalog.byId(args[2]); if (one == null) { say(sender, "<red>Item não encontrado."); return true; } list = List.of(one); }
            for (Catalog.Item item : list) { if (give) store.grant(target.getUniqueId(), item.id()); else store.revoke(target.getUniqueId(), item.id()); }
            say(sender, "<green>" + (give ? "Concedido" : "Removido") + ": " + list.size() + " item(ns) para " + args[1] + ".");
            return true;
        }
        say(sender, "<gray>Uso: <white>/orbitcosmeticos <status|recarregar|dar <jogador> <item|todos>|tirar <jogador> <item|todos>>");
        return true;
    }

    /** Staff: aplica o visual do VIP na armadura vestida (e no item da mão), para testar e para montar kits. */
    private boolean vipVisual(Player p, String[] args) {
        if (!p.hasPermission("orbitcosmeticos.admin")) { say(p, "<red>Sem permissão."); return true; }
        if (args.length == 0) { say(p, "<gray>Uso: <white>/visualvip <" + String.join("|", VipVisual.IDS) + "|remover>"); return true; }
        String arg = args[0].toLowerCase(Locale.ROOT);
        if (arg.equals("remover") || arg.equals("remove")) {
            int n = VipVisual.removeWorn(p);
            say(p, n == 0 ? "<red>Nenhuma peça de armadura vestida ou na mão." : "<green>Visual removido de " + n + " peça(s).");
            return true;
        }
        if (!VipVisual.VIPS.containsKey(arg)) { say(p, "<red>VIP sem visual: <white>" + args[0] + "<red>. Disponíveis: <white>" + String.join(", ", VipVisual.IDS)); return true; }
        int n = VipVisual.applyWorn(p, arg);
        say(p, n == 0 ? "<red>Vista a armadura ou segure uma peça para aplicar o visual." : "<green>Visual " + arg + " aplicado em " + n + " peça(s).");
        return true;
    }

    private static int parse(String text) { try { return Integer.parseInt(text); } catch (NumberFormatException e) { return -1; } }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        List<String> options = new ArrayList<>();
        if (name.equals("eterloja")) {
            if (args.length == 1) options.addAll(List.of("cat", "item", "diario", "combo", "saldo"));
            else if (args.length == 2 && (args[0].equalsIgnoreCase("cat") || args[0].equalsIgnoreCase("item"))) options.addAll(List.of("emotes", "auras", "skins"));
        } else if (name.equals("emote") || name.equals("aura") || name.equals("skinferramenta")) {
            Catalog.Cat cat = name.equals("emote") ? Catalog.Cat.EMOTE : name.equals("aura") ? Catalog.Cat.AURA : Catalog.Cat.SKIN;
            if (args.length == 1) {
                for (Catalog.Item item : Catalog.of(cat)) options.add(item.id());
                options.add(name.equals("emote") ? "parar" : "remover");
                if (name.equals("aura")) { options.add("vista"); options.add("previa"); }
                if (name.equals("emote")) options.add("aceitar");
            } else if (args.length == 2 && name.equals("emote")) for (Player online : Bukkit.getOnlinePlayers()) options.add(online.getName());
            else if (args.length == 2 && name.equals("aura") && (args[0].equalsIgnoreCase("previa") || args[0].equalsIgnoreCase("preview"))) for (Catalog.Item item : Catalog.of(cat)) options.add(item.id());
        } else if (name.equals("visualvip")) {
            if (args.length == 1) { options.addAll(VipVisual.IDS); options.add("remover"); }
        } else if (name.equals("orbitcosmeticos")) {
            if (args.length == 1) options.addAll(List.of("status", "recarregar", "dar", "tirar"));
            else if (args.length == 2) for (Player online : Bukkit.getOnlinePlayers()) options.add(online.getName());
            else if (args.length == 3) { options.add("todos"); for (Catalog.Item item : Catalog.ALL) options.add(item.id()); }
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(prefix));
        return options;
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
        boolean open(Player p, String id) { return api.open(p, id, new HashMap<>()); }
    }
}
