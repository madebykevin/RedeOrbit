package net.redeorbit.smp.economy;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.admin.EthersService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;

/** Dialog Engine wallet data and secure player-to-player currency transfers. */
public final class WalletModule implements AutoCloseable {
    private record HistoryRow(String currency, long amount, String type, String other, long at) {}
    private record Snapshot(long lumens, long ether, long essence, List<String> history) {}

    private final OrbitSMP plugin;
    private final EconomyService economy;
    private final WalletCurrencyStore extraCurrencies;
    private final EthersService ethers;
    private final Map<UUID, Snapshot> snapshots = new ConcurrentHashMap<>();
    private final DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(ZoneId.of("America/Sao_Paulo"));

    public WalletModule(OrbitSMP plugin, EconomyService economy) throws Exception {
        this.plugin = plugin;
        this.economy = economy;
        this.ethers = Objects.requireNonNull(plugin.ethers(), "EthersService ausente");
        this.extraCurrencies = new WalletCurrencyStore(new java.io.File(plugin.getDataFolder(), "wallet-currencies.db"));
    }

    public void open(Player player) {
        if (!canUse(player)) return;
        if (!Bukkit.getPluginManager().isPluginEnabled("DialogEngine")) {
            plugin.tell(player, "<red>A carteira está indisponível: Dialog Engine não está ativo.");
            return;
        }
        UUID accountId = plugin.accountId(player);
        loadSnapshot(player, accountId).whenComplete((snapshot, error) -> run(player, () -> {
            if (error != null) {
                plugin.tell(player, "<red>Não foi possível carregar sua carteira.");
                plugin.getLogger().warning("Falha ao carregar carteira de " + player.getName() + ": " + rootMessage(error));
                return;
            }
            // PlaceholderAPI supplies the Bukkit/offline UUID, while AuthMe can
            // use its own account UUID. Keep both keys so dialogs resolve either.
            snapshots.put(accountId, snapshot);
            snapshots.put(player.getUniqueId(), snapshot);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "de open orbit:wallet " + player.getName());
        }));
    }

    public void handleCommand(Player player, String[] args) {
        if (args.length == 0) {
            open(player);
            return;
        }
        if (!args[0].equalsIgnoreCase("enviar") && !args[0].equalsIgnoreCase("transferir")) {
            plugin.tell(player, "<light_purple>Uso: /carteira | /carteira enviar <jogador> <lumens|eter|essencias> <quantidade>");
            return;
        }
        if (!canUse(player)) return;
        if (args.length != 4) {
            plugin.tell(player, "<light_purple>Uso: /carteira enviar <jogador> <lumens|eter|essencias> <quantidade>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null || target.equals(player) || !plugin.isSmpWorld(target.getWorld().getName())
                || plugin.accountId(target) == null) {
            plugin.tell(player, "<red>Escolha outro jogador online e autenticado em um mundo do SMP.");
            return;
        }

        String currency = normalizeCurrency(args[2]);
        if (currency == null) {
            plugin.tell(player, "<red>Moeda inválida. Use Lumens, Éter ou Essências.");
            return;
        }
        long amount;
        try {
            BigDecimal parsed = new BigDecimal(args[3].replace(',', '.'));
            if (parsed.signum() <= 0) throw new NumberFormatException();
            if (currency.equals("LUMENS")) {
                amount = parsed.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
                if (amount > plugin.maxTransferCents()) throw new ArithmeticException("transfer-limit");
            } else {
                amount = parsed.setScale(0, RoundingMode.UNNECESSARY).longValueExact();
            }
        } catch (ArithmeticException ex) {
            if ("transfer-limit".equals(ex.getMessage())) plugin.tell(player, "<red>Valor excede o limite de transferência.");
            else plugin.tell(player, "<red>Quantidade inválida. Lumens aceitam até duas casas decimais; Éter e Essências usam números inteiros.");
            return;
        } catch (Exception ex) {
            plugin.tell(player, "<red>Quantidade inválida. Lumens aceitam até duas casas decimais; Éter e Essências usam números inteiros.");
            return;
        }

        UUID fromId = plugin.accountId(player);
        UUID toId = plugin.accountId(target);
        if (fromId == null || toId == null) {
            plugin.tell(player, "<red>Não foi possível confirmar as contas dos dois jogadores.");
            return;
        }
        CompletableFuture<Boolean> transfer = currency.equals("LUMENS")
                ? economy.transfer(fromId, player.getName(), toId, target.getName(), amount)
                : currency.equals("ETHER")
                ? CompletableFuture.completedFuture(ethers.transfer(fromId, toId, amount))
                : extraCurrencies.transfer(fromId, player.getName(), toId, target.getName(), currency, amount);
        transfer.whenComplete((success, error) -> run(player, () -> {
            if (error != null) {
                plugin.tell(player, "<red>Não foi possível concluir a transferência. Confira o saldo e tente novamente.");
                plugin.getLogger().warning("Falha na transferência da carteira de " + player.getName() + ": " + rootMessage(error));
                open(player);
                return;
            }
            if (!Boolean.TRUE.equals(success)) {
                plugin.tell(player, "<red>Saldo insuficiente para concluir essa transferência.");
                open(player);
                return;
            }
            String displayAmount = currency.equals("LUMENS") ? plugin.formatMoneyExact(amount) : integer(amount);
            String displayCurrency = currencyLabel(currency);
            plugin.tell(player, "<green>Você enviou <white>" + displayAmount + " " + displayCurrency + "<green> para <white>" + target.getName() + "<green>.");
            if (target.isOnline()) plugin.tell(target, "<green>Você recebeu <white>" + displayAmount + " " + displayCurrency + "<green> de <white>" + player.getName() + "<green>.");
            open(player);
        }));
    }

    /** PlaceholderAPI values consumed by Dialog Engine at the moment the dialog opens. */
    public String placeholder(UUID accountId, String parameter) {
        Snapshot snapshot = snapshots.get(accountId);
        if (snapshot == null) return "Sem dados";
        String key = parameter.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "wallet_lumens" -> plugin.formatMoneyExact(snapshot.lumens());
            case "wallet_ether" -> integer(snapshot.ether());
            case "wallet_essence" -> integer(snapshot.essence());
            default -> {
                if (key.startsWith("wallet_history_")) {
                    try {
                        int index = Integer.parseInt(key.substring("wallet_history_".length())) - 1;
                        yield index >= 0 && index < snapshot.history().size() ? snapshot.history().get(index) : "Sem movimentação";
                    } catch (NumberFormatException ignored) { yield null; }
                }
                yield null;
            }
        };
    }

    private boolean canUse(Player player) {
        if (!plugin.isSmpWorld(player.getWorld().getName())) {
            plugin.tell(player, "<red>A carteira só pode ser usada nos mundos do SMP.");
            return false;
        }
        if (plugin.accountId(player) == null) {
            plugin.tell(player, "<red>Entre na sua conta antes de usar a carteira.");
            return false;
        }
        return true;
    }

    private CompletableFuture<Snapshot> loadSnapshot(Player player, UUID accountId) {
        CompletableFuture<Long> lumens = economy.balance(accountId, player.getName());
        CompletableFuture<Long> ether = CompletableFuture.completedFuture(ethers.balance(accountId));
        CompletableFuture<Long> essence = extraCurrencies.balance(accountId, player.getName(), "ESSENCE");
        CompletableFuture<List<EconomyService.Entry>> lumenHistory = economy.history(accountId, 8);
        CompletableFuture<List<WalletCurrencyStore.Entry>> extraHistory = extraCurrencies.history(accountId, 12);
        return CompletableFuture.allOf(lumens, ether, essence, lumenHistory, extraHistory).thenApply(ignored -> {
            List<HistoryRow> rows = new ArrayList<>();
            for (EconomyService.Entry row : lumenHistory.join()) rows.add(new HistoryRow("LUMENS", row.cents(), row.type(), row.otherName(), row.createdAt()));
            for (WalletCurrencyStore.Entry row : extraHistory.join()) rows.add(new HistoryRow(row.currency(), row.amount(), row.type(), row.otherName(), row.createdAt()));
            rows.sort(Comparator.comparingLong(HistoryRow::at).reversed());
            List<String> history = rows.stream().limit(3).map(this::formatHistory).toList();
            return new Snapshot(lumens.join(), ether.join(), essence.join(), history);
        });
    }

    private String formatHistory(HistoryRow row) {
        boolean incoming = row.amount() >= 0;
        long magnitude = row.amount() == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(row.amount());
        String amount = row.currency().equals("LUMENS")
                ? plugin.formatMoneyExact(magnitude)
                : integer(magnitude) + " " + currencyLabel(row.currency());
        String other = Objects.requireNonNullElse(row.other(), "—").replaceAll("[\\r\\n]+", " ").trim();
        if (other.length() > 14) other = other.substring(0, 13) + "…";
        return (incoming ? "+ " : "- ") + amount + " | " + other + " | "
                + timeFormat.format(Instant.ofEpochMilli(row.at()));
    }

    private void run(Player player, Runnable action) {
        if (!player.isOnline()) return;
        Bukkit.getScheduler().runTask(plugin, () -> { if (player.isOnline()) action.run(); });
    }

    private static String normalizeCurrency(String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "lumens", "lumen", "lum" -> "LUMENS";
            case "eter", "éter", "ether" -> "ETHER";
            case "essencia", "essencias", "essência", "essências", "essence" -> "ESSENCE";
            default -> null;
        };
    }

    private static String currencyLabel(String currency) {
        return switch (currency) { case "LUMENS" -> "Lumens"; case "ETHER" -> "Éter"; case "ESSENCE" -> "Essências"; default -> currency; };
    }

    private static String integer(long value) { return NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR")).format(value); }

    private static String rootMessage(Throwable error) {
        while (error instanceof CompletionException && error.getCause() != null) error = error.getCause();
        return Objects.requireNonNullElse(error.getMessage(), error.getClass().getSimpleName());
    }

    @Override public void close() {
        snapshots.clear();
        extraCurrencies.close();
    }
}
