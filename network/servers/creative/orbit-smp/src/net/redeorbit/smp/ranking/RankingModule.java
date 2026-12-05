package net.redeorbit.smp.ranking;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Public SMP rankings backed by a periodically refreshed cache. */
public final class RankingModule implements CommandExecutor {
    private final OrbitSMP plugin;
    private final EconomyService store;
    private volatile List<EconomyService.SoulRank> souls = List.of();
    private volatile List<EconomyService.Rank> money = List.of(), streaks = List.of();
    private volatile List<EconomyService.Clan> clans = List.of();
    private volatile List<EconomyService.ClanRank> clanSouls = List.of();
    private volatile List<EconomyService.PlaytimeRank> playtime = List.of();
    private volatile boolean ready, refreshing;

    public RankingModule(OrbitSMP plugin, EconomyService store) {
        this.plugin = plugin;
        this.store = store;
        Objects.requireNonNull(plugin.getCommand("ranking")).setExecutor(this);
        Objects.requireNonNull(plugin.getCommand("top")).setExecutor(this);
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::refresh, 1L, 1200L);
    }

    private void refresh() {
        if (refreshing || !plugin.isEnabled()) return;
        refreshing = true;
        var soulsFuture = store.topSouls(50, 0);
        var moneyFuture = store.top(50, 0);
        var clansFuture = store.topClans(50, 0);
        var clanSoulsFuture = store.topClanSouls(50, 0);
        var streakFuture = store.topStreaks(50, 0);
        var playtimeFuture = store.topPlaytime(50, 0);
        CompletableFuture.allOf(soulsFuture, moneyFuture, clansFuture, clanSoulsFuture, streakFuture, playtimeFuture)
            .whenComplete((ignored, error) -> {
                refreshing = false;
                if (error != null) {
                    Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                    plugin.getLogger().warning("Falha ao atualizar cache dos rankings: " + cause.getMessage());
                    return;
                }
                souls = List.copyOf(soulsFuture.join());
                money = List.copyOf(moneyFuture.join());
                clans = List.copyOf(clansFuture.join());
                clanSouls = List.copyOf(clanSoulsFuture.join());
                streaks = List.copyOf(streakFuture.join());
                playtime = List.copyOf(playtimeFuture.join());
                ready = true;
            });
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Use esse comando dentro do jogo."); return true; }
        if (!plugin.isSmpWorld(player.getWorld().getName())) { plugin.tell(player, "<red>Rankings só funcionam nos mundos do SMP."); return true; }
        String category = "souls";
        int page = 1;
        if (args.length > 0) {
            category = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "souls", "almas", "alma" -> "souls";
                case "money", "dinheiro", "moedas", "saldo" -> "money";
                case "clans", "clan", "clas", "clãs", "cla" -> "clans";
                case "clansouls", "clas-almas", "almas-clas", "almas-clãs" -> "clansouls";
                case "streak", "sequencia", "sequência", "abates" -> "streak";
                case "playtime", "tempo", "tempo-jogo", "tempo-de-jogo" -> "playtime";
                default -> "?";
            };
            if (category.equals("?")) { usage(player); return true; }
        }
        if (args.length > 1) {
            if (args.length > 2) { usage(player); return true; }
            try { page = Math.max(1, Integer.parseInt(args[1])); }
            catch (NumberFormatException ex) { plugin.tell(player, "<red>Página inválida."); return true; }
        }
        if (!ready) { plugin.tell(player, "<yellow>Rankings estão carregando. Tente de novo em instantes."); return true; }
        int offset = (page - 1) * 10;
        switch (category) {
            case "money" -> show(player, "Maiores saldos", page, money, offset, row -> "<white>" + row.name() + " <light_purple>· " + plugin.formatMoney(row.cents()));
            case "clans" -> show(player, "Clãs com mais integrantes", page, clans, offset, row -> "<white>" + row.name() + " <light_purple>[" + row.tag() + "] <gray>· " + row.members() + " integrantes");
            case "clansouls" -> show(player, "Clãs com mais almas", page, clanSouls, offset, row -> "<white>" + row.name() + " <light_purple>[" + row.tag() + "] <gray>· " + row.souls() + " almas · " + row.members() + " integrantes");
            case "playtime" -> show(player, "Maior tempo no SMP", page, playtime, offset, row -> "<white>" + row.name() + " <light_purple>· " + duration(row.millis()));
            case "streak" -> show(player, "Maiores sequências", page, streaks, offset, row -> "<white>" + row.name() + " <light_purple>· " + row.cents() + " abates seguidos");
            default -> show(player, "Maiores almas", page, souls, offset, row -> "<white>" + row.name() + " <light_purple>· " + row.souls() + " almas <gray>· " + row.kills() + " abates");
        }
        return true;
    }

    private <T> void show(Player player, String title, int page, List<T> ranking, int offset, java.util.function.Function<T, String> line) {
        plugin.tell(player, "<light_purple><bold>Ranking: " + title + " · página " + page);
        if (offset >= ranking.size()) { plugin.tell(player, "<gray>Nenhum resultado nesta página."); return; }
        int end = Math.min(offset + 10, ranking.size());
        for (int index = offset; index < end; index++) plugin.tell(player, "<dark_gray>" + (index + 1) + ". " + line.apply(ranking.get(index)));
    }

    private void usage(Player player) { plugin.tell(player, "<red>Uso: /top <almas|dinheiro|clãs|almas-clãs|sequência|tempo> [página]."); }
    private String duration(long millis) { long seconds=Math.max(0,millis/1000);long days=seconds/86400,hours=(seconds%86400)/3600,minutes=(seconds%3600)/60;if(days>0)return days+"d "+hours+"h";if(hours>0)return hours+"h "+minutes+"m";return minutes+"m"; }
}
