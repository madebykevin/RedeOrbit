package net.redeorbit.board;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Orbit Board: placares bonitos para os modos da rede. Cada modo monta o seu com {@link TopBar} (dois lados, no topo)
 * ou {@link SideBoard} (lista lateral com cabeças). Este plugin não conhece as regras de nenhum modo.
 */
public final class OrbitBoard extends JavaPlugin implements TabExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final Map<UUID, TopBar> demoTop = new ConcurrentHashMap<>();
    private final Map<UUID, SideBoard> demoSide = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        var command = getCommand("placar");
        if (command != null) { command.setExecutor(this); command.setTabCompleter(this); }
        getLogger().info("OrbitBoard ativo.");
    }

    @Override
    public void onDisable() {
        demoTop.values().forEach(TopBar::close);
        demoSide.values().forEach(SideBoard::close);
    }

    /** Pausa ou retoma o scoreboard do TAB para o jogador (o TAB também usa a lateral). Falha em silêncio se o TAB não existir. */
    static void suspendTab(Player player, boolean suspend) {
        try {
            Class<?> api = Class.forName("me.neznamy.tab.api.TabAPI");
            Object instance = api.getMethod("getInstance").invoke(null);
            Object tabPlayer = api.getMethod("getPlayer", UUID.class).invoke(instance, player.getUniqueId());
            Object manager = api.getMethod("getScoreboardManager").invoke(instance);
            if (tabPlayer == null || manager == null) return;
            for (var method : manager.getClass().getMethods()) {
                if (method.getName().equals("setScoreboardVisible") && method.getParameterCount() == 3) {
                    method.invoke(manager, tabPlayer, !suspend, false);
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { }
    }

    // ---------- /placar (demonstração para testes) ----------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Comando disponível somente para jogadores."); return true; }
        if (!player.hasPermission("orbitboard.admin")) { say(player, "<red>Você não tem permissão para isso."); return true; }
        String sub = args.length == 0 ? "ajuda" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "topo", "top" -> {
                clear(player);
                TopBar bar = new TopBar();
                List<Player> others = new ArrayList<>(Bukkit.getOnlinePlayers());
                others.remove(player);
                List<Player> right = others.isEmpty() ? List.of(player) : others.subList(0, 1);
                bar.update(new TopBar.Side("VERMELHO", NamedTextColor.RED, 1, List.of(player)),
                        new TopBar.Side("AZUL", NamedTextColor.BLUE, 2, right), 0.4);
                bar.show(player);
                demoTop.put(player.getUniqueId(), bar);
                say(player, "<gray>Placar de topo de demonstração ligado. Use <white>/placar limpar</white> para remover.");
            }
            case "lista", "list" -> {
                clear(player);
                SideBoard board = new SideBoard(MM.deserialize("<gradient:#A855F7:#7C3AED><bold>BEDWARS</bold></gradient>"));
                List<SideBoard.Row> rows = new ArrayList<>();
                String[] states = { "<green>vivo", "<red>cama destruída", "<dark_gray>eliminado" };
                int i = 0;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    rows.add(new SideBoard.Row(p, MM.deserialize("<white>" + p.getName() + " <gray>- " + states[i++ % states.length])));
                }
                board.update(rows);
                board.show(player);
                demoSide.put(player.getUniqueId(), board);
                say(player, "<gray>Lista lateral de demonstração ligada. Use <white>/placar limpar</white> para remover.");
            }
            case "limpar", "clear" -> { clear(player); say(player, "<gray>Placares de demonstração removidos."); }
            default -> say(player, "<gray>Use <white>/placar topo</white>, <white>/placar lista</white> ou <white>/placar limpar</white>.");
        }
        return true;
    }

    private void clear(Player player) {
        TopBar top = demoTop.remove(player.getUniqueId());
        if (top != null) top.close();
        SideBoard side = demoSide.remove(player.getUniqueId());
        if (side != null) side.close();
    }

    private static void say(Player player, String text) {
        player.sendMessage(MM.deserialize("<dark_purple>✦ <light_purple>Placar <dark_gray>» " + text));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        List<String> out = new ArrayList<>();
        for (String s : List.of("topo", "lista", "limpar")) if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
        return out;
    }
}
