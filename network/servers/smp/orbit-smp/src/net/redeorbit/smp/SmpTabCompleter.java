package net.redeorbit.smp;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.*;

/** Context-aware, permission-filtered suggestions for every OrbitSMP command. */
final class SmpTabCompleter implements TabCompleter {
    private final OrbitSMP plugin;
    private final List<String> products;
    private final List<String> kits;

    SmpTabCompleter(OrbitSMP plugin) {
        this.plugin = plugin;
        YamlConfiguration market = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "market.yml"));
        ConfigurationSection productSection = market.getConfigurationSection("products");
        products = productSection == null ? List.of("pedra", "pedregulho", "tronco_carvalho", "carvao") : List.copyOf(productSection.getKeys(false));
        YamlConfiguration kitConfig = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "kits.yml"));
        ConfigurationSection kitSection = kitConfig.getConfigurationSection("modes.smp.kits");
        kits = kitSection == null ? List.of("basico") : List.copyOf(kitSection.getKeys(false));
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.testPermissionSilent(sender)) return List.of();
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("smp") && sender instanceof Player player && !plugin.isSmpWorld(player.getWorld().getName())) return List.of();
        List<String> options = List.of();
        String part = args[args.length - 1];
        if (args.length == 1) options = first(sender, name);
        else options = next(sender, name, args);
        return filter(options, part);
    }

    private List<String> first(CommandSender s, String name) {
        return switch (name) {
            case "money" -> List.of("saldo", "history", "historico", "ajuda");
            case "balance" -> s.hasPermission("orbitsmp.economy.view-others") ? onlineSmp() : List.of();
            case "pay" -> onlineSmpExcept(s);
            case "baltop" -> List.of("1", "2", "3");
            case "top", "ranking" -> List.of("almas", "dinheiro", "clans", "almas-clans", "sequencia", "tempo");
            case "smp" -> adminAreas(s);
            case "setspawn", "setrtp", "orbitsmpspawn", "smpmenu", "shop", "sell", "homes", "tpaccept", "tpdeny", "tpacancel", "soulstop", "daily" -> List.of();
            case "sethome" -> List.of("casa", "base", "mina");
            case "home", "delhome" -> List.of();
            case "rtp" -> List.of("confirmar", "cancelar");
            case "tpa", "tpahere" -> onlineSmpExcept(s);
            case "trade" -> {
                List<String> choices=new ArrayList<>(onlineSmpExcept(s));
                choices.addAll(List.of("accept","aceitar","deny","recusar","cancel","cancelar","money","dinheiro"));
                yield choices;
            }
            case "tpauto" -> List.of("on", "off", "status", "sim", "nao");
            case "buy" -> products;
            case "market" -> List.of("explore", "buscar", "sell", "vender", "mine", "meus", "history", "historico", "claim", "resgatar", "cancel", "cancelar", "home");
            case "ah" -> List.of("sell", "vender", "listings", "anuncios", "mine", "meus", "claim", "resgatar", "cancel", "cancelar");
            case "clan" -> List.of("create", "criar", "invite", "convidar", "join", "entrar", "accept", "aceitar", "deny", "recusar", "info", "members", "membros", "leave", "sair", "base", "setbase", "bank", "banco", "deposit", "depositar", "withdraw", "sacar", "kick", "expulsar", "role", "cargo", "transfer", "transferir", "disband", "dissolver", "tag", "color", "cor", "description", "descricao", "ally", "alianca", "allies", "aliados", "enemy", "rival", "enemies", "rivais", "top", "chat", "help");
            case "souls" -> List.of("saldo", "top", "historico", "ajuda");
            case "kits" -> List.of();
            case "kit" -> List.of("preview", "ver", "claim", "resgatar", "ajuda");
            default -> List.of();
        };
    }

    private List<String> next(CommandSender s, String name, String[] a) {
        String root = a[0].toLowerCase(Locale.ROOT);
        if (name.equals("pay") && a.length == 2) return List.of("1", "10", "100", "500", "1000", "10000");
        if ((name.equals("balance") && a.length == 2 && s.hasPermission("orbitsmp.economy.view-others")) || (name.equals("smp") && a.length == 3 && root.equals("economy"))) return onlineSmp();
        if (name.equals("baltop") && a.length == 2 || Set.of("top", "ranking").contains(name) && a.length == 2) return List.of("1", "2", "3");
        if (Set.of("tpa", "tpahere", "trade").contains(name) && a.length == 2 && !Set.of("accept", "aceitar", "deny", "recusar", "cancel", "cancelar", "money", "dinheiro").contains(root)) return onlineSmpExcept(s);
        if (name.equals("trade") && Set.of("money", "dinheiro").contains(root) && a.length == 2) return List.of("0", "1", "10", "100", "1000");
        if (name.equals("money") && Set.of("history", "historico").contains(root) && a.length == 2) return List.of("1", "2", "3");
        if (name.equals("buy") && a.length == 2) return List.of("1", "16", "32", "64");
        if (name.equals("sell") && a.length == 1) return List.of("mao", "tudo");
        if (name.equals("market")) return marketNext(root, a);
        if (name.equals("ah")) return auctionNext(root, a);
        if (name.equals("clan")) return clanNext(root, a);
        if (name.equals("kit") && Set.of("preview", "ver").contains(root)) return kits;
        if (name.equals("smp")) return smpNext(s, a);
        return List.of();
    }

    private List<String> smpNext(CommandSender s, String[] a) {
        if (a.length == 2) return switch (a[0].toLowerCase(Locale.ROOT)) {
            case "economy" -> s.hasPermission("orbitsmp.admin.economy") ? List.of("balance", "set", "add", "remove") : List.of();
            case "mundo", "world" -> s.hasPermission("orbitsmp.admin.world") ? List.of("status", "rule", "pvp", "build", "fome", "dano", "luz") : List.of();
            case "kit" -> s.hasPermission("orbitsmp.admin.kit") ? List.of("create", "edit", "delete", "permission", "cooldown", "reload", "list") : List.of();
            case "daily" -> s.hasPermission("orbitsmp.admin.daily") ? List.of("reload") : List.of();
            default -> List.of();
        };
        if (a.length == 3 && a[0].equalsIgnoreCase("economy") && s.hasPermission("orbitsmp.admin.economy")) return a[1].equalsIgnoreCase("balance") || a[1].matches("set|add|remove") ? onlineSmp() : List.of();
        if (a.length == 4 && a[0].equalsIgnoreCase("economy") && s.hasPermission("orbitsmp.admin.economy")) return List.of("100", "1000", "10000", "100000");
        if (a.length == 3 && a[0].equalsIgnoreCase("kit") && s.hasPermission("orbitsmp.admin.kit")) return a[1].equalsIgnoreCase("create") ? List.of() : kits;
        if (a.length == 4 && a[0].equalsIgnoreCase("kit") && s.hasPermission("orbitsmp.admin.kit")) return List.of("orbitsmp.kit.eclipse", "orbitsmp.kit.astral", "orbitsmp.kit.oblivion", "orbitsmp.kit.quasar");
        if (a.length == 4 && Set.of("world", "mundo").contains(a[0].toLowerCase(Locale.ROOT))) return List.of("true", "false", "on", "off");
        return List.of();
    }

    private List<String> marketNext(String root, String[] a) {
        if (Set.of("sell", "vender").contains(root) && a.length == 2) return List.of("1", "16", "32", "64");
        if (Set.of("history", "historico").contains(root) && a.length == 2) return List.of("all", "compras", "vendas");
        if (Set.of("listings", "anuncios", "explore", "buscar").contains(root)) return List.of();
        return List.of();
    }

    private List<String> auctionNext(String root, String[] a) {
        if (Set.of("sell", "vender").contains(root) && a.length == 2) return List.of("100", "1000", "10000");
        if (Set.of("sell", "vender").contains(root) && a.length == 3) return List.of("1", "6", "12", "24", "48", "72");
        return List.of();
    }

    private List<String> clanNext(String root, String[] a) {
        if (Set.of("invite", "convidar", "kick", "expulsar").contains(root) && a.length == 2) return onlineSmpExcept(null);
        if (Set.of("accept", "join", "entrar", "info").contains(root) && a.length == 2) return List.of();
        if (Set.of("role", "cargo").contains(root) && a.length == 2) return onlineSmpExcept(null);
        if (Set.of("role", "cargo").contains(root) && a.length == 3) return List.of("coleader", "officer", "member", "vice", "oficial", "membro");
        if (Set.of("create", "criar").contains(root) && a.length == 3) return List.of("TAG");
        if (Set.of("deposit", "depositar", "withdraw", "sacar").contains(root) && a.length == 2) return List.of("100", "1000", "10000");
        if (Set.of("ally", "alianca", "aliança").contains(root) && a.length == 2) return List.of("aceitar", "recusar", "cancelar");
        if (Set.of("enemy", "rival").contains(root) && a.length == 2) return List.of("remover");
        if (Set.of("transfer", "transferir").contains(root) && a.length == 2) return onlineSmpExcept(null);
        return List.of();
    }

    private List<String> adminAreas(CommandSender sender) {
        List<String> values = new ArrayList<>(List.of("help", "ajuda"));
        if (sender.hasPermission("orbitsmp.admin.economy")) values.add("economy");
        if (sender.hasPermission("orbitsmp.admin.mundo") || sender.hasPermission("orbitsmp.admin.world")) { values.add("mundo"); values.add("world"); }
        if (sender.hasPermission("orbitsmp.admin.kit")) values.add("kit");
        if (sender.hasPermission("orbitsmp.admin.daily")) values.add("daily");
        return values;
    }

    private List<String> onlineSmp() { return Bukkit.getOnlinePlayers().stream().filter(p -> plugin.isSmpWorld(p.getWorld().getName())).map(Player::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList(); }
    private List<String> onlineSmpExcept(CommandSender sender) { return Bukkit.getOnlinePlayers().stream().filter(p -> plugin.isSmpWorld(p.getWorld().getName())).filter(p -> sender == null || !sender.getName().equalsIgnoreCase(p.getName())).map(Player::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList(); }
    private List<String> filter(List<String> values, String prefix) { String p=prefix.toLowerCase(Locale.ROOT);return values.stream().filter(Objects::nonNull).filter(v->v.toLowerCase(Locale.ROOT).startsWith(p)).distinct().limit(100).toList(); }
}
