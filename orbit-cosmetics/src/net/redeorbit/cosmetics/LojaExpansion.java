package net.redeorbit.cosmetics;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@code %orbitloja_*%}: saldo, combo, ofertas do dia e rótulos dos itens para os menus.
 * <ul>
 * <li>{@code balance}, {@code combo_label}, {@code combo_items}, {@code combo_price}, {@code combo_reset}, {@code daily_reset}</li>
 * <li>{@code daily_N_label} (N de 1 a 6), {@code daily_N_desc} e {@code daily_N_price} (preço do card ou "✔ Adquirido")</li>
 * <li>{@code emote_N_label}, {@code aura_N_label}, {@code skin_N_label} e o mesmo com {@code _desc}</li>
 * <li>Para lore de menu (CustomMenus quebra a linha no \n): {@code combo_items_lines} (um item por linha) e
 * {@code <cat>_N_desclines} / {@code daily_N_desclines} (descrição quebrada em linhas de até 32 caracteres)</li>
 * <li>{@code aura_active}</li>
 * </ul>
 */
final class LojaExpansion extends PlaceholderExpansion {
    private final OrbitCosmetics plugin;

    /** Modelos que se alternam nos ícones das categorias do menu principal (trocam a cada 3 segundos). */
    static final List<String> AURA_ICONS = List.of("aurora", "nebulosa", "chuva-de-estrelas", "anel-orbital", "pulso-solar", "halo-celestial", "vaga-lumes", "lotus-lunar",
            "cometas", "runas-arcanas", "cristais-de-gelo", "brasas-vivas", "eclipse", "mare-cristalina", "constelacao", "asas-celestiais");
    static final List<String> SKIN_ICONS = List.of("espada-cosmica", "machado-nebuloso", "picareta-estelar", "lamina-supernova", "gume-buraco-negro", "sabre-aurora", "espada-eclipse",
            "machado-meteoro", "machado-europa", "picareta-asteroide", "picareta-quasar", "arco-constelacao", "maca-pulsar");
    static final long ICON_MS = 3000;

    /** Índice do ícone atual; igual para todos os jogadores no mesmo instante. */
    static int iconIndex(int size) { return (int) ((System.currentTimeMillis() / ICON_MS) % size); }

    private static String icon(String folder, List<String> ids) { return "orbit:" + folder + "/" + ids.get(iconIndex(ids.size())); }

    LojaExpansion(OrbitCosmetics plugin) { this.plugin = plugin; }

    @Override public String getIdentifier() { return "orbitloja"; }
    @Override public String getAuthor() { return "Rede Orbit"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) return "";
        UUID id = player.getUniqueId();
        Store store = plugin.store();
        String key = params.toLowerCase(Locale.ROOT);
        switch (key) {
            case "balance": return Store.fmt(store.ethers().balance(id));
            case "combo_label": return store.comboLabel(id);
            case "combo_price": return Store.fmt(store.comboPrice(id));
            case "combo_items": {
                StringBuilder out = new StringBuilder();
                for (Catalog.Item item : store.combo()) { if (out.length() > 0) out.append(" + "); out.append(store.owns(id, item.id()) ? "✔ " : "").append(item.name()); }
                return out.toString();
            }
            case "combo_items_lines": {
                StringBuilder out = new StringBuilder();
                for (Catalog.Item item : store.combo()) { if (out.length() > 0) out.append('\n'); out.append(store.owns(id, item.id()) ? "✔ " : "- ").append(item.name()); }
                return out.toString();
            }
            case "daily_reset": return store.dailyReset();
            case "combo_reset": return store.comboReset();
            case "aura_icon": return icon("aura", AURA_ICONS);
            case "skin_icon": return icon("skin", SKIN_ICONS);
            case "aura_active": {
                Catalog.Item item = Catalog.byId(store.aura(id));
                return item == null ? "nenhuma" : item.name();
            }
            default: break;
        }
        String[] parts = key.split("_");
        if (parts.length != 3) return null;
        int n;
        try { n = Integer.parseInt(parts[1]); } catch (NumberFormatException e) { return null; }
        boolean lines = parts[2].equals("desclines");
        boolean desc = lines || parts[2].equals("desc");
        boolean price = parts[2].equals("price");
        if (!desc && !price && !parts[2].equals("label")) return null;
        Catalog.Item item;
        if (parts[0].equals("daily")) {
            List<Catalog.Item> daily = store.daily();
            if (n < 1 || n > daily.size()) return "";
            item = daily.get(n - 1);
            return desc ? (lines ? wrap(item.desc()) : item.desc()) : price ? store.dailyPriceLabel(id, item) : store.dailyLabel(id, item);
        }
        Catalog.Cat cat = Catalog.Cat.of(parts[0]);
        if (cat == null) return null;
        List<Catalog.Item> items = Catalog.of(cat);
        if (n < 1 || n > items.size()) return "";
        item = items.get(n - 1);
        if (price) return null;
        return desc ? (lines ? wrap(item.desc()) : item.desc()) : store.label(id, item, store.price(id, item));
    }

    /** Quebra o texto em linhas de até 32 caracteres, sem cortar palavras. */
    static String wrap(String text) {
        StringBuilder out = new StringBuilder();
        int line = 0;
        for (String word : text.split(" ")) {
            if (line > 0 && line + 1 + word.length() > 32) { out.append('\n'); line = 0; }
            else if (line > 0) { out.append(' '); line++; }
            out.append(word);
            line += word.length();
        }
        return out.toString();
    }
}
