package net.redeorbit.cosmetics;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Posse global, preços, combo, ofertas do dia e compra com Éteres. */
final class Store {
    enum Result { OK, ALREADY, NO_FUNDS, UNAVAILABLE, FAILED }

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final NumberFormat NUMBER = NumberFormat.getIntegerInstance(new Locale("pt", "BR"));

    private final OrbitCosmetics plugin;
    private final Ethers ethers = new Ethers();
    private final Map<UUID, Set<String>> owned = new ConcurrentHashMap<>();
    private final Map<UUID, String> aura = new ConcurrentHashMap<>();
    private volatile Db db;

    Store(OrbitCosmetics plugin) { this.plugin = plugin; }

    void database(Db db) { this.db = db; }
    boolean ready() { return db != null && ethers.available(); }
    Ethers ethers() { return ethers; }
    static String fmt(long value) { return NUMBER.format(value); }

    // ---------- posse ----------
    void load(UUID id) {
        Db database = db;
        if (database == null) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Set<String> items = database.owned(id);
                String equipped = database.aura(id);
                Set<String> set = ConcurrentHashMap.newKeySet();
                set.addAll(items);
                owned.put(id, set);
                if (equipped != null && items.contains(equipped)) aura.put(id, equipped); else aura.remove(id);
            } catch (SQLException e) {
                plugin.getLogger().warning("Não consegui carregar os cosméticos de " + id + ": " + e.getMessage());
            }
        });
    }

    void unload(UUID id) { owned.remove(id); aura.remove(id); }
    boolean loaded(UUID id) { return owned.containsKey(id); }
    boolean owns(UUID id, String item) { Set<String> set = owned.get(id); return set != null && set.contains(item); }
    String aura(UUID id) { return aura.get(id); }
    Set<String> ownedSet(UUID id) { return owned.getOrDefault(id, Set.of()); }

    /** Registra a posse no cache e no banco; se o banco falhar, desfaz o cache. */
    void grant(UUID id, String item) {
        owned.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).add(item);
        Db database = db;
        if (database == null) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try { database.addOwned(id, item); }
            catch (SQLException e) { plugin.getLogger().severe("Falha ao gravar o cosmético " + item + " de " + id + ": " + e.getMessage()); }
        });
    }

    void revoke(UUID id, String item) {
        Set<String> set = owned.get(id);
        if (set != null) set.remove(item);
        if (item.equals(aura.get(id))) setAura(id, null);
        Db database = db;
        if (database == null) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try { database.removeOwned(id, item); }
            catch (SQLException e) { plugin.getLogger().warning("Falha ao remover o cosmético " + item + ": " + e.getMessage()); }
        });
    }

    void setAura(UUID id, String item) {
        if (item == null) aura.remove(id); else aura.put(id, item);
        Db database = db;
        if (database == null) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try { database.setAura(id, item); }
            catch (SQLException e) { plugin.getLogger().warning("Falha ao gravar a aura equipada: " + e.getMessage()); }
        });
    }

    // ---------- preços ----------
    int price(Catalog.Item item) { return Math.max(1, plugin.getConfig().getInt("precos." + item.id(), item.price())); }

    /**
     * Desconto de coleção: cada aura que o jogador já tem tira {@code colecao.percentual-por-aura}% das próximas auras,
     * até {@code colecao.maximo}%. Incentiva completar a coleção sem precisar pagar no site.
     */
    int collectionPercent(UUID id, Catalog.Item item) {
        if (item.cat() != Catalog.Cat.AURA) return 0;
        int per = Math.max(0, plugin.getConfig().getInt("colecao.percentual-por-aura", 3));
        int max = Math.min(90, Math.max(0, plugin.getConfig().getInt("colecao.maximo", 30)));
        int count = 0;
        for (String owned : ownedSet(id)) { Catalog.Item it = Catalog.byId(owned); if (it != null && it.cat() == Catalog.Cat.AURA) count++; }
        return Math.min(max, count * per);
    }

    /** Preço para este jogador, já com o desconto de coleção. */
    int price(UUID id, Catalog.Item item) { return Math.max(1, price(item) * (100 - collectionPercent(id, item)) / 100); }

    /** Preço da oferta do dia para este jogador (desconto do dia e de coleção somados, até 90%). */
    int dailyPrice(UUID id, Catalog.Item item) {
        int percent = Math.min(90, Math.max(0, plugin.getConfig().getInt("diario.desconto-percentual", 20)) + collectionPercent(id, item));
        return Math.max(1, price(item) * (100 - percent) / 100);
    }

    int dailyPrice(Catalog.Item item) {
        int percent = Math.min(90, Math.max(0, plugin.getConfig().getInt("diario.desconto-percentual", 20)));
        return Math.max(1, price(item) * (100 - percent) / 100);
    }

    // ---------- rotação ----------
    /** Dias desde {@code combo.inicio} (horário de Brasília). */
    long daysSinceStart() {
        LocalDate start;
        try { start = LocalDate.parse(plugin.getConfig().getString("combo.inicio", "2026-12-08")); }
        catch (RuntimeException e) { start = LocalDate.of(2026, 12, 8); }
        return LocalDate.now(ZONE).toEpochDay() - start.toEpochDay();
    }

    int bannerDays() { return Math.max(1, plugin.getConfig().getInt("combo.dias", 14)); }

    /** Índice do banner no ar e do dia da loja rotativa, usados também no id da tela desenhada. */
    int bannerIndex() {
        int size = plugin.getConfig().getList("combo.rotacao", List.of()).size();
        return size == 0 ? 0 : (int) Math.floorMod(Math.floorDiv(daysSinceStart(), bannerDays()), (long) size);
    }

    int dayIndex() {
        int size = plugin.getConfig().getList("diario.rotacao", List.of()).size();
        return size == 0 ? 0 : (int) Math.floorMod(daysSinceStart(), (long) size);
    }

    /** Tela desenhada da loja para hoje: {@code eterloja_b<banner>_d<dia>}. */
    String shopScreen() { return "eterloja_b" + bannerIndex() + "_d" + dayIndex(); }

    private List<Catalog.Item> rotation(String path, int index) {
        List<?> lists = plugin.getConfig().getList(path, List.of());
        List<Catalog.Item> out = new ArrayList<>();
        if (lists.isEmpty() || !(lists.get(index) instanceof List<?> ids)) return out;
        boolean emotes = plugin.getConfig().getBoolean("emotes.ativo", true);
        for (Object raw : ids) {
            Catalog.Item item = Catalog.byId(String.valueOf(raw));
            if (item != null && !out.contains(item) && (emotes || item.cat() != Catalog.Cat.EMOTE)) out.add(item);
        }
        return out;
    }

    String comboReset() {
        long left = bannerDays() - Math.floorMod(daysSinceStart(), (long) bannerDays());
        ZonedDateTime now = ZonedDateTime.now(ZONE);
        Duration untilMidnight = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(ZONE));
        long days = left - 1;
        return "Termina em " + (days > 0 ? days + "d " : "") + untilMidnight.toHours() + "h";
    }

    /** Seis ofertas, trocadas à meia-noite (horário de Brasília), seguindo {@code diario.rotacao}; sem rotação, sorteio do dia. */
    List<Catalog.Item> daily() {
        List<Catalog.Item> fixed = rotation("diario.rotacao", dayIndex());
        if (!fixed.isEmpty()) return List.copyOf(fixed);
        int size = Math.max(1, Math.min(Catalog.ALL.size() - (plugin.getConfig().getBoolean("emotes.ativo", true) ? 0 : Catalog.of(Catalog.Cat.EMOTE).size()), plugin.getConfig().getInt("diario.itens", 6)));
        List<Catalog.Item> pool = new ArrayList<>();
        boolean emotes = plugin.getConfig().getBoolean("emotes.ativo", true);
        for (Catalog.Item item : Catalog.ALL) if (emotes || item.cat() != Catalog.Cat.EMOTE) pool.add(item);
        Collections.shuffle(pool, new Random(LocalDate.now(ZONE).toEpochDay() * 7919L + 13L));
        return List.copyOf(pool.subList(0, size));
    }

    String dailyReset() {
        ZonedDateTime now = ZonedDateTime.now(ZONE);
        Duration left = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(ZONE));
        return "Troca em " + left.toHours() + "h " + (left.toMinutesPart()) + "min";
    }

    /** Itens do banner no ar ({@code combo.rotacao}); sem rotação, {@code combo.itens}. */
    List<Catalog.Item> combo() {
        List<Catalog.Item> banner = rotation("combo.rotacao", bannerIndex());
        if (!banner.isEmpty()) return banner;
        List<Catalog.Item> out = new ArrayList<>();
        for (String id : plugin.getConfig().getStringList("combo.itens")) {
            Catalog.Item item = Catalog.byId(id);
            if (item != null && !out.contains(item) && (item.cat() != Catalog.Cat.EMOTE || plugin.getConfig().getBoolean("emotes.ativo", true))) out.add(item);
        }
        return out;
    }

    int comboFull(UUID id) {
        int sum = 0;
        for (Catalog.Item item : combo()) if (!owns(id, item.id())) sum += price(item);
        return sum;
    }

    int comboPrice(UUID id) {
        int percent = Math.min(90, Math.max(0, plugin.getConfig().getInt("combo.desconto-percentual", 25)));
        int full = comboFull(id);
        return full == 0 ? 0 : Math.max(1, full * (100 - percent) / 100);
    }

    // ---------- compra ----------
    Result buy(Player player, Catalog.Item item, int price) {
        UUID id = player.getUniqueId();
        if (!ready() || !loaded(id)) return Result.UNAVAILABLE;
        if (owns(id, item.id())) return Result.ALREADY;
        if (ethers.balance(id) < price) return Result.NO_FUNDS;
        if (!ethers.withdraw(id, price)) return Result.FAILED;
        grant(id, item.id());
        return Result.OK;
    }

    Result buyCombo(Player player) {
        UUID id = player.getUniqueId();
        if (!ready() || !loaded(id)) return Result.UNAVAILABLE;
        int price = comboPrice(id);
        if (price == 0) return Result.ALREADY;
        if (ethers.balance(id) < price) return Result.NO_FUNDS;
        if (!ethers.withdraw(id, price)) return Result.FAILED;
        for (Catalog.Item item : combo()) if (!owns(id, item.id())) grant(id, item.id());
        return Result.OK;
    }

    // ---------- textos dos botões ----------
    String useLabel(Catalog.Item item) {
        return switch (item.cat()) {
            case EMOTE -> "usar";
            case AURA -> "ativar";
            case SKIN -> "aplicar";
        };
    }

    /** Rótulo de um item numa lista: preço se não for seu, ação se já for. */
    String label(UUID id, Catalog.Item item, int price) {
        if (!loaded(id)) return item.name() + " - carregando...";
        if (owns(id, item.id())) {
            if (item.cat() == Catalog.Cat.AURA && item.id().equals(aura.get(id))) return "✔ " + item.name() + " - ativa (clique para remover)";
            return "✔ " + item.name() + " - " + useLabel(item);
        }
        int off = collectionPercent(id, item);
        return item.name() + " - " + fmt(price) + " Éteres" + (off > 0 ? " (-" + off + "% coleção)" : "");
    }

    /** Preço do card da loja rotativa: "✔ Adquirido" ou o valor com desconto. */
    String dailyPriceLabel(UUID id, Catalog.Item item) {
        if (!loaded(id)) return "...";
        if (owns(id, item.id())) return "✔ Adquirido";
        return fmt(dailyPrice(id, item)) + " Éteres";
    }

    String dailyLabel(UUID id, Catalog.Item item) {
        if (owns(id, item.id())) return "✔ " + item.name() + " - " + useLabel(item);
        return item.name() + " - " + fmt(dailyPrice(id, item)) + " Éteres (era " + fmt(price(item)) + ")";
    }

    String comboLabel(UUID id) {
        int price = comboPrice(id);
        if (price == 0) return "Combo já adquirido";
        return "Comprar combo - " + fmt(price) + " Éteres (em vez de " + fmt(comboFull(id)) + ")";
    }
}
